package com.ngstudio.crowdrush

import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.ngstudio.crowdrush.app.AppState
import com.ngstudio.crowdrush.app.CrowdRushApp
import com.ngstudio.crowdrush.app.LocalServices
import com.ngstudio.crowdrush.engine.Gfx
import com.ngstudio.crowdrush.engine.GlHost
import com.ngstudio.crowdrush.engine.GodotRenderHost
import com.ngstudio.crowdrush.engine.RushEngine
import com.ngstudio.crowdrush.ui.screens.GameRoot
import com.ngstudio.crowdrush.world.ArenaFeedback

class MainActivity : ComponentActivity() {
    private lateinit var engine: RushEngine
    private lateinit var state: AppState
    private var godotHost: GodotRenderHost? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val ctl = WindowCompat.getInsetsController(window, window.decorView)
        ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ctl.hide(WindowInsetsCompat.Type.navigationBars())

        val svc = (application as CrowdRushApp).services
        lateinit var appState: AppState
        val feedback = object : ArenaFeedback {
            override fun sound(name: String, volume: Float, rate: Float) = svc.sounds.play(name, volume, rate)
            override fun haptic(kind: Int) = svc.haptics.play(kind)
            override fun cue(type: Int, value: Int) { runOnUiThread { appState.postCue(type, value) } }
        }
        engine = RushEngine(this, feedback)
        engine.qualitySetting = svc.profile.value.settings.quality
        val forceClassic = BuildConfig.DEBUG && intent?.getBooleanExtra("classic", false) == true
        attachRenderer(svc.profile.value.settings.engine == 0 && !forceClassic)
        appState = AppState(svc, engine)
        state = appState

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!appState.back()) finish()
            }
        })

        if (BuildConfig.DEBUG) {
            val lv = intent?.getIntExtra("level", 0) ?: 0
            if (lv > 0) appState.debugStartLevel = lv
        }

        setContent {
            CompositionLocalProvider(LocalServices provides svc) {
                GameRoot(appState)
            }
        }
    }

    /** Godot renderer by default; the classic GLES renderer if chosen in Settings or if Godot cannot start. */
    private fun attachRenderer(wantGodot: Boolean) {
        if (wantGodot) {
            Gfx.godot = true
            // debug builds: `--es gargs "shadows=0 msaa=0 scale=0.8"` overrides render settings for profiling
            val dbgArgs = if (BuildConfig.DEBUG) (intent?.getStringExtra("gargs") ?: "").split(' ').filter { it.isNotBlank() } else emptyList()
            val host = GodotRenderHost(this, engine, dbgArgs)
            engine.host = host
            if (host.start()) {
                godotHost = host
                Log.i("RushEngine", "renderer: Godot")
                return
            }
            Log.w("RushEngine", "Godot unavailable, using the classic renderer")
        }
        Gfx.godot = false
        engine.host = GlHost(this, engine)
        Log.i("RushEngine", "renderer: classic GLES")
    }

    override fun onStart() {
        super.onStart()
        godotHost?.onStart()
    }

    override fun onResume() {
        super.onResume()
        engine.onResume()
        state.svc.music.resume()
    }

    override fun onPause() {
        super.onPause()
        engine.onPause()
        state.svc.music.pause()
        engine.paused = true
    }

    override fun onStop() {
        super.onStop()
        godotHost?.onStop()
    }

    override fun onDestroy() {
        val gh = godotHost
        if (gh != null) {
            gh.onDestroy()
            // Godot cannot be restarted inside the same process: finish cleanly so the next launch starts fresh.
            if (isFinishing) {
                state.svc.profile.flush()
                super.onDestroy()
                android.os.Process.killProcess(android.os.Process.myPid())
                return
            }
        }
        super.onDestroy()
    }
}
