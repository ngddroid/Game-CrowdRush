package com.ngstudio.crowdrush.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import com.ngstudio.crowdrush.app.LocalServices
import com.ngstudio.crowdrush.ui.theme.GC
import com.ngstudio.crowdrush.ui.theme.GF
import kotlin.math.PI
import kotlin.math.sin

// ---------------------------------------------------------------- text

/** Chunky display text with a thick dark outline and soft drop shadow (game-style). */
@Composable
fun GameText(
    text: String, size: TextUnit, modifier: Modifier = Modifier, color: Color = Color.White,
    outline: Color = GC.Ink, outlineWidth: Dp = 0.dp, align: TextAlign = TextAlign.Center, maxLines: Int = 2,
    brush: Brush? = null,
) {
    val density = LocalDensity.current
    val ow = if (outlineWidth > 0.dp) with(density) { outlineWidth.toPx() } else with(density) { size.toPx() * 0.16f }
    val base = TextStyle(fontFamily = GF.Display, fontSize = size, textAlign = align, lineHeight = size * 1.05f)
    Box(modifier) {
        Text(text, style = base.copy(color = Color.Black.copy(alpha = 0.35f), drawStyle = Stroke(ow, join = StrokeJoin.Round)), maxLines = maxLines,
            modifier = Modifier.offset(y = 2.dp), overflow = TextOverflow.Clip)
        Text(text, style = base.copy(color = outline, drawStyle = Stroke(ow, join = StrokeJoin.Round)), maxLines = maxLines, overflow = TextOverflow.Clip)
        if (brush != null) Text(text, style = base.copy(brush = brush), maxLines = maxLines, overflow = TextOverflow.Clip)
        else Text(text, style = base.copy(color = color), maxLines = maxLines, overflow = TextOverflow.Clip)
    }
}

@Composable
fun BodyText(text: String, size: TextUnit = 14.sp, color: Color = Color.White, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start, maxLines: Int = 3) {
    Text(text, modifier = modifier, color = color, fontFamily = GF.Body, fontSize = size, textAlign = align, maxLines = maxLines,
        overflow = TextOverflow.Ellipsis, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, lineHeight = size * 1.25f)
}

// ---------------------------------------------------------------- press feedback

/** Bouncy press scale + tap sound + haptic tick. */
fun Modifier.pressable(enabled: Boolean = true, sound: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val svc = LocalServices.current
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium), label = "press")
    val click by androidx.compose.runtime.rememberUpdatedState(onClick)
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .pointerInput(enabled) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                if (!enabled) return@awaitEachGesture
                pressed = true
                val up = waitForUpOrCancellation()
                pressed = false
                if (up != null) { if (sound) svc.tap(); click() }
            }
        }
}

// ---------------------------------------------------------------- buttons

enum class Btn(val top: Color, val bottom: Color, val edge: Color) {
    GREEN(Color(0xFF86F25E), Color(0xFF1FA846), Color(0xFF0B5F28)),
    BLUE(Color(0xFF5CC6FF), Color(0xFF1A66D6), Color(0xFF0B347A)),
    GOLD(Color(0xFFFFDD55), Color(0xFFFF9A0A), Color(0xFF9E5200)),
    PINK(Color(0xFFFF7DBE), Color(0xFFD92C7A), Color(0xFF7A0F45)),
    /** Dark slate secondary button. */
    PURPLE(Color(0xFF3E4A70), Color(0xFF232B4A), Color(0xFF0E1326)),
    RED(Color(0xFFFF7A82), Color(0xFFE0283F), Color(0xFF7E0E22)),
    GREY(Color(0xFF4A5274), Color(0xFF2C3352), Color(0xFF151A2E)),
    MINT(Color(0xFF8CFFE9), Color(0xFF16BFA4), Color(0xFF07665A)),
    VIOLET(Color(0xFFB27BFF), Color(0xFF7A2EF0), Color(0xFF3A1290)),
}

/** The signature 3D candy button: depth edge, gradient face, gloss and optional moving shine. */
@Composable
fun GameButton(
    modifier: Modifier = Modifier,
    style: Btn = Btn.GREEN,
    enabled: Boolean = true,
    shine: Boolean = false,
    corner: Dp = 18.dp,
    depth: Dp = 5.dp,
    sound: Boolean = true,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    val s = if (enabled) style else Btn.GREY
    val svc = LocalServices.current
    var pressed by remember { mutableStateOf(false) }
    val press by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 900f), label = "btn")
    val shineT = if (shine) rememberInfiniteTransition(label = "shine").animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "s").value else -1f
    val density = LocalDensity.current
    val dpx = with(density) { depth.toPx() }
    val cr = with(density) { corner.toPx() }
    Box(
        modifier
            .graphicsLayer { val k = 1f - press * 0.04f; scaleX = k; scaleY = k }
            .pointerInput(enabled) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    val up = waitForUpOrCancellation()
                    pressed = false
                    if (up != null) {
                        if (enabled) { if (sound) svc.tap(); onClick() } else { svc.sounds.play("ui_error", 0.6f); svc.haptics.play(0) }
                    }
                }
            }
            .drawBehind {
                val off = press * dpx
                val w = size.width; val h = size.height - dpx
                // drop shadow
                drawRoundRect(Color.Black.copy(alpha = 0.28f), Offset(0f, dpx + 3f), Size(w, h), CornerRadius(cr))
                // depth edge
                drawRoundRect(s.edge, Offset(0f, dpx), Size(w, h), CornerRadius(cr))
                // face
                drawRoundRect(Brush.verticalGradient(listOf(s.top, s.bottom), off, off + h), Offset(0f, off), Size(w, h), CornerRadius(cr))
                // outline
                drawRoundRect(GC.Ink.copy(alpha = 0.55f), Offset(0f, off), Size(w, h), CornerRadius(cr), style = Stroke(2.2f * density.density))
                // gloss
                drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.4f), Color.White.copy(alpha = 0.03f)), off + 3f, off + h * 0.5f),
                    Offset(w * 0.05f, off + 3f), Size(w * 0.9f, h * 0.42f), CornerRadius(cr * 0.8f))
                if (shineT >= 0f) {
                    val x = -w * 0.4f + shineT * w * 2.2f
                    clipRoundRect(off, w, h, cr) {
                        drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.45f), Color.Transparent), Offset(x - w * 0.15f, 0f), Offset(x + w * 0.15f, h)), Offset(0f, off), Size(w, h))
                    }
                }
            }
            .padding(bottom = depth),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.graphicsLayer { translationY = press * dpx }.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, content = content,
        )
    }
}

private inline fun androidx.compose.ui.graphics.drawscope.DrawScope.clipRoundRect(top: Float, w: Float, h: Float, r: Float, crossinline block: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) {
    val path = androidx.compose.ui.graphics.Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, top, w, top + h, CornerRadius(r))) }
    clipPath(path) { block() }
}

@Composable
fun TextButton3D(text: String, modifier: Modifier = Modifier, style: Btn = Btn.GREEN, size: TextUnit = 22.sp, enabled: Boolean = true, shine: Boolean = false,
                 icon: GameIcon? = null, onClick: () -> Unit) {
    GameButton(modifier, style, enabled, shine, onClick = onClick) {
        if (icon != null) { Icon(icon, (size.value * 1.15f).dp); Spacer(Modifier.width(6.dp)) }
        GameText(text, size, maxLines = 1)
    }
}

/** Round icon button (back, close, settings...). */
@Composable
fun RoundButton(icon: GameIcon, modifier: Modifier = Modifier, style: Btn = Btn.PURPLE, size: Dp = 48.dp, iconSize: Dp = 26.dp, badge: Boolean = false, onClick: () -> Unit) {
    Box(modifier.size(size)) {
        GameButton(Modifier.fillMaxSize(), style, corner = size / 2, depth = 4.dp, onClick = onClick) { Icon(icon, iconSize) }
        if (badge) Badge(Modifier.align(Alignment.TopEnd).offset(2.dp, (-2).dp))
    }
}

@Composable
fun Badge(modifier: Modifier = Modifier, text: String = "!") {
    val pulse by rememberInfiniteTransition(label = "badge").animateFloat(0.9f, 1.15f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "p")
    Box(modifier.size(20.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }.background(GC.Red, CircleShape).border(2.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
        GameText(text, 11.sp, outlineWidth = 1.5.dp)
    }
}

// ---------------------------------------------------------------- panels

@Composable
fun Panel(modifier: Modifier = Modifier, corner: Dp = 24.dp, top: Color = Color(0xFF1C2442), bottom: Color = Color(0xFF0E1326), border: Color = GC.LineHi, content: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(corner)
    Box(
        modifier
            .drawBehind {
                drawRoundRect(Color.Black.copy(alpha = 0.45f), Offset(0f, 8f), size, CornerRadius(corner.toPx()))
                // soft outer glow in the border colour
                drawRoundRect(border.copy(alpha = 0.18f), Offset(-3f, -3f), Size(size.width + 6f, size.height + 6f), CornerRadius(corner.toPx() + 3f))
            }
            .clip(shape)
            .background(Brush.verticalGradient(listOf(top, bottom)))
            .border(2.dp, Brush.verticalGradient(listOf(border, border.copy(alpha = 0.35f))), shape)
            .drawWithContent {
                drawContent()
                drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.07f), Color.Transparent), 0f, size.height * 0.3f), Offset(4f, 4f), Size(size.width - 8f, size.height * 0.28f), CornerRadius(corner.toPx() * 0.8f))
            },
        content = content,
    )
}

/** Dark glass card used for every list / grid item. [highlight] = selected or ready (gold rim + glow). */
@Composable
fun DarkCard(modifier: Modifier = Modifier, highlight: Boolean = false, accent: Color = GC.Gold, content: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .drawBehind {
                drawRoundRect(Color.Black.copy(alpha = 0.4f), Offset(0f, 6f), size, CornerRadius(18.dp.toPx()))
                if (highlight) drawRoundRect(accent.copy(alpha = 0.22f), Offset(-4f, -4f), Size(size.width + 8f, size.height + 8f), CornerRadius(22.dp.toPx()))
            }
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF1B2240), Color(0xFF111629))))
            .border(if (highlight) 2.5.dp else 1.5.dp, if (highlight) accent else GC.Line, shape)
            .drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.05f), Color.Transparent), 0f, size.height * 0.4f))
            },
        content = content,
    )
}

/** Ribbon banner title with folded ends. */
@Composable
fun Ribbon(text: String, modifier: Modifier = Modifier, color: Color = GC.Pink, dark: Color = Color(0xFFB0186A), textSize: TextUnit = 26.sp) {
    Box(modifier.height(56.dp).drawBehind {
        val w = size.width; val h = size.height
        val fold = h * 0.35f
        val tail = androidx.compose.ui.graphics.Path().apply { moveTo(0f, h * 0.25f); lineTo(fold * 1.6f, h * 0.25f); lineTo(fold * 1.6f, h); lineTo(0f, h); lineTo(fold * 0.7f, h * 0.62f); close() }
        drawPath(tail, dark)
        val tail2 = androidx.compose.ui.graphics.Path().apply { moveTo(w, h * 0.25f); lineTo(w - fold * 1.6f, h * 0.25f); lineTo(w - fold * 1.6f, h); lineTo(w, h); lineTo(w - fold * 0.7f, h * 0.62f); close() }
        drawPath(tail2, dark)
        drawRoundRect(GC.Ink.copy(alpha = 0.6f), Offset(fold, 0f), Size(w - fold * 2, h * 0.82f), CornerRadius(10f))
        drawRoundRect(Brush.verticalGradient(listOf(lerp(color, Color.White, 0.3f), color)), Offset(fold + 3f, 3f), Size(w - fold * 2 - 6f, h * 0.82f - 6f), CornerRadius(8f))
        drawRoundRect(Color.White.copy(alpha = 0.25f), Offset(fold + 8f, 6f), Size(w - fold * 2 - 16f, h * 0.2f), CornerRadius(6f))
    }, contentAlignment = Alignment.TopCenter) {
        GameText(text, textSize, Modifier.padding(top = 6.dp, start = 40.dp, end = 40.dp), maxLines = 1)
    }
}

// ---------------------------------------------------------------- currency & bars

@Composable
fun CurrencyPill(icon: GameIcon, amount: Long, modifier: Modifier = Modifier, onPlus: (() -> Unit)? = null) {
    val shown by animateIntAsState(amount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), tween(700), label = "cur")
    Box(modifier.height(38.dp)) {
        Row(
            Modifier.padding(start = 16.dp).height(32.dp).align(Alignment.CenterStart)
                .background(Color(0xE60A0E1C), RoundedCornerShape(16.dp))
                .border(1.5.dp, GC.Line, RoundedCornerShape(16.dp))
                .padding(start = 22.dp, end = if (onPlus != null) 4.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GameText(formatNum(shown.toLong()), 17.sp, maxLines = 1, outlineWidth = 2.dp)
            if (onPlus != null) {
                Spacer(Modifier.width(6.dp))
                Box(Modifier.size(24.dp).background(GC.Green, CircleShape).border(2.dp, GC.Ink.copy(alpha = 0.5f), CircleShape).pressable(onClick = onPlus), contentAlignment = Alignment.Center) { Icon(GameIcon.PLUS, 14.dp) }
            }
        }
        Icon(icon, 36.dp, Modifier.align(Alignment.CenterStart))
    }
}

fun formatNum(v: Long): String = when {
    v >= 10_000_000 -> "${v / 1_000_000}M"
    v >= 1_000_000 -> String.format(java.util.Locale.US, "%.1fM", v / 1_000_000.0)
    v >= 100_000 -> "${v / 1000}K"
    else -> String.format(java.util.Locale.US, "%,d", v)
}

/** Candy progress bar with gloss and optional label. */
@Composable
fun CandyBar(progress: Float, modifier: Modifier = Modifier, fill: Color = GC.Lime, fillDark: Color = GC.Green, height: Dp = 18.dp, label: String? = null) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(450), label = "bar")
    Box(modifier.height(height), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = CornerRadius(size.height / 2)
            drawRoundRect(GC.Ink, cornerRadius = r)
            drawRoundRect(Color(0xFF1A2038), Offset(3f, 3f), Size(size.width - 6f, size.height - 6f), r)
            if (p > 0.001f) {
                val fw = (size.width - 6f) * p
                drawRoundRect(Brush.verticalGradient(listOf(lerp(fill, Color.White, 0.25f), fill, fillDark)), Offset(3f, 3f), Size(fw.coerceAtLeast(size.height - 6f), size.height - 6f), r)
                drawRoundRect(Color.White.copy(alpha = 0.35f), Offset(8f, 5f), Size((fw - 10f).coerceAtLeast(0f), (size.height - 6f) * 0.3f), r)
            }
        }
        // labels stay readable even on thin bars (they may overhang the bar slightly)
        if (label != null) GameText(label, maxOf(height.value * 0.62f, 10.5f).sp, maxLines = 1, outlineWidth = if (height < 16.dp) 2.5.dp else 2.dp)
    }
}

/** Game-styled toggle switch. */
@Composable
fun GameToggle(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val svc = LocalServices.current
    val t by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 700f), label = "tog")
    Box(modifier.size(70.dp, 36.dp).clickable(remember { MutableInteractionSource() }, null) { svc.sounds.play("ui_toggle"); svc.haptics.play(0); onChange(!checked) }) {
        Canvas(Modifier.fillMaxSize()) {
            val r = CornerRadius(size.height / 2)
            drawRoundRect(GC.Ink, cornerRadius = r)
            drawRoundRect(lerp(Color(0xFF2B3557), GC.Green, t), Offset(3f, 3f), Size(size.width - 6f, size.height - 6f), r)
            val d = size.height - 10f
            val x = 5f + (size.width - 10f - d) * t
            drawCircle(Color.Black.copy(alpha = 0.25f), d / 2, Offset(x + d / 2, size.height / 2 + 3f))
            drawCircle(Brush.verticalGradient(listOf(Color.White, Color(0xFFDCD6EE))), d / 2, Offset(x + d / 2, size.height / 2))
        }
    }
}

// ---------------------------------------------------------------- backdrops & effects

/** Animated menu background: deep navy night, a perspective grid, slow light sweep and drifting embers. */
@Composable
fun MenuBackdrop(modifier: Modifier = Modifier, top: Color = Color(0xFF111A3A), bottom: Color = GC.Night) {
    val t by rememberInfiniteTransition(label = "bg").animateFloat(0f, 1f, infiniteRepeatable(tween(20000, easing = LinearEasing)), label = "t")
    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(top, Color(0xFF0A0F24), bottom)))
        // horizon glow
        drawCircle(Brush.radialGradient(listOf(GC.Gold.copy(alpha = 0.10f), Color.Transparent), Offset(size.width * 0.5f, size.height * 0.62f), size.width * 0.9f),
            size.width * 0.9f, Offset(size.width * 0.5f, size.height * 0.62f))
        drawCircle(Brush.radialGradient(listOf(GC.Foe.copy(alpha = 0.10f), Color.Transparent), Offset(size.width * 0.1f, size.height * 0.15f), size.width * 0.7f),
            size.width * 0.7f, Offset(size.width * 0.1f, size.height * 0.15f))
        // perspective floor grid scrolling toward the viewer
        val hy = size.height * 0.62f
        val grid = GC.Cyan.copy(alpha = 0.07f)
        for (k in -8..8) {
            val xb = size.width / 2 + k * size.width * 0.22f
            drawLine(grid, Offset(size.width / 2 + k * size.width * 0.03f, hy), Offset(xb, size.height), 1.5f)
        }
        for (k in 0 until 9) {
            val f = ((k + t * 9f) % 9f) / 9f
            val y = hy + (size.height - hy) * f * f
            drawLine(grid.copy(alpha = 0.07f * f + 0.01f), Offset(0f, y), Offset(size.width, y), 1.5f)
        }
        // drifting embers
        for (k in 0 until 22) {
            val seed = k * 37.17f
            val x = ((seed * 13.3f) % 1f + (seed % 0.37f)).let { (it % 1f) } * size.width
            val y = size.height * (1.1f - ((t * (0.5f + (k % 5) * 0.1f) + k / 22f) % 1.2f))
            val r = (1.5f + (k * 7) % 4) * density
            val c = if (k % 3 == 0) GC.Foe else GC.Gold
            drawCircle(c.copy(alpha = 0.10f), r * 3.2f, Offset(x, y))
            drawCircle(c.copy(alpha = 0.55f), r * 0.7f, Offset(x, y))
        }
    }
}

/** One-shot confetti burst overlay. */
@Composable
fun Confetti(trigger: Int, modifier: Modifier = Modifier) {
    val anim = remember { Animatable(1f) }
    LaunchedEffect(trigger) { if (trigger > 0) { anim.snapTo(0f); anim.animateTo(1f, tween(2200, easing = LinearEasing)) } }
    val cols = listOf(GC.Gold, GC.GoldDeep, GC.Cyan, GC.White, GC.Lime, GC.Pink)
    Canvas(modifier.fillMaxSize()) {
        val p = anim.value
        if (p >= 1f) return@Canvas
        for (k in 0 until 90) {
            val rnd = java.util.Random(k * 31L + trigger)
            val sx = size.width * (0.5f + (rnd.nextFloat() - 0.5f) * 0.3f)
            val vx = (rnd.nextFloat() - 0.5f) * size.width * 1.4f
            val vy = -size.height * (0.6f + rnd.nextFloat() * 0.5f)
            val x = sx + vx * p
            val y = size.height * 0.45f + vy * p + size.height * 1.6f * p * p
            val rot = rnd.nextFloat() * 360f + p * 720f * (if (k % 2 == 0) 1 else -1)
            rotate(rot, Offset(x, y)) {
                drawRect(cols[k % cols.size].copy(alpha = (1f - p).coerceIn(0f, 1f) * 1.4f.coerceAtMost(1f)), Offset(x - 6f, y - 4f), Size(12f * density / 2.5f + 8f, 8f * density / 2.5f + 4f))
            }
        }
    }
}

/** Dimmed modal container with a springy pop-in. */
@Composable
fun PopupHost(onDismiss: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    val anim = remember { Animatable(0.6f) }
    val svc = LocalServices.current
    LaunchedEffect(Unit) { svc.sounds.play("ui_open", 0.7f); anim.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 500f)) }
    Box(
        Modifier.fillMaxSize().background(Color(0xC2030510))
            .clickable(remember { MutableInteractionSource() }, null) { onDismiss?.invoke() },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 22.dp)
                .graphicsLayer { scaleX = anim.value; scaleY = anim.value; alpha = ((anim.value - 0.6f) / 0.4f).coerceIn(0f, 1f) }
                .clickable(remember { MutableInteractionSource() }, null) {},
            horizontalAlignment = Alignment.CenterHorizontally, content = content,
        )
    }
}

/** Pulsing scale used for call-to-action elements. */
@Composable
fun rememberPulse(min: Float = 0.96f, max: Float = 1.04f, ms: Int = 800): Float =
    rememberInfiniteTransition(label = "pulse").animateFloat(min, max, infiniteRepeatable(tween(ms), RepeatMode.Reverse), label = "pv").value

/** Floating bob (for illustrations). */
@Composable
fun rememberBob(amp: Float = 6f, ms: Int = 1600): Float =
    rememberInfiniteTransition(label = "bob").animateFloat(-amp, amp, infiniteRepeatable(tween(ms), RepeatMode.Reverse), label = "bv").value

/** Typographic game logo: gold title with a ribbon subtitle (scales with [modifier] width). */
@Composable
fun BrandLogo(modifier: Modifier = Modifier, titleSize: TextUnit = 46.sp) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        GameText("JELLY LEGION", titleSize, maxLines = 1, outlineWidth = 5.dp,
            brush = Brush.verticalGradient(listOf(Color(0xFFFFF6C8), GC.Gold, GC.GoldDeep)))
        Box(Modifier.offset(y = (-4).dp).background(Brush.verticalGradient(listOf(Color(0xFF2E3A66), Color(0xFF141A30))), RoundedCornerShape(10.dp))
            .border(1.5.dp, GC.Gold, RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 2.dp)) {
            GameText("CROWD RUSH", (titleSize.value * 0.42f).sp, maxLines = 1, outlineWidth = 2.dp, color = Color.White)
        }
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(2.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, GC.Gold.copy(alpha = 0.6f)))))
        GameText(text, 17.sp, Modifier.padding(horizontal = 10.dp), color = GC.Gold, maxLines = 1)
        Box(Modifier.weight(1f).height(2.dp).background(Brush.horizontalGradient(listOf(GC.Gold.copy(alpha = 0.6f), Color.Transparent))))
    }
}

/** Fades the left/right edges of a horizontally scrolling row so it reads as scrollable instead of cut off. */
fun Modifier.horizontalEdgeFade(width: Dp = 22.dp): Modifier = this
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val w = width.toPx()
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), 0f, w),
            size = androidx.compose.ui.geometry.Size(w, size.height), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - w, size.width),
            topLeft = androidx.compose.ui.geometry.Offset(size.width - w, 0f), size = androidx.compose.ui.geometry.Size(w, size.height),
            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    }
