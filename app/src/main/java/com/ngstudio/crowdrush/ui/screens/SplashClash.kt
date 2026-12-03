package com.ngstudio.crowdrush.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ngstudio.crowdrush.engine.Rgb
import com.ngstudio.crowdrush.ui.kit.GameText
import com.ngstudio.crowdrush.ui.theme.GC
import com.ngstudio.crowdrush.world.Faction
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private fun Rgb.col() = Color(r, g, b)

/** One soldier slot in a formation: row 0 = back (small, high), 2 = front (big, low). */
private data class Slot(val row: Int, val index: Int)

/** Your legion's outer front-row slot, taken by the Colonel. */
private val COLONEL_SLOT = Slot(2, 1)

private val FORMATION = listOf(Slot(0, 0), Slot(0, 1), Slot(0, 2), Slot(1, 0), Slot(1, 1), Slot(1, 2), Slot(2, 0), Slot(2, 1))

/**
 * Splash "Army clash": the Colonel leads the player's legion in from the left (see SplashColonel.kt), the next rival's army from the right, and they
 * meet at a VS burst. [charge] (0..1, the loading progress) drives how far the armies have advanced.
 */
@Composable
fun ArmyClash(modifier: Modifier, playerColor: Color, rival: Faction, charge: Float) {
    val loop = rememberInfiniteTransition(label = "clash")
    val t by loop.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "t")
    val pulse by loop.animateFloat(0.9f, 1.12f, infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "p")
    val foe = remember(rival.id) { Color(rival.ui) }
    val foeSuit = rival.suit.col(); val foeHelmet = rival.helmet.col(); val foeSkin = rival.skin.col()
    val foePants = rival.pants.col(); val foeEye = rival.eye.col(); val foeDark = rival.dark.col()
    val horns = rival.id == 0
    val c = charge.coerceIn(0f, 1f)

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height
                drawSides(w, h, lerp(playerColor, Color.Black, 0.72f), lerp(foeDark, Color.Black, 0.35f), t)
                // armies, back rows first so the front rows overlap them
                for (row in 0..2) for (slot in FORMATION) if (slot.row == row) {
                    // the Colonel stands where the outer front-row soldier of your legion would be
                    if (slot != COLONEL_SLOT) drawSoldier(w, h, slot, c, t, left = true) { x, y, s, tilt ->
                        rotate(tilt, Offset(x, y)) { drawTrooper(x, y, s, playerColor, pose = if ((slot.index + row) % 2 == 0) 1 else 0) }
                    }
                    drawSoldier(w, h, slot, c, t, left = false) { x, y, s, tilt ->
                        rotate(tilt, Offset(x, y)) {
                            drawTrooper(x, y, s, foeSuit, enemy = true, helmetColor = foeHelmet, skinColor = foeSkin, pantsColor = foePants, eyeColor = foeEye, horns = horns)
                        }
                    }
                }
                drawBurst(w / 2f, h * 0.5f, h * 0.2f * (0.55f + 0.45f * c) * pulse, t)
            }
            // the Colonel leads your legion from the front-left (SplashColonel.kt)
            ColonelHero(c, Modifier.matchParentSize())
            // the VS badge sits on the clash point
            Box(Modifier.size(66.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }
                .background(Brush.radialGradient(listOf(GC.Red, GC.RedDeep)), CircleShape).border(3.dp, GC.Ink, CircleShape), contentAlignment = Alignment.Center) {
                GameText("VS", 30.sp, outlineWidth = 2.dp)
            }
        }
        Box(Modifier.padding(top = 4.dp).background(Color(0xCC0A0E1C), RoundedCornerShape(12.dp)).border(1.5.dp, foe, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 3.dp)) {
            GameText("NEXT RIVAL: ${rival.name.uppercase()}", 14.sp, color = foe, maxLines = 1, outlineWidth = 2.dp)
        }
    }
}

/** Places one soldier of a side: charges from off-screen toward the centre as [c] grows, bobbing as it runs. */
private inline fun DrawScope.drawSoldier(w: Float, h: Float, slot: Slot, c: Float, t: Float, left: Boolean,
                                        draw: DrawScope.(x: Float, y: Float, s: Float, tilt: Float) -> Unit) {
    val (row, i) = slot
    val s = h * when (row) { 0 -> 0.21f; 1 -> 0.26f; else -> 0.31f }
    val baseY = h * when (row) { 0 -> 0.38f; 1 -> 0.53f; else -> 0.72f }
    val spacing = w * when (row) { 0 -> 0.12f; 1 -> 0.135f; else -> 0.16f }
    val gap = w * when (row) { 0 -> 0.14f; 1 -> 0.15f; else -> 0.13f }
    val dir = if (left) -1f else 1f
    // rows are staggered so heads in the back row show between the shoulders in front
    val finalX = w / 2f + dir * (gap + i * spacing + (if (row == 1) spacing * 0.45f else 0f))
    val startX = finalX + dir * w * 0.6f
    // each soldier starts a little later than the one in front of it
    val k = ((c * 1.35f) - (i * 0.08f + (2 - row) * 0.05f)).coerceIn(0f, 1f)
    val e = 1f - (1f - k) * (1f - k)
    val x = startX + (finalX - startX) * e
    val phase = t * 2f + i * 1.3f + row * 0.7f + (if (left) 0f else 0.9f)
    val running = 1f - e * 0.6f
    val y = baseY - abs(sin(phase)) * s * 0.07f * (0.4f + running)
    val tilt = -dir * 7f * (0.3f + running) + sin(phase) * 2f
    draw(x, y, s, tilt)
}

/** Two tinted halves with a jagged gold seam: your side on the left, the rival's on the right. */
private fun DrawScope.drawSides(w: Float, h: Float, mine: Color, theirs: Color, t: Float) {
    val zig = floatArrayOf(0.5f, 0.46f, 0.55f, 0.47f, 0.54f, 0.49f, 0.52f)
    val seam = Path().apply {
        moveTo(w * zig[0], 0f)
        for (k in 1 until zig.size) lineTo(w * zig[k], h * k / (zig.size - 1))
    }
    val leftShape = Path().apply { addPath(seam); lineTo(0f, h); lineTo(0f, 0f); close() }
    val rightShape = Path().apply { addPath(seam); lineTo(w, h); lineTo(w, 0f); close() }
    // soft round glows (no hard edges against the menu backdrop)
    // radius kept inside the canvas so the glow fades out before any edge
    val r = minOf(w * 0.5f, h * 0.5f)
    drawPath(leftShape, Brush.radialGradient(listOf(mine.copy(alpha = 0.9f), mine.copy(alpha = 0.45f), Color.Transparent), Offset(w * 0.28f, h * 0.55f), r))
    drawPath(rightShape, Brush.radialGradient(listOf(theirs.copy(alpha = 0.9f), theirs.copy(alpha = 0.45f), Color.Transparent), Offset(w * 0.72f, h * 0.55f), r))
    val glow = 0.45f + 0.25f * sin(t * 3f)
    val fade = Brush.verticalGradient(listOf(Color.Transparent, GC.Gold.copy(alpha = glow), GC.Gold.copy(alpha = glow), Color.Transparent), h * 0.12f, h * 0.95f)
    drawPath(seam, fade, alpha = 0.5f, style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.03f))
    drawPath(seam, fade, style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.008f))
    // dust along the battle line
    for (k in 0 until 10) {
        val px = w * (0.08f + k * 0.093f)
        val py = h * 0.86f + sin(t * 2f + k) * h * 0.01f
        drawCircle(Color(0xFFC9A27A).copy(alpha = 0.18f), h * (0.02f + (k % 3) * 0.008f), Offset(px, py))
    }
}

/** Gold impact star with spinning rays behind the VS badge. */
private fun DrawScope.drawBurst(cx: Float, cy: Float, r: Float, t: Float) {
    rotate(t * 57.3f * 0.25f, Offset(cx, cy)) {
        for (k in 0 until 12) {
            val a = k * (2 * PI / 12).toFloat()
            drawLine(GC.Gold.copy(alpha = 0.35f), Offset(cx + cos(a) * r * 0.6f, cy + sin(a) * r * 0.6f),
                Offset(cx + cos(a) * r * 1.5f, cy + sin(a) * r * 1.5f), r * 0.09f)
        }
    }
    val star = Path()
    for (k in 0 until 16) {
        val a = -PI / 2 + k * PI / 8
        val rr = if (k % 2 == 0) r else r * 0.55f
        val x = cx + (cos(a) * rr).toFloat(); val y = cy + (sin(a) * rr).toFloat()
        if (k == 0) star.moveTo(x, y) else star.lineTo(x, y)
    }
    star.close()
    drawPath(star, Brush.radialGradient(listOf(Color(0xFFFFF3B0), GC.Gold, GC.GoldDeep), Offset(cx, cy), r))
}
