package com.ngstudio.crowdrush.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ngstudio.crowdrush.ui.theme.GC
import com.ngstudio.crowdrush.ui.theme.GF
import kotlinx.coroutines.delay

// =====================================================================================================
// Commander briefings: the narrator of the game (tutorial tips, new rivals, results).
// A framed portrait badge + a speech card with a name plate, typewriter text and highlighted keywords.
// Write *words* between asterisks to highlight them.
// =====================================================================================================

private val INK = Color(0xFF14101E)
private val SKIN = Color(0xFFF4C7A0)
private val SKIN_SHADE = Color(0xFFD99A72)
private val COAT = Color(0xFF1F4FB8)
private val COAT_DARK = Color(0xFF14337C)
private val CAP = Color(0xFF1A2A5E)
private val STACHE = Color(0xFF5A3420)

/**
 * Bust portrait of the Commander inside a round badge of radius [r]. [mood]: 0 calm, 1 cheering, 2 worried.
 * [mouth] 0..1 opens the mouth (talking), [blink] closes the eyes.
 */
fun DrawScope.drawCommanderPortrait(cx: Float, cy: Float, r: Float, mood: Int = 0, mouth: Float = 0f, blink: Boolean = false, accent: Color = GC.Gold) {
    val ring = r * 0.09f
    // ---- badge: soft glow, gold ring, deep backdrop
    drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.45f), Color.Transparent), Offset(cx, cy), r * 1.25f), r * 1.25f, Offset(cx, cy))
    drawCircle(INK, r + ring * 0.6f, Offset(cx, cy))
    drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFE58A), accent, Color(0xFFC7700A)), cy - r, cy + r), r, Offset(cx, cy))
    val inner = r - ring
    drawCircle(Brush.radialGradient(listOf(Color(0xFF3B6FE0), Color(0xFF16245A)), Offset(cx, cy - inner * 0.3f), inner * 1.2f), inner, Offset(cx, cy))
    // light rays behind the head
    for (k in 0 until 8) {
        val a = k / 8f * 6.2832f
        drawLine(Color.White.copy(alpha = 0.06f), Offset(cx, cy), Offset(cx + kotlin.math.cos(a) * inner, cy + kotlin.math.sin(a) * inner), inner * 0.18f)
    }
    val clip = Path().apply { addOval(Rect(cx - inner, cy - inner, cx + inner, cy + inner)) }
    clipPath(clip) {
        val s = inner // drawing unit
        val headY = cy - s * 0.02f
        // ---- shoulders + coat
        val coat = Path().apply {
            moveTo(cx - s * 1.05f, cy + s * 1.1f)
            lineTo(cx - s * 0.95f, cy + s * 0.68f)
            quadraticTo(cx - s * 0.86f, cy + s * 0.42f, cx - s * 0.42f, cy + s * 0.4f)
            lineTo(cx + s * 0.42f, cy + s * 0.4f)
            quadraticTo(cx + s * 0.86f, cy + s * 0.42f, cx + s * 0.95f, cy + s * 0.68f)
            lineTo(cx + s * 1.05f, cy + s * 1.1f)
            close()
        }
        drawPath(coat, Brush.verticalGradient(listOf(COAT, COAT_DARK), cy + s * 0.4f, cy + s * 1.1f))
        drawPath(coat, INK, style = Stroke(s * 0.035f))
        // shirt V + red neckerchief
        val v = Path().apply { moveTo(cx - s * 0.2f, cy + s * 0.4f); lineTo(cx, cy + s * 0.78f); lineTo(cx + s * 0.2f, cy + s * 0.4f); close() }
        drawPath(v, Color(0xFFF2F4FA)); drawPath(v, INK, style = Stroke(s * 0.025f))
        val kerch = Path().apply { moveTo(cx - s * 0.12f, cy + s * 0.42f); lineTo(cx, cy + s * 0.6f); lineTo(cx + s * 0.12f, cy + s * 0.42f); close() }
        drawPath(kerch, Color(0xFFE53950))
        // lapels
        for (sg in listOf(-1f, 1f)) {
            val lap = Path().apply { moveTo(cx + sg * s * 0.2f, cy + s * 0.4f); lineTo(cx + sg * s * 0.34f, cy + s * 0.44f); lineTo(cx + sg * s * 0.05f, cy + s * 0.92f); close() }
            drawPath(lap, Color(0xFF2E62D8)); drawPath(lap, INK, style = Stroke(s * 0.02f))
        }
        // gold epaulettes with fringe
        for (sg in listOf(-1f, 1f)) {
            val ex = cx + sg * s * 0.66f; val ey = cy + s * 0.5f
            for (k in 0 until 5) drawLine(Color(0xFFE8A21A), Offset(ex + (k - 2) * s * 0.07f, ey + s * 0.04f), Offset(ex + (k - 2) * s * 0.075f, ey + s * 0.17f), s * 0.03f, StrokeCap.Round)
            drawOval(Brush.verticalGradient(listOf(Color(0xFFFFE58A), Color(0xFFE89A12)), ey - s * 0.09f, ey + s * 0.07f), Offset(ex - s * 0.2f, ey - s * 0.09f), Size(s * 0.4f, s * 0.16f))
            drawOval(INK, Offset(ex - s * 0.2f, ey - s * 0.09f), Size(s * 0.4f, s * 0.16f), style = Stroke(s * 0.022f))
        }
        // red sash + medals
        drawLine(Color(0xFFE53950), Offset(cx + s * 0.38f, cy + s * 0.42f), Offset(cx - s * 0.1f, cy + s * 1.05f), s * 0.11f)
        val medals = listOf(Color(0xFFFFD34D), Color(0xFFDCE3F0), Color(0xFFFF9A3C))
        for ((k, mc) in medals.withIndex()) {
            val mx = cx - s * 0.48f + k * s * 0.13f; val my = cy + s * 0.62f + (k % 2) * s * 0.02f
            drawRect(listOf(Color(0xFFE53950), Color(0xFF2EC8FF), Color(0xFF7CF25B))[k], Offset(mx - s * 0.035f, my - s * 0.1f), Size(s * 0.07f, s * 0.07f))
            drawCircle(INK, s * 0.052f, Offset(mx, my))
            drawCircle(mc, s * 0.04f, Offset(mx, my))
            drawCircle(Color.White.copy(alpha = 0.7f), s * 0.012f, Offset(mx - s * 0.012f, my - s * 0.012f))
        }
        // ---- neck + ears + head
        drawRect(SKIN_SHADE, Offset(cx - s * 0.13f, cy + s * 0.2f), Size(s * 0.26f, s * 0.24f))
        for (sg in listOf(-1f, 1f)) {
            drawOval(INK, Offset(cx + sg * s * 0.37f - s * 0.08f, headY - s * 0.06f), Size(s * 0.16f, s * 0.2f))
            drawOval(SKIN, Offset(cx + sg * s * 0.37f - s * 0.065f, headY - s * 0.045f), Size(s * 0.13f, s * 0.17f))
        }
        val head = Rect(cx - s * 0.37f, headY - s * 0.36f, cx + s * 0.37f, headY + s * 0.42f)
        drawOval(INK, head.topLeft - Offset(s * 0.025f, s * 0.025f), Size(head.width + s * 0.05f, head.height + s * 0.05f))
        drawOval(Brush.radialGradient(listOf(Color(0xFFFFE0C4), SKIN, SKIN_SHADE), Offset(cx - s * 0.1f, headY - s * 0.05f), s * 0.55f), head.topLeft, head.size)
        // cheeks
        for (sg in listOf(-1f, 1f)) drawCircle(Color(0xFFFF8A8A).copy(alpha = 0.35f), s * 0.07f, Offset(cx + sg * s * 0.22f, headY + s * 0.12f))
        // eyes
        val eyeY = headY + s * 0.0f
        for (sg in listOf(-1f, 1f)) {
            val ex = cx + sg * s * 0.14f
            if (blink) drawLine(INK, Offset(ex - s * 0.06f, eyeY), Offset(ex + s * 0.06f, eyeY), s * 0.03f, StrokeCap.Round)
            else {
                drawOval(Color.White, Offset(ex - s * 0.07f, eyeY - s * 0.085f), Size(s * 0.14f, s * 0.17f))
                drawOval(INK, Offset(ex - s * 0.07f, eyeY - s * 0.085f), Size(s * 0.14f, s * 0.17f), style = Stroke(s * 0.018f))
                drawCircle(Color(0xFF2B3A6A), s * 0.045f, Offset(ex + sg * s * 0.008f, eyeY + s * 0.01f))
                drawCircle(INK, s * 0.024f, Offset(ex + sg * s * 0.008f, eyeY + s * 0.01f))
                drawCircle(Color.White, s * 0.014f, Offset(ex - s * 0.012f, eyeY - s * 0.02f))
            }
            // brows by mood
            val tilt = when (mood) { 1 -> -0.05f; 2 -> 0.06f; else -> 0.02f }
            drawLine(STACHE, Offset(ex - s * 0.09f, eyeY - s * 0.13f - sg * tilt * s), Offset(ex + s * 0.09f, eyeY - s * 0.13f + sg * tilt * s), s * 0.05f, StrokeCap.Round)
        }
        // nose
        drawOval(SKIN_SHADE, Offset(cx - s * 0.055f, headY + s * 0.07f), Size(s * 0.11f, s * 0.1f))
        drawOval(Color.White.copy(alpha = 0.35f), Offset(cx - s * 0.035f, headY + s * 0.08f), Size(s * 0.04f, s * 0.03f))
        // mouth (under the moustache)
        val my = headY + s * 0.27f
        if (mouth > 0.05f || mood == 1) {
            val open = if (mood == 1) maxOf(mouth, 0.7f) else mouth
            drawOval(Color(0xFF5A1A22), Offset(cx - s * 0.09f, my - s * 0.03f), Size(s * 0.18f, s * (0.05f + 0.1f * open)))
            drawOval(Color(0xFFFF7A8A), Offset(cx - s * 0.05f, my + s * 0.02f + s * 0.04f * open), Size(s * 0.1f, s * 0.04f * (0.4f + open)))
        } else {
            val smile = Path().apply { moveTo(cx - s * 0.08f, my); quadraticTo(cx, my + (if (mood == 2) -s * 0.04f else s * 0.05f), cx + s * 0.08f, my) }
            drawPath(smile, INK, style = Stroke(s * 0.025f, cap = StrokeCap.Round))
        }
        // curled moustache
        for (sg in listOf(-1f, 1f)) {
            val m = Path().apply {
                moveTo(cx, headY + s * 0.17f)
                cubicTo(cx + sg * s * 0.1f, headY + s * 0.12f, cx + sg * s * 0.24f, headY + s * 0.16f, cx + sg * s * 0.27f, headY + s * 0.1f)
                cubicTo(cx + sg * s * 0.3f, headY + s * 0.2f, cx + sg * s * 0.14f, headY + s * 0.26f, cx, headY + s * 0.22f)
                close()
            }
            drawPath(m, STACHE); drawPath(m, INK, style = Stroke(s * 0.018f))
        }
        // ---- peaked officer cap
        val crown = Path().apply {
            moveTo(cx - s * 0.42f, headY - s * 0.2f)
            cubicTo(cx - s * 0.5f, headY - s * 0.55f, cx + s * 0.5f, headY - s * 0.6f, cx + s * 0.44f, headY - s * 0.2f)
            close()
        }
        drawPath(crown, Brush.verticalGradient(listOf(Color(0xFF2E4590), CAP), headY - s * 0.6f, headY - s * 0.2f))
        drawPath(crown, INK, style = Stroke(s * 0.03f))
        drawRect(Brush.verticalGradient(listOf(Color(0xFFFFE58A), Color(0xFFE89A12)), headY - s * 0.27f, headY - s * 0.17f), Offset(cx - s * 0.42f, headY - s * 0.27f), Size(s * 0.86f, s * 0.1f))
        drawRect(INK, Offset(cx - s * 0.42f, headY - s * 0.27f), Size(s * 0.86f, s * 0.1f), style = Stroke(s * 0.02f))
        val visor = Path().apply {
            moveTo(cx - s * 0.4f, headY - s * 0.17f)
            quadraticTo(cx, headY - s * 0.02f, cx + s * 0.42f, headY - s * 0.17f)
            quadraticTo(cx, headY - s * 0.1f, cx - s * 0.4f, headY - s * 0.17f)
        }
        drawPath(visor, Color(0xFF0C0F1C)); drawPath(visor, INK, style = Stroke(s * 0.02f))
        drawLine(Color.White.copy(alpha = 0.45f), Offset(cx - s * 0.2f, headY - s * 0.12f), Offset(cx + s * 0.1f, headY - s * 0.11f), s * 0.018f, StrokeCap.Round)
        // cap badge: star in a gold wreath
        val bx = cx; val by = headY - s * 0.4f
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF3B0), accent), Offset(bx, by), s * 0.12f), s * 0.11f, Offset(bx, by))
        drawCircle(INK, s * 0.11f, Offset(bx, by), style = Stroke(s * 0.018f))
        val star = Path()
        for (k in 0 until 10) {
            val a = -1.5708f + k * 0.6283f
            val rr = if (k % 2 == 0) s * 0.075f else s * 0.032f
            val px = bx + kotlin.math.cos(a) * rr; val py = by + kotlin.math.sin(a) * rr
            if (k == 0) star.moveTo(px, py) else star.lineTo(px, py)
        }
        star.close()
        drawPath(star, Color(0xFFE53950))
        // rim light on the cap top
        drawArc(Color.White.copy(alpha = 0.25f), 200f, 100f, false, Offset(cx - s * 0.4f, headY - s * 0.58f), Size(s * 0.8f, s * 0.5f), style = Stroke(s * 0.03f))
    }
    // glossy ring highlight
    drawArc(Color.White.copy(alpha = 0.55f), 200f, 70f, false, Offset(cx - r + ring * 0.5f, cy - r + ring * 0.5f), Size((r - ring * 0.5f) * 2f, (r - ring * 0.5f) * 2f), style = Stroke(ring * 0.35f, cap = StrokeCap.Round))
}

/** Animated Commander badge: blinks every few seconds and moves his mouth while [talking]. */
@Composable
fun CommanderBadge(modifier: Modifier = Modifier, mood: Int = 0, talking: Boolean = false, accent: Color = GC.Gold) {
    val t = rememberInfiniteTransition(label = "cmd")
    val clock by t.animateFloat(0f, 1f, infiniteRepeatable(tween(3600, easing = LinearEasing), RepeatMode.Restart), label = "clock")
    val talk by t.animateFloat(0f, 1f, infiniteRepeatable(tween(170, easing = LinearEasing), RepeatMode.Reverse), label = "talk")
    val talkingState by rememberUpdatedState(talking)
    Canvas(modifier) {
        val r = size.minDimension / 2f * 0.86f
        drawCommanderPortrait(size.width / 2f, size.height / 2f, r, mood, if (talkingState) talk else 0f, clock in 0.96f..1f, accent)
    }
}

/** Parses *emphasis* into a gold, bold span. */
fun emphasize(raw: String, accent: Color = GC.Gold): AnnotatedString = buildAnnotatedString {
    var bold = false
    for (part in raw.split('*')) {
        if (bold) withStyle(SpanStyle(color = accent, fontWeight = FontWeight.Bold)) { append(part) } else append(part)
        bold = !bold
    }
}

/** Typewriter reveal: the hidden tail stays laid out (transparent) so the card never jumps while typing. */
private fun reveal(full: AnnotatedString, n: Int): AnnotatedString = buildAnnotatedString {
    append(full)
    if (n < full.length) addStyle(SpanStyle(color = Color.Transparent), n, full.length)
}

/**
 * The Commander speaks: portrait badge + speech card with a name plate and typewriter text.
 * Tap while typing to show everything, tap again to close. With [autoClose] it closes itself after a read time.
 */
@Composable
fun CommanderBriefing(
    text: String,
    modifier: Modifier = Modifier,
    name: String = "COMMANDER",
    mood: Int = 0,
    accent: Color = GC.Gold,
    badge: Dp = 96.dp,
    textSize: TextUnit = 17.sp,
    autoClose: Boolean = true,
    onDone: () -> Unit = {},
) {
    val full = remember(text, accent) { emphasize(text, accent) }
    var shown by remember(text) { mutableIntStateOf(0) }
    val done by rememberUpdatedState(onDone)
    val typing = shown < full.length
    LaunchedEffect(text) {
        while (shown < full.length) {
            val ch = full[shown]
            delay(if (ch == '.' || ch == '!' || ch == '?') 140 else if (ch == ',') 70 else 22)
            shown++
        }
        if (autoClose) { delay(2200L + full.length * 28L); done() }
    }
    val enter = remember(text) { Animatable(0f) }
    LaunchedEffect(text) { enter.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 320f)) }
    val blinkT = rememberInfiniteTransition(label = "next")
    val nextA by blinkT.animateFloat(0.25f, 1f, infiniteRepeatable(tween(520), RepeatMode.Reverse), label = "nextA")

    Box(modifier.graphicsLayer { translationY = (1f - enter.value) * -60f; alpha = enter.value.coerceIn(0f, 1f); scaleX = 0.9f + 0.1f * enter.value; scaleY = scaleX }
        .pressable(sound = false) { if (typing) shown = full.length else done() }) {
        Row(verticalAlignment = Alignment.Top) {
            CommanderBadge(Modifier.size(badge), mood, talking = typing, accent = accent)
            Box(Modifier.padding(top = 14.dp).offset(x = (-10).dp).weight(1f)
                .drawBehind {
                    val corner = CornerRadius(18.dp.toPx())
                    val tail = Path().apply { moveTo(0f, 22.dp.toPx()); lineTo(16.dp.toPx(), 12.dp.toPx()); lineTo(16.dp.toPx(), 34.dp.toPx()); close() }
                    drawRoundRect(Color(0x66000000), Offset(10.dp.toPx(), 4.dp.toPx()), Size(size.width - 10.dp.toPx(), size.height), corner)
                    drawPath(tail, INK)
                    drawRoundRect(INK, Offset(10.dp.toPx(), 0f), Size(size.width - 10.dp.toPx(), size.height), corner)
                    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE6ECFA))), Offset(13.dp.toPx(), 3.dp.toPx()),
                        Size(size.width - 16.dp.toPx(), size.height - 6.dp.toPx()), CornerRadius(15.dp.toPx()))
                    val tailIn = Path().apply { moveTo(4.dp.toPx(), 22.dp.toPx()); lineTo(16.dp.toPx(), 15.dp.toPx()); lineTo(16.dp.toPx(), 31.dp.toPx()); close() }
                    drawPath(tailIn, Color.White)
                }) {
                Column(Modifier.padding(start = 26.dp, end = 14.dp, top = 9.dp, bottom = 11.dp)) {
                    Box(Modifier.background(Brush.horizontalGradient(listOf(accent, Color(0xFFFF9500))), RoundedCornerShape(8.dp))
                        .border(1.5.dp, INK, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 1.dp)) {
                        GameText(name, 13.sp, maxLines = 1, outlineWidth = 1.5.dp)
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(reveal(full, shown), color = Color(0xFF1B2140), fontFamily = GF.Body, fontSize = textSize, fontWeight = FontWeight.SemiBold,
                        lineHeight = textSize * 1.22f, maxLines = 5)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
                        Canvas(Modifier.size(14.dp, 10.dp).graphicsLayer { alpha = if (typing) 0f else nextA }) {
                            val p = Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2f, size.height); close() }
                            drawPath(p, accent); drawPath(p, INK, style = Stroke(2f))
                        }
                    }
                }
            }
        }
    }
}

/** Versus card used on the loading screen: your legion against the level's rival faction. */
@Composable
fun VersusEmblem(color: Color, modifier: Modifier = Modifier, label: String) {
    Box(modifier.size(64.dp).drawBehind {
        val w = size.width; val h = size.height
        val shield = Path().apply {
            moveTo(w * 0.5f, h * 0.02f); lineTo(w * 0.95f, h * 0.18f); lineTo(w * 0.88f, h * 0.62f)
            quadraticTo(w * 0.78f, h * 0.86f, w * 0.5f, h * 0.98f); quadraticTo(w * 0.22f, h * 0.86f, w * 0.12f, h * 0.62f)
            lineTo(w * 0.05f, h * 0.18f); close()
        }
        drawPath(shield, INK)
        val inset = Path().apply {
            moveTo(w * 0.5f, h * 0.09f); lineTo(w * 0.87f, h * 0.22f); lineTo(w * 0.81f, h * 0.6f)
            quadraticTo(w * 0.73f, h * 0.8f, w * 0.5f, h * 0.9f); quadraticTo(w * 0.27f, h * 0.8f, w * 0.19f, h * 0.6f)
            lineTo(w * 0.13f, h * 0.22f); close()
        }
        drawPath(inset, Brush.verticalGradient(listOf(color.copy(alpha = 1f), color.copy(red = color.red * 0.55f, green = color.green * 0.55f, blue = color.blue * 0.55f))))
        drawArc(Color.White.copy(alpha = 0.35f), 200f, 60f, false, Offset(w * 0.2f, h * 0.15f), Size(w * 0.6f, h * 0.5f), style = Stroke(w * 0.05f, cap = StrokeCap.Round))
    }, contentAlignment = Alignment.Center) {
        GameText(label, 22.sp, maxLines = 1, outlineWidth = 2.dp)
    }
}
