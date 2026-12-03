package com.ngstudio.crowdrush.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.ngstudio.crowdrush.R
import com.ngstudio.crowdrush.app.AppState
import com.ngstudio.crowdrush.app.LocalServices
import com.ngstudio.crowdrush.app.Route
import com.ngstudio.crowdrush.app.Tab
import com.ngstudio.crowdrush.levels.Balance
import com.ngstudio.crowdrush.levels.LevelKind
import com.ngstudio.crowdrush.levels.TutorialCue
import com.ngstudio.crowdrush.meta.Economy
import com.ngstudio.crowdrush.meta.LevelResult
import com.ngstudio.crowdrush.meta.Reward
import com.ngstudio.crowdrush.sim.Phase
import com.ngstudio.crowdrush.sim.Arena
import com.ngstudio.crowdrush.sim.PowerUp
import com.ngstudio.crowdrush.app.Popup
import com.ngstudio.crowdrush.ads.SimulatedAdGateway
import com.ngstudio.crowdrush.ui.kit.BodyText
import com.ngstudio.crowdrush.ui.kit.Btn
import com.ngstudio.crowdrush.ui.kit.CandyBar
import com.ngstudio.crowdrush.ui.kit.Confetti
import com.ngstudio.crowdrush.ui.kit.GameButton
import com.ngstudio.crowdrush.ui.kit.GameIcon
import com.ngstudio.crowdrush.ui.kit.GameText
import com.ngstudio.crowdrush.ui.kit.GameToggle
import com.ngstudio.crowdrush.ui.kit.Icon
import com.ngstudio.crowdrush.ui.kit.Panel
import com.ngstudio.crowdrush.ui.kit.PopupHost
import com.ngstudio.crowdrush.ui.kit.Ribbon
import com.ngstudio.crowdrush.ui.kit.RoundButton
import com.ngstudio.crowdrush.ui.kit.TextButton3D
import com.ngstudio.crowdrush.ui.kit.formatNum
import com.ngstudio.crowdrush.ui.kit.pressable
import com.ngstudio.crowdrush.ui.kit.rememberBob
import com.ngstudio.crowdrush.ui.kit.rememberPulse
import com.ngstudio.crowdrush.ui.theme.GC
import com.ngstudio.crowdrush.ui.kit.CommanderBriefing
import com.ngstudio.crowdrush.ui.kit.CommanderBadge
import com.ngstudio.crowdrush.world.ArenaFeedback
import com.ngstudio.crowdrush.world.ArenaScene
import com.ngstudio.crowdrush.world.Themes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private class Outcome(val won: Boolean, val result: LevelResult, val reward: Reward)

@Composable
fun GameScreen(state: AppState, route: Route.Game) {
    val svc = LocalServices.current
    val level = route.level
    var scene by remember(route) { mutableStateOf<ArenaScene?>(null) }
    var paused by remember(route) { mutableStateOf(false) }
    var outcome by remember(route) { mutableStateOf<Outcome?>(null) }
    var applied by remember(route) { mutableStateOf(false) }
    var banner by remember(route) { mutableStateOf<Pair<String, Color>?>(null) }
    var bannerId by remember(route) { mutableIntStateOf(0) }
    // Commander briefings shown one after another (tutorial tips, new rival announcements)
    var briefings by remember(route) { mutableStateOf(listOf<String>()) }
    var firedOnce by remember(route) { mutableStateOf(false) }
    var vignette by remember(route) { mutableIntStateOf(0) }
    var endCue by remember(route) { mutableIntStateOf(0) }
    var frame by remember { mutableIntStateOf(0) }
    val profile by svc.profile.state.collectAsState()
    val heroUnlocked = profile.maxUnlocked >= 6 || level >= 6

    LaunchedEffect(route) {
        state.engine.setActive(true)
        val p = svc.profile.value
        state.engine.startLevel(level, Economy.assist(p, level), Economy.loadout(p), Economy.cosmetics(p), p.settings.quality) { s ->
            scene = s
            if (svc.debug && state.debugStartStage > 0) {
                val st = state.debugStartStage
                state.debugStartStage = 0
                state.engine.queueEvent { s.arena.debugJumpToStage(st) }
            }
            com.ngstudio.crowdrush.telemetry.Telemetry.levelStart(level, s.bp.kind, com.ngstudio.crowdrush.levels.ThemeSchedule.world(level))
            val fam = Themes.get(s.bp.theme).musicFamily
            svc.music.play(if (s.bp.kind == LevelKind.BOSS) "music_boss" else listOf("music_game_a", "music_game_b", "music_game_c")[fam])
            val queue = ArrayList<String>()
            tutorialText(s.bp.tutorial)?.let { queue.add(it) }
            if (level > 3 && com.ngstudio.crowdrush.world.Factions.isIntro(level)) {
                val fa = s.faction
                queue.add("New rival: *${fa.name}*! ${fa.motto}. Smash their citadel to win!")
            }
            briefings = queue
        }
    }
    LaunchedEffect(scene) { while (true) { withFrameNanos { }; frame++ } }
    // the battle also freezes behind popups (e.g. the debug watch-ad dialog for an empty power)
    LaunchedEffect(paused, outcome, state.popup) { state.engine.paused = paused || state.popup != null || (outcome != null && outcome?.won == false); svc.music.duck(paused) }
    DisposableEffect(Unit) { onDispose { if (state.popup is Popup.AdUnlock) state.popup = null } }

    // lifecycle: pause when the app goes to background
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE && outcome == null && scene != null) paused = true }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); state.engine.paused = false }
    }
    BackHandler(enabled = outcome == null) { paused = !paused }

    fun finish(won: Boolean) {
        val s = scene ?: return
        val a = s.arena
        val r = LevelResult(level, s.bp.kind, won, if (won) a.stars() else 0, a.stageProgress.let { (a.stageIndex + it) / s.bp.stages.size },
            a.jellyPops, a.grumpPops, a.hoopPasses, a.heroesLaunched, a.fortsDestroyed, a.bossesDefeated,
            a.leftoverJellies + a.jellies.n, a.vaultCoins.toInt(), a.totalTime)
        val rw = Economy.reward(svc.profile.value, r)
        outcome = Outcome(won, r, rw)
        // a loss is only final once the player leaves the defeat screen (a revive can still turn it into a win)
        if (won) com.ngstudio.crowdrush.telemetry.Telemetry.levelEnd(r, rw)
        if (won) {
            applied = true
            svc.profile.update { Economy.apply(it, r, rw) }
        }
    }

    // UI cues from the simulation
    LaunchedEffect(state.cue) {
        val c = state.cue ?: return@LaunchedEffect
        val s = scene ?: return@LaunchedEffect
        when (c.type) {
            ArenaFeedback.CUE_STAGE_START -> { banner = (if (s.bp.stages.size > 1) "STAGE ${c.value + 1}" else if (s.bp.kind == LevelKind.BONUS) "SUGAR RUSH!" else "GO!") to GC.Gold; bannerId++ }
            ArenaFeedback.CUE_STAGE_CLEAR -> { banner = (if (c.value + 1 < s.bp.stages.size) "STAGE CLEAR!" else if (s.bp.kind == LevelKind.BOSS) "BOSS DEFEATED!" else "FORT DESTROYED!") to GC.Lime; bannerId++ }
            ArenaFeedback.CUE_WAVE -> if (level <= 12) { banner = "WAVE INCOMING!" to GC.Coral; bannerId++ }
            ArenaFeedback.CUE_FEVER -> if (c.value == 1) { banner = "FEVER MODE!" to GC.Pink; bannerId++ }
            ArenaFeedback.CUE_BRUTE -> { banner = "BRUTE!" to GC.Red; bannerId++ }
            ArenaFeedback.CUE_WARLORD -> { banner = "WARLORD!" to GC.Gold; bannerId++ }
            ArenaFeedback.CUE_WARLORD_DOWN -> { banner = "WARLORD DOWN!" to GC.Lime; bannerId++ }
            ArenaFeedback.CUE_BOSS_SHIELD -> { banner = "BOSS SHIELD!" to GC.Sky; bannerId++ }
            ArenaFeedback.CUE_GATE_UNLOCK -> { banner = "UNLOCKED!" to GC.Gold; bannerId++ }
            ArenaFeedback.CUE_COMBO -> { banner = "COMBO ×${c.value}!" to GC.Mint; bannerId++ }
            ArenaFeedback.CUE_SHIELD_HIT -> vignette++
            ArenaFeedback.CUE_HERO_READY -> if (heroUnlocked && level == 6) briefings = briefings + "Hero ready! Tap the *glowing button* to launch Gummo!"
            // the end of a level must not be cancelled by later cues (shield hits keep arriving), so it gets its own effect
            ArenaFeedback.CUE_VICTORY -> if (endCue == 0) endCue = ArenaFeedback.CUE_VICTORY
            ArenaFeedback.CUE_DEFEAT -> if (endCue == 0) endCue = ArenaFeedback.CUE_DEFEAT
        }
    }
    LaunchedEffect(endCue) {
        when (endCue) {
            // let the camera pull-back and coin fountain play before the results card covers them
            ArenaFeedback.CUE_VICTORY -> { svc.sounds.play("win_fanfare"); delay(1700); finish(true); state.engine.celebrate() }
            ArenaFeedback.CUE_DEFEAT -> { delay(700); finish(false); svc.sounds.play("lose_jingle") }
        }
    }

    val s = scene
    val hud = s?.hud
    @Suppress("UNUSED_EXPRESSION") frame

    Box(Modifier.fillMaxSize()) {
        // input layer: hold to fire, drag to aim (relative)
        if (s != null && outcome == null && !paused) {
            Box(Modifier.fillMaxSize().pointerInput(s) {
                val sens = svc.profile.value.settings.sensitivity
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    s.arena.firing = true
                    firedOnce = true
                    var id = down.id
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == id } ?: ev.changes.first().also { id = it.id }
                        if (!ch.pressed) break
                        val dx = ch.positionChange().x
                        if (dx != 0f) s.arena.addDrag(dx / size.width * 10.8f * sens * 1.12f)
                        ch.consume()
                    }
                    s.arena.firing = false
                }
            })
        }

        if (s == null) LoadingCurtain(level, profile.jelly.let { com.ngstudio.crowdrush.world.Catalog.jellies.getOrNull(it)?.color?.c() } ?: GC.Gold)

        if (hud != null && outcome == null) {
            // shield-hit vignette
            ShieldVignette(vignette)
            // slim top HUD (spec C8): one row + a thin target bar, so the citadel stays visible
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 10.dp, vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RoundButton(GameIcon.PAUSE, size = 40.dp, iconSize = 20.dp) { paused = true }
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Row(Modifier.background(Color(0xB30A0E1C), RoundedCornerShape(14.dp)).border(1.dp, GC.Line, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            GameText(if (s.bp.kind == LevelKind.BOSS) "BOSS · LV $level" else "LEVEL $level", 17.sp, maxLines = 1, outlineWidth = 2.dp)
                            if (hud.stages > 1) {
                                Spacer(Modifier.width(8.dp))
                                for (k in 0 until hud.stages) {
                                    val done = k < hud.stage; val cur = k == hud.stage
                                    Box(Modifier.padding(horizontal = 2.dp).size(if (cur) 16.dp else 10.dp, 8.dp).background(if (done) GC.Lime else if (cur) GC.Gold else Color.White.copy(alpha = 0.3f), RoundedCornerShape(4.dp)))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    ArmyPill(hud.army, s.cos.jelly.color.c())
                }
                Spacer(Modifier.height(5.dp))
                TargetBar(s, frame)
                if (hud.warlordOn) WarlordBar(s, frame)
                if (hud.feverOn || hud.fever > 0.02f) FeverBar(hud.fever, hud.feverOn)
            }
            // charge gauge pinned beside the cannon (spec C5)
            if (heroUnlocked && hud.cannonVisible && !hud.isVault) BoxWithConstraints(Modifier.fillMaxSize()) {
                // sit on the side away from the power rack when the cannon is on the left half
                val gx = if (hud.cannonSx < 0.42f) maxWidth * hud.cannonSx + 30.dp else maxWidth * hud.cannonSx - 64.dp
                val gy = maxHeight * hud.cannonSy - 46.dp
                ChargeGauge(hud.charge, hud.heroReady, Modifier.offset(gx, gy)) { s.arena.requestHero() }
            }
            // bottom HUD
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp), verticalAlignment = Alignment.Bottom) {
                ShieldGauge(hud.shield)
                Spacer(Modifier.weight(1f))
                if (heroUnlocked) HeroButton(s.arena.loadout.hero.ordinal, hud.charge, hud.heroReady) { s.arena.requestHero() }
            }
            // power-up rack (left edge, above the shield gauge)
            if (level >= PowerUp.UNLOCK_LEVEL && !hud.isVault) {
                Column(Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 14.dp, bottom = 108.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (u in PowerUp.entries) {
                        PowerButton(u, profile.powerStock.getOrElse(u.ordinal) { 0 }, s.arena.powerCooldown(u) / Arena.POWER_COOLDOWN) {
                            val p = svc.profile.value
                            if (p.powerStock.getOrElse(u.ordinal) { 0 } <= 0) {
                                if (svc.ads is SimulatedAdGateway) state.popup = Popup.AdUnlock("Get 3 × ${u.title}", u.title) { pr ->
                                    val st = pr.powerStock.copyOf(PowerUp.entries.size); st[u.ordinal] = minOf(Economy.POWER_STOCK_MAX, st[u.ordinal] + 3); pr.copy(powerStock = st)
                                } else { svc.sounds.play("ui_error"); state.showToast("Out of ${u.title} — get more in the Armory") }
                            } else if (s.arena.tryQueuePower(u)) {
                                svc.profile.update { Economy.usePower(it, u) ?: it }
                                banner = (u.title.uppercase() + "!") to powerColor(u); bannerId++
                                svc.haptics.play(2)
                            } else svc.sounds.play("ui_error", 0.5f)
                        }
                    }
                }
            }
            // active effect chips
            if (hud.frenzy > 0f || hud.frozen > 0f) Row(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 128.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hud.frenzy > 0f) EffectChip("FRENZY ${hud.frenzy.toInt() + 1}s", Color(0xFFFF7A1A))
                if (hud.frozen > 0f) EffectChip("FROZEN ${hud.frozen.toInt() + 1}s", Color(0xFF7CD8FF))
            }
            if (level == 1 && !firedOnce) HoldToFireHint()
        }

        // banners
        banner?.let { (text, color) -> BannerPop(text, color, bannerId) }

        // Commander briefing under the HUD (never over the cannon or the power rack)
        val current = briefings.firstOrNull()
        if (current != null && outcome == null && s != null) {
            Box(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 96.dp, start = 10.dp, end = 12.dp)) {
                CommanderBriefing(current, Modifier.fillMaxWidth(), mood = if (current.startsWith("New rival")) 0 else 1, badge = 74.dp, textSize = 15.sp) {
                    briefings = briefings.drop(1)
                }
            }
        }

        if (paused && outcome == null) PauseOverlay(state, onResume = { paused = false }, onRestart = { paused = false; state.play(level) }, onHome = { paused = false; leaveToHome(state) })

        outcome?.let { o ->
            if (o.won) VictoryOverlay(state, o, onNext = { if (level < Balance.MAX_LEVEL) state.play(level + 1) else leaveToHome(state) }, onHome = { leaveToHome(state) })
            else DefeatOverlay(state, o, s,
                onRevive = { state.engine.queueEvent { s?.arena?.revive() }; outcome = null; endCue = 0 },
                onRetry = { applyLoss(state, o, applied); applied = true; state.play(level) },
                onHome = { applyLoss(state, o, applied); applied = true; leaveToHome(state) },
                onUpgrade = { applyLoss(state, o, applied); applied = true; state.tab = Tab.WORKSHOP; leaveToHome(state) })
        }
    }
}

private fun applyLoss(state: AppState, o: Outcome, alreadyApplied: Boolean) {
    if (alreadyApplied) return
    com.ngstudio.crowdrush.telemetry.Telemetry.levelEnd(o.result, o.reward)
    state.svc.profile.update { Economy.apply(it, o.result, o.reward) }
}

private fun leaveToHome(state: AppState) {
    state.engine.endLevel()
    state.reset(com.ngstudio.crowdrush.app.Route.Home)
}

private fun tutorialText(c: TutorialCue?): String? = when (c) {
    TutorialCue.AIM_AND_FIRE -> "Welcome, soldier! *Hold anywhere* to fire, then *drag* left and right to aim through the gate."
    TutorialCue.CHOOSE_LANE -> "Bigger numbers make a bigger army! Aim for the *×3 gate*."
    TutorialCue.STOP_GRUMPS -> "Enemy troops incoming! *Stop them* before they reach your cannon."
    TutorialCue.BURST_HOOP -> "*Gold gates* burst out extra troops. Keep hitting them!"
    TutorialCue.SUGAR_RUSH -> "*Gold Rush!* Send troops into the vault for bonus coins!"
    TutorialCue.HERO -> "Keep firing to *charge your Hero*, then tap the hero button to launch Gummo!"
    TutorialCue.BUMPERS -> "*Bumpers* bounce troops around and moving gates slide. Time your shots!"
    TutorialCue.RED_HOOPS -> "Careful! *Red gates* shrink your army. Steer around them!"
    TutorialCue.BRUTE -> "*Brutes* are tough! Focus your fire to bring them down."
    TutorialCue.BOSS -> "Boss fight! Stop the *Bubblegum Golem* before it reaches your cannon!"
    TutorialCue.WARLORD -> "A *Warlord* leads this army! His armor shrugs off weak troops and he calls guards. Raise *Troop Power* and *Fire Rate* and stop him before he reaches your base!"
    null -> null
}

// ================================================================= HUD pieces

@Composable
private fun LoadingCurtain(level: Int, squad: Color) {
    val fa = remember(level) { com.ngstudio.crowdrush.world.Factions.forLevel(level) }
    val foe = Color(fa.ui)
    val world = remember(level) { com.ngstudio.crowdrush.world.Worlds.spec(com.ngstudio.crowdrush.world.Worlds.forLevel(level)).name }
    val bob = rememberBob(6f, 900)
    val pulse = rememberPulse(0.92f, 1.08f, 600)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF14204A), GC.Night))), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 20.dp)) {
            GameText("LEVEL $level", 44.sp)
            GameText(world, 20.sp, color = GC.Gold, maxLines = 1)
            Spacer(Modifier.height(26.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                    Canvas(Modifier.size(140.dp, 120.dp).offset(y = bob.dp)) { drawSquad(size.width / 2, size.height * 0.62f, size.height * 0.95f, squad, 5) }
                    GameText("YOUR LEGION", 17.sp, color = GC.Gold, maxLines = 1)
                }
                Box(Modifier.size(64.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }.background(Brush.radialGradient(listOf(GC.Red, GC.RedDeep)), CircleShape)
                    .border(3.dp, GC.Ink, CircleShape), contentAlignment = Alignment.Center) { GameText("VS", 28.sp, outlineWidth = 2.dp) }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                    Canvas(Modifier.size(140.dp, 120.dp).offset(y = (-bob).dp)) { drawSquad(size.width / 2, size.height * 0.62f, size.height * 0.95f, Color(fa.suit.r, fa.suit.g, fa.suit.b), 5, enemy = true) }
                    GameText(fa.name.uppercase(), 17.sp, color = foe, maxLines = 1)
                }
            }
            Spacer(Modifier.height(18.dp))
            Box(Modifier.background(Color(0xB30A0E1C), RoundedCornerShape(16.dp)).border(1.5.dp, foe.copy(alpha = 0.7f), RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 8.dp)) {
                BodyText("\u201C${fa.motto}\u201D", 16.sp, GC.Cream, align = TextAlign.Center, maxLines = 2)
            }
            Spacer(Modifier.height(14.dp))
            BodyText("Deploying troops…", 15.sp, GC.Lilac)
        }
    }
}

@Composable
private fun ArmyPill(army: Int, color: Color) {
    Row(Modifier.background(Color(0xCC0A0E1C), RoundedCornerShape(16.dp)).border(1.dp, GC.Line, RoundedCornerShape(16.dp)).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(26.dp)) { drawTrooper(size.width / 2, size.height / 2, size.minDimension, color) }
        Spacer(Modifier.width(4.dp))
        GameText(formatNum(army.toLong()), 17.sp, maxLines = 1, outlineWidth = 2.dp)
    }
}

/** Second HUD bar while the enemy Warlord is on the field. */
@Composable
private fun WarlordBar(s: ArenaScene, tick: Int) {
    val h = s.hud
    @Suppress("UNUSED_EXPRESSION") tick
    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 4.dp).background(Color(0xB30A0E1C), RoundedCornerShape(14.dp))
        .border(1.5.dp, GC.Gold, RoundedCornerShape(14.dp)).padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).background(GC.GoldDeep, CircleShape).border(2.dp, GC.Ink, CircleShape), contentAlignment = Alignment.Center) { Icon(GameIcon.SHIELD, 15.dp) }
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            GameText("WARLORD · ARMORED", 12.sp, align = TextAlign.Start, maxLines = 1, outlineWidth = 2.dp, color = GC.Gold)
            CandyBar(h.warlordHp / h.warlordMax.toFloat(), Modifier.fillMaxWidth(), fill = GC.Gold, fillDark = GC.GoldDeep, height = 15.dp, label = formatNum(h.warlordHp.toLong().coerceAtLeast(0)))
        }
    }
}

@Composable
private fun TargetBar(s: ArenaScene, tick: Int) {
    val h = s.hud
    @Suppress("UNUSED_EXPRESSION") tick
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp).background(Color(0xB30A0E1C), RoundedCornerShape(14.dp)).border(1.dp, GC.Line, RoundedCornerShape(14.dp)).padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        when {
            h.isVault -> {
                Icon(GameIcon.COIN, 28.dp); Spacer(Modifier.width(6.dp))
                CandyBar(h.vaultLeft / 20f, Modifier.weight(1f), fill = GC.Gold, fillDark = GC.GoldDeep, height = 22.dp, label = "${h.vaultLeft.toInt().coerceAtLeast(0)}s")
                Spacer(Modifier.width(8.dp)); GameText("+${h.vaultCoins}", 17.sp, color = GC.Gold, maxLines = 1, outlineWidth = 2.dp)
            }
            else -> {
                val foe = Color(h.factionColor)
                Box(Modifier.size(24.dp).background(foe, CircleShape).border(2.dp, GC.Ink, CircleShape), contentAlignment = Alignment.Center) { Icon(if (h.isBoss) GameIcon.SWORDS else GameIcon.HOME, 15.dp) }
                Spacer(Modifier.width(6.dp))
                Column(Modifier.weight(1f)) {
                    if (h.isBoss) GameText(h.bossName, 13.sp, align = TextAlign.Start, maxLines = 1, outlineWidth = 2.dp, color = GC.PinkLight)
                    CandyBar(h.targetHp / h.targetMax.toFloat().coerceAtLeast(1f), Modifier.fillMaxWidth(), fill = lerp(foe, Color.White, 0.25f), fillDark = lerp(foe, Color.Black, 0.25f), height = 17.dp, label = formatNum(h.targetHp.toLong().coerceAtLeast(0)))
                }
            }
        }
    }
}

@Composable
private fun FeverBar(v: Float, on: Boolean) {
    // thin rainbow strip tucked under the target bar (no label row, so the citadel stays visible)
    val pulse = rememberPulse(0.6f, 1f, 260)
    Canvas(Modifier.fillMaxWidth().padding(start = 52.dp, end = 30.dp, top = 3.dp).height(6.dp)) {
        val r = androidx.compose.ui.geometry.CornerRadius(size.height)
        drawRoundRect(Color(0xCC0A0E1C), cornerRadius = r)
        val w = (if (on) 1f else v) * size.width
        drawRoundRect(Brush.horizontalGradient(listOf(GC.Red, GC.Gold, GC.Lime, GC.Sky, GC.Violet, GC.Pink)), size = Size(w, size.height), cornerRadius = r, alpha = if (on) pulse else 0.9f)
    }
}

@Composable
private fun ShieldGauge(frac: Float) {
    val low = frac < 0.3f
    val pulse = if (low) rememberPulse(0.9f, 1.12f, 350) else 1f
    Box(Modifier.size(76.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            drawCircle(Color.Black.copy(alpha = 0.45f), r)
            drawArc(Color.White.copy(alpha = 0.15f), -90f, 360f, false, Offset(8f, 8f), Size(size.width - 16f, size.height - 16f), style = Stroke(12f))
            val c = if (low) GC.Red else if (frac < 0.6f) GC.Gold else GC.Mint
            drawArc(c, -90f, 360f * frac, false, Offset(8f, 8f), Size(size.width - 16f, size.height - 16f), style = Stroke(12f, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(GameIcon.SHIELD, 28.dp, tint = if (low) GC.Red else Color.White)
            GameText("${(frac * 100).toInt()}%", 13.sp, maxLines = 1, outlineWidth = 2.dp)
        }
    }
}

@Composable
private fun HeroButton(type: Int, charge: Float, ready: Boolean, onLaunch: () -> Unit) {
    val pulse = if (ready) rememberPulse(0.94f, 1.1f, 420) else 1f
    Box(Modifier.size(96.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }.pressable(enabled = ready, sound = false) { onLaunch() }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            if (ready) drawCircle(Brush.radialGradient(listOf(GC.Gold.copy(alpha = 0.8f), Color.Transparent)), r * 1.0f)
            drawCircle(GC.Ink, r * 0.86f)
            drawCircle(Brush.verticalGradient(listOf(Color(0xFF2A355E), Color(0xFF0E1326))), r * 0.78f)
            drawArc(Color.White.copy(alpha = 0.15f), -90f, 360f, false, Offset(r * 0.18f, r * 0.18f), Size(r * 1.64f, r * 1.64f), style = Stroke(r * 0.12f))
            drawArc(if (ready) GC.Gold else GC.Cyan, -90f, 360f * charge, false, Offset(r * 0.18f, r * 0.18f), Size(r * 1.64f, r * 1.64f), style = Stroke(r * 0.12f, cap = StrokeCap.Round))
        }
        HeroPreview(type, Modifier.size(60.dp), locked = false)
        if (ready) Box(Modifier.align(Alignment.BottomCenter).offset(y = 6.dp).background(GC.Gold, RoundedCornerShape(10.dp)).border(2.dp, GC.Ink, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp)) { GameText("TAP!", 15.sp, outlineWidth = 2.dp) }
    }
}

private fun powerColor(u: PowerUp) = when (u) {
    PowerUp.FRENZY -> Color(0xFFFF7A1A); PowerUp.AIRSTRIKE -> Color(0xFFFF4B5C); PowerUp.FREEZE -> Color(0xFF7CD8FF); PowerUp.REPAIR -> Color(0xFF7CFFB0)
}

@Composable
private fun EffectChip(text: String, c: Color) {
    Box(Modifier.background(Color(0xCC0A0E1C), RoundedCornerShape(12.dp)).border(1.5.dp, c, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 3.dp)) {
        GameText(text, 14.sp, color = c, maxLines = 1, outlineWidth = 2.dp)
    }
}

/** Round power-up button with stock badge and a cooldown sweep. [cooldown] is 1 → 0 while recharging. */
@Composable
private fun PowerButton(u: PowerUp, stock: Int, cooldown: Float, onTap: () -> Unit) {
    val c = powerColor(u)
    val ready = cooldown <= 0f && stock > 0
    Box(Modifier.size(56.dp).pressable(sound = false) { onTap() }) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            if (ready) drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.45f), Color.Transparent)), r * 1.1f)
            drawCircle(GC.Ink, r * 0.95f)
            drawCircle(Brush.verticalGradient(listOf(Color(0xFF2A355E), Color(0xFF0E1326))), r * 0.86f)
            drawCircle(if (ready) c else GC.Line, r * 0.9f, style = Stroke(r * 0.09f))
        }
        PowerIcon(u, Modifier.fillMaxSize().padding(12.dp))
        if (cooldown > 0f) Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            drawArc(Color.Black.copy(alpha = 0.6f), -90f, 360f * cooldown, true, Offset(r * 0.14f, r * 0.14f), Size(r * 1.72f, r * 1.72f))
        }
        Box(Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).size(22.dp).background(if (stock > 0) GC.Gold else GC.Violet, CircleShape).border(2.dp, GC.Ink, CircleShape), contentAlignment = Alignment.Center) {
            if (stock > 0) GameText("$stock", 11.sp, outlineWidth = 1.5.dp, maxLines = 1) else Icon(GameIcon.PLUS, 12.dp)
        }
    }
}

/** Vertical capsule beside the cannon: fills with each shot, turns gold and pulses when the hero is ready. */
@Composable
private fun ChargeGauge(charge: Float, ready: Boolean, modifier: Modifier, onTap: () -> Unit) {
    val pulse = if (ready) rememberPulse(0.92f, 1.12f, 380) else 1f
    Box(modifier.size(36.dp, 74.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }.pressable(enabled = ready, sound = false) { onTap() }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(22.dp, 64.dp)) {
            val r = androidx.compose.ui.geometry.CornerRadius(size.width / 2)
            if (ready) drawRoundRect(GC.Gold.copy(alpha = 0.35f), Offset(-6f, -6f), Size(size.width + 12f, size.height + 12f), androidx.compose.ui.geometry.CornerRadius(size.width / 2 + 6f))
            drawRoundRect(GC.Ink, cornerRadius = r)
            drawRoundRect(Color.White, Offset(3f, 3f), Size(size.width - 6f, size.height - 6f), r)
            drawRoundRect(Color(0xFF1A2038), Offset(6f, 6f), Size(size.width - 12f, size.height - 12f), r)
            val h = (size.height - 12f) * charge.coerceIn(0f, 1f)
            if (h > 1f) {
                val fill = if (ready) Brush.verticalGradient(listOf(Color(0xFFFFF3A0), GC.Gold, GC.GoldDeep)) else Brush.verticalGradient(listOf(Color(0xFF8AF4FF), GC.Cyan, Color(0xFF0E8FD6)))
                drawRoundRect(fill, Offset(6f, size.height - 6f - h), Size(size.width - 12f, h), r)
            }
        }
        Icon(GameIcon.BOLT, 16.dp, Modifier.align(Alignment.Center))
        if (ready) Box(Modifier.align(Alignment.TopCenter).offset(y = (-14).dp).background(GC.Gold, RoundedCornerShape(8.dp)).border(1.5.dp, GC.Ink, RoundedCornerShape(8.dp)).padding(horizontal = 5.dp)) {
            GameText("TAP!", 11.sp, outlineWidth = 1.5.dp, maxLines = 1)
        }
    }
}

@Composable
private fun HoldToFireHint() {
    val bob = rememberBob(30f, 900)
    Box(Modifier.fillMaxSize().padding(bottom = 180.dp), contentAlignment = Alignment.BottomCenter) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.offset(x = bob.dp).size(64.dp).background(Color.White.copy(alpha = 0.9f), CircleShape).border(4.dp, GC.Gold, CircleShape), contentAlignment = Alignment.Center) { Icon(GameIcon.HAND, 40.dp, tint = GC.Ink) }
            Spacer(Modifier.height(8.dp))
            GameText("HOLD & DRAG", 26.sp, color = GC.Gold)
        }
    }
}

@Composable
private fun BannerPop(text: String, color: Color, id: Int) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(id) { a.snapTo(0f); a.animateTo(1f, tween(1400)) }
    val t = a.value
    if (t >= 1f) return
    val scale = if (t < 0.15f) 0.4f + t / 0.15f * 0.8f else if (t < 0.25f) 1.2f - (t - 0.15f) * 2f else 1f
    val alpha = if (t > 0.8f) (1f - t) / 0.2f else 1f
    Box(Modifier.fillMaxSize().padding(bottom = 120.dp), contentAlignment = Alignment.Center) {
        GameText(text, if (text.length > 12) 34.sp else 44.sp, color = color, modifier = Modifier.padding(horizontal = 16.dp).graphicsLayer { scaleX = scale; scaleY = scale; this.alpha = alpha; rotationZ = -4f })
    }
}

@Composable
private fun ShieldVignette(trigger: Int) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(trigger) { if (trigger > 0) { a.snapTo(0.55f); a.animateTo(0f, tween(450)) } }
    if (a.value > 0.01f) Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.radialGradient(listOf(Color.Transparent, GC.Red.copy(alpha = a.value)), center, size.maxDimension * 0.7f))
    }
}

// ================================================================= overlays

@Composable
private fun PauseOverlay(state: AppState, onResume: () -> Unit, onRestart: () -> Unit, onHome: () -> Unit) {
    val svc = LocalServices.current
    val p by svc.profile.state.collectAsState()
    PopupHost(onDismiss = onResume) {
        Ribbon("PAUSED", color = GC.Blue, dark = Color(0xFF0B347A))
        Panel(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingToggle(GameIcon.MUSIC, "Music", p.settings.music) { v -> svc.profile.update { it.copy(settings = it.settings.copy(music = v)) }; svc.applySettings() }
                SettingToggle(GameIcon.SOUND, "Sound FX", p.settings.sfx) { v -> svc.profile.update { it.copy(settings = it.settings.copy(sfx = v)) }; svc.applySettings() }
                SettingToggle(GameIcon.VIBRATE, "Vibration", p.settings.haptics) { v -> svc.profile.update { it.copy(settings = it.settings.copy(haptics = v)) }; svc.applySettings() }
                Spacer(Modifier.height(4.dp))
                TextButton3D("RESUME", Modifier.fillMaxWidth().height(62.dp), Btn.GREEN, 24.sp, icon = GameIcon.PLAY, shine = true, onClick = onResume)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton3D("RESTART", Modifier.weight(1f).height(56.dp), Btn.GOLD, 18.sp, icon = GameIcon.RETRY, onClick = onRestart)
                    TextButton3D("HOME", Modifier.weight(1f).height(56.dp), Btn.BLUE, 18.sp, icon = GameIcon.HOME, onClick = onHome)
                }
            }
        }
    }
    @Suppress("UNUSED_EXPRESSION") state
}

@Composable
fun SettingToggle(icon: GameIcon, label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).background(Color.Black.copy(alpha = 0.25f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { Icon(icon, 26.dp) }
        Spacer(Modifier.width(12.dp))
        GameText(label, 19.sp, Modifier.weight(1f), align = TextAlign.Start, maxLines = 1)
        GameToggle(value, onChange)
    }
}

@Composable
private fun VictoryOverlay(state: AppState, o: Outcome, onNext: () -> Unit, onHome: () -> Unit) {
    val svc = LocalServices.current
    var tripled by remember { mutableStateOf(false) }
    var shownStars by remember { mutableIntStateOf(0) }
    var confetti by remember { mutableIntStateOf(0) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(Unit) {
        confetti++
        delay(500)
        for (k in 1..o.result.stars) { shownStars = k; svc.sounds.play("star_$k"); svc.haptics.play(1); delay(380) }
        delay(200); svc.sounds.play("coin_burst", 0.8f)
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))
    Confetti(confetti)
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Ribbon(if (o.result.kind == LevelKind.BONUS) "SWEET!" else "VICTORY!", color = GC.Gold, dark = Color(0xFFC26A00), textSize = 32.sp)
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
            for (k in 1..3) {
                val on = k <= shownStars
                val sc = remember { Animatable(0f) }
                LaunchedEffect(on) { if (on) { sc.snapTo(2f); sc.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 400f)) } }
                Box(Modifier.size(if (k == 2) 86.dp else 70.dp).offset(y = if (k == 2) (-12).dp else 0.dp), contentAlignment = Alignment.Center) {
                    Icon(GameIcon.STAR_EMPTY, if (k == 2) 80.dp else 64.dp)
                    if (on) Icon(GameIcon.STAR, if (k == 2) 80.dp else 64.dp, Modifier.graphicsLayer { scaleX = sc.value; scaleY = sc.value })
                }
            }
        }
        val bob = rememberBob(8f, 700)
        CommanderBadge(Modifier.size(170.dp).offset(y = bob.dp), mood = 1)
        Panel(Modifier.fillMaxWidth()) {
            // fill the panel: Panel is a Box, so a wrapping Column sat at its top-left
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                GameText("LEVEL ${o.result.level} COMPLETE", 20.sp, color = GC.Lilac, maxLines = 1)
                val beaten = remember(o.result.level) { com.ngstudio.crowdrush.world.Factions.forLevel(o.result.level) }
                if (o.result.kind != LevelKind.BONUS) BodyText("${beaten.name} defeated!", 14.sp, Color(beaten.ui), align = TextAlign.Center)
                if (o.result.level < Balance.MAX_LEVEL) {
                    val next = com.ngstudio.crowdrush.world.Worlds.spec(com.ngstudio.crowdrush.world.Worlds.forLevel(o.result.level + 1))
                    BodyText("Next battlefield: ${next.name}", 13.sp, Color(next.uiAccent), align = TextAlign.Center)
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    RewardChip(GameIcon.COIN, o.reward.coins * (if (tripled) 3 else 1))
                    if (o.reward.gems > 0) RewardChip(GameIcon.GEM, o.reward.gems)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (state.svc.ads.canShowRewarded && !tripled && o.reward.coins > 0) {
            TextButton3D("×3 COINS", Modifier.fillMaxWidth(0.8f).height(62.dp), Btn.PINK, 22.sp, icon = GameIcon.VIDEO) {
                state.svc.ads.showRewarded("triple_coins") { ok ->
                    if (ok) scope.launch {
                        tripled = true
                        svc.profile.update { it.copy(coins = it.coins + o.reward.coins * 2L) }
                        svc.sounds.play("coin_burst"); confetti++
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        TextButton3D(if (o.result.level >= Balance.MAX_LEVEL) "FINISH" else "NEXT LEVEL", Modifier.fillMaxWidth(0.8f).height(72.dp), Btn.GREEN, 28.sp, icon = GameIcon.PLAY, shine = true, onClick = onNext)
        Spacer(Modifier.height(10.dp))
        TextButton3D("HOME", Modifier.fillMaxWidth(0.5f).height(52.dp), Btn.BLUE, 18.sp, icon = GameIcon.HOME, onClick = onHome)
    }
}

@Composable
private fun RewardChip(icon: GameIcon, amount: Int) {
    val shown = androidx.compose.animation.core.animateIntAsState(amount, tween(900), label = "rw").value
    Row(Modifier.background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, 34.dp); Spacer(Modifier.width(6.dp)); GameText("+${formatNum(shown.toLong())}", 26.sp, maxLines = 1)
    }
}

@Composable
private fun DefeatOverlay(state: AppState, o: Outcome, s: ArenaScene?, onRevive: () -> Unit, onRetry: () -> Unit, onHome: () -> Unit, onUpgrade: () -> Unit) {
    val tips = listOf("Upgrade Fire Rate in the Workshop for a bigger army!", "Launch your Hero when enemies bunch up.", "Steer around red gates — they shrink your army.",
        "Sweep across the track to stop wide waves.", "Bigger multipliers beat more gates. Aim for the highest number!",
        "Try a new cannon from the Armory — each one fires differently.", "Save an Airstrike for the moment a wave reaches your cannon.")
    val tip = remember { tips.random() }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)))
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        // rounded up: a fort with a sliver of HP left must not read "0%" (it looked like a lost-after-winning bug)
        val left = s?.hud?.let { if (it.targetHp <= 0) 0 else kotlin.math.ceil(it.targetHp * 100f / it.targetMax.coerceAtLeast(1)).toInt().coerceIn(1, 100) } ?: 0
        // "So close" only when the target really was nearly down (it said so even with the fort untouched)
        Ribbon(if (left <= 35) "SO CLOSE!" else "BASE LOST!", color = GC.Red, dark = GC.RedDeep, textSize = 32.sp)
        CommanderBadge(Modifier.size(170.dp), mood = 2)
        Panel(Modifier.fillMaxWidth()) {
            // fill the panel: Panel is a Box, so a wrapping Column sat at its top-left
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                GameText(if (s?.hud?.isBoss == true) "Boss at $left%" else "Fort at $left%", 24.sp, color = GC.Gold)
                Spacer(Modifier.height(6.dp))
                BodyText(tip, 15.sp, Color.White, align = TextAlign.Center)
                if (o.reward.coins > 0) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) { Icon(GameIcon.COIN, 24.dp); GameText(" +${o.reward.coins}", 18.sp) }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (state.svc.ads.canShowRewarded && s?.arena?.revived == false) {
            TextButton3D("REVIVE", Modifier.fillMaxWidth(0.8f).height(66.dp), Btn.GREEN, 26.sp, icon = GameIcon.VIDEO, shine = true) {
                state.svc.ads.showRewarded("revive") { ok -> if (ok) onRevive() }
            }
            Spacer(Modifier.height(10.dp))
        }
        TextButton3D("TRY AGAIN", Modifier.fillMaxWidth(0.8f).height(62.dp), Btn.GOLD, 24.sp, icon = GameIcon.RETRY, onClick = onRetry)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(0.8f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton3D("UPGRADE", Modifier.weight(1f).height(52.dp), Btn.PURPLE, 14.sp, icon = GameIcon.WRENCH, onClick = onUpgrade)
            TextButton3D("HOME", Modifier.weight(1f).height(52.dp), Btn.BLUE, 14.sp, icon = GameIcon.HOME, onClick = onHome)
        }
    }
}

@Suppress("unused")
private val unusedPhase = Phase.PLAY
