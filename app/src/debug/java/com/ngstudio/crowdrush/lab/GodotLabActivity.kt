package com.ngstudio.crowdrush.lab

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import androidx.fragment.app.FragmentActivity
import org.godotengine.godot.Godot
import org.godotengine.godot.GodotFragment
import org.godotengine.godot.GodotHost
import org.godotengine.godot.plugin.GodotPlugin
import org.godotengine.godot.plugin.UsedByGodot
import kotlin.math.cos
import kotlin.math.sin

/**
 * Debug-only Godot performance lab.
 * adb shell am start -n com.ngstudio.crowdrush/.lab.GodotLabActivity --es args "count=600 shadows=1 glow=1 msaa=2 scale=1" --es method mobile
 */
class GodotLabActivity : FragmentActivity(), GodotHost {
    private var fragment: GodotFragment? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this).apply { id = View.generateViewId() }
        setContentView(root)
        val f = GodotFragment()
        supportFragmentManager.beginTransaction().replace(root.id, f).commitNow()
        fragment = f
    }

    override fun getActivity(): Activity = this
    override fun getGodot(): Godot = Godot.getInstance(this)

    override fun getCommandLine(): List<String> {
        val method = intent?.getStringExtra("method") ?: "mobile"
        val args = (intent?.getStringExtra("args") ?: "").split(' ').filter { it.isNotBlank() }
        val base = if (method == "compat") listOf("--rendering-method", "gl_compatibility", "--rendering-driver", "opengl3")
        else listOf("--rendering-method", "mobile", "--rendering-driver", "vulkan")
        return base + listOf("++", "lab") + args
    }

    override fun getHostPlugins(engine: Godot): Set<GodotPlugin> = setOf(LabBridge(engine))
}

/** Generates a running crowd's instance data on the Kotlin side, like the real game will. */
class LabBridge(godot: Godot) : GodotPlugin(godot) {
    override fun getPluginName() = "RushBridge"
    private var buf = FloatArray(0)
    private var t = 0f
    private var last = 0L

    @UsedByGodot
    fun labFrame(count: Int): FloatArray {
        val now = System.nanoTime()
        val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceIn(0f, 0.1f)
        last = now
        t += dt
        if (buf.size != count * 20) buf = FloatArray(count * 20)
        val d = buf
        for (i in 0 until count) {
            val o = i * 20
            val lane = (i % 24) - 11.5f
            val z = -((i / 24) * 1.1f + t * 3f) % 60f
            val x = lane * 0.4f + sin(t * 2f + i) * 0.1f
            val yaw = if (i % 2 == 0) 0f else 3.14159f
            val c = cos(yaw); val s = sin(yaw)
            // basis rows + origin (Godot MultiMesh 3D layout)
            d[o] = c; d[o + 1] = 0f; d[o + 2] = s; d[o + 3] = x
            d[o + 4] = 0f; d[o + 5] = 1f; d[o + 6] = 0f; d[o + 7] = 0.35f
            d[o + 8] = -s; d[o + 9] = 0f; d[o + 10] = c; d[o + 11] = z
            val enemy = i % 2 == 1
            d[o + 12] = if (enemy) 0.55f else 0.95f; d[o + 13] = if (enemy) 0.3f else 0.9f; d[o + 14] = if (enemy) 0.85f else 0.95f; d[o + 15] = 1f
            d[o + 16] = i * 0.37f; d[o + 17] = 1f; d[o + 18] = 6f; d[o + 19] = 0f
        }
        return d
    }
}
