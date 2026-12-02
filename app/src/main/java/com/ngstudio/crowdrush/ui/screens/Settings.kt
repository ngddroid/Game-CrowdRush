package com.ngstudio.crowdrush.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.ngstudio.crowdrush.BuildConfig
import com.ngstudio.crowdrush.app.AppState
import com.ngstudio.crowdrush.app.LocalServices
import com.ngstudio.crowdrush.app.Route
import com.ngstudio.crowdrush.levels.Balance
import com.ngstudio.crowdrush.ui.kit.BodyText
import com.ngstudio.crowdrush.ui.kit.Btn
import com.ngstudio.crowdrush.ui.kit.CandyBar
import com.ngstudio.crowdrush.ui.kit.GameIcon
import com.ngstudio.crowdrush.ui.kit.GameText
import com.ngstudio.crowdrush.ui.kit.Icon
import com.ngstudio.crowdrush.ui.kit.MenuBackdrop
import com.ngstudio.crowdrush.ui.kit.Panel
import com.ngstudio.crowdrush.ui.kit.Ribbon
import com.ngstudio.crowdrush.ui.kit.RoundButton
import com.ngstudio.crowdrush.ui.kit.SectionHeader
import com.ngstudio.crowdrush.ui.kit.TextButton3D
import com.ngstudio.crowdrush.ui.kit.pressable
import com.ngstudio.crowdrush.ui.theme.GC

@Composable
fun SettingsScreen(state: AppState) {
    val svc = LocalServices.current
    val p by svc.profile.state.collectAsState()
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { state.engine.setActive(false) }
    // notifications: the toggle shows "on" only when the setting is on *and* Android lets us post
    var notifyAllowed by remember { mutableStateOf(com.ngstudio.crowdrush.notify.Notifier.canPost(ctx)) }
    fun setNotifications(on: Boolean) {
        svc.profile.update { it.copy(settings = it.settings.copy(notifications = on)) }
        com.ngstudio.crowdrush.notify.PushService.syncTopic(on)
        if (!on) com.ngstudio.crowdrush.notify.Reminders.cancelAll(ctx)
        com.ngstudio.crowdrush.telemetry.Telemetry.event("notifications_setting", "on", on.toString())
    }
    val askNotify = rememberNotificationPermission(
        onBlocked = { state.showToast("Allow notifications for Legion Rush in Android settings"); openNotificationSettings(ctx) },
    ) { granted ->
        notifyAllowed = granted
        if (granted) setNotifications(true) else state.showToast("Notifications stay off")
    }
    // coming back from Android's settings page: pick up a change made there
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) notifyAllowed = com.ngstudio.crowdrush.notify.Notifier.canPost(ctx)
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    Box(Modifier.fillMaxSize()) {
        MenuBackdrop()
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(GameIcon.BACK) { state.back() }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Ribbon("SETTINGS", color = GC.Blue, dark = androidx.compose.ui.graphics.Color(0xFF0B347A)) }
                Spacer(Modifier.width(48.dp))
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Panel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        SettingToggle(GameIcon.MUSIC, "Music", p.settings.music) { v -> svc.profile.update { it.copy(settings = it.settings.copy(music = v)) }; svc.applySettings(); if (v) svc.music.play("music_menu") }
                        SettingToggle(GameIcon.SOUND, "Sound FX", p.settings.sfx) { v -> svc.profile.update { it.copy(settings = it.settings.copy(sfx = v)) }; svc.applySettings() }
                        SettingToggle(GameIcon.VIBRATE, "Vibration", p.settings.haptics) { v -> svc.profile.update { it.copy(settings = it.settings.copy(haptics = v)) }; svc.applySettings(); svc.haptics.play(2) }
                        SettingToggle(GameIcon.BELL, "Notifications", p.settings.notifications && notifyAllowed) { v ->
                            if (v) askNotify() else setNotifications(false)
                        }
                        // graphics quality
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).background(Color.Black.copy(alpha = 0.25f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { Icon(GameIcon.SPARKLE, 26.dp) }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                GameText("Graphics", 19.sp, align = TextAlign.Start, maxLines = 1)
                                Row(Modifier.padding(top = 4.dp).background(Color(0xCC0A0E1C), RoundedCornerShape(12.dp)).padding(3.dp)) {
                                    listOf("Auto", "Low", "High", "Ultra").forEachIndexed { i, label ->
                                        val sel = p.settings.quality == i
                                        Box(Modifier.weight(1f).height(34.dp).background(if (sel) Brush.verticalGradient(listOf(GC.Gold, GC.GoldDeep)) else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)), RoundedCornerShape(10.dp))
                                            .pressable { svc.profile.update { it.copy(settings = it.settings.copy(quality = i)) }; state.engine.qualitySetting = i }, contentAlignment = Alignment.Center) {
                                            GameText(label, 14.sp, maxLines = 1, outlineWidth = 1.5.dp, color = if (sel) Color.White else GC.Lilac)
                                        }
                                    }
                                }
                                BodyText(when (p.settings.quality) {
                                    1 -> "Lighter scenery and effects for smoother play"
                                    2 -> "Full scenery, effects and anti-aliasing"
                                    3 -> if (p.settings.engine == 0) "Real-time shadows + anti-aliasing (powerful phones)" else "Ultra shadows need the Godot engine"
                                    else -> "Switches to Low automatically if the game runs slow"
                                }, 12.sp, GC.Lilac)
                            }
                        }
                        // 3D engine (Godot renderer or the classic GLES renderer); switching restarts the game
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).background(Color.Black.copy(alpha = 0.25f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { Icon(GameIcon.GEAR, 26.dp) }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                GameText("3D Engine", 19.sp, align = TextAlign.Start, maxLines = 1)
                                Row(Modifier.padding(top = 4.dp).background(Color(0xCC0A0E1C), RoundedCornerShape(12.dp)).padding(3.dp)) {
                                    listOf("Godot HQ", "Classic").forEachIndexed { i, label ->
                                        val sel = p.settings.engine == i
                                        Box(Modifier.weight(1f).height(34.dp).background(if (sel) Brush.verticalGradient(listOf(GC.Gold, GC.GoldDeep)) else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)), RoundedCornerShape(10.dp))
                                            .pressable {
                                                if (!sel) {
                                                    svc.profile.update { it.copy(settings = it.settings.copy(engine = i)) }
                                                    com.ngstudio.crowdrush.app.Restart.now(ctx, svc)
                                                }
                                            }, contentAlignment = Alignment.Center) {
                                            GameText(label, 14.sp, maxLines = 1, outlineWidth = 1.5.dp, color = if (sel) Color.White else GC.Lilac)
                                        }
                                    }
                                }
                                BodyText(if (p.settings.engine == 0) "Godot renderer · best visuals" else "Lightweight renderer for older phones", 12.sp, GC.Lilac)
                            }
                        }
                        // aim sensitivity
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).background(Color.Black.copy(alpha = 0.25f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { Icon(GameIcon.HAND, 26.dp) }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                GameText("Aim Sensitivity", 19.sp, align = TextAlign.Start, maxLines = 1)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    RoundButton(GameIcon.MINUS, size = 38.dp, iconSize = 22.dp, style = Btn.BLUE) { svc.profile.update { it.copy(settings = it.settings.copy(sensitivity = (it.settings.sensitivity - 0.1f).coerceAtLeast(0.6f))) } }
                                    CandyBar((p.settings.sensitivity - 0.6f) / 1.0f, Modifier.weight(1f).padding(horizontal = 8.dp), fill = GC.Sky, fillDark = GC.Blue, height = 20.dp,
                                        label = String.format(java.util.Locale.US, "%.1f×", p.settings.sensitivity))
                                    RoundButton(GameIcon.PLUS, size = 38.dp, iconSize = 22.dp, style = Btn.BLUE) { svc.profile.update { it.copy(settings = it.settings.copy(sensitivity = (it.settings.sensitivity + 0.1f).coerceAtMost(1.6f))) } }
                                }
                            }
                        }
                    }
                }
                SectionHeader("ABOUT")
                Panel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextButton3D("Terms & Conditions", Modifier.fillMaxWidth().height(56.dp), Btn.BLUE, 19.sp, icon = GameIcon.DOC) { state.go(Route.Legal("terms")) }
                        TextButton3D("Privacy Policy", Modifier.fillMaxWidth().height(56.dp), Btn.BLUE, 19.sp, icon = GameIcon.SHIELD) { state.go(Route.Legal("privacy")) }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TextButton3D("Rate Us", Modifier.weight(1f).height(56.dp), Btn.GOLD, 18.sp, icon = GameIcon.STAR) {
                                val uri = Uri.parse("market://details?id=${ctx.packageName}")
                                try { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri)) } catch (_: Exception) {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${ctx.packageName}")))
                                }
                            }
                            TextButton3D("Share", Modifier.weight(1f).height(56.dp), Btn.PINK, 18.sp, icon = GameIcon.SHARE) {
                                val i = Intent(Intent.ACTION_SEND).setType("text/plain")
                                    .putExtra(Intent.EXTRA_TEXT, "I'm leading a crowd army in Legion Rush! Join me: https://play.google.com/store/apps/details?id=${ctx.packageName}")
                                ctx.startActivity(Intent.createChooser(i, "Share Legion Rush"))
                            }
                        }
                        BodyText("Legion Rush: Crowd Army War · v${BuildConfig.VERSION_NAME}", 13.sp, GC.Lilac, Modifier.fillMaxWidth(), align = TextAlign.Center)
                        BodyText("Fonts: Lilita One & Fredoka (SIL Open Font License)", 12.sp, GC.Lilac.copy(alpha = 0.7f), Modifier.fillMaxWidth(), align = TextAlign.Center)
                    }
                }
                if (svc.debug) {
                    SectionHeader("DEBUG TOOLS")
                    Panel(Modifier.fillMaxWidth(), top = Color(0xFF6B2B3B), bottom = Color(0xFF3A1222), border = GC.Coral) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            BodyText("Only visible in debug builds.", 13.sp, GC.PinkLight)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TextButton3D("+10K", Modifier.weight(1f).height(52.dp), Btn.GOLD, 18.sp, icon = GameIcon.COIN) { svc.profile.update { it.copy(coins = it.coins + 10_000) } }
                                TextButton3D("+500", Modifier.weight(1f).height(52.dp), Btn.PINK, 18.sp, icon = GameIcon.GEM) { svc.profile.update { it.copy(gems = it.gems + 500) } }
                            }
                            TextButton3D("Unlock next 50 levels", Modifier.fillMaxWidth().height(52.dp), Btn.PURPLE, 17.sp) { svc.profile.update { it.copy(maxUnlocked = (it.maxUnlocked + 50).coerceAtMost(Balance.MAX_LEVEL)) } }
                            TextButton3D("Reset progress", Modifier.fillMaxWidth().height(52.dp), Btn.RED, 17.sp) { svc.profile.reset(); state.showToast("Progress reset") }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** In-app legal page: themed top bar + WebView showing the bundled HTML (offline). */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LegalScreen(state: AppState, page: String) {
    LaunchedEffect(Unit) { state.engine.setActive(false) }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF111A3A), GC.Night)))) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp).pointerInput(Unit) { detectHorizontalDragGestures { _, _ -> } }, verticalAlignment = Alignment.CenterVertically) {
            RoundButton(GameIcon.BACK) { state.back() }
            Spacer(Modifier.width(12.dp))
            GameText(if (page == "terms") "Terms & Conditions" else "Privacy Policy", 24.sp, Modifier.weight(1f), align = TextAlign.Start, maxLines = 1)
            Icon(if (page == "terms") GameIcon.DOC else GameIcon.SHIELD, 34.dp)
        }
        Box(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 8.dp).clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))) {
            AndroidView(factory = { c ->
                WebView(c).apply {
                    setBackgroundColor(android.graphics.Color.parseColor("#0A0E1C"))
                    settings.javaScriptEnabled = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: android.webkit.WebResourceRequest?): Boolean {
                            val url = request?.url ?: return false
                            if (url.scheme == "file" || url.toString().startsWith("file:///android_asset/")) return false
                            if (url.scheme == "mailto" || url.scheme == "https" || url.scheme == "http") { try { c.startActivity(Intent(Intent.ACTION_VIEW, url)) } catch (_: Exception) {} }
                            return true
                        }
                    }
                    // same files as the website (assets/legal): privacy_policy.html, terms_conditions.html, index.html
                    loadUrl("file:///android_asset/legal/" + (if (page == "terms") "terms_conditions" else "privacy_policy") + ".html")
                }
            }, modifier = Modifier.fillMaxSize())
        }
    }
    @Suppress("UNUSED_EXPRESSION") Modifier.pressable { }
}
