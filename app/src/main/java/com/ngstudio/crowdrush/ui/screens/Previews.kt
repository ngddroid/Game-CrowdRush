package com.ngstudio.crowdrush.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import com.ngstudio.crowdrush.engine.Rgb
import com.ngstudio.crowdrush.sim.CannonType
import com.ngstudio.crowdrush.sim.PowerUp
import com.ngstudio.crowdrush.sim.Vehicle
import com.ngstudio.crowdrush.sim.VehicleClass
import com.ngstudio.crowdrush.ui.theme.GC
import com.ngstudio.crowdrush.world.BlasterSkin
import com.ngstudio.crowdrush.world.Catalog
import com.ngstudio.crowdrush.world.Figures
import com.ngstudio.crowdrush.world.JellySkin
import com.ngstudio.crowdrush.world.ThemeSpec
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun Rgb.c(a: Float = 1f) = Color(r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), b.coerceIn(0f, 1f), a)

private val INK = Color(0xFF0A0C16)
private val SKIN = Color(0xFFF2C29A)
private val PANTS = Color(0xFF2B3142)
private val BOOT = Color(0xFF171A24)

/** Fills [p] with [fill] and an ink outline of width [w] (cartoon style). */
private fun DrawScope.inked(p: Path, fill: Brush, w: Float) {
    drawPath(p, INK, style = Stroke(w, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    drawPath(p, fill)
}

private fun rr(x: Float, y: Float, w: Float, h: Float, r: Float) = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(x, y, x + w, y + h, CornerRadius(r))) }
private fun oval(cx: Float, cy: Float, rx: Float, ry: Float) = Path().apply { addOval(androidx.compose.ui.geometry.Rect(cx - rx, cy - ry, cx + rx, cy + ry)) }
private fun shade(c: Color) = Brush.verticalGradient(listOf(lerp(c, Color.White, 0.28f), c, lerp(c, Color.Black, 0.28f)))

/**
 * Front-facing chibi soldier. [s] is the full height. [gear]: 0 helmet, 1 cap, 2 crown, 3 bandana, 4 glow visor.
 * [enemy] draws a Grump (violet, horns, glowing eyes). [pose] 0 stand, 1 cheer (arms up), 2 sad. [accessory] = hero gear 0..7.
 */
fun DrawScope.drawTrooper(cx: Float, cy: Float, s: Float, color: Color, gear: Int = 0, enemy: Boolean = false, pose: Int = 0, accessory: Int = -1) {
    val w = s * 0.035f
    val top = cy - s * 0.5f
    fun y(f: Float) = top + s * f
    val suit = color
    val helmet = if (enemy) Color(0xFF3E1690) else lerp(color, Color.Black, 0.12f)
    val skin = if (enemy) Color(0xFF3A2458) else SKIN
    // shadow
    drawOval(Color.Black.copy(alpha = 0.35f), Offset(cx - s * 0.26f, y(0.95f)), Size(s * 0.52f, s * 0.08f))
    // hero back items (behind the body)
    when (accessory) {
        1 -> { drawCircle(INK, s * 0.17f, Offset(cx + s * 0.2f, y(0.48f))); drawCircle(Color(0xFF2B2140), s * 0.15f, Offset(cx + s * 0.2f, y(0.48f))); drawCircle(Color(0xFFFFE36B), s * 0.035f, Offset(cx + s * 0.3f, y(0.32f))) }
        3 -> { drawLine(Color(0xFFDADFE8), Offset(cx - s * 0.22f, y(0.95f)), Offset(cx - s * 0.22f, y(0.02f)), s * 0.025f); inked(Path().apply { moveTo(cx - s * 0.22f, y(0.03f)); lineTo(cx - s * 0.5f, y(0.09f)); lineTo(cx - s * 0.22f, y(0.17f)); close() }, shade(Color(0xFFFFD23F)), w * 0.6f) }
        6 -> for (sg in listOf(-1f, 1f)) inked(rr(cx + sg * s * 0.17f - s * 0.06f, y(0.36f), s * 0.12f, s * 0.26f, s * 0.05f), shade(Color(0xFF8A3A16)), w * 0.6f)
    }
    // legs + boots
    for (sg in listOf(-1f, 1f)) {
        inked(rr(cx + sg * s * 0.085f - s * 0.055f, y(0.68f), s * 0.11f, s * 0.22f, s * 0.04f), shade(if (enemy) Color(0xFF24123F) else PANTS), w)
        inked(rr(cx + sg * s * 0.095f - s * 0.07f, y(0.86f), s * 0.14f, s * 0.08f, s * 0.035f), shade(BOOT), w)
    }
    // arms
    val armUp = pose == 1
    for (sg in listOf(-1f, 1f)) {
        val ax = cx + sg * s * 0.2f
        if (armUp) {
            withTransform({ rotate(-sg * 150f, Offset(ax, y(0.44f))) }) {
                inked(rr(ax - s * 0.05f, y(0.44f), s * 0.1f, s * 0.22f, s * 0.05f), shade(suit), w)
                drawCircle(INK, s * 0.055f, Offset(ax, y(0.67f))); drawCircle(if (enemy) Color(0xFF2B2F3D) else BOOT, s * 0.042f, Offset(ax, y(0.67f)))
            }
        } else {
            val tilt = if (pose == 2) 8f else 14f
            withTransform({ rotate(-sg * tilt, Offset(ax, y(0.44f))) }) {
                inked(rr(ax - s * 0.05f, y(0.42f), s * 0.1f, s * 0.24f, s * 0.05f), shade(suit), w)
                drawCircle(INK, s * 0.055f, Offset(ax, y(0.67f))); drawCircle(if (enemy) Color(0xFF2B2F3D) else BOOT, s * 0.042f, Offset(ax, y(0.67f)))
            }
        }
    }
    // torso + belt + chest strap
    inked(rr(cx - s * 0.17f, y(0.4f), s * 0.34f, s * 0.32f, s * 0.11f), shade(suit), w)
    drawRect(if (enemy) Color(0xFF1A0D30) else Color(0xFF2A2F3D), Offset(cx - s * 0.165f, y(0.64f)), Size(s * 0.33f, s * 0.045f))
    drawRect(Color(0xFFFFE08A), Offset(cx - s * 0.03f, y(0.643f)), Size(s * 0.06f, s * 0.04f))
    drawLine(Color.Black.copy(alpha = 0.3f), Offset(cx - s * 0.13f, y(0.43f)), Offset(cx + s * 0.11f, y(0.62f)), s * 0.03f)
    // shoulder pads
    for (sg in listOf(-1f, 1f)) inked(oval(cx + sg * s * 0.17f, y(0.43f), s * 0.07f, s * 0.045f), shade(helmet), w * 0.7f)
    // hero chest accessories
    when (accessory) {
        0 -> { inked(oval(cx - s * 0.27f, y(0.56f), s * 0.11f, s * 0.15f), shade(Color(0xFFFFC21A)), w); drawCircle(Color(0xFFFF4B5C), s * 0.045f, Offset(cx - s * 0.27f, y(0.56f))) }
        2 -> { val p = Path(); for (k in 0 until 10) { val a = -PI / 2 + k * PI / 5; val r = if (k % 2 == 0) s * 0.075f else s * 0.032f; val x = cx + (cos(a) * r).toFloat(); val yy = y(0.53f) + (sin(a) * r).toFloat(); if (k == 0) p.moveTo(x, yy) else p.lineTo(x, yy) }; p.close(); inked(p, shade(Color(0xFFFFE36B)), w * 0.5f) }
        4 -> drawRoundRect(Color(0xFF2E6BD6), Offset(cx - s * 0.15f, y(0.38f)), Size(s * 0.3f, s * 0.06f), CornerRadius(s * 0.03f))
        5 -> for (k in 0 until 3) drawRoundRect(Color(0xFF47F0FF), Offset(cx - s * 0.12f, y(0.48f + k * 0.06f)), Size(s * 0.24f, s * 0.018f), CornerRadius(s * 0.01f))
        6 -> { drawLine(Color(0xFF3A3F4E), Offset(cx + s * 0.22f, y(0.6f)), Offset(cx + s * 0.38f, y(0.6f)), s * 0.04f, StrokeCap.Round); drawCircle(Color(0xFFFFB347), s * 0.05f, Offset(cx + s * 0.41f, y(0.6f))) }
    }
    // neck + head
    drawRect(skin, Offset(cx - s * 0.04f, y(0.34f)), Size(s * 0.08f, s * 0.07f))
    inked(oval(cx, y(0.25f), s * 0.15f, s * 0.15f), Brush.radialGradient(listOf(lerp(skin, Color.White, 0.2f), skin, lerp(skin, Color.Black, 0.2f)), Offset(cx - s * 0.04f, y(0.22f)), s * 0.2f), w)
    // face
    val eyeY = y(0.27f)
    if (enemy) {
        for (sg in listOf(-1f, 1f)) {
            drawCircle(GC.FoeGlow.copy(alpha = 0.35f), s * 0.04f, Offset(cx + sg * s * 0.055f, eyeY))
            drawOval(GC.FoeGlow, Offset(cx + sg * s * 0.055f - s * 0.028f, eyeY - s * 0.012f), Size(s * 0.056f, s * 0.026f))
        }
        drawLine(INK, Offset(cx - s * 0.05f, eyeY + s * 0.065f), Offset(cx + s * 0.05f, eyeY + s * 0.05f), s * 0.018f, StrokeCap.Round)
    } else {
        for (sg in listOf(-1f, 1f)) {
            drawOval(INK, Offset(cx + sg * s * 0.055f - s * 0.022f, eyeY - s * 0.03f), Size(s * 0.044f, s * 0.058f))
            drawCircle(Color.White, s * 0.011f, Offset(cx + sg * s * 0.055f + s * 0.007f, eyeY - s * 0.013f))
        }
        when (pose) {
            1 -> drawArc(INK, 10f, 160f, true, Offset(cx - s * 0.055f, eyeY + s * 0.02f), Size(s * 0.11f, s * 0.08f))
            2 -> drawArc(INK, 200f, 140f, false, Offset(cx - s * 0.05f, eyeY + s * 0.055f), Size(s * 0.1f, s * 0.06f), style = Stroke(s * 0.018f, cap = StrokeCap.Round))
            else -> drawArc(INK, 20f, 140f, false, Offset(cx - s * 0.04f, eyeY + s * 0.025f), Size(s * 0.08f, s * 0.05f), style = Stroke(s * 0.016f, cap = StrokeCap.Round))
        }
        drawOval(Color(0x55FF6F6F), Offset(cx - s * 0.12f, eyeY + s * 0.03f), Size(s * 0.05f, s * 0.025f))
        drawOval(Color(0x55FF6F6F), Offset(cx + s * 0.07f, eyeY + s * 0.03f), Size(s * 0.05f, s * 0.025f))
    }
    // helmet / headgear
    val hy = y(0.2f)
    if (gear != 3) {
        val dome = Path().apply { addArc(androidx.compose.ui.geometry.Rect(cx - s * 0.165f, hy - s * 0.12f, cx + s * 0.165f, hy + s * 0.14f), 180f, 180f); close() }
        inked(dome, shade(if (accessory == 0 || accessory == 7) Color(0xFF8E98AC) else helmet), w)
        inked(rr(cx - s * 0.18f, hy - s * 0.005f, s * 0.36f, s * 0.035f, s * 0.017f), shade(lerp(helmet, Color.Black, 0.15f)), w * 0.6f)
        drawOval(Color.White.copy(alpha = 0.3f), Offset(cx - s * 0.11f, hy - s * 0.09f), Size(s * 0.08f, s * 0.035f))
    }
    when (gear) {
        1 -> inked(rr(cx - s * 0.06f, hy + s * 0.005f, s * 0.24f, s * 0.03f, s * 0.015f), shade(lerp(helmet, Color.White, 0.1f)), w * 0.5f)
        2 -> { val p = Path().apply { moveTo(cx - s * 0.09f, hy - s * 0.1f); lineTo(cx - s * 0.09f, hy - s * 0.19f); lineTo(cx - s * 0.045f, hy - s * 0.14f); lineTo(cx, hy - s * 0.21f); lineTo(cx + s * 0.045f, hy - s * 0.14f); lineTo(cx + s * 0.09f, hy - s * 0.19f); lineTo(cx + s * 0.09f, hy - s * 0.1f); close() }; inked(p, shade(GC.Gold), w * 0.6f) }
        3 -> inked(rr(cx - s * 0.16f, hy - s * 0.02f, s * 0.32f, s * 0.05f, s * 0.02f), shade(Color(0xFFE53950)), w * 0.6f)
        4 -> { drawRoundRect(Color(0xFF7CF7FF).copy(alpha = 0.35f), Offset(cx - s * 0.15f, eyeY - s * 0.05f), Size(s * 0.3f, s * 0.07f), CornerRadius(s * 0.035f)); drawRoundRect(Color(0xFF7CF7FF), Offset(cx - s * 0.14f, eyeY - s * 0.035f), Size(s * 0.28f, s * 0.04f), CornerRadius(s * 0.02f)) }
    }
    if (enemy) for (sg in listOf(-1f, 1f)) inked(Path().apply { moveTo(cx + sg * s * 0.08f, hy - s * 0.08f); lineTo(cx + sg * s * 0.16f, hy - s * 0.2f); lineTo(cx + sg * s * 0.12f, hy - s * 0.06f); close() }, shade(Color(0xFFE8D8FF)), w * 0.5f)
    // hero headgear
    when (accessory) {
        0 -> inked(oval(cx, hy - s * 0.15f, s * 0.03f, s * 0.06f), shade(Color(0xFFFF4B5C)), w * 0.5f)
        2 -> for (sg in listOf(-1f, 1f)) { drawLine(INK, Offset(cx + sg * s * 0.05f, hy - s * 0.1f), Offset(cx + sg * s * 0.1f, hy - s * 0.22f), s * 0.02f); drawCircle(Color(0xFFFF7AC8), s * 0.03f, Offset(cx + sg * s * 0.1f, hy - s * 0.23f)) }
        4 -> for (k in 0 until 5) { val x = cx - s * 0.1f + k * s * 0.05f; inked(Path().apply { moveTo(x - s * 0.02f, hy - s * 0.09f); lineTo(x, hy - s * (0.17f + (k % 2) * 0.04f)); lineTo(x + s * 0.02f, hy - s * 0.09f); close() }, shade(Color(0xFFDFFBFF)), w * 0.4f) }
        5 -> inked(Path().apply { moveTo(cx + s * 0.02f, hy - s * 0.26f); lineTo(cx - s * 0.05f, hy - s * 0.15f); lineTo(cx, hy - s * 0.15f); lineTo(cx - s * 0.03f, hy - s * 0.07f); lineTo(cx + s * 0.06f, hy - s * 0.18f); lineTo(cx + s * 0.01f, hy - s * 0.18f); close() }, shade(Color(0xFFFFF7A0)), w * 0.5f)
        7 -> for (sg in listOf(-1f, 1f)) inked(Path().apply { moveTo(cx + sg * s * 0.13f, hy - s * 0.05f); quadraticTo(cx + sg * s * 0.26f, hy - s * 0.1f, cx + sg * s * 0.22f, hy - s * 0.25f); lineTo(cx + sg * s * 0.1f, hy - s * 0.09f); close() }, shade(Color(0xFFF2E6D0)), w * 0.5f)
    }
    if (pose == 2) drawCircle(Color(0xFF7CD8FF), s * 0.02f, Offset(cx + s * 0.08f, eyeY + s * 0.05f))
}

/** Commander mascot (replaces the old jelly professor). [mood] 0 normal, 1 cheer, 2 sad. */
fun DrawScope.drawCommander(cx: Float, cy: Float, s: Float, mood: Int = 0) {
    drawCircle(Brush.radialGradient(listOf(GC.Gold.copy(alpha = 0.28f), Color.Transparent), Offset(cx, cy), s * 0.6f), s * 0.6f, Offset(cx, cy))
    drawTrooper(cx, cy, s, GC.Gold, gear = 1, pose = mood)
    // officer details: mustache + medal
    val top = cy - s * 0.5f
    if (mood != 1) {
        val my = top + s * 0.315f
        drawOval(Color(0xFF5A3A22), Offset(cx - s * 0.07f, my), Size(s * 0.065f, s * 0.03f))
        drawOval(Color(0xFF5A3A22), Offset(cx + s * 0.005f, my), Size(s * 0.065f, s * 0.03f))
    }
    drawCircle(INK, s * 0.03f, Offset(cx + s * 0.09f, top + s * 0.5f)); drawCircle(Color(0xFFFFE36B), s * 0.022f, Offset(cx + s * 0.09f, top + s * 0.5f))
    drawRect(Color(0xFFE53950), Offset(cx + s * 0.075f, top + s * 0.44f), Size(s * 0.03f, s * 0.035f))
}

/** A small crowd of troopers (onboarding / ads / empty states). */
fun DrawScope.drawSquad(cx: Float, cy: Float, s: Float, color: Color, count: Int = 5, enemy: Boolean = false) {
    val n = count.coerceIn(1, 9)
    for (k in 0 until n) {
        val row = if (k < (n + 1) / 2) 0 else 1
        val i = if (row == 0) k else k - (n + 1) / 2
        val inRow = if (row == 0) (n + 1) / 2 else n / 2
        val x = cx + (i - (inRow - 1) / 2f) * s * 0.36f + row * s * 0.0f
        val y = cy - row * s * 0.22f
        val sz = s * (if (row == 0) 0.62f else 0.52f)
        if (row == 1) drawTrooper(x, y, sz, color, enemy = enemy)
    }
    for (k in 0 until (n + 1) / 2) {
        val inRow = (n + 1) / 2
        drawTrooper(cx + (k - (inRow - 1) / 2f) * s * 0.36f, cy + s * 0.05f, s * 0.62f, color, enemy = enemy, pose = if (!enemy && k % 2 == 1) 1 else 0)
    }
}

@Composable
fun JellyPreview(skin: JellySkin, modifier: Modifier = Modifier) {
    Canvas(modifier) { drawTrooper(size.width / 2, size.height * 0.52f, size.minDimension * 0.92f, skin.color.c(), skin.hat) }
}

val heroColors = Figures.heroColors.map { Color(it) }

@Composable
fun HeroPreview(type: Int, modifier: Modifier = Modifier, locked: Boolean = false) {
    Canvas(modifier) {
        val c = if (locked) Color(0xFF3A4260) else heroColors[type.coerceIn(0, heroColors.size - 1)]
        if (!locked) drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.35f), Color.Transparent)), size.minDimension * 0.5f)
        drawTrooper(size.width / 2, size.height * 0.54f, size.minDimension * 0.9f, c, gear = if (type == 7) 0 else 0, accessory = type)
    }
}

@Composable
fun BlasterPreview(skin: BlasterSkin, modifier: Modifier = Modifier, type: CannonType = CannonType.ROOKIE) {
    Canvas(modifier) { drawCannon(size.width / 2, size.height * 0.56f, size.minDimension * 0.95f, skin, type) }
}

@Composable
fun CannonPreview(type: CannonType, skin: BlasterSkin, modifier: Modifier = Modifier) = BlasterPreview(skin, modifier, type)

/** Weapon cluster for a firing pattern, drawn pointing right from (ox, oy). [k] scales calibre and length. */
fun DrawScope.drawGuns(ox: Float, oy: Float, s: Float, skin: BlasterSkin, type: CannonType, k: Float = 1f) {
    val w = s * 0.03f
    val body = skin.body.c(); val trim = skin.trim.c(); val wheel = skin.wheel.c(); val accent = skin.accent.c()
    val steel = lerp(lerp(wheel, Color.White, 0.25f), Color(0xFF9AA3B5), 0.5f)
    fun barrel(y: Float, ang: Float, r: Float, len: Float) {
        val rr = r * k; val ll = len * k
        withTransform({ rotate(ang, Offset(ox + s * 0.02f, y)) }) {
            inked(rr(ox, y - s * 0.05f * rr, s * ll, s * 0.1f * rr, s * 0.03f * rr), Brush.verticalGradient(listOf(lerp(steel, Color.White, 0.3f), steel, lerp(steel, Color.Black, 0.35f)), y - s * 0.05f * rr, y + s * 0.05f * rr), w)
            inked(rr(ox + s * (ll - 0.02f), y - s * 0.06f * rr, s * 0.07f * k, s * 0.12f * rr, s * 0.02f), shade(lerp(body, Color.Black, 0.2f)), w * 0.8f)
            drawRect(trim, Offset(ox + s * ll * 0.35f, y - s * 0.055f * rr), Size(s * 0.03f * k, s * 0.11f * rr))
        }
    }
    when (type) {
        CannonType.ROOKIE -> barrel(oy, 0f, 1f, 0.42f)
        CannonType.TWIN -> { barrel(oy - s * 0.055f * k, 0f, 0.75f, 0.42f); barrel(oy + s * 0.055f * k, 0f, 0.75f, 0.42f) }
        CannonType.SPREAD -> { barrel(oy, -18f, 0.7f, 0.36f); barrel(oy, 18f, 0.7f, 0.36f); barrel(oy, 0f, 0.75f, 0.42f) }
        CannonType.GATLING -> {
            for (j in -2..2) inked(rr(ox, oy + j * s * 0.028f * k - s * 0.012f * k, s * 0.46f * k, s * 0.024f * k, s * 0.012f * k), shade(steel), w * 0.5f)
            for (xx in listOf(0.04f, 0.22f, 0.42f)) inked(rr(ox + s * xx * k, oy - s * 0.08f * k, s * 0.035f * k, s * 0.16f * k, s * 0.015f), shade(trim), w * 0.6f)
        }
        CannonType.PLASMA -> {
            inked(rr(ox, oy - s * 0.03f * k, s * 0.5f * k, s * 0.06f * k, s * 0.03f * k), shade(Color(0xFF2A2F3D)), w)
            for (j in 0 until 4) { drawRoundRect(Color(0xFF5CF4FF).copy(alpha = 0.35f), Offset(ox + s * (0.06f + j * 0.1f) * k, oy - s * 0.08f * k), Size(s * 0.05f * k, s * 0.16f * k), CornerRadius(s * 0.025f)); inked(rr(ox + s * (0.07f + j * 0.1f) * k, oy - s * 0.065f * k, s * 0.03f * k, s * 0.13f * k, s * 0.015f), shade(Color(0xFF5CF4FF)), w * 0.5f) }
            drawCircle(Color(0xFF5CF4FF).copy(alpha = 0.4f), s * 0.07f * k, Offset(ox + s * 0.52f * k, oy)); drawCircle(Color(0xFFE8FDFF), s * 0.035f * k, Offset(ox + s * 0.52f * k, oy))
        }
        CannonType.MORTAR -> barrel(oy - s * 0.02f, -40f, 1.6f, 0.26f)
        CannonType.STORM -> {
            for (r in listOf(-1f, 1f)) for (c in listOf(-1f, 1f)) barrel(oy + r * s * 0.05f * k, 0f, 0.55f, 0.38f + c * 0.02f)
            inked(rr(ox - s * 0.14f * k, oy - s * 0.11f * k, s * 0.2f * k, s * 0.22f * k, s * 0.04f), shade(lerp(body, Color.Black, 0.1f)), w)
            drawRect(accent, Offset(ox - s * 0.12f * k, oy - s * 0.02f * k), Size(s * 0.16f * k, s * 0.04f * k))
        }
    }
}

private fun DrawScope.wheelAt(x: Float, y: Float, r: Float, skin: BlasterSkin) {
    drawCircle(INK, r, Offset(x, y)); drawCircle(lerp(skin.wheel.c(), Color.Black, 0.2f), r * 0.83f, Offset(x, y))
    drawCircle(skin.trim.c(), r * 0.33f, Offset(x, y)); drawCircle(INK, r * 0.12f, Offset(x, y))
}

/** Side-view cannon portrait (field / bastion / royal / iron styles) matching the 3D model's barrel layout. */
fun DrawScope.drawCannon(cx: Float, cy: Float, s: Float, skin: BlasterSkin, type: CannonType, style: Int = 0) {
    val w = s * 0.03f
    val body = skin.body.c(); val trim = skin.trim.c(); val accent = skin.accent.c()
    drawOval(Color.Black.copy(alpha = 0.35f), Offset(cx - s * 0.42f, cy + s * 0.27f), Size(s * 0.84f, s * 0.1f))
    val tcx = cx - s * 0.02f; val tcy = cy - s * 0.04f
    if (style == 1) { // bastion: stone ring + sandbags instead of wheels
        inked(Path().apply { moveTo(cx - s * 0.44f, cy + s * 0.3f); lineTo(cx - s * 0.38f, cy - s * 0.02f); lineTo(cx + s * 0.38f, cy - s * 0.02f); lineTo(cx + s * 0.44f, cy + s * 0.3f); close() }, shade(Color(0xFF7D838F)), w)
        for (k in 0 until 5) inked(oval(cx - s * 0.32f + k * s * 0.16f, cy + s * 0.26f, s * 0.085f, s * 0.05f), shade(Color(0xFFC8B07A)), w * 0.6f)
    } else {
        inked(rr(cx - s * 0.44f, cy - s * 0.06f, s * 0.16f, s * 0.14f, s * 0.03f), shade(accent), w)
        inked(rr(cx - s * 0.36f, cy - s * 0.02f, s * 0.7f, s * 0.2f, s * 0.06f), shade(lerp(body, Color.Black, 0.15f)), w)
        drawRect(trim, Offset(cx - s * 0.34f, cy + s * 0.05f), Size(s * 0.66f, s * 0.025f))
        if (style == 2) { drawRect(Color(0xFF8A1C3A), Offset(cx - s * 0.3f, cy + s * 0.09f), Size(s * 0.6f, s * 0.05f)); drawRect(GC.Gold, Offset(cx - s * 0.3f, cy + s * 0.105f), Size(s * 0.6f, s * 0.012f)) }
        if (style == 3) { for (k in 0 until 6) drawCircle(Color(0xFF6B7385), s * 0.012f, Offset(cx - s * 0.3f + k * s * 0.11f, cy + s * 0.02f)); inked(rr(cx - s * 0.3f, cy - s * 0.36f, s * 0.06f, s * 0.36f, s * 0.02f), shade(Color(0xFF3A3F4E)), w * 0.7f) }
    }
    drawGuns(tcx + s * 0.08f, tcy - s * 0.08f, s, skin, type)
    val turret = Path().apply { addArc(androidx.compose.ui.geometry.Rect(tcx - s * 0.24f, tcy - s * 0.24f, tcx + s * 0.24f, tcy + s * 0.2f), 180f, 180f); close() }
    inked(turret, shade(body), w)
    drawCircle(trim, s * 0.035f, Offset(tcx, tcy - s * 0.24f))
    if (style == 2) { // crown finial
        inked(Path().apply { moveTo(tcx - s * 0.06f, tcy - s * 0.26f); lineTo(tcx - s * 0.06f, tcy - s * 0.33f); lineTo(tcx - s * 0.03f, tcy - s * 0.29f); lineTo(tcx, tcy - s * 0.35f); lineTo(tcx + s * 0.03f, tcy - s * 0.29f); lineTo(tcx + s * 0.06f, tcy - s * 0.33f); lineTo(tcx + s * 0.06f, tcy - s * 0.26f); close() }, shade(GC.Gold), w * 0.5f)
    }
    drawOval(Color.White.copy(alpha = 0.25f), Offset(tcx - s * 0.15f, tcy - s * 0.2f), Size(s * 0.12f, s * 0.05f))
    if (skin.glowTrim) drawRect(trim.copy(alpha = 0.35f), Offset(cx - s * 0.36f, cy + s * 0.04f), Size(s * 0.7f, s * 0.045f))
    if (style != 1) for (sg in listOf(-1f, 1f)) wheelAt(cx + sg * s * 0.22f, cy + s * 0.2f, s * 0.12f, skin)
}

private fun DrawScope.drawTracks(cx: Float, cy: Float, s: Float, len: Float) {
    inked(rr(cx - s * len, cy - s * 0.07f, s * len * 2, s * 0.16f, s * 0.08f), shade(Color(0xFF22252E)), s * 0.03f)
    val n = (len * 9).toInt()
    for (k in 0 until n) { val x = cx - s * (len - 0.07f) + k * s * (len * 2 - 0.14f) / (n - 1); drawCircle(Color(0xFF5A6070), s * 0.045f, Offset(x, cy + s * 0.01f)); drawCircle(Color(0xFF2A2F3D), s * 0.018f, Offset(x, cy + s * 0.01f)) }
}

fun DrawScope.drawTank(cx: Float, cy: Float, s: Float, skin: BlasterSkin, type: CannonType, heavy: Boolean, panzer: Boolean) {
    val w = s * 0.03f
    val body = skin.body.c(); val trim = skin.trim.c()
    drawOval(Color.Black.copy(alpha = 0.35f), Offset(cx - s * 0.46f, cy + s * 0.22f), Size(s * 0.92f, s * 0.1f))
    drawTracks(cx, cy + s * 0.16f, s, if (panzer) 0.44f else 0.38f)
    // hull
    val hull = if (panzer) Path().apply { moveTo(cx - s * 0.46f, cy + s * 0.08f); lineTo(cx - s * 0.4f, cy - s * 0.04f); lineTo(cx + s * 0.32f, cy - s * 0.04f); lineTo(cx + s * 0.48f, cy + s * 0.06f); lineTo(cx + s * 0.44f, cy + s * 0.12f); lineTo(cx - s * 0.44f, cy + s * 0.12f); close() }
    else Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(cx - s * 0.4f, cy - s * 0.03f, cx + s * 0.4f, cy + s * 0.12f, CornerRadius(s * 0.03f))) }
    inked(hull, shade(lerp(body, Color.Black, 0.12f)), w)
    if (panzer) inked(rr(cx - s * 0.46f, cy + s * 0.04f, s * 0.92f, s * 0.07f, s * 0.02f), shade(lerp(body, Color.Black, 0.25f)), w * 0.6f)
    drawRect(trim, Offset(cx - s * 0.36f, cy + s * 0.0f), Size(s * 0.7f, s * 0.018f))
    // turret + guns
    val ty = cy - s * 0.1f
    drawGuns(cx + s * 0.1f, ty, s, skin, type, if (panzer) 1.15f else 0.95f)
    val turret = when {
        panzer -> Path().apply { moveTo(cx - s * 0.22f, cy - s * 0.04f); lineTo(cx - s * 0.18f, cy - s * 0.18f); lineTo(cx + s * 0.12f, cy - s * 0.18f); lineTo(cx + s * 0.2f, cy - s * 0.04f); close() }
        heavy -> Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(cx - s * 0.2f, cy - s * 0.19f, cx + s * 0.16f, cy - s * 0.03f, CornerRadius(s * 0.05f))) }
        else -> Path().apply { addArc(androidx.compose.ui.geometry.Rect(cx - s * 0.2f, cy - s * 0.22f, cx + s * 0.2f, cy + s * 0.12f), 180f, 180f); close() }
    }
    inked(turret, shade(body), w)
    inked(rr(cx - s * 0.08f, cy - s * 0.24f, s * 0.1f, s * 0.05f, s * 0.02f), shade(lerp(body, Color.Black, 0.3f)), w * 0.6f)
    drawLine(Color(0xFF3A3F4E), Offset(cx + s * 0.08f, cy - s * 0.18f), Offset(cx + s * 0.08f, cy - s * 0.42f), s * 0.012f)
    drawCircle(skin.accent.c(), s * 0.015f, Offset(cx + s * 0.08f, cy - s * 0.42f))
}

fun DrawScope.drawArmy(cx: Float, cy: Float, s: Float, skin: BlasterSkin, type: CannonType, style: Int) {
    val w = s * 0.03f
    val body = skin.body.c()
    drawOval(Color.Black.copy(alpha = 0.35f), Offset(cx - s * 0.44f, cy + s * 0.22f), Size(s * 0.88f, s * 0.1f))
    val glass = Brush.verticalGradient(listOf(Color(0xFFD8F8FF), Color(0xFF7CE6FF)))
    when (style) {
        0 -> { // jeep
            inked(rr(cx - s * 0.42f, cy - s * 0.0f, s * 0.84f, s * 0.15f, s * 0.05f), shade(body), w)
            inked(Path().apply { moveTo(cx + s * 0.12f, cy); lineTo(cx + s * 0.2f, cy - s * 0.16f); lineTo(cx + s * 0.24f, cy - s * 0.16f); lineTo(cx + s * 0.17f, cy); close() }, glass, w * 0.6f)
            drawLine(Color(0xFF3A3F4E), Offset(cx - s * 0.3f, cy), Offset(cx - s * 0.26f, cy - s * 0.18f), s * 0.02f); drawLine(Color(0xFF3A3F4E), Offset(cx - s * 0.26f, cy - s * 0.18f), Offset(cx - s * 0.05f, cy - s * 0.18f), s * 0.02f)
            drawGuns(cx - s * 0.12f, cy - s * 0.12f, s, skin, type, 0.72f)
        }
        1 -> { // truck
            inked(rr(cx - s * 0.44f, cy - s * 0.02f, s * 0.6f, s * 0.16f, s * 0.03f), shade(lerp(body, Color.Black, 0.2f)), w)
            inked(rr(cx + s * 0.14f, cy - s * 0.2f, s * 0.3f, s * 0.34f, s * 0.06f), shade(body), w)
            inked(rr(cx + s * 0.3f, cy - s * 0.16f, s * 0.12f, s * 0.1f, s * 0.02f), glass, w * 0.6f)
            inked(rr(cx - s * 0.24f, cy - s * 0.12f, s * 0.12f, s * 0.1f, s * 0.02f), shade(lerp(body, Color.Black, 0.35f)), w * 0.6f)
            drawGuns(cx - s * 0.22f, cy - s * 0.18f, s, skin, type, 0.8f)
        }
        else -> { // APC
            inked(Path().apply { moveTo(cx - s * 0.44f, cy + s * 0.14f); lineTo(cx - s * 0.44f, cy - s * 0.12f); lineTo(cx + s * 0.28f, cy - s * 0.12f); lineTo(cx + s * 0.44f, cy + s * 0.02f); lineTo(cx + s * 0.44f, cy + s * 0.14f); close() }, shade(body), w)
            for (k in 0 until 3) inked(rr(cx - s * 0.32f + k * s * 0.18f, cy - s * 0.06f, s * 0.08f, s * 0.05f, s * 0.015f), glass, w * 0.5f)
            drawRect(skin.trim.c(), Offset(cx - s * 0.42f, cy + s * 0.04f), Size(s * 0.84f, s * 0.018f))
            drawGuns(cx - s * 0.02f, cy - s * 0.2f, s, skin, type, 0.78f)
            inked(Path().apply { addArc(androidx.compose.ui.geometry.Rect(cx - s * 0.14f, cy - s * 0.26f, cx + s * 0.1f, cy - s * 0.06f), 180f, 180f); close() }, shade(lerp(body, Color.Black, 0.1f)), w)
        }
    }
    for (sg in listOf(-1f, 1f)) wheelAt(cx + sg * s * 0.27f, cy + s * 0.17f, s * 0.13f, skin)
}

fun DrawScope.drawHeli(cx: Float, cy: Float, s: Float, skin: BlasterSkin, type: CannonType, style: Int) {
    val w = s * 0.03f
    val body = skin.body.c()
    drawOval(Color.Black.copy(alpha = 0.2f), Offset(cx - s * 0.34f, cy + s * 0.34f), Size(s * 0.68f, s * 0.08f))
    // tail boom + fin + tail rotor
    inked(Path().apply { moveTo(cx - s * 0.12f, cy - s * 0.06f); lineTo(cx - s * 0.5f, cy - s * 0.12f); lineTo(cx - s * 0.5f, cy - s * 0.07f); lineTo(cx - s * 0.12f, cy + s * 0.04f); close() }, shade(lerp(body, Color.Black, 0.1f)), w)
    inked(Path().apply { moveTo(cx - s * 0.44f, cy - s * 0.1f); lineTo(cx - s * 0.52f, cy - s * 0.26f); lineTo(cx - s * 0.47f, cy - s * 0.26f); lineTo(cx - s * 0.4f, cy - s * 0.11f); close() }, shade(body), w * 0.7f)
    drawCircle(Color(0xFF2A2F3D).copy(alpha = 0.5f), s * 0.07f, Offset(cx - s * 0.5f, cy - s * 0.12f), style = Stroke(s * 0.015f))
    // skids
    drawLine(INK, Offset(cx - s * 0.22f, cy + s * 0.26f), Offset(cx + s * 0.26f, cy + s * 0.26f), s * 0.028f, StrokeCap.Round)
    for (x in listOf(-0.1f, 0.14f)) drawLine(INK, Offset(cx + s * x, cy + s * 0.12f), Offset(cx + s * (x - 0.03f), cy + s * 0.26f), s * 0.02f)
    if (style == 1) inked(rr(cx - s * 0.08f, cy + s * 0.04f, s * 0.22f, s * 0.07f, s * 0.035f), shade(skin.accent.c()), w * 0.6f)
    drawGuns(cx + s * 0.18f, cy + s * 0.12f, s, skin, type, 0.6f)
    // fuselage + glass
    inked(oval(cx + s * 0.04f, cy, s * 0.25f, s * 0.15f), shade(body), w)
    inked(Path().apply { addArc(androidx.compose.ui.geometry.Rect(cx + s * 0.06f, cy - s * 0.14f, cx + s * 0.3f, cy + s * 0.06f), 270f, 140f); close() }, Brush.verticalGradient(listOf(Color(0xFFD8F8FF), Color(0xFF7CE6FF))), w * 0.6f)
    drawRect(skin.trim.c(), Offset(cx - s * 0.18f, cy + s * 0.02f), Size(s * 0.36f, s * 0.018f))
    // rotor
    drawLine(Color(0xFF3A3F4E), Offset(cx + s * 0.02f, cy - s * 0.15f), Offset(cx + s * 0.02f, cy - s * 0.22f), s * 0.03f)
    drawLine(INK, Offset(cx - s * 0.46f, cy - s * 0.23f), Offset(cx + s * 0.5f, cy - s * 0.21f), s * 0.03f, StrokeCap.Round)
    drawLine(Color(0xFF5A6070), Offset(cx - s * 0.44f, cy - s * 0.23f), Offset(cx + s * 0.48f, cy - s * 0.21f), s * 0.014f, StrokeCap.Round)
}

/** Any vehicle's shop portrait. */
fun DrawScope.drawVehicle(cx: Float, cy: Float, s: Float, skin: BlasterSkin, v: Vehicle) = when (v.cls) {
    VehicleClass.CANNON -> drawCannon(cx, cy, s, skin, v.fire, v.style)
    VehicleClass.TANK -> drawTank(cx, cy, s, skin, v.fire, heavy = v.style == 1, panzer = false)
    VehicleClass.PANZER -> drawTank(cx, cy, s, skin, v.fire, heavy = true, panzer = true)
    VehicleClass.ARMY -> drawArmy(cx, cy, s, skin, v.fire, v.style)
    VehicleClass.HELI -> drawHeli(cx, cy - s * 0.05f, s, skin, v.fire, v.style)
}

@Composable
fun VehiclePreview(v: Vehicle, skin: BlasterSkin, modifier: Modifier = Modifier) {
    Canvas(modifier) { drawVehicle(size.width / 2, size.height * 0.56f, size.minDimension * 0.95f, skin, v) }
}

/** Power-up icon art. */
fun DrawScope.drawPower(cx: Float, cy: Float, s: Float, p: PowerUp) {
    val w = s * 0.05f
    when (p) {
        PowerUp.FRENZY -> {
            drawCircle(Color(0xFFFF7A1A).copy(alpha = 0.3f), s * 0.45f, Offset(cx, cy))
            val bolt = Path().apply { moveTo(cx + s * 0.08f, cy - s * 0.42f); lineTo(cx - s * 0.22f, cy + s * 0.05f); lineTo(cx - s * 0.02f, cy + s * 0.05f); lineTo(cx - s * 0.1f, cy + s * 0.42f); lineTo(cx + s * 0.22f, cy - s * 0.08f); lineTo(cx + s * 0.02f, cy - s * 0.08f); close() }
            inked(bolt, Brush.verticalGradient(listOf(Color(0xFFFFF3A0), Color(0xFFFFA51F), Color(0xFFFF5A1F))), w)
        }
        PowerUp.AIRSTRIKE -> {
            withTransform({ rotate(-35f, Offset(cx, cy)) }) {
                inked(rr(cx - s * 0.1f, cy - s * 0.35f, s * 0.2f, s * 0.6f, s * 0.1f), shade(Color(0xFFD8DEE8)), w)
                inked(Path().apply { moveTo(cx - s * 0.1f, cy - s * 0.28f); lineTo(cx, cy - s * 0.48f); lineTo(cx + s * 0.1f, cy - s * 0.28f); close() }, shade(Color(0xFFFF4B5C)), w)
                for (sg in listOf(-1f, 1f)) inked(Path().apply { moveTo(cx + sg * s * 0.1f, cy + s * 0.1f); lineTo(cx + sg * s * 0.24f, cy + s * 0.28f); lineTo(cx + sg * s * 0.1f, cy + s * 0.25f); close() }, shade(Color(0xFFFF4B5C)), w * 0.7f)
                drawCircle(Color(0xFFFFB347), s * 0.09f, Offset(cx, cy + s * 0.34f))
            }
        }
        PowerUp.FREEZE -> {
            drawCircle(Color(0xFF7CD8FF).copy(alpha = 0.3f), s * 0.45f, Offset(cx, cy))
            for (k in 0 until 6) rotate(k * 60f, Offset(cx, cy)) {
                drawLine(INK, Offset(cx, cy), Offset(cx, cy - s * 0.4f), s * 0.11f, StrokeCap.Round)
                drawLine(Color(0xFFE6FBFF), Offset(cx, cy), Offset(cx, cy - s * 0.4f), s * 0.06f, StrokeCap.Round)
                drawLine(Color(0xFFE6FBFF), Offset(cx, cy - s * 0.26f), Offset(cx - s * 0.1f, cy - s * 0.34f), s * 0.04f, StrokeCap.Round)
                drawLine(Color(0xFFE6FBFF), Offset(cx, cy - s * 0.26f), Offset(cx + s * 0.1f, cy - s * 0.34f), s * 0.04f, StrokeCap.Round)
            }
        }
        PowerUp.REPAIR -> {
            drawCircle(Color(0xFF7CFFB0).copy(alpha = 0.3f), s * 0.45f, Offset(cx, cy))
            inked(rr(cx - s * 0.32f, cy - s * 0.22f, s * 0.64f, s * 0.46f, s * 0.08f), shade(Color(0xFF2E3A5E)), w)
            inked(rr(cx - s * 0.06f, cy - s * 0.16f, s * 0.12f, s * 0.34f, s * 0.03f), shade(Color(0xFF7CFFB0)), w * 0.6f)
            inked(rr(cx - s * 0.17f, cy - s * 0.05f, s * 0.34f, s * 0.12f, s * 0.03f), shade(Color(0xFF7CFFB0)), w * 0.6f)
        }
    }
}

@Composable
fun PowerIcon(p: PowerUp, modifier: Modifier = Modifier) { Canvas(modifier) { drawPower(size.width / 2, size.height / 2, size.minDimension, p) } }

@Composable
fun TrailPreview(trail: Catalog.Trail, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val c = trail.color.c()
        if (trail.shape < 0) {
            drawCircle(Color.White.copy(alpha = 0.15f), size.minDimension * 0.3f, center, style = Stroke(6f))
            drawLine(Color.White.copy(alpha = 0.25f), Offset(size.width * 0.3f, size.height * 0.7f), Offset(size.width * 0.7f, size.height * 0.3f), 6f)
            return@Canvas
        }
        for (k in 0 until 9) {
            val t = k / 8f
            val x = size.width * (0.12f + t * 0.56f)
            val y = size.height * (0.78f - t * 0.42f) + sin(t * 9f) * size.height * 0.05f
            val r = size.minDimension * (0.04f + t * 0.05f)
            drawCircle(c.copy(alpha = 0.2f + t * 0.4f), r * 2.2f, Offset(x, y))
            drawCircle(c.copy(alpha = 0.5f + t * 0.5f), r, Offset(x, y))
            drawCircle(Color.White.copy(alpha = 0.8f * t), r * 0.45f, Offset(x, y))
        }
        drawTrooper(size.width * 0.78f, size.height * 0.36f, size.minDimension * 0.5f, GC.Gold, pose = 1)
    }
}

/** Mini landscape card art for a theme. */
@Composable
fun ThemePreview(t: ThemeSpec, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        drawRect(Brush.verticalGradient(listOf(t.skyTop.c(), t.skyBottom.c())))
        for (k in 0 until 14) { val x = (k * 73 % 100) / 100f * w; val y = (k * 37 % 45) / 100f * h; drawCircle(Color.White.copy(alpha = 0.5f), 1.6f, Offset(x, y)) }
        drawCircle(t.sun.c(0.5f), h * 0.1f, Offset(w * 0.78f, h * 0.28f))
        val hills = Path().apply { moveTo(0f, h * 0.55f); for (k in 0..6) { val x = w * k / 6f; quadraticTo(x - w * 0.08f, h * (0.38f + (k % 2) * 0.08f), x, h * 0.52f) }; lineTo(w, h); lineTo(0f, h); close() }
        drawPath(hills, t.terrainB.c())
        drawRect(Brush.verticalGradient(listOf(t.liquidA.c(), t.liquidB.c())), Offset(0f, h * 0.6f), Size(w, h * 0.4f))
        val track = Path().apply { moveTo(w * 0.44f, h * 0.55f); lineTo(w * 0.56f, h * 0.55f); lineTo(w * 0.86f, h); lineTo(w * 0.14f, h); close() }
        drawPath(track, t.trackA.c())
        for (k in 0 until 6) { val y = h * (0.6f + k * 0.08f); drawLine(t.trackB.c(0.8f), Offset(w * (0.42f - k * 0.05f), y), Offset(w * (0.58f + k * 0.05f), y), 3f) }
        drawLine(t.trim.c(0.35f), Offset(w * 0.44f, h * 0.55f), Offset(w * 0.14f, h), 12f)
        drawLine(t.trim.c(), Offset(w * 0.44f, h * 0.55f), Offset(w * 0.14f, h), 5f)
        drawLine(t.trim.c(0.35f), Offset(w * 0.56f, h * 0.55f), Offset(w * 0.86f, h), 12f)
        drawLine(t.trim.c(), Offset(w * 0.56f, h * 0.55f), Offset(w * 0.86f, h), 5f)
        drawTrooper(w * 0.44f, h * 0.8f, h * 0.3f, GC.Gold)
        drawTrooper(w * 0.57f, h * 0.68f, h * 0.22f, GC.Foe, enemy = true)
    }
}
