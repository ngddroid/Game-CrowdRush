package com.ngstudio.crowdrush.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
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
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors

/** Something that owns a drawing surface and calls [RushEngine] on its render thread every frame. */
interface RenderHost {
    val view: View
    /** Wakes the render thread (classic GL when idle). */
    fun requestRender()
    /** Continuous rendering on/off (battery saving under opaque screens). */
    fun setContinuous(on: Boolean)
    fun onHostPause()
    fun onHostResume()
}

/**
 * Owns the scenes (home diorama or a running level) independently of who draws them:
 * [GlHost] (classic GLES renderer) or [GodotRenderHost] (Godot renderer, see docs/OVERHAUL_PLAN.md).
 * All scene work happens on the host's render thread; level building runs on a worker thread.
 */
class RushEngine(context: Context, private val feedback: ArenaFeedback) {
    enum class Mode { NONE, DIORAMA, ARENA }

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val typeface = ResourcesCompat.getFont(context, R.font.lilita_one) ?: android.graphics.Typeface.DEFAULT_BOLD
    private val events = ConcurrentLinkedQueue<Runnable>()

    @Volatile var mode = Mode.NONE; private set
    @Volatile var arenaScene: ArenaScene? = null; private set
    @Volatile var paused = false
    @Volatile var ready = false; private set
    var onReady: (() -> Unit)? = null

    /** The drawing host; set once by MainActivity before the view is shown. */
    lateinit var host: RenderHost
    val view: View get() = host.view
    val usesGodot: Boolean get() = Gfx.godot

    private var kit: RenderKit? = null
    private var bank: MeshBank? = null
    private var diorama: DioramaScene? = null
    private var pendingDiorama: Pair<Int, Cosmetics>? = null
    private var dioramaRival = 0
    private var dioramaWorld = -1
    @Volatile private var width = 1
    @Volatile private var height = 1
    private var lastNanos = 0L
    @Volatile private var active = true
    private var sceneQuality = 2
    /** Settings → Graphics: 0 auto, 1 low, 2 high (+MSAA), 3 ultra (+MSAA + real-time shadows, Godot only). */
    @Volatile var qualitySetting = 0

    // ================================================================= render-thread entry points (hosts)
    /** A (new) GPU context exists: everything GPU-side must be (re)built. */
    fun onContextCreated() {
        val k = RenderKit(TextAtlas(typeface))
        kit = k
        bank = MeshBank(k)
        diorama = null
        arenaScene = null
        // pre-warm the most used meshes so the first level starts instantly
        bank?.let { b -> b.grump; b.wheel; b.hoopPost; b.hoopBeam; b.hoopPanel; b.fortKeep; b.fortTower; b.jellyHi(0); b.jellyLo(0) }
        if (!ready) { ready = true; main.post { onReady?.invoke() } }
        pendingDiorama?.let { (t, c) -> buildDiorama(t, c) }
        if (mode == Mode.ARENA) mode = Mode.DIORAMA
    }

    fun onSurfaceSize(w: Int, h: Int) { width = w.coerceAtLeast(1); height = h.coerceAtLeast(1) }

    /** Runs queued UI events, ticks and draws the current scene. */
    fun renderFrame() {
        while (true) {
            val r = events.poll() ?: break
            try { r.run() } catch (t: Throwable) { Log.e("RushEngine", "event failed", t) }
        }
        val now = System.nanoTime()
        val dt = if (lastNanos == 0L) 0.016f else ((now - lastNanos) / 1e9f).coerceIn(0.001f, 0.1f)
        lastNanos = now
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

    /** Godot host: records one frame and returns its header (see [GodotFrame]). */
    fun godotFrame(): FloatArray {
        val f = Gfx.frame
        val m = mode
        f.begin(if (m == Mode.ARENA && arenaScene != null) 2 else if (m == Mode.DIORAMA && diorama != null) 1 else 0)
        renderFrame()
        val q = if (mode == Mode.ARENA) sceneQuality else 2
        f.quality = q
        // real-time sun shadows only on Graphics → Ultra (Godot): they halve the frame rate on Mali-G57 MP1
        f.shadows = qualitySetting == 3 && q >= 2
        f.active = active
        f.msaa = qualitySetting >= 2
        return f.end()
    }

    // ================================================================= UI-thread API
    fun queueEvent(r: Runnable) { events.add(r); if (::host.isInitialized) host.requestRender() }

    private fun buildDiorama(world: Int, cos: Cosmetics) {
        val k = kit ?: return
        val b = bank ?: return
        diorama?.release()
        diorama = DioramaScene(k, b, com.ngstudio.crowdrush.world.Worlds.spec(world), cos, dioramaRival)
        dioramaWorld = world
        pendingDiorama = null
    }

    /** Shows the home diorama (rebuilds if the theme or cosmetics changed). */
    fun showDiorama(world: Int, cos: Cosmetics, rival: Int = 0) {
        queueEvent {
            dioramaRival = rival
            diorama?.let { if (it.rival != rival) it.rival = rival }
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

    /** Average fps of the last level (auto quality drops to low below 50). */
    @Volatile var lastLevelFps = 60

    /**
     * Builds and starts a level. [onStarted] is called on the main thread with the scene once it is drawing.
     * [quality]: 0 auto, 1 low, 2 high (from Settings).
     */
    fun startLevel(level: Int, assist: Float, loadout: Loadout, cos: Cosmetics, quality: Int = 0, onStarted: (ArenaScene) -> Unit) {
        arenaScene?.let { prev -> lastLevelFps = prev.hud.avgFps }
        qualitySetting = quality
        val q = when (quality) { 1 -> 1; 2, 3 -> 2; else -> if (lastLevelFps < 50) 1 else 2 }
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
                sceneQuality = q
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
    fun setActive(on: Boolean) {
        active = on
        if (on) lastNanos = 0L
        if (::host.isInitialized) host.setContinuous(on)
    }

    fun onResume() { lastNanos = 0L; if (::host.isInitialized) host.onHostResume() }
    fun onPause() { if (::host.isInitialized) host.onHostPause() }
}
