package com.ngstudio.crowdrush.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ngstudio.crowdrush.app.AppState
import com.ngstudio.crowdrush.app.LocalServices
import com.ngstudio.crowdrush.app.Popup
import com.ngstudio.crowdrush.levels.Balance
import com.ngstudio.crowdrush.levels.DifficultyScript
import com.ngstudio.crowdrush.levels.LevelKind
import com.ngstudio.crowdrush.levels.ThemeSchedule
import com.ngstudio.crowdrush.ui.kit.GameIcon
import com.ngstudio.crowdrush.ui.kit.GameText
import com.ngstudio.crowdrush.ui.kit.Icon
import com.ngstudio.crowdrush.ui.kit.RoundButton
import com.ngstudio.crowdrush.ui.kit.pressable
import com.ngstudio.crowdrush.ui.kit.rememberPulse
import com.ngstudio.crowdrush.ui.theme.GC
import com.ngstudio.crowdrush.world.Themes
import kotlinx.coroutines.launch
import kotlin.math.sin

private const val ROW_DP = 96

/** Path x-position (0..1) of a level node: a gentle winding road. */
private fun nodeX(level: Int): Float = 0.5f + 0.3f * sin(level * 0.62f)

@Composable
fun WorldMapScreen(state: AppState) {
    val svc = LocalServices.current
    val p by svc.profile.state.collectAsState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        state.engine.setActive(false)
        // items are in reverse order (level 1 at the bottom); index = level - 1 for reverseLayout
        listState.scrollToItem((p.maxUnlocked - 3).coerceAtLeast(0))
    }
    val widthDp = LocalConfiguration.current.screenWidthDp
    Box(Modifier.fillMaxSize().background(GC.Night)) {
        LazyColumn(Modifier.fillMaxSize(), state = listState, reverseLayout = true) {
            items(Balance.MAX_LEVEL, key = { it }) { idx ->
                val level = idx + 1
                MapRow(state, level, widthDp, p.isUnlocked(level), p.starsOf(level), level == p.maxUnlocked)
            }
        }
        // header
        Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(GC.Night, Color.Transparent))).statusBarsPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(GameIcon.BACK) { state.back() }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                GameText("World Map", 26.sp, align = androidx.compose.ui.text.style.TextAlign.Start, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically) { Icon(GameIcon.STAR, 18.dp); GameText(" ${p.totalStars} / ${Balance.MAX_LEVEL * 3}", 14.sp, color = GC.Gold, outlineWidth = 2.dp) }
            }
            RoundButton(GameIcon.PLAY, style = com.ngstudio.crowdrush.ui.kit.Btn.GREEN) {
                scope.launch { listState.animateScrollToItem((p.maxUnlocked - 3).coerceAtLeast(0)) }
            }
        }
    }
}

@Composable
private fun MapRow(state: AppState, level: Int, widthDp: Int, unlocked: Boolean, stars: Int, current: Boolean) {
    val world = ThemeSchedule.world(level)
    val theme = Themes.get(ThemeSchedule.theme(level), ThemeSchedule.variant(level))
    val accent = Color(theme.uiAccent)
    val kind = DifficultyScript.kindOf(level)
    val firstOfWorld = (level - 1) % ThemeSchedule.LEVELS_PER_WORLD == 0
    val bgTop = theme.skyTop.c(); val bgBottom = theme.terrainB.c()
    Box(Modifier.fillMaxWidth().height(ROW_DP.dp).background(Brush.verticalGradient(listOf(bgTop.copy(alpha = 0.55f), bgBottom.copy(alpha = 0.55f))).let { it }).background(GC.Night.copy(alpha = 0.45f))) {
        // road segment to the next level (drawn upward)
        Canvas(Modifier.fillMaxSize()) {
            val xc = size.width * nodeX(level)
            val xUp = (xc + size.width * nodeX(level + 1)) / 2f
            val xDown = (xc + size.width * nodeX(level - 1)) / 2f
            val hh = size.height
            val yc = hh * 0.5f
            val segs = ArrayList<Pair<Offset, Offset>>(2)
            if (level < Balance.MAX_LEVEL) segs.add(Offset(xc, yc) to Offset(xUp, 0f))
            if (level > 1) segs.add(Offset(xDown, hh) to Offset(xc, yc))
            for ((a, b) in segs) {
                drawLine(Color.Black.copy(alpha = 0.35f), a + Offset(0f, 4f), b + Offset(0f, 4f), 26f)
                drawLine(if (unlocked) GC.Cream else Color(0xFF2B3557), a, b, 20f)
                drawLine(if (unlocked) accent else Color(0xFF1A2038), a, b, 5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 14f)))
            }
        }
        val big = kind == LevelKind.BOSS
        val nodeSize = if (big) 74.dp else if (current) 66.dp else 56.dp
        val x = (widthDp * nodeX(level)).dp - nodeSize / 2
        val pulse = if (current) rememberPulse(0.94f, 1.08f, 650) else 1f
        Box(Modifier.offset(x = x).align(Alignment.CenterStart).size(nodeSize).graphicsLayer { scaleX = pulse; scaleY = pulse }
            .pressable {
                val svc = state.svc
                if (unlocked) state.play(level)
                else if (svc.debug) state.popup = Popup.UnlockLevel(level)
                else { svc.sounds.play("ui_error"); state.showToast("Beat level ${svc.profile.value.maxUnlocked} first!") }
            }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2
                val main = when { !unlocked -> Color(0xFF2E3657); big -> GC.Red; kind == LevelKind.BONUS -> GC.Gold; current -> GC.Green; else -> GC.Sky }
                drawCircle(Color.Black.copy(alpha = 0.35f), r, Offset(r, r + 5f))
                drawCircle(GC.Ink, r)
                drawCircle(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.5f).compositeOver(main), main)), r * 0.86f)
                drawCircle(Color.White.copy(alpha = 0.3f), r * 0.6f, Offset(r * 0.8f, r * 0.65f), style = Stroke(r * 0.08f))
            }
            when {
                !unlocked -> Icon(GameIcon.LOCK, nodeSize * 0.5f)
                kind == LevelKind.BONUS -> Column(horizontalAlignment = Alignment.CenterHorizontally) { Icon(GameIcon.GIFT, nodeSize * 0.42f); GameText("$level", 12.sp, maxLines = 1, outlineWidth = 2.dp) }
                else -> GameText("$level", if (level >= 1000) 15.sp else 19.sp, maxLines = 1)
            }
            if (big && unlocked) Box(Modifier.align(Alignment.TopCenter).offset(y = (-14).dp).background(GC.Ink, RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 1.dp)) { GameText("BOSS", 11.sp, color = GC.Red, outlineWidth = 1.5.dp) }
        }
        if (unlocked && stars > 0) Row(Modifier.offset(x = x + nodeSize / 2 - 30.dp, y = (ROW_DP / 2 + 22).dp)) {
            for (k in 1..3) Icon(if (k <= stars) GameIcon.STAR else GameIcon.STAR_EMPTY, 20.dp)
        }
        if (current) Box(Modifier.offset(x = x + nodeSize + 6.dp).align(Alignment.CenterStart).background(GC.Ink.copy(alpha = 0.8f), RoundedCornerShape(10.dp)).border(2.dp, GC.Gold, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 4.dp)) {
            GameText("PLAY!", 14.sp, color = GC.Gold, outlineWidth = 2.dp)
        }
        if (firstOfWorld) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 30.dp).height(30.dp).background(accent.copy(alpha = 0.92f), RoundedCornerShape(14.dp)).border(2.dp, GC.Ink.copy(alpha = 0.6f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            GameText("CHAPTER ${world + 1}", 14.sp, maxLines = 1, outlineWidth = 2.dp)
        }
    }
    @Suppress("UNUSED_EXPRESSION") CircleShape
    @Suppress("UNUSED_EXPRESSION") Modifier.navigationBarsPadding()
}

private fun Color.compositeOver(bg: Color): Color {
    val a = alpha
    return Color(red * a + bg.red * (1 - a), green * a + bg.green * (1 - a), blue * a + bg.blue * (1 - a), 1f)
}
