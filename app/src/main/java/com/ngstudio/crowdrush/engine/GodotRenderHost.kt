package com.ngstudio.crowdrush.engine

import android.app.Activity
import android.util.Log
import android.view.View
import android.widget.FrameLayout
import org.godotengine.godot.Godot
import org.godotengine.godot.GodotHost
import org.godotengine.godot.plugin.GodotPlugin
import org.godotengine.godot.plugin.UsedByGodot

/**
 * Godot renderer host. Godot 4.7 runs embedded in [container] (no Godot activity/fragment); its main loop
 * calls [RushBridge.frame] every frame, which ticks the Kotlin scene and returns the recorded frame.
 * The Godot project lives in /godot and is packaged at the APK assets root (res://).
 */
class GodotRenderHost(private val act: Activity, private val engine: RushEngine, private val userArgs: List<String> = emptyList()) : RenderHost, GodotHost {
    private val godot: Godot = Godot.getInstance(act)
    val container = FrameLayout(act)
    override val view: View get() = container

    /** Starts the Godot engine and its render view. Returns false if Godot cannot run on this device. */
    fun start(): Boolean = try {
        container.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> engine.onSurfaceSize(v.width, v.height) }
        val ok = godot.initEngine(this, commandLine, setOf(RushBridge(godot, engine)))
        ok && godot.onInitRenderView(this, container) != null
    } catch (t: Throwable) {
        Log.e("RushEngine", "Godot failed to start", t)
        false
    }

    private val commandLine = listOf("--rendering-method", "gl_compatibility", "--rendering-driver", "opengl3") +
        (if (userArgs.isEmpty()) emptyList() else listOf("++") + userArgs)

    // ---- GodotHost
    override fun getActivity(): Activity = act
    override fun getGodot(): Godot = godot
    override fun getCommandLine(): List<String> = commandLine
    override fun getHostPlugins(engine: Godot): Set<GodotPlugin> = emptySet()
    override fun onGodotForceQuit(instance: Godot) {
        Log.w("RushEngine", "Godot requested quit")
    }

    // ---- lifecycle (forwarded by MainActivity)
    fun onStart() = godot.onStart(this)
    fun onStop() = godot.onStop(this)
    fun onDestroy() = godot.onDestroy(this)

    /** Keeps the back key and focus with the Compose UI (Godot's view would otherwise swallow BACK). */
    fun releaseFocus() {
        val rv = godot.renderView?.view ?: return
        rv.isFocusable = false
        rv.isFocusableInTouchMode = false
        rv.clearFocus()
    }

    // ---- RenderHost
    override fun requestRender() {}
    override fun setContinuous(on: Boolean) {}
    override fun onHostPause() = godot.onPause(this)
    override fun onHostResume() { godot.onResume(this); container.post { releaseFocus() } }
}

/**
 * The Android plugin seen by GDScript as `Engine.get_singleton("RushBridge")`.
 * Every method runs on Godot's main-loop thread. Keep in sync with godot/render/game.gd.
 */
class RushBridge(godot: Godot, private val engine: RushEngine) : GodotPlugin(godot) {
    override fun getPluginName() = "RushBridge"

    @UsedByGodot fun godotReady() = engine.onContextCreated()
    @UsedByGodot fun frame(): FloatArray = engine.godotFrame()
    @UsedByGodot fun cmdData(slot: Int): FloatArray = Gfx.frame.slotData(slot)
    @UsedByGodot fun takeNewMeshes(): IntArray = GodotMeshes.takeAdded()
    @UsedByGodot fun takeFreedMeshes(): IntArray = GodotMeshes.takeFreed()
    @UsedByGodot fun meshInfo(id: Int): IntArray = GodotMeshes.info(id)
    @UsedByGodot fun meshStream(id: Int, k: Int): ByteArray = GodotMeshes.stream(id, k)
    @UsedByGodot fun meshDone(id: Int) = GodotMeshes.done(id)
    @UsedByGodot fun atlasVersion(): Int = GodotAtlas.version
    @UsedByGodot fun atlasInfo(): IntArray = intArrayOf(GodotAtlas.width, GodotAtlas.height)
    @UsedByGodot fun atlasBytes(): ByteArray = GodotAtlas.bytes
}
