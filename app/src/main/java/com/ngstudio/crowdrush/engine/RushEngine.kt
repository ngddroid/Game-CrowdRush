package com.ngstudio.crowdrush.engine

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.res.ResourcesCompat
import com.ngstudio.crowdrush.R
import com.ngstudio.crowdrush.levels.LevelBlueprint
import com.ngstudio.crowdrush.levels.LevelForge
import com.ngstudio.crowdrush.sim.Arena
import com.ngstudio.crowdrush.sim.Loadout
import com.ngstudio.crowdrush.world.ArenaDressing
import com.ngstudio.crowdrush.world.ArenaFeedback
import com.ngstudio.crowdrush.world.ArenaScene
import com.ngstudio.crowdrush.world.Cosmetics
import com.ngstudio.crowdrush.world.DioramaScene
import com.ngstudio.crowdrush.world.MeshBank
import com.ngstudio.crowdrush.world.Themes
import java.util.concurrent.Executors
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10

/** Multisampled config chooser (4x MSAA when available; Mali resolves it almost for free). */
private class MsaaChooser : GLSurfaceView.EGLConfigChooser {
    override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
        val EGL_OPENGL_ES3_BIT = 0x40
        fun attempt(samples: Int): EGLConfig? {
            val attrs = mutableListOf(
                EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, 16, EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
            )
            if (samples > 0) attrs += listOf(EGL10.EGL_SAMPLE_BUFFERS, 1, EGL10.EGL_SAMPLES, samples)
            attrs += EGL10.EGL_NONE
            val arr = attrs.toIntArray()
            val num = IntArray(1)
            egl.eglChooseConfig(display, arr, null, 0, num)
            if (num[0] <= 0) return null
            val configs = arrayOfNulls<EGLConfig>(num[0])
            egl.eglChooseConfig(display, arr, configs, num[0], num)
            return configs.firstOrNull()
        }
        return attempt(4) ?: attempt(2) ?: attempt(0) ?: error("No GLES3 config")
    }
}

/**
 * Owns the GL surface and switches between the home diorama and a running level.
 * All GL work happens on the GL thread; CPU-heavy level building runs on a worker thread.
 */
@SuppressLint("ViewConstructor")
class RushEngine(context: Context, private val feedback: ArenaFeedback) : GLSurfaceView(context) {
    enum class Mode { NONE, DIORAMA, ARENA }

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val typeface = ResourcesCompat.getFont(context, R.font.lilita_one) ?: android.graphics.Typeface.DEFAULT_BOLD

    @Volatile var mode = Mode.NONE; private set
    @Volatile var arenaScene: ArenaScene? = null; private set
    @Volatile var paused = false
    @Volatile var ready = false; private set
    var onReady: (() -> Unit)? = null

    private var kit: RenderKit? = null
    private var bank: MeshBank? = null
    private var diorama: DioramaScene? = null
    private var pendingDiorama: Pair<Int, Cosmetics>? = null
    private var dioramaWorld = -1
    private var width = 1; private var height = 1
    private var lastNanos = 0L

    private val renderer = object : Renderer {
        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            // context (re)created: everything GPU-side must be rebuilt
            val k = RenderKit(TextAtlas(typeface))
            kit = k
            bank = MeshBank(k)
            diorama = null
            arenaScene?.let { /* GPU objects are gone with the old context */ }
            arenaScene = null
            // pre-warm the most used meshes so the first level starts instantly
            bank?.let { b -> b.grump; b.wheel; b.hoopPost; b.hoopBeam; b.hoopPanel; b.fortKeep; b.fortTower; b.jellyHi(0); b.jellyLo(0) }
            glClearColor(0.1f, 0.05f, 0.24f, 1f)
            if (!ready) { ready = true; main.post { onReady?.invoke() } }
            pendingDiorama?.let { (t, c) -> buildDiorama(t, c) }
            if (mode == Mode.ARENA) mode = Mode.DIORAMA
        }

        override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
            width = w; height = h
            glViewport(0, 0, w, h)
        }

        override fun onDrawFrame(gl: GL10?) {
            val now = System.nanoTime()
            val dt = if (lastNanos == 0L) 0.016f else ((now - lastNanos) / 1e9f).coerceIn(0.001f, 0.1f)
            lastNanos = now
            glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
            val aspect = width.toFloat() / height.coerceAtLeast(1)
            try {
                when (mode) {
                    Mode.DIORAMA -> diorama?.let { it.update(dt, aspect); it.draw() }
                    Mode.ARENA -> arenaScene?.let { if (!paused) it.update(dt, aspect) else it.update(0f, aspect); it.draw() }
                    Mode.NONE -> {}
                }
            } catch (t: Throwable) {
                Log.e("RushEngine", "frame failed", t)
            }
        }
    }

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(MsaaChooser())
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    private fun buildDiorama(world: Int, cos: Cosmetics) {
        val k = kit ?: return
        val b = bank ?: return
        diorama?.release()
        diorama = DioramaScene(k, b, com.ngstudio.crowdrush.world.Worlds.spec(world), cos)
        dioramaWorld = world
        pendingDiorama = null
    }

    /** Shows the home diorama (rebuilds if the theme or cosmetics changed). */
    fun showDiorama(world: Int, cos: Cosmetics) {
        queueEvent {
            val d = diorama
            if (d == null || dioramaWorld != world) {
                if (kit == null) pendingDiorama = world to cos else buildDiorama(world, cos)
            } else d.cos = cos
            arenaScene?.release(); arenaScene = null
            mode = Mode.DIORAMA
        }
        setActive(true)
    }

    fun celebrate() = queueEvent { diorama?.celebrate() }

    /**
     * Builds and starts a level. [onStarted] is called on the main thread with the scene once it is drawing.
     */
    /** Average fps of the last level (auto quality drops to low below 50). */
    @Volatile var lastLevelFps = 60

    /** [quality]: 0 auto, 1 low, 2 high (from Settings). */
    fun startLevel(level: Int, assist: Float, loadout: Loadout, cos: Cosmetics, quality: Int = 0, onStarted: (ArenaScene) -> Unit) {
        arenaScene?.let { prev -> lastLevelFps = prev.hud.avgFps }
        val q = when (quality) { 1 -> 1; 2 -> 2; else -> if (lastLevelFps < 50) 1 else 2 }
        worker.execute {
            val bp: LevelBlueprint = LevelForge.build(level, assist)
            val theme = Themes.get(bp.theme, bp.themeVariant)
            val dressing = ArenaDressing.build(bp, theme, compact = q <= 1)
            val arena = Arena(bp, loadout)
            queueEvent {
                val k = kit ?: return@queueEvent
                val b = bank ?: return@queueEvent
                arenaScene?.release()
                val scene = ArenaScene(k, b, bp, arena, dressing, theme, cos, feedback, q)
                arenaScene = scene
                paused = false
                mode = Mode.ARENA
                main.post { onStarted(scene) }
            }
        }
        setActive(true)
    }

    fun endLevel() {
        arenaScene?.let { lastLevelFps = it.hud.avgFps }
        queueEvent { arenaScene?.release(); arenaScene = null; if (mode == Mode.ARENA) mode = Mode.DIORAMA }
    }

    /** Stops continuous rendering when a fully opaque screen covers the 3D view (saves battery). */
    fun setActive(active: Boolean) {
        renderMode = if (active) RENDERMODE_CONTINUOUSLY else RENDERMODE_WHEN_DIRTY
        if (active) lastNanos = 0L
    }
}
