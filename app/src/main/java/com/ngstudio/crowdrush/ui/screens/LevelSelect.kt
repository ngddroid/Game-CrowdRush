package com.ngstudio.crowdrush.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ngstudio.crowdrush.app.AppState
import com.ngstudio.crowdrush.app.LocalServices
import com.ngstudio.crowdrush.app.Popup
import com.ngstudio.crowdrush.app.Route
import com.ngstudio.crowdrush.levels.Balance
import com.ngstudio.crowdrush.levels.DifficultyScript
import com.ngstudio.crowdrush.levels.LevelKind
import com.ngstudio.crowdrush.levels.ThemeSchedule
import com.ngstudio.crowdrush.ui.kit.BodyText
import com.ngstudio.crowdrush.ui.kit.Btn
import com.ngstudio.crowdrush.ui.kit.GameIcon
import com.ngstudio.crowdrush.ui.kit.GameText
import com.ngstudio.crowdrush.ui.kit.Icon
import com.ngstudio.crowdrush.ui.kit.MenuBackdrop
import com.ngstudio.crowdrush.ui.kit.RoundButton
import com.ngstudio.crowdrush.ui.kit.TextButton3D
import com.ngstudio.crowdrush.ui.kit.pressable
import com.ngstudio.crowdrush.ui.kit.rememberPulse
import com.ngstudio.crowdrush.ui.theme.GC
import com.ngstudio.crowdrush.ui.kit.horizontalEdgeFade
import com.ngstudio.crowdrush.world.Themes
import com.ngstudio.crowdrush.world.Worlds
import kotlinx.coroutines.launch

/**
 * Level picker: pick a world (50 levels each) along the top, then any level in the grid.
 * Locked levels open the watch-ad unlock in debug builds and explain the rule in release builds.
 */
@Composable
fun LevelSelectScreen(state: AppState) {
    val svc = LocalServices.current
    val p by svc.profile.state.collectAsState()
    val perWorld = ThemeSchedule.LEVELS_PER_WORLD
    val worlds = (Balance.MAX_LEVEL + perWorld - 1) / perWorld
    val currentWorld = ThemeSchedule.world(p.maxUnlocked)
    var world by remember { mutableIntStateOf(currentWorld) }
    val chips = rememberLazyListState()
    val grid = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        state.engine.setActive(false)
        chips.scrollToItem((currentWorld - 1).coerceAtLeast(0))
    }
    LaunchedEffect(world) { grid.scrollToItem(0) }
    // each level has its own random world; the banner previews the chapter's first one
    val theme = Worlds.spec(Worlds.forLevel(world * perWorld + 1))
    val accent = GC.Gold

    Box(Modifier.fillMaxSize()) {
        MenuBackdrop()
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // header
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(GameIcon.BACK) { state.back() }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    GameText("Select Level", 26.sp, align = TextAlign.Start, maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(GameIcon.STAR, 18.dp)
                        GameText(" ${p.totalStars} / ${Balance.MAX_LEVEL * 3}", 14.sp, color = GC.Gold, outlineWidth = 2.dp)
                        BodyText("   Reached ${p.maxUnlocked}", 13.sp, GC.Lilac)
                    }
                }
                RoundButton(GameIcon.MAP, style = Btn.PURPLE) { state.go(Route.Map) }
            }
            // world chips
            LazyRow(Modifier.horizontalEdgeFade(), state = chips, contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items((0 until worlds).toList()) { w ->
                    val sel = w == world
                    val open = p.isUnlocked(w * perWorld + 1) || (w * perWorld + 1..minOf(Balance.MAX_LEVEL, (w + 1) * perWorld)).any { it in p.adUnlocked }
                    val t = Themes.get(ThemeSchedule.theme(w * perWorld + 1))
                    Box(Modifier.height(44.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (sel) Brush.verticalGradient(listOf(GC.Gold, GC.GoldDeep)) else Brush.verticalGradient(listOf(Color(0xFF1D2541), Color(0xFF111629))))
                        .border(1.5.dp, if (sel) GC.Gold else if (w == currentWorld) Color(t.uiAccent) else GC.Line, RoundedCornerShape(14.dp))
                        .pressable { world = w }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!open) { Icon(GameIcon.LOCK, 16.dp); Spacer(Modifier.width(4.dp)) }
                            GameText("Chapter ${w + 1}", 15.sp, maxLines = 1, outlineWidth = 2.dp, color = if (sel) Color.White else if (open) Color.White else GC.Muted)
                        }
                    }
                }
            }
            // world banner
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).background(Brush.horizontalGradient(listOf(theme.skyTop.c(), theme.skyBottom.c(0.8f))), RoundedCornerShape(16.dp))
                .border(1.5.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    GameText("Chapter ${world + 1}", 20.sp, align = TextAlign.Start, maxLines = 1, color = accent)
                    BodyText("Every level is a different world · ${Worlds.COUNT} worlds", 12.sp, Color.White.copy(alpha = 0.85f))
                    BodyText("Levels ${world * perWorld + 1} – ${minOf(Balance.MAX_LEVEL, (world + 1) * perWorld)}", 13.sp, Color.White)
                }
                val worldStars = (world * perWorld + 1..minOf(Balance.MAX_LEVEL, (world + 1) * perWorld)).sumOf { p.starsOf(it) }
                Icon(GameIcon.STAR, 22.dp); GameText(" $worldStars/${perWorld * 3}", 16.sp, outlineWidth = 2.dp)
            }
            // level grid
            LazyVerticalGrid(GridCells.Fixed(5), Modifier.weight(1f).fillMaxWidth(), state = grid, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val from = world * perWorld + 1
                val to = minOf(Balance.MAX_LEVEL, (world + 1) * perWorld)
                items((to - from + 1), key = { from + it }) { i ->
                    val level = from + i
                    LevelTile(state, level, p.isUnlocked(level), p.starsOf(level), level == p.maxUnlocked)
                }
                item(span = { GridItemSpan(5) }) { Spacer(Modifier.height(8.dp)) }
            }
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton3D("CURRENT", Modifier.weight(1f).height(56.dp), Btn.PURPLE, 18.sp, icon = GameIcon.HOME) {
                    world = currentWorld
                    scope.launch { chips.animateScrollToItem((currentWorld - 1).coerceAtLeast(0)) }
                }
                TextButton3D("PLAY ${p.maxUnlocked}", Modifier.weight(1.3f).height(56.dp), Btn.GREEN, 20.sp, icon = GameIcon.PLAY, shine = true) { state.play(p.maxUnlocked) }
            }
        }
    }
}

@Composable
private fun LevelTile(state: AppState, level: Int, unlocked: Boolean, stars: Int, current: Boolean) {
    val svc = LocalServices.current
    val kind = DifficultyScript.kindOf(level)
    val pulse = if (current) rememberPulse(0.95f, 1.06f, 650) else 1f
    val main = when { !unlocked -> Color(0xFF2A3150); kind == LevelKind.BOSS -> GC.Red; kind == LevelKind.BONUS -> GC.GoldDeep; current -> GC.Green; stars > 0 -> Color(0xFF2E6BD6); else -> Color(0xFF3B4A80) }
    Box(Modifier.fillMaxWidth().aspectRatio(0.86f)
        .pressable {
            when {
                unlocked -> state.play(level)
                svc.debug -> state.popup = Popup.UnlockLevel(level)
                else -> { svc.sounds.play("ui_error"); state.showToast("Beat level ${svc.profile.value.maxUnlocked} first!") }
            }
        }
        .graphicsLayer { scaleX = pulse; scaleY = pulse }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = androidx.compose.ui.geometry.CornerRadius(size.minDimension * 0.24f)
            drawRoundRect(Color.Black.copy(alpha = 0.4f), Offset(0f, 5f), size, r)
            if (current) drawRoundRect(GC.Gold.copy(alpha = 0.35f), Offset(-4f, -4f), androidx.compose.ui.geometry.Size(size.width + 8f, size.height + 8f), r)
            drawRoundRect(GC.Ink, cornerRadius = r)
            drawRoundRect(Brush.verticalGradient(listOf(lerpC(main, Color.White, 0.25f), main, lerpC(main, Color.Black, 0.25f))), Offset(3f, 3f), androidx.compose.ui.geometry.Size(size.width - 6f, size.height - 6f), r)
            drawRoundRect(Color.White.copy(alpha = 0.18f), Offset(8f, 6f), androidx.compose.ui.geometry.Size(size.width - 16f, size.height * 0.28f), r)
            // swatch of this level's world (sky → ground), so the grid shows the variety at a glance
            val wt = Worlds.spec(Worlds.forLevel(level))
            val sw = size.height * 0.11f
            drawRoundRect(Brush.horizontalGradient(listOf(wt.skyTop.c(), wt.skyBottom.c(), wt.trackA.c(), wt.liquidA.c())),
                Offset(size.width * 0.18f, size.height - sw - 9f), androidx.compose.ui.geometry.Size(size.width * 0.64f, sw), androidx.compose.ui.geometry.CornerRadius(sw / 2), alpha = if (unlocked) 1f else 0.45f)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            when {
                !unlocked -> Icon(GameIcon.LOCK, 26.dp)
                kind == LevelKind.BONUS -> Icon(GameIcon.GIFT, 24.dp)
                kind == LevelKind.BOSS -> Icon(GameIcon.SWORDS, 22.dp)
            }
            GameText("$level", if (level >= 1000) 14.sp else 18.sp, maxLines = 1, outlineWidth = 2.dp, color = if (unlocked) Color.White else GC.Muted)
            if (unlocked) Row { for (k in 1..3) Icon(if (k <= stars) GameIcon.STAR else GameIcon.STAR_EMPTY, 12.dp) }
        }
        if (current) Box(Modifier.align(Alignment.TopCenter).offset(y = (-8).dp).background(GC.Gold, RoundedCornerShape(6.dp)).padding(horizontal = 5.dp)) {
            GameText("NEXT", 10.sp, outlineWidth = 1.dp, maxLines = 1)
        }
    }
}

private fun lerpC(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)
