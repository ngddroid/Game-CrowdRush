package com.ngstudio.crowdrush.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ngstudio.crowdrush.R
import com.ngstudio.crowdrush.ads.SimulatedAdGateway
import com.ngstudio.crowdrush.app.AppState
import com.ngstudio.crowdrush.app.Popup
import com.ngstudio.crowdrush.app.LocalServices
import com.ngstudio.crowdrush.meta.Economy
import com.ngstudio.crowdrush.ui.kit.BodyText
import com.ngstudio.crowdrush.ui.kit.Btn
import com.ngstudio.crowdrush.ui.kit.Confetti
import com.ngstudio.crowdrush.ui.kit.GameIcon
import com.ngstudio.crowdrush.ui.kit.GameText
import com.ngstudio.crowdrush.ui.kit.Icon
import com.ngstudio.crowdrush.ui.kit.Panel
import com.ngstudio.crowdrush.ui.kit.PopupHost
import com.ngstudio.crowdrush.ui.kit.Ribbon
import com.ngstudio.crowdrush.ui.kit.RoundButton
import com.ngstudio.crowdrush.ui.kit.TextButton3D
import com.ngstudio.crowdrush.ui.kit.formatNum
import com.ngstudio.crowdrush.ui.kit.rememberBob
import com.ngstudio.crowdrush.ui.theme.GC
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
private fun CloseCorner(onClose: () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopEnd) { RoundButton(GameIcon.CLOSE, style = Btn.RED, size = 42.dp, iconSize = 20.dp) { onClose() } }
}

// ================================================================= daily reward calendar

@Composable
fun DailyRewardDialog(state: AppState) {
    val svc = LocalServices.current
    val p by svc.profile.state.collectAsState()
    val rewards = Economy.dailyRewards(p)
    val idx = Economy.currentDailyIndex(p)
    val available = Economy.dailyAvailable(p)
    var confetti by remember { mutableIntStateOf(0) }
    fun claim(mult: Int) {
        Economy.claimDaily(svc.profile.value, multiplier = mult)?.let { next ->
            svc.profile.update { next }; svc.sounds.play("reward_claim"); svc.haptics.play(2); confetti++
        }
    }
    Box(Modifier.fillMaxSize()) {
        PopupHost(onDismiss = { state.popup = null }) {
            CloseCorner { state.popup = null }
            Ribbon("DAILY GIFTS", color = GC.Gold, dark = Color(0xFFC26A00))
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    BodyText("Come back every day — rewards grow with your streak!", 14.sp, GC.Lilac, align = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    for (row in 0 until 2) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val range = if (row == 0) 0..3 else 4..6
                            for (d in range) {
                                val (c, g) = rewards[d]
                                val claimed = d < idx || (!available && d == idx - 1) || (!available && d < idx)
                                val today = d == idx && available
                                DayCell(d + 1, c, g, claimed, today, Modifier.weight(if (d == 6) 2f else 1f))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    if (available) {
                        TextButton3D("CLAIM", Modifier.fillMaxWidth().height(62.dp), Btn.GREEN, 24.sp, shine = true) { claim(1) }
                        if (svc.ads.canShowRewarded) {
                            Spacer(Modifier.height(8.dp))
                            TextButton3D("CLAIM ×2", Modifier.fillMaxWidth().height(54.dp), Btn.PINK, 20.sp, icon = GameIcon.VIDEO) { svc.ads.showRewarded("daily_double") { ok -> if (ok) claim(2) } }
                        }
                    } else GameText("See you tomorrow!", 20.sp, color = GC.Gold)
                }
            }
        }
        Confetti(confetti)
    }
}

@Composable
private fun DayCell(day: Int, coins: Int, gems: Int, claimed: Boolean, today: Boolean, modifier: Modifier) {
    val bg = when { today -> Brush.verticalGradient(listOf(GC.Gold, GC.GoldDeep)); claimed -> Brush.verticalGradient(listOf(Color(0xFF2E9E6A), Color(0xFF1C6E48))); else -> Brush.verticalGradient(listOf(Color(0xFF6B47D6), Color(0xFF3B1890))) }
    Box(modifier.height(92.dp).background(bg, RoundedCornerShape(14.dp)).border(if (today) 3.dp else 2.dp, if (today) Color.White else GC.Ink.copy(alpha = 0.5f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GameText("DAY $day", 12.sp, maxLines = 1, outlineWidth = 1.5.dp)
            Icon(if (day == 7) GameIcon.CHEST else if (gems > 0) GameIcon.GEM else GameIcon.COIN, 34.dp)
            GameText(if (gems > 0 && coins > 0) "${formatNum(coins.toLong())}+$gems" else formatNum((if (gems > 0) gems else coins).toLong()), 12.sp, maxLines = 1, outlineWidth = 1.5.dp)
        }
        if (claimed) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) { Icon(GameIcon.CHECK, 34.dp, tint = GC.Lime) }
    }
}

// ================================================================= lucky spin

@Composable
fun SpinDialog(state: AppState) {
    val svc = LocalServices.current
    val p by svc.profile.state.collectAsState()
    val prizes = remember(p.maxUnlocked) { Economy.spinPrizes(p) }
    val rotation = remember { Animatable(0f) }
    var spinning by remember { mutableStateOf(false) }
    var won by remember { mutableStateOf<Int?>(null) }
    var confetti by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val n = prizes.size
    val seg = 360f / n
    val cols = listOf(GC.Red, GC.Gold, GC.Sky, GC.Pink, GC.Lime, GC.Violet, GC.GoldDeep, GC.Mint)
    fun spin(free: Boolean) {
        if (spinning) return
        spinning = true; won = null
        val idx = Economy.rollSpin(svc.profile.value)
        // segment idx centre must end under the top pointer (-90°)
        val target = rotation.value - (rotation.value % 360f) + 360f * 6 + (360f - (idx * seg + seg / 2))
        scope.launch {
            var lastTick = rotation.value
            launch {
                while (spinning) {
                    if (rotation.value - lastTick >= seg) { lastTick = rotation.value; svc.sounds.play("spin_tick", 0.6f); svc.haptics.play(0) }
                    delay(16)
                }
            }
            rotation.animateTo(target, tween(4200, easing = CubicBezierEasing(0.1f, 0.7f, 0.15f, 1f)))
            spinning = false
            won = idx
            svc.profile.update { Economy.claimSpin(it, idx, free) }
            svc.sounds.play("spin_win"); svc.haptics.play(3); confetti++
        }
    }
    Box(Modifier.fillMaxSize()) {
        PopupHost(onDismiss = { if (!spinning) state.popup = null }) {
            CloseCorner { if (!spinning) state.popup = null }
            Ribbon("LUCKY SPIN", color = GC.Pink, dark = Color(0xFFB0186A))
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth(0.92f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize().graphicsLayer { rotationZ = rotation.value }) {
                            val r = size.minDimension / 2
                            drawCircle(GC.Ink, r)
                            for (i in 0 until n) {
                                drawArc(cols[i % cols.size], -90f + i * seg, seg, true, Offset(r * 0.06f, r * 0.06f), Size(r * 1.88f, r * 1.88f))
                                drawArc(Color.White.copy(alpha = 0.25f), -90f + i * seg, seg, true, Offset(r * 0.06f, r * 0.06f), Size(r * 1.88f, r * 1.88f), style = Stroke(3f))
                                val a = ((-90f + i * seg + seg / 2) * PI / 180).toFloat()
                                val cx = r + cos(a) * r * 0.62f; val cy = r + sin(a) * r * 0.62f
                                rotate(-90f + i * seg + seg / 2 + 90f, Offset(cx, cy)) {
                                    val iy = cy - r * 0.08f
                                    if (prizes[i].gems > 0) {
                                        val d = r * 0.1f
                                        val gp = androidx.compose.ui.graphics.Path().apply { moveTo(cx - d, iy - d * 0.3f); lineTo(cx - d * 0.5f, iy - d); lineTo(cx + d * 0.5f, iy - d); lineTo(cx + d, iy - d * 0.3f); lineTo(cx, iy + d * 1.1f); close() }
                                        drawPath(gp, GC.Ink, style = Stroke(5f)); drawPath(gp, Color(0xFFFF8CD6))
                                    } else {
                                        drawCircle(GC.Ink, r * 0.1f, Offset(cx, iy)); drawCircle(GC.Gold, r * 0.085f, Offset(cx, iy)); drawCircle(GC.GoldDeep, r * 0.055f, Offset(cx, iy), style = Stroke(3f))
                                    }
                                    val paint = android.graphics.Paint().apply { color = android.graphics.Color.WHITE; textSize = r * 0.12f; textAlign = android.graphics.Paint.Align.CENTER; isFakeBoldText = true; setShadowLayer(4f, 0f, 2f, android.graphics.Color.BLACK) }
                                    drawContext.canvas.nativeCanvas.drawText(prizes[i].label, cx, cy + r * 0.2f, paint)
                                }
                            }
                            for (k in 0 until n) { val a = ((-90f + k * seg) * PI / 180).toFloat(); drawCircle(Color.White, r * 0.035f, Offset(r + cos(a) * r * 0.9f, r + sin(a) * r * 0.9f)) }
                            drawCircle(Brush.radialGradient(listOf(Color.White, GC.Gold)), r * 0.14f)
                            drawCircle(GC.Ink, r * 0.14f, style = Stroke(5f))
                        }
                        // pointer
                        Canvas(Modifier.size(40.dp).align(Alignment.TopCenter).offset(y = (-6).dp)) {
                            val path = androidx.compose.ui.graphics.Path().apply { moveTo(size.width * 0.1f, 0f); lineTo(size.width * 0.9f, 0f); lineTo(size.width / 2, size.height); close() }
                            drawPath(path, GC.Ink); drawPath(path, Color.White, style = Stroke(4f))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    won?.let { w -> GameText("You won ${prizes[w].label} ${if (prizes[w].gems > 0) "gems" else "coins"}!", 20.sp, color = GC.Gold) }
                    Spacer(Modifier.height(8.dp))
                    if (Economy.freeSpinAvailable(p)) TextButton3D("FREE SPIN", Modifier.fillMaxWidth().height(62.dp), Btn.GREEN, 24.sp, enabled = !spinning, shine = true) { spin(true) }
                    else if (svc.ads.canShowRewarded) TextButton3D("SPIN AGAIN", Modifier.fillMaxWidth().height(62.dp), Btn.PINK, 22.sp, icon = GameIcon.VIDEO, enabled = !spinning) { svc.ads.showRewarded("extra_spin") { ok -> if (ok) spin(false) } }
                    else GameText("Next free spin tomorrow", 18.sp, color = GC.Lilac)
                }
            }
        }
        Confetti(confetti)
    }
}

// ================================================================= star chest

@Composable
fun ChestDialog(state: AppState) {
    val svc = LocalServices.current
    val p by svc.profile.state.collectAsState()
    var opened by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var confetti by remember { mutableIntStateOf(0) }
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val ready = Economy.chestReady(p)
    LaunchedEffect(ready) { if (ready) while (opened == null) { shake.animateTo(1f, tween(90)); shake.animateTo(-1f, tween(90)); shake.animateTo(0f, tween(90)); delay(900) } }
    Box(Modifier.fillMaxSize()) {
        PopupHost(onDismiss = { state.popup = null }) {
            CloseCorner { state.popup = null }
            Ribbon("STAR CHEST", color = GC.Violet, dark = GC.Purple)
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val bob = rememberBob(6f)
                    Image(painterResource(if (opened != null) R.drawable.art_chest_open else R.drawable.art_chest), null,
                        Modifier.height(200.dp).offset(y = bob.dp).graphicsLayer { rotationZ = shake.value * 6f })
                    Spacer(Modifier.height(8.dp))
                    val o = opened
                    if (o != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically) { Icon(GameIcon.COIN, 36.dp); GameText(" +${formatNum(o.first.toLong())}", 26.sp) }
                            Row(verticalAlignment = Alignment.CenterVertically) { Icon(GameIcon.GEM, 36.dp); GameText(" +${o.second}", 26.sp) }
                        }
                        Spacer(Modifier.height(10.dp))
                        TextButton3D("AWESOME!", Modifier.fillMaxWidth().height(60.dp), Btn.GREEN, 22.sp) { state.popup = null }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) { Icon(GameIcon.STAR, 28.dp); GameText(" ${p.totalStars} / ${Economy.nextChestAt(p)}", 22.sp, color = GC.Gold) }
                        BodyText("Earn stars by finishing levels with a healthy shield. Every ${Economy.STARS_PER_CHEST} stars opens a chest!", 14.sp, GC.Lilac, align = TextAlign.Center)
                        Spacer(Modifier.height(10.dp))
                        TextButton3D("OPEN", Modifier.fillMaxWidth().height(62.dp), Btn.GOLD, 24.sp, enabled = ready, shine = ready) {
                            val reward = Economy.chestReward(svc.profile.value)
                            Economy.openChest(svc.profile.value)?.let { next ->
                                svc.profile.update { next }
                                svc.sounds.play("chest_open"); svc.haptics.play(3)
                                scope.launch { delay(500); svc.sounds.play("coin_burst"); opened = reward; confetti++ }
                            }
                        }
                    }
                }
            }
        }
        Confetti(confetti)
    }
}

// ================================================================= debug: watch ad to unlock a level

@Composable
fun UnlockLevelDialog(state: AppState, level: Int) {
    val svc = LocalServices.current
    PopupHost(onDismiss = { state.popup = null }) {
        CloseCorner { state.popup = null }
        Ribbon("LOCKED", color = GC.Violet, dark = GC.Purple)
        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center) {
                    Box(Modifier.size(110.dp).background(Color.Black.copy(alpha = 0.3f), CircleShape))
                    Icon(GameIcon.LOCK, 80.dp)
                }
                Spacer(Modifier.height(8.dp))
                GameText("Level $level", 30.sp, color = GC.Gold)
                BodyText("Watch a short video to unlock this level right now.", 16.sp, Color.White, align = TextAlign.Center)
                Spacer(Modifier.height(14.dp))
                TextButton3D("WATCH AD", Modifier.fillMaxWidth().height(64.dp), Btn.GREEN, 24.sp, icon = GameIcon.VIDEO, shine = true) {
                    svc.ads.showRewarded("unlock_level") { ok ->
                        if (ok) {
                            svc.profile.update { it.copy(adUnlocked = it.adUnlocked + level) }
                            svc.sounds.play("unlock"); svc.haptics.play(2)
                            state.popup = null
                            state.showToast("Level $level unlocked!")
                            state.play(level)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                TextButton3D("NOT NOW", Modifier.fillMaxWidth(0.6f).height(50.dp), Btn.GREY, 17.sp) { state.popup = null }
            }
        }
    }
}

/** Debug builds: unlock any locked item by watching a simulated rewarded video. */
@Composable
fun AdUnlockDialog(state: AppState, req: Popup.AdUnlock) {
    val svc = LocalServices.current
    PopupHost(onDismiss = { state.popup = null }) {
        CloseCorner { state.popup = null }
        Ribbon("FREE UNLOCK", color = GC.Violet, dark = Color(0xFF3A1290))
        Panel(Modifier.fillMaxWidth(), border = GC.Violet) {
            Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center) {
                    Box(Modifier.size(104.dp).background(Brush.radialGradient(listOf(GC.Violet.copy(alpha = 0.45f), Color.Transparent)), CircleShape))
                    Icon(GameIcon.VIDEO, 70.dp)
                }
                Spacer(Modifier.height(6.dp))
                GameText(req.title, 24.sp, color = GC.Gold, maxLines = 2)
                BodyText("Watch a short video to get ${req.item} for free.", 15.sp, Color.White, align = TextAlign.Center)
                Box(Modifier.padding(top = 6.dp).background(GC.Gold.copy(alpha = 0.15f), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                    BodyText("Debug build · simulated ad", 12.sp, GC.Gold)
                }
                Spacer(Modifier.height(14.dp))
                TextButton3D("WATCH AD", Modifier.fillMaxWidth().height(62.dp), Btn.GREEN, 24.sp, icon = GameIcon.VIDEO, shine = true) {
                    svc.ads.showRewarded("unlock_item") { ok ->
                        if (ok) {
                            svc.profile.update { req.grant(it) }
                            svc.sounds.play("unlock"); svc.haptics.play(2)
                            state.popup = null
                            state.showToast("${req.item} unlocked!")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                TextButton3D("NOT NOW", Modifier.fillMaxWidth(0.6f).height(48.dp), Btn.GREY, 17.sp) { state.popup = null }
            }
        }
    }
}

@Composable
fun InfoDialog(state: AppState, title: String, body: String) {
    PopupHost(onDismiss = { state.popup = null }) {
        Ribbon(title, color = GC.Sky, dark = GC.Blue)
        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BodyText(body, 16.sp, Color.White, align = TextAlign.Center, maxLines = 8)
                Spacer(Modifier.height(12.dp))
                TextButton3D("OK", Modifier.fillMaxWidth(0.6f).height(54.dp), Btn.GREEN, 20.sp) { state.popup = null }
            }
        }
    }
}

// ================================================================= exit + in-app update

/** Back on the home screen: confirm before closing the game. */
@Composable
fun ExitDialog(state: AppState) {
    PopupHost(onDismiss = { state.popup = null }) {
        Ribbon("LEAVING?", color = GC.Red, dark = Color(0xFF8A1030))
        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center) {
                    Box(Modifier.size(104.dp).background(Color.Black.copy(alpha = 0.3f), CircleShape))
                    Icon(GameIcon.SWORDS, 72.dp)
                }
                Spacer(Modifier.height(8.dp))
                GameText("Exit the game?", 26.sp, color = GC.Gold, maxLines = 1)
                BodyText("Your squad will be waiting for you right here.", 16.sp, Color.White, align = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                TextButton3D("KEEP PLAYING", Modifier.fillMaxWidth().height(62.dp), Btn.GREEN, 22.sp) { state.popup = null }
                Spacer(Modifier.height(8.dp))
                TextButton3D("EXIT", Modifier.fillMaxWidth(0.6f).height(50.dp), Btn.RED, 18.sp) {
                    state.popup = null
                    com.ngstudio.crowdrush.telemetry.Telemetry.event("app_exit_confirmed")
                    state.exitApp()
                }
            }
        }
    }
}

/** A Play update is available (flexible flow). */
@Composable
fun UpdateAvailableDialog(state: AppState) {
    PopupHost(onDismiss = { state.postponeUpdate() }) {
        Ribbon("NEW UPDATE", color = GC.Sky, dark = GC.Blue)
        Panel(Modifier.fillMaxWidth(), border = GC.Sky) {
            Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center) {
                    Box(Modifier.size(104.dp).background(Brush.radialGradient(listOf(GC.Sky.copy(alpha = 0.45f), Color.Transparent)), CircleShape))
                    Icon(GameIcon.GIFT, 70.dp)
                }
                Spacer(Modifier.height(8.dp))
                GameText("A new version is ready!", 24.sp, color = GC.Gold, maxLines = 2)
                BodyText("Update now for the latest fixes and features. It downloads in the background while you play.", 15.sp, Color.White, align = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                TextButton3D("UPDATE", Modifier.fillMaxWidth().height(62.dp), Btn.GREEN, 24.sp, shine = true) { state.startUpdate() }
                Spacer(Modifier.height(8.dp))
                TextButton3D("LATER", Modifier.fillMaxWidth(0.6f).height(50.dp), Btn.GREY, 17.sp) { state.postponeUpdate() }
            }
        }
    }
}

/** The flexible update finished downloading: restart to install. */
@Composable
fun UpdateReadyDialog(state: AppState) {
    PopupHost(onDismiss = { state.laterUpdateReady() }) {
        Ribbon("UPDATE READY", color = GC.Green, dark = Color(0xFF0E6B3A))
        Panel(Modifier.fillMaxWidth(), border = GC.Green) {
            Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(GameIcon.CHECK, 72.dp)
                Spacer(Modifier.height(8.dp))
                GameText("Downloaded!", 26.sp, color = GC.Gold, maxLines = 1)
                BodyText("Restart the game to finish updating. Your progress is saved.", 15.sp, Color.White, align = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                TextButton3D("RESTART", Modifier.fillMaxWidth().height(62.dp), Btn.GREEN, 24.sp, shine = true) {
                    state.popup = null
                    state.svc.profile.flush()
                    state.restartForUpdate()
                }
                Spacer(Modifier.height(8.dp))
                TextButton3D("LATER", Modifier.fillMaxWidth(0.6f).height(50.dp), Btn.GREY, 17.sp) { state.laterUpdateReady() }
            }
        }
    }
}

// ================================================================= simulated test ad (debug builds only)

@Composable
fun SimulatedAdOverlay(gateway: SimulatedAdGateway) {
    val req = gateway.request.value ?: return
    val progress = remember(req) { Animatable(0f) }
    var done by remember(req) { mutableStateOf(false) }
    LaunchedEffect(req) {
        progress.animateTo(1f, tween(3000, easing = LinearEasing))
        done = true
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0C1430), Color(0xFF02030A))))
        .clickable(remember { MutableInteractionSource() }, null) {}, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.background(GC.Gold, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 2.dp)) { GameText("TEST AD", 16.sp, outlineWidth = 1.5.dp) }
            Spacer(Modifier.height(16.dp))
            Canvas(Modifier.fillMaxWidth(0.8f).height(170.dp)) { drawSquad(size.width / 2, size.height * 0.55f, size.height, GC.Gold, 7) }
            Spacer(Modifier.height(12.dp))
            BodyText("Simulated rewarded video · debug build only", 14.sp, GC.Lilac)
            Spacer(Modifier.height(24.dp))
            Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    drawArc(Color.White.copy(alpha = 0.2f), 0f, 360f, false, style = Stroke(10f))
                    drawArc(GC.Mint, -90f, 360f * progress.value, false, style = Stroke(10f))
                }
                if (!done) GameText("${(3 - (progress.value * 3).toInt()).coerceAtLeast(1)}", 32.sp) else Icon(GameIcon.CHECK, 44.dp, tint = GC.Lime)
            }
            Spacer(Modifier.height(24.dp))
            if (done) TextButton3D("COLLECT REWARD", Modifier.fillMaxWidth(0.75f).height(60.dp), Btn.GREEN, 22.sp, shine = true) { gateway.finish(true) }
            else TextButton3D("CLOSE", Modifier.fillMaxWidth(0.4f).height(46.dp), Btn.GREY, 16.sp) { gateway.finish(false) }
        }
    }
}
