package com.ngstudio.crowdrush.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ngstudio.crowdrush.R
import com.ngstudio.crowdrush.app.AppState
import com.ngstudio.crowdrush.app.LocalServices
import com.ngstudio.crowdrush.app.Popup
import com.ngstudio.crowdrush.app.Route
import com.ngstudio.crowdrush.app.Tab
import com.ngstudio.crowdrush.data.Profile
import com.ngstudio.crowdrush.levels.DifficultyScript
import com.ngstudio.crowdrush.levels.LevelKind
import com.ngstudio.crowdrush.levels.ThemeSchedule
import com.ngstudio.crowdrush.meta.Achievements
import com.ngstudio.crowdrush.meta.Economy
import com.ngstudio.crowdrush.ui.kit.Badge
import com.ngstudio.crowdrush.ui.kit.BrandLogo
import com.ngstudio.crowdrush.ui.kit.Btn
import com.ngstudio.crowdrush.ui.kit.CandyBar
import com.ngstudio.crowdrush.ui.kit.CurrencyPill
import com.ngstudio.crowdrush.ui.kit.GameButton
import com.ngstudio.crowdrush.ui.kit.GameIcon
import com.ngstudio.crowdrush.ui.kit.GameText
import com.ngstudio.crowdrush.ui.kit.Icon
import com.ngstudio.crowdrush.ui.kit.MenuBackdrop
import com.ngstudio.crowdrush.ui.kit.RoundButton
import com.ngstudio.crowdrush.ui.kit.pressable
import com.ngstudio.crowdrush.ui.kit.rememberBob
import com.ngstudio.crowdrush.ui.kit.rememberPulse
import com.ngstudio.crowdrush.ui.theme.GC
import com.ngstudio.crowdrush.world.Themes

@Composable
fun HomeScreen(state: AppState) {
    val svc = LocalServices.current
    val profile by svc.profile.state.collectAsState()
    LaunchedEffect(profile.theme, profile.blaster, profile.jelly, profile.maxUnlocked, profile.cannon, profile.hero) { state.refreshDiorama() }
    LaunchedEffect(Unit) {
        svc.music.play("music_menu")
        state.ensureDailyState()
        if (!state.dailyAutoShown && Economy.dailyAvailable(svc.profile.value) && svc.profile.value.stats.plays > 0) {
            state.dailyAutoShown = true
            state.popup = Popup.Daily
        }
    }
    val battle = state.tab == Tab.BATTLE
    DisposableEffect(battle) { state.engine.setActive(battle); onDispose { } }

    FirstNotificationPrompt(state)
    Box(Modifier.fillMaxSize()) {
        if (!battle) MenuBackdrop()
        else {
            // readability gradients over the 3D diorama
            Box(Modifier.fillMaxWidth().height(240.dp).background(Brush.verticalGradient(listOf(GC.Night.copy(alpha = 0.92f), GC.Night.copy(alpha = 0.4f), Color.Transparent))))
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.fillMaxWidth().height(400.dp).background(Brush.verticalGradient(listOf(Color.Transparent, GC.Night.copy(alpha = 0.7f), GC.Night.copy(alpha = 0.97f)))))
            }
            // vignette for a moodier frame
            Canvas(Modifier.fillMaxSize()) { drawRect(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)), center, size.maxDimension * 0.75f)) }
        }
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopBar(state, profile)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(state.tab, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, label = "tab") { t ->
                    when (t) {
                        Tab.BATTLE -> BattleTab(state, profile)
                        Tab.SHOP -> ShopTab(state, profile)
                        Tab.WORKSHOP -> WorkshopTab(state, profile)
                        Tab.THEMES -> ThemesTab(state, profile)
                        Tab.QUESTS -> QuestsTab(state, profile)
                    }
                }
            }
            BottomDock(state, profile)
        }
    }
}

@Composable
private fun TopBar(state: AppState, p: Profile) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        // level badge
        Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
            Icon(GameIcon.STAR, 52.dp)
            GameText("${p.maxUnlocked}", if (p.maxUnlocked >= 1000) 12.sp else 15.sp, Modifier.offset(y = 2.dp), maxLines = 1, outlineWidth = 2.dp)
        }
        Spacer(Modifier.width(6.dp))
        CurrencyPill(GameIcon.COIN, p.coins, Modifier.weight(1f)) { state.tab = Tab.QUESTS }
        Spacer(Modifier.width(6.dp))
        CurrencyPill(GameIcon.GEM, p.gems.toLong(), Modifier.weight(0.8f)) { state.tab = Tab.QUESTS }
        Spacer(Modifier.width(6.dp))
        RoundButton(GameIcon.GEAR, size = 46.dp, iconSize = 28.dp) { state.go(Route.Settings) }
    }
}

private data class DockItem(val tab: Tab, val icon: GameIcon, val label: String)

@Composable
private fun BottomDock(state: AppState, p: Profile) {
    val items = listOf(
        DockItem(Tab.SHOP, GameIcon.SHOP, "Armory"), DockItem(Tab.WORKSHOP, GameIcon.WRENCH, "Workshop"),
        DockItem(Tab.BATTLE, GameIcon.SWORDS, "Battle"), DockItem(Tab.QUESTS, GameIcon.SCROLL, "Missions"),
    )
    val questBadge = p.quests.any { it.progress >= it.target && !it.claimed } || Economy.dailyAvailable(p) || Economy.freeSpinAvailable(p) || Economy.chestReady(p) || Achievements.anyReady(p)
    val workshopBadge = com.ngstudio.crowdrush.levels.Upgrade.entries.any { u -> Economy.upgradeCost(p, u)?.let { it <= p.coins } == true }
    Box(Modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(86.dp).align(Alignment.BottomCenter)) {
            drawRoundRect(Color.Black.copy(alpha = 0.5f), Offset(0f, -6f), Size(size.width, size.height + 40f), CornerRadius(36f))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF1A2140), Color(0xFF080B16))), Offset(0f, 0f), Size(size.width, size.height + 40f), CornerRadius(36f))
            drawRoundRect(Brush.horizontalGradient(listOf(Color.Transparent, GC.Gold.copy(alpha = 0.7f), Color.Transparent)), Offset(size.width * 0.1f, 0f), Size(size.width * 0.8f, 3f))
            drawRoundRect(GC.Line, Offset(0f, 0f), Size(size.width, size.height + 40f), CornerRadius(36f), style = androidx.compose.ui.graphics.drawscope.Stroke(3f))
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 6.dp).height(92.dp), verticalAlignment = Alignment.Bottom) {
            for (it in items) {
                val sel = state.tab == it.tab
                val lift by animateFloatAsState(if (sel) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 500f), label = "dock")
                Box(Modifier.weight(if (sel) 1.35f else 1f).fillMaxHeight().pressable { if (state.tab != it.tab) state.tab = it.tab }, contentAlignment = Alignment.BottomCenter) {
                    if (sel) Box(Modifier.padding(bottom = 6.dp).fillMaxWidth(0.94f).height(70.dp).background(Brush.verticalGradient(listOf(Color(0xFFFFD84D), Color(0xFFFF9500))), RoundedCornerShape(20.dp)).border(2.dp, GC.Ink.copy(alpha = 0.6f), RoundedCornerShape(20.dp)))
                    Column(Modifier.padding(bottom = 10.dp).graphicsLayer { translationY = -lift * 18f }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box {
                            Icon(it.icon, (34 + lift * 14).dp)
                            if ((it.tab == Tab.QUESTS && questBadge) || (it.tab == Tab.WORKSHOP && workshopBadge)) Badge(Modifier.align(Alignment.TopEnd).offset(6.dp, (-4).dp))
                        }
                        GameText(it.label, if (sel) 14.sp else 12.sp, maxLines = 1, outlineWidth = 2.dp, color = if (sel) Color.White else GC.Muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun BattleTab(state: AppState, p: Profile) {
    val level = p.maxUnlocked
    val world = ThemeSchedule.world(level)
    val theme = com.ngstudio.crowdrush.world.Worlds.spec(com.ngstudio.crowdrush.world.Worlds.forLevel(level))
    val inWorld = (level - 1) % ThemeSchedule.LEVELS_PER_WORLD + 1
    val kind = DifficultyScript.kindOf(level)
    val pulse = rememberPulse(0.97f, 1.04f, 700)
    val bob = rememberBob(5f)
    Box(Modifier.fillMaxSize()) {
        BrandLogo(Modifier.align(Alignment.TopCenter).padding(top = 6.dp).offset(y = bob.dp), 34.sp)
        // side buttons
        Column(Modifier.align(Alignment.CenterStart).padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SideButton(GameIcon.CALENDAR, "Daily", Economy.dailyAvailable(p)) { state.popup = Popup.Daily }
            SideButton(GameIcon.WHEEL, "Spin", Economy.freeSpinAvailable(p)) { state.popup = Popup.Spin }
        }
        Column(Modifier.align(Alignment.CenterEnd).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SideButton(GameIcon.MAP, "Map", false) { state.go(Route.Map) }
            SideButton(GameIcon.SHIELD, "Armory", false) { state.tab = Tab.SHOP }
            SideButton(GameIcon.CHEST, "${p.totalStars}/${Economy.nextChestAt(p)}", Economy.chestReady(p)) { state.popup = Popup.Chest }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GameText("Chapter ${world + 1} · ${theme.name}", 18.sp, color = Color(theme.uiAccent), maxLines = 1)
            }
            Spacer(Modifier.height(6.dp))
            CandyBar(inWorld / ThemeSchedule.LEVELS_PER_WORLD.toFloat(), Modifier.fillMaxWidth(0.8f), fill = GC.Gold, fillDark = GC.GoldDeep, height = 20.dp, label = "$inWorld / ${ThemeSchedule.LEVELS_PER_WORLD}")
            Spacer(Modifier.height(12.dp))
            val tag = when (kind) { LevelKind.BOSS -> "BOSS FIGHT"; LevelKind.BONUS -> "GOLD RUSH"; else -> null }
            val rival = remember(level) { com.ngstudio.crowdrush.world.Factions.forLevel(level) }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
                if (tag != null) { GameText(tag, 16.sp, color = if (kind == LevelKind.BOSS) GC.Red else GC.Gold, maxLines = 1); Spacer(Modifier.width(8.dp)) }
                if (kind != LevelKind.BONUS) Box(Modifier.background(Color(0xCC0A0E1C), RoundedCornerShape(12.dp)).border(1.5.dp, Color(rival.ui), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 2.dp)) {
                    GameText("VS ${rival.name.uppercase()}", 14.sp, color = Color(rival.ui), maxLines = 1, outlineWidth = 2.dp)
                }
            }
            Row(Modifier.fillMaxWidth(0.94f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // level picker
                GameButton(Modifier.weight(0.38f).height(88.dp), style = Btn.PURPLE, corner = 24.dp, depth = 6.dp, onClick = { state.go(Route.Levels) }) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(GameIcon.MAP, 30.dp)
                        GameText("LEVELS", 13.sp, maxLines = 1, outlineWidth = 2.dp)
                    }
                }
                GameButton(Modifier.weight(1f).height(88.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }, style = if (kind == LevelKind.BOSS) Btn.RED else Btn.GREEN, shine = true, corner = 26.dp, depth = 7.dp,
                    onClick = { state.play(level) }) {
                    Icon(GameIcon.PLAY, 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        GameText("PLAY", 34.sp, maxLines = 1)
                        GameText("LEVEL $level", 16.sp, color = Color(0xFFFFF4C2), maxLines = 1, outlineWidth = 2.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SideButton(icon: GameIcon, label: String, badge: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Box(Modifier.size(60.dp).background(Brush.verticalGradient(listOf(Color(0xFF26305A), Color(0xFF0E1326))), RoundedCornerShape(18.dp))
                .border(1.5.dp, if (badge) GC.Gold else GC.LineHi, RoundedCornerShape(18.dp)).pressable(onClick = onClick), contentAlignment = Alignment.Center) { Icon(icon, 40.dp) }
            if (badge) Badge(Modifier.align(Alignment.TopEnd).offset(5.dp, (-5).dp))
        }
        GameText(label, 12.sp, maxLines = 1, outlineWidth = 2.dp)
    }
}

@Suppress("unused")
private fun circle() = CircleShape
