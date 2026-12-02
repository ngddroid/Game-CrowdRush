package com.ngstudio.crowdrush.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Brush
import com.ngstudio.crowdrush.ui.kit.BrandLogo
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ngstudio.crowdrush.R
import com.ngstudio.crowdrush.app.AppState
import com.ngstudio.crowdrush.app.LocalServices
import com.ngstudio.crowdrush.app.Route
import com.ngstudio.crowdrush.ui.kit.BodyText
import com.ngstudio.crowdrush.ui.kit.Btn
import com.ngstudio.crowdrush.ui.kit.CandyBar
import com.ngstudio.crowdrush.ui.kit.GameText
import com.ngstudio.crowdrush.ui.kit.MenuBackdrop
import com.ngstudio.crowdrush.ui.kit.Panel
import com.ngstudio.crowdrush.ui.kit.TextButton3D
import com.ngstudio.crowdrush.ui.kit.rememberBob
import com.ngstudio.crowdrush.ui.kit.rememberPulse
import com.ngstudio.crowdrush.ui.theme.GC
import com.ngstudio.crowdrush.ui.kit.drawCommanderPortrait
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ================================================================= splash

@Composable
fun SplashScreen(state: AppState) {
    val svc = LocalServices.current
    val logo = remember { Animatable(0f) }
    val squad = remember { Animatable(0f) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        svc.music.play("music_menu")
        launch { logo.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 180f)) }
        launch { delay(350); squad.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 160f)) }
        progress.animateTo(0.75f, tween(1500, easing = LinearEasing))
        while (!state.engine.ready) delay(50)
        progress.animateTo(1f, tween(400))
        delay(250)
        state.ensureDailyState()
        if (svc.profile.value.onboarded) state.reset(Route.Home) else state.reset(Route.Onboarding)
        val dbg = state.debugStartLevel
        if (svc.debug && dbg > 0 && svc.profile.value.onboarded) {
            state.debugStartLevel = 0
            svc.profile.update { it.copy(adUnlocked = it.adUnlocked + dbg) }
            state.play(dbg)
        }
    }
    Box(Modifier.fillMaxSize()) {
        MenuBackdrop()
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(0.45f))
            BrandLogo(Modifier.graphicsLayer { scaleX = logo.value; scaleY = logo.value; rotationZ = (1f - logo.value) * -8f }, 50.sp)
            Spacer(Modifier.weight(0.2f))
            // Army clash: your legion (equipped squad colour) charges the next rival; the loading bar drives the charge
            val p = svc.profile.value
            val mine = remember(p.jelly) { com.ngstudio.crowdrush.world.Catalog.jellies.getOrNull(p.jelly)?.color?.let { Color(it.r, it.g, it.b) } ?: GC.Gold }
            val rival = remember(p.maxUnlocked) { com.ngstudio.crowdrush.world.Factions.forLevel(p.maxUnlocked) }
            ArmyClash(Modifier.fillMaxWidth().height(330.dp).graphicsLayer { alpha = squad.value }, mine, rival, progress.value)
            Spacer(Modifier.height(18.dp))
            CandyBar(progress.value, Modifier.fillMaxWidth(0.7f), fill = GC.Gold, fillDark = GC.GoldDeep, height = 22.dp)
            Spacer(Modifier.height(10.dp))
            BodyText(loadingLine(progress.value), 14.sp, GC.Lilac)
            Spacer(Modifier.height(40.dp))
        }
    }
}

private fun loadingLine(p: Float) = when {
    p < 0.3f -> "Rallying the troops…"
    p < 0.6f -> "Loading the cannons…"
    p < 0.9f -> "Building 5,000 levels…"
    else -> "Ready!"
}

// ================================================================= onboarding (no skip button)

private data class Page(val art: Int?, val title: String, val body: String, val draw: androidx.compose.ui.graphics.drawscope.DrawScope.(Float) -> Unit)

@Composable
fun OnboardingScreen(state: AppState) {
    val svc = LocalServices.current
    val pages = remember {
        listOf(
            Page(null, "Welcome, Soldier!", "I'm your *Commander*. Our legion is lined up and ready. Let's lead them to victory!") { b ->
                drawCommanderPortrait(size.width * 0.5f, size.height * 0.47f + b, size.height * 0.4f, 1)
            },
            Page(R.drawable.art_hoop, "Fire & Multiply", "*Hold* to fire troops from your cannon. *Drag* to aim them through gates and multiply your army!") { b ->
                drawCannon(size.width * 0.32f, size.height * 0.72f - b, size.height * 0.5f, com.ngstudio.crowdrush.world.Catalog.blasters[0], com.ngstudio.crowdrush.sim.CannonType.TWIN)
                drawSquad(size.width * 0.7f, size.height * 0.78f + b, size.height * 0.36f, GC.Gold, 5)
            },
            Page(null, "Beat the Rivals", "Ten *rival armies* want our land! Stop their troops, then *smash their citadel*!") { b ->
                val rivals = listOf(0, 1, 2).map { com.ngstudio.crowdrush.world.Factions.get(it).suit }
                for ((k, c) in rivals.withIndex()) drawSquad(size.width * (0.2f + k * 0.3f), size.height * 0.36f - (if (k == 1) b else -b), size.height * 0.3f,
                    androidx.compose.ui.graphics.Color(c.r, c.g, c.b), 3, enemy = true)
                drawSquad(size.width * 0.5f, size.height * 0.82f + b, size.height * 0.42f, GC.Gold, 7)
            },
            Page(R.drawable.art_chest_open, "Collect & Upgrade", "Earn coins, unlock *50 attack vehicles*, *8 heroes* and powers. 5,000 levels across 520 worlds await!") { b ->
                for ((k, t) in com.ngstudio.crowdrush.sim.CannonType.entries.take(3).withIndex())
                    drawCannon(size.width * (0.2f + k * 0.3f), size.height * 0.85f + (if (k == 1) -b else b), size.height * 0.28f, com.ngstudio.crowdrush.world.Catalog.blasters[k * 4], t)
            },
        )
    }
    var page by remember { mutableIntStateOf(0) }
    fun next() {
        if (page < pages.size - 1) { svc.sounds.play("whoosh", 0.6f); page++ }
        else {
            svc.sounds.play("reward_claim")
            svc.profile.update { it.copy(onboarded = true) }
            com.ngstudio.crowdrush.telemetry.Telemetry.tutorialComplete()
            state.reset(Route.Home)
        }
    }
    BackHandler(enabled = page > 0) { page-- }
    Box(Modifier.fillMaxSize().pointerInput(Unit) {
        var acc = 0f
        detectHorizontalDragGestures(onDragEnd = { if (acc < -80f) next() else if (acc > 80f && page > 0) page--; acc = 0f }) { _, d -> acc += d }
    }) {
        MenuBackdrop()
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(12.dp))
            GameText("${page + 1} / ${pages.size}", 16.sp, color = GC.Lilac)
            AnimatedContent(page, Modifier.weight(1f), transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(380)) { it * dir } + fadeIn(tween(300))) togetherWith (slideOutHorizontally(tween(380)) { -it * dir } + fadeOut(tween(250)))
            }, label = "onb") { i ->
                val pg = pages[i]
                val bob = rememberBob(8f, 1800)
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Box(Modifier.fillMaxWidth().height(340.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(300.dp).background(Brush.radialGradient(listOf(GC.Gold.copy(alpha = 0.16f), Color.Transparent)), CircleShape).border(2.dp, GC.Gold.copy(alpha = 0.25f), CircleShape))
                        if (pg.art != null) Image(painterResource(pg.art), null, Modifier.fillMaxWidth(0.5f).align(Alignment.TopCenter).offset(y = bob.dp))
                        Canvas(Modifier.fillMaxSize()) { pg.draw(this, bob * density) }
                    }
                    Spacer(Modifier.height(18.dp))
                    GameText(pg.title, 32.sp, color = GC.Gold)
                    Spacer(Modifier.height(10.dp))
                    com.ngstudio.crowdrush.ui.kit.CommanderBriefing(pg.body, Modifier.fillMaxWidth(), mood = if (i == 0) 1 else 0, badge = 86.dp, textSize = 17.sp, autoClose = false)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                for (k in pages.indices) {
                    val on = k == page
                    Box(Modifier.size(if (on) 28.dp else 12.dp, 12.dp).background(if (on) GC.Gold else Color.White.copy(alpha = 0.3f), CircleShape))
                }
            }
            Spacer(Modifier.height(20.dp))
            val pulse = rememberPulse()
            TextButton3D(if (page == pages.size - 1) "LET'S GO!" else "NEXT", Modifier.fillMaxWidth(0.78f).height(72.dp).graphicsLayer { scaleX = pulse; scaleY = pulse },
                style = if (page == pages.size - 1) Btn.GREEN else Btn.BLUE, size = 28.sp, shine = true) { next() }
            Spacer(Modifier.height(16.dp))
            @Suppress("UNUSED_EXPRESSION") Spacer(Modifier.width(1.dp))
        }
    }
}
