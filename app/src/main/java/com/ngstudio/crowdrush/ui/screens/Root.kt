package com.ngstudio.crowdrush.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.ngstudio.crowdrush.ads.SimulatedAdGateway
import com.ngstudio.crowdrush.app.AppState
import com.ngstudio.crowdrush.app.Popup
import com.ngstudio.crowdrush.app.Route
import com.ngstudio.crowdrush.ui.kit.GameText
import com.ngstudio.crowdrush.ui.theme.GC
import kotlinx.coroutines.delay

/** Root of the app: the 3D engine view at the back, routed screens and overlays on top. */
@Composable
fun GameRoot(state: AppState) {
    // analytics screen views + Crashlytics breadcrumbs
    val screen = screenName(state.route, state.tab)
    androidx.compose.runtime.LaunchedEffect(screen) { com.ngstudio.crowdrush.telemetry.Telemetry.screen(screen) }
    // update prompts wait for a quiet moment on Home (no other popup, not mid-battle)
    androidx.compose.runtime.LaunchedEffect(state.pendingUpdatePopup, state.popup, state.route) {
        if (state.pendingUpdatePopup == null || state.popup != null || state.route != Route.Home) return@LaunchedEffect
        delay(700)
        val p = state.pendingUpdatePopup
        if (p != null && state.popup == null && state.route == Route.Home) { state.popup = p; state.pendingUpdatePopup = null }
    }
    Box(Modifier.fillMaxSize().background(GC.Night)) {
        AndroidView(factory = { state.engine.view }, modifier = Modifier.fillMaxSize())

        AnimatedContent(
            targetState = state.route,
            transitionSpec = { (fadeIn(tween(260)) + scaleIn(tween(320), initialScale = 0.96f)) togetherWith fadeOut(tween(200)) },
            label = "route",
            contentKey = { r -> if (r is Route.Game) "game" else r.toString() },
        ) { r ->
            when (r) {
                Route.Splash -> SplashScreen(state)
                Route.Onboarding -> OnboardingScreen(state)
                Route.Home -> HomeScreen(state)
                Route.Map -> WorldMapScreen(state)
                Route.Levels -> LevelSelectScreen(state)
                is Route.Game -> GameScreen(state, r)
                Route.Settings -> SettingsScreen(state)
                is Route.Legal -> LegalScreen(state, r.page)
            }
        }

        when (val p = state.popup) {
            Popup.Daily -> DailyRewardDialog(state)
            Popup.Spin -> SpinDialog(state)
            Popup.Chest -> ChestDialog(state)
            is Popup.UnlockLevel -> UnlockLevelDialog(state, p.level)
            is Popup.Info -> InfoDialog(state, p.title, p.body)
            is Popup.AdUnlock -> AdUnlockDialog(state, p)
            Popup.Exit -> ExitDialog(state)
            is Popup.UpdateAvailable -> UpdateAvailableDialog(state)
            Popup.UpdateReady -> UpdateReadyDialog(state)
            null -> {}
        }

        (state.svc.ads as? SimulatedAdGateway)?.let { SimulatedAdOverlay(it) }

        ToastHost(state)
    }
}

@Composable
private fun ToastHost(state: AppState) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(state.toastId) {
        if (state.toastId > 0) { visible = true; delay(1800); visible = false }
    }
    val msg = state.toast
    if (visible && msg != null) {
        Box(Modifier.fillMaxSize().systemBarsPadding().padding(bottom = 120.dp), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier.background(Color(0xF00C1122), RoundedCornerShape(20.dp)).border(1.5.dp, GC.Gold.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) { GameText(msg, 17.sp, maxLines = 2) }
        }
    }
}

private fun screenName(r: Route, tab: com.ngstudio.crowdrush.app.Tab): String = when (r) {
    Route.Splash -> "splash"
    Route.Onboarding -> "onboarding"
    Route.Home -> "home_" + tab.name.lowercase()
    Route.Map -> "world_map"
    Route.Levels -> "level_select"
    is Route.Game -> "game"
    Route.Settings -> "settings"
    is Route.Legal -> "legal_" + r.page
}
