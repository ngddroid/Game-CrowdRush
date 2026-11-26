package com.ngstudio.crowdrush

import android.os.Bundle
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
import com.ngstudio.crowdrush.engine.RushEngine
import com.ngstudio.crowdrush.ui.screens.GameRoot
import com.ngstudio.crowdrush.world.ArenaFeedback

class MainActivity : ComponentActivity() {
    private lateinit var engine: RushEngine
    private lateinit var state: AppState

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
}
