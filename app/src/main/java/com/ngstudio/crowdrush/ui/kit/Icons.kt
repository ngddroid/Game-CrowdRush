package com.ngstudio.crowdrush.ui.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ngstudio.crowdrush.ui.theme.GC
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Hand-drawn game icons (vector, crisp at any size, no image files). */
enum class GameIcon { COIN, GEM, STAR, STAR_EMPTY, LOCK, GEAR, BACK, CLOSE, PLAY, PAUSE, HOME, RETRY, MUSIC, SOUND, VIBRATE, SPARKLE, HAND, DOC, SHIELD, HEART, SHARE, SHOP, WRENCH, SWORDS, PALETTE, SCROLL, MAP, GIFT, WHEEL, CHEST, BOLT, CHECK, VIDEO, INFO, PLUS, MINUS, TROPHY, CALENDAR, BELL }

@Composable
fun Icon(icon: GameIcon, size: Dp, modifier: Modifier = Modifier, tint: Color? = null) {
    Canvas(modifier.size(size)) { drawGameIcon(icon, tint) }
}

private fun star(cx: Float, cy: Float, r: Float, inner: Float = 0.48f): Path = Path().apply {
    for (k in 0 until 10) {
        val a = -PI / 2 + k * PI / 5
        val rr = if (k % 2 == 0) r else r * inner
        val x = cx + (cos(a) * rr).toFloat(); val y = cy + (sin(a) * rr).toFloat()
        if (k == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

fun DrawScope.drawGameIcon(icon: GameIcon, tint: Color? = null) {
    val w = size.width; val h = size.height; val s = min(w, h)
    val cx = w / 2; val cy = h / 2
    val ink = GC.Ink
    val line = s * 0.085f
    val fg = tint ?: Color.White
    fun stroke(path: Path, c: Color = fg, width: Float = line) = drawPath(path, c, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    fun outlined(path: Path, fill: Brush, outline: Color = ink) { drawPath(path, outline, style = Stroke(line * 1.2f, join = StrokeJoin.Round)); drawPath(path, fill) }
    when (icon) {
        GameIcon.COIN -> {
            drawCircle(ink, s * 0.48f, Offset(cx, cy))
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE68A), GC.Gold, GC.GoldDeep), Offset(cx - s * 0.12f, cy - s * 0.14f), s * 0.55f), s * 0.42f, Offset(cx, cy))
            drawCircle(GC.GoldDeep, s * 0.29f, Offset(cx, cy), style = Stroke(s * 0.05f))
            drawPath(star(cx, cy + s * 0.01f, s * 0.17f), Color(0xFFFFF3C4))
            drawCircle(Color.White.copy(alpha = 0.6f), s * 0.07f, Offset(cx - s * 0.2f, cy - s * 0.2f))
        }
        GameIcon.GEM -> {
            val p = Path().apply { moveTo(cx - s * 0.4f, cy - s * 0.12f); lineTo(cx - s * 0.2f, cy - s * 0.36f); lineTo(cx + s * 0.2f, cy - s * 0.36f); lineTo(cx + s * 0.4f, cy - s * 0.12f); lineTo(cx, cy + s * 0.42f); close() }
            outlined(p, Brush.linearGradient(listOf(Color(0xFFFFB3E6), GC.Pink, Color(0xFFB0157A)), Offset(cx, cy - s * 0.4f), Offset(cx, cy + s * 0.4f)))
            val top = Path().apply { moveTo(cx - s * 0.4f, cy - s * 0.12f); lineTo(cx + s * 0.4f, cy - s * 0.12f); lineTo(cx + s * 0.2f, cy - s * 0.36f); lineTo(cx - s * 0.2f, cy - s * 0.36f); close() }
            drawPath(top, Color.White.copy(alpha = 0.35f))
            drawLine(Color.White.copy(alpha = 0.5f), Offset(cx - s * 0.12f, cy - s * 0.12f), Offset(cx, cy + s * 0.36f), s * 0.03f)
        }
        GameIcon.STAR, GameIcon.STAR_EMPTY -> {
            val p = star(cx, cy + s * 0.03f, s * 0.47f)
            if (icon == GameIcon.STAR) outlined(p, Brush.verticalGradient(listOf(Color(0xFFFFF09A), GC.Gold, GC.GoldDeep)))
            else outlined(p, Brush.verticalGradient(listOf(Color(0xFF6A5A9A), Color(0xFF3E2F6E))))
            if (icon == GameIcon.STAR) drawCircle(Color.White.copy(alpha = 0.55f), s * 0.06f, Offset(cx - s * 0.1f, cy - s * 0.1f))
        }
        GameIcon.LOCK -> {
            drawArc(ink, 180f, 180f, false, Offset(cx - s * 0.22f, cy - s * 0.4f), Size(s * 0.44f, s * 0.5f), style = Stroke(s * 0.16f))
            drawArc(Color(0xFFD6DCE8), 180f, 180f, false, Offset(cx - s * 0.22f, cy - s * 0.4f), Size(s * 0.44f, s * 0.5f), style = Stroke(s * 0.08f))
            drawRoundRect(ink, Offset(cx - s * 0.36f, cy - s * 0.12f), Size(s * 0.72f, s * 0.56f), CornerRadius(s * 0.12f))
            drawRoundRect(Brush.verticalGradient(listOf(GC.Gold, GC.GoldDeep)), Offset(cx - s * 0.31f, cy - s * 0.07f), Size(s * 0.62f, s * 0.46f), CornerRadius(s * 0.09f))
            drawCircle(ink, s * 0.07f, Offset(cx, cy + s * 0.12f))
        }
        GameIcon.GEAR -> {
            val p = Path()
            val teeth = 8
            for (k in 0 until teeth * 2) {
                val a = k * PI / teeth
                val r = if (k % 2 == 0) s * 0.46f else s * 0.36f
                val a1 = a - PI / teeth / 2; val a2 = a + PI / teeth / 2
                val x1 = cx + (cos(a1) * r).toFloat(); val y1 = cy + (sin(a1) * r).toFloat()
                val x2 = cx + (cos(a2) * r).toFloat(); val y2 = cy + (sin(a2) * r).toFloat()
                if (k == 0) p.moveTo(x1, y1) else p.lineTo(x1, y1)
                p.lineTo(x2, y2)
            }
            p.close()
            outlined(p, Brush.verticalGradient(listOf(Color.White, Color(0xFFCFD6E6))))
            drawCircle(ink, s * 0.15f, Offset(cx, cy))
        }
        GameIcon.BACK -> stroke(Path().apply { moveTo(cx + s * 0.15f, cy - s * 0.3f); lineTo(cx - s * 0.17f, cy); lineTo(cx + s * 0.15f, cy + s * 0.3f) }, width = s * 0.16f)
        GameIcon.CLOSE -> { stroke(Path().apply { moveTo(cx - s * 0.25f, cy - s * 0.25f); lineTo(cx + s * 0.25f, cy + s * 0.25f); moveTo(cx + s * 0.25f, cy - s * 0.25f); lineTo(cx - s * 0.25f, cy + s * 0.25f) }, width = s * 0.15f) }
        GameIcon.PLAY -> drawPath(Path().apply { moveTo(cx - s * 0.22f, cy - s * 0.32f); lineTo(cx + s * 0.34f, cy); lineTo(cx - s * 0.22f, cy + s * 0.32f); close() }, fg)
        GameIcon.PAUSE -> { drawRoundRect(fg, Offset(cx - s * 0.26f, cy - s * 0.3f), Size(s * 0.18f, s * 0.6f), CornerRadius(s * 0.06f)); drawRoundRect(fg, Offset(cx + s * 0.08f, cy - s * 0.3f), Size(s * 0.18f, s * 0.6f), CornerRadius(s * 0.06f)) }
        GameIcon.HOME -> { val p = Path().apply { moveTo(cx - s * 0.36f, cy - s * 0.02f); lineTo(cx, cy - s * 0.36f); lineTo(cx + s * 0.36f, cy - s * 0.02f); moveTo(cx - s * 0.26f, cy - s * 0.08f); lineTo(cx - s * 0.26f, cy + s * 0.32f); lineTo(cx + s * 0.26f, cy + s * 0.32f); lineTo(cx + s * 0.26f, cy - s * 0.08f) }; stroke(p, width = s * 0.12f) }
        GameIcon.RETRY -> { drawArc(fg, -60f, 290f, false, Offset(cx - s * 0.3f, cy - s * 0.3f), Size(s * 0.6f, s * 0.6f), style = Stroke(s * 0.12f, cap = StrokeCap.Round)); drawPath(Path().apply { moveTo(cx + s * 0.1f, cy - s * 0.42f); lineTo(cx + s * 0.36f, cy - s * 0.3f); lineTo(cx + s * 0.12f, cy - s * 0.12f); close() }, fg) }
        GameIcon.MUSIC -> { drawCircle(fg, s * 0.13f, Offset(cx - s * 0.18f, cy + s * 0.24f)); drawCircle(fg, s * 0.13f, Offset(cx + s * 0.22f, cy + s * 0.16f)); stroke(Path().apply { moveTo(cx - s * 0.06f, cy + s * 0.24f); lineTo(cx - s * 0.06f, cy - s * 0.32f); lineTo(cx + s * 0.34f, cy - s * 0.4f); lineTo(cx + s * 0.34f, cy + s * 0.16f) }, width = s * 0.08f) }
        GameIcon.SOUND -> { drawPath(Path().apply { moveTo(cx - s * 0.38f, cy - s * 0.12f); lineTo(cx - s * 0.2f, cy - s * 0.12f); lineTo(cx + s * 0.02f, cy - s * 0.32f); lineTo(cx + s * 0.02f, cy + s * 0.32f); lineTo(cx - s * 0.2f, cy + s * 0.12f); lineTo(cx - s * 0.38f, cy + s * 0.12f); close() }, fg); drawArc(fg, -50f, 100f, false, Offset(cx - s * 0.1f, cy - s * 0.22f), Size(s * 0.36f, s * 0.44f), style = Stroke(s * 0.07f, cap = StrokeCap.Round)); drawArc(fg, -50f, 100f, false, Offset(cx - s * 0.12f, cy - s * 0.38f), Size(s * 0.56f, s * 0.76f), style = Stroke(s * 0.07f, cap = StrokeCap.Round)) }
        GameIcon.VIBRATE -> { drawRoundRect(fg, Offset(cx - s * 0.16f, cy - s * 0.32f), Size(s * 0.32f, s * 0.64f), CornerRadius(s * 0.07f), style = Stroke(s * 0.08f)); for (sg in listOf(-1f, 1f)) stroke(Path().apply { moveTo(cx + sg * s * 0.3f, cy - s * 0.18f); lineTo(cx + sg * s * 0.4f, cy - s * 0.06f); lineTo(cx + sg * s * 0.3f, cy + s * 0.06f); lineTo(cx + sg * s * 0.4f, cy + s * 0.18f) }, width = s * 0.06f) }
        GameIcon.SPARKLE -> { drawPath(star(cx, cy, s * 0.42f, 0.28f), fg); drawPath(star(cx + s * 0.3f, cy - s * 0.3f, s * 0.12f, 0.3f), fg) }
        GameIcon.HAND -> { drawRoundRect(fg, Offset(cx - s * 0.08f, cy - s * 0.38f), Size(s * 0.16f, s * 0.5f), CornerRadius(s * 0.08f)); drawRoundRect(fg, Offset(cx - s * 0.26f, cy - s * 0.04f), Size(s * 0.52f, s * 0.42f), CornerRadius(s * 0.16f)); stroke(Path().apply { moveTo(cx - s * 0.42f, cy - s * 0.3f); lineTo(cx - s * 0.24f, cy - s * 0.3f); moveTo(cx + s * 0.24f, cy - s * 0.3f); lineTo(cx + s * 0.42f, cy - s * 0.3f) }, width = s * 0.06f) }
        GameIcon.DOC -> { drawRoundRect(fg, Offset(cx - s * 0.28f, cy - s * 0.38f), Size(s * 0.56f, s * 0.76f), CornerRadius(s * 0.08f)); for (k in 0 until 3) drawLine(GC.Purple, Offset(cx - s * 0.16f, cy - s * 0.18f + k * s * 0.17f), Offset(cx + s * 0.16f, cy - s * 0.18f + k * s * 0.17f), s * 0.06f, StrokeCap.Round) }
        GameIcon.SHIELD -> { val p = Path().apply { moveTo(cx, cy - s * 0.4f); lineTo(cx + s * 0.34f, cy - s * 0.26f); quadraticTo(cx + s * 0.32f, cy + s * 0.22f, cx, cy + s * 0.42f); quadraticTo(cx - s * 0.32f, cy + s * 0.22f, cx - s * 0.34f, cy - s * 0.26f); close() }; drawPath(p, fg); stroke(Path().apply { moveTo(cx - s * 0.14f, cy); lineTo(cx - s * 0.02f, cy + s * 0.12f); lineTo(cx + s * 0.16f, cy - s * 0.1f) }, GC.Purple, s * 0.07f) }
        GameIcon.HEART -> { val p = Path().apply { moveTo(cx, cy + s * 0.36f); cubicTo(cx - s * 0.5f, cy, cx - s * 0.3f, cy - s * 0.42f, cx, cy - s * 0.16f); cubicTo(cx + s * 0.3f, cy - s * 0.42f, cx + s * 0.5f, cy, cx, cy + s * 0.36f); close() }; drawPath(p, fg) }
        GameIcon.SHARE -> { val pts = listOf(Offset(cx + s * 0.24f, cy - s * 0.26f), Offset(cx - s * 0.24f, cy), Offset(cx + s * 0.24f, cy + s * 0.26f)); drawLine(fg, pts[0], pts[1], s * 0.07f); drawLine(fg, pts[1], pts[2], s * 0.07f); pts.forEach { drawCircle(fg, s * 0.11f, it) } }
        GameIcon.SHOP -> { outlined(Path().apply { moveTo(cx - s * 0.36f, cy - s * 0.12f); lineTo(cx + s * 0.36f, cy - s * 0.12f); lineTo(cx + s * 0.3f, cy + s * 0.4f); lineTo(cx - s * 0.3f, cy + s * 0.4f); close() }, Brush.verticalGradient(listOf(GC.PinkLight, GC.Pink))); drawArc(ink, 180f, 180f, false, Offset(cx - s * 0.18f, cy - s * 0.38f), Size(s * 0.36f, s * 0.5f), style = Stroke(s * 0.08f)); drawPath(star(cx, cy + s * 0.13f, s * 0.12f), GC.Gold) }
        GameIcon.WRENCH -> { rotate(-45f, Offset(cx, cy)) { drawRoundRect(ink, Offset(cx - s * 0.1f, cy - s * 0.2f), Size(s * 0.2f, s * 0.62f), CornerRadius(s * 0.08f)); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE9EEF7), Color(0xFFAEB8CC))), Offset(cx - s * 0.06f, cy - s * 0.16f), Size(s * 0.12f, s * 0.54f), CornerRadius(s * 0.05f)); drawCircle(ink, s * 0.22f, Offset(cx, cy - s * 0.26f)); drawCircle(Color(0xFFE9EEF7), s * 0.17f, Offset(cx, cy - s * 0.26f)); drawRect(ink, Offset(cx - s * 0.06f, cy - s * 0.5f), Size(s * 0.12f, s * 0.2f)) } }
        GameIcon.SWORDS -> { for (sg in listOf(-1f, 1f)) rotate(sg * 40f, Offset(cx, cy)) { drawRoundRect(ink, Offset(cx - s * 0.08f, cy - s * 0.46f), Size(s * 0.16f, s * 0.66f), CornerRadius(s * 0.06f)); drawRoundRect(Brush.verticalGradient(listOf(Color.White, Color(0xFFBFD0E8))), Offset(cx - s * 0.05f, cy - s * 0.43f), Size(s * 0.1f, s * 0.6f), CornerRadius(s * 0.04f)); drawRoundRect(GC.Gold, Offset(cx - s * 0.18f, cy + s * 0.14f), Size(s * 0.36f, s * 0.08f), CornerRadius(s * 0.04f)); drawRoundRect(GC.Purple, Offset(cx - s * 0.05f, cy + s * 0.2f), Size(s * 0.1f, s * 0.2f), CornerRadius(s * 0.04f)) } }
        GameIcon.PALETTE -> { val p = Path().apply { addOval(androidx.compose.ui.geometry.Rect(cx - s * 0.42f, cy - s * 0.34f, cx + s * 0.42f, cy + s * 0.36f)) }; outlined(p, Brush.verticalGradient(listOf(GC.Cream, GC.CreamDeep))); listOf(GC.Red to Offset(-0.18f, -0.14f), GC.Sky to Offset(0.06f, -0.2f), GC.Lime to Offset(0.24f, -0.02f), GC.Gold to Offset(-0.22f, 0.12f)).forEach { (c, o) -> drawCircle(c, s * 0.09f, Offset(cx + o.x * s, cy + o.y * s)) }; drawCircle(ink.copy(alpha = 0.3f), s * 0.07f, Offset(cx + s * 0.1f, cy + s * 0.18f)) }
        GameIcon.SCROLL -> { outlined(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(cx - s * 0.3f, cy - s * 0.38f, cx + s * 0.3f, cy + s * 0.38f, CornerRadius(s * 0.1f))) }, Brush.verticalGradient(listOf(GC.Cream, GC.CreamDeep))); stroke(Path().apply { moveTo(cx - s * 0.16f, cy - s * 0.06f); lineTo(cx - s * 0.04f, cy + s * 0.08f); lineTo(cx + s * 0.18f, cy - s * 0.18f) }, GC.Green, s * 0.09f); drawLine(GC.Purple.copy(alpha = 0.5f), Offset(cx - s * 0.16f, cy + s * 0.22f), Offset(cx + s * 0.16f, cy + s * 0.22f), s * 0.05f, StrokeCap.Round) }
        GameIcon.MAP -> { outlined(Path().apply { moveTo(cx - s * 0.4f, cy - s * 0.3f); lineTo(cx - s * 0.13f, cy - s * 0.38f); lineTo(cx + s * 0.13f, cy - s * 0.3f); lineTo(cx + s * 0.4f, cy - s * 0.38f); lineTo(cx + s * 0.4f, cy + s * 0.3f); lineTo(cx + s * 0.13f, cy + s * 0.38f); lineTo(cx - s * 0.13f, cy + s * 0.3f); lineTo(cx - s * 0.4f, cy + s * 0.38f); close() }, Brush.verticalGradient(listOf(Color(0xFFB8F0A0), Color(0xFF6CC85A)))); stroke(Path().apply { moveTo(cx - s * 0.26f, cy + s * 0.18f); quadraticTo(cx, cy - s * 0.3f, cx + s * 0.24f, cy - s * 0.1f) }, GC.Red, s * 0.05f); drawCircle(GC.Red, s * 0.07f, Offset(cx + s * 0.24f, cy - s * 0.12f)) }
        GameIcon.GIFT -> { drawRoundRect(ink, Offset(cx - s * 0.38f, cy - s * 0.12f), Size(s * 0.76f, s * 0.54f), CornerRadius(s * 0.08f)); drawRoundRect(Brush.verticalGradient(listOf(GC.PinkLight, GC.Pink)), Offset(cx - s * 0.34f, cy - s * 0.08f), Size(s * 0.68f, s * 0.46f), CornerRadius(s * 0.06f)); drawRect(GC.Gold, Offset(cx - s * 0.07f, cy - s * 0.1f), Size(s * 0.14f, s * 0.5f)); drawRoundRect(GC.Gold, Offset(cx - s * 0.42f, cy - s * 0.2f), Size(s * 0.84f, s * 0.14f), CornerRadius(s * 0.05f)); drawCircle(GC.Gold, s * 0.1f, Offset(cx - s * 0.12f, cy - s * 0.28f)); drawCircle(GC.Gold, s * 0.1f, Offset(cx + s * 0.12f, cy - s * 0.28f)) }
        GameIcon.WHEEL -> { val cols = listOf(GC.Red, GC.Gold, GC.Lime, GC.Sky, GC.Violet, GC.Pink); drawCircle(ink, s * 0.46f, Offset(cx, cy)); for (k in 0 until 6) drawArc(cols[k], k * 60f, 60f, true, Offset(cx - s * 0.41f, cy - s * 0.41f), Size(s * 0.82f, s * 0.82f)); drawCircle(Color.White, s * 0.1f, Offset(cx, cy)); drawPath(Path().apply { moveTo(cx - s * 0.08f, cy - s * 0.5f); lineTo(cx + s * 0.08f, cy - s * 0.5f); lineTo(cx, cy - s * 0.32f); close() }, Color.White) }
        GameIcon.CHEST -> { drawRoundRect(ink, Offset(cx - s * 0.4f, cy - s * 0.26f), Size(s * 0.8f, s * 0.64f), CornerRadius(s * 0.12f)); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF9B6BFF), Color(0xFF5A2BB0))), Offset(cx - s * 0.36f, cy - s * 0.22f), Size(s * 0.72f, s * 0.56f), CornerRadius(s * 0.1f)); drawRect(GC.Gold, Offset(cx - s * 0.36f, cy - s * 0.02f), Size(s * 0.72f, s * 0.08f)); drawRoundRect(GC.Gold, Offset(cx - s * 0.1f, cy - s * 0.08f), Size(s * 0.2f, s * 0.22f), CornerRadius(s * 0.04f)); drawCircle(GC.Mint, s * 0.05f, Offset(cx, cy + s * 0.03f)) }
        GameIcon.BOLT -> drawPath(Path().apply { moveTo(cx + s * 0.06f, cy - s * 0.44f); lineTo(cx - s * 0.26f, cy + s * 0.06f); lineTo(cx - s * 0.02f, cy + s * 0.06f); lineTo(cx - s * 0.1f, cy + s * 0.44f); lineTo(cx + s * 0.26f, cy - s * 0.08f); lineTo(cx + s * 0.02f, cy - s * 0.08f); close() }, fg)
        GameIcon.CHECK -> stroke(Path().apply { moveTo(cx - s * 0.28f, cy); lineTo(cx - s * 0.06f, cy + s * 0.22f); lineTo(cx + s * 0.3f, cy - s * 0.22f) }, width = s * 0.15f)
        GameIcon.VIDEO -> { drawRoundRect(fg, Offset(cx - s * 0.4f, cy - s * 0.24f), Size(s * 0.56f, s * 0.48f), CornerRadius(s * 0.1f)); drawPath(Path().apply { moveTo(cx + s * 0.18f, cy - s * 0.04f); lineTo(cx + s * 0.42f, cy - s * 0.2f); lineTo(cx + s * 0.42f, cy + s * 0.2f); lineTo(cx + s * 0.18f, cy + s * 0.04f); close() }, fg) }
        GameIcon.INFO -> { drawCircle(fg, s * 0.42f, Offset(cx, cy), style = Stroke(s * 0.08f)); drawLine(fg, Offset(cx, cy - s * 0.02f), Offset(cx, cy + s * 0.22f), s * 0.1f, StrokeCap.Round); drawCircle(fg, s * 0.06f, Offset(cx, cy - s * 0.2f)) }
        GameIcon.PLUS -> stroke(Path().apply { moveTo(cx, cy - s * 0.28f); lineTo(cx, cy + s * 0.28f); moveTo(cx - s * 0.28f, cy); lineTo(cx + s * 0.28f, cy) }, width = s * 0.16f)
        GameIcon.MINUS -> stroke(Path().apply { moveTo(cx - s * 0.28f, cy); lineTo(cx + s * 0.28f, cy) }, width = s * 0.16f)
        GameIcon.TROPHY -> { outlined(Path().apply { moveTo(cx - s * 0.3f, cy - s * 0.38f); lineTo(cx + s * 0.3f, cy - s * 0.38f); quadraticTo(cx + s * 0.3f, cy + s * 0.1f, cx, cy + s * 0.12f); quadraticTo(cx - s * 0.3f, cy + s * 0.1f, cx - s * 0.3f, cy - s * 0.38f); close() }, Brush.verticalGradient(listOf(Color(0xFFFFF09A), GC.GoldDeep))); drawRect(GC.GoldDeep, Offset(cx - s * 0.06f, cy + s * 0.1f), Size(s * 0.12f, s * 0.18f)); drawRoundRect(GC.Purple, Offset(cx - s * 0.22f, cy + s * 0.26f), Size(s * 0.44f, s * 0.14f), CornerRadius(s * 0.04f)) }
        GameIcon.CALENDAR -> { drawRoundRect(ink, Offset(cx - s * 0.38f, cy - s * 0.32f), Size(s * 0.76f, s * 0.7f), CornerRadius(s * 0.1f)); drawRoundRect(Color.White, Offset(cx - s * 0.34f, cy - s * 0.14f), Size(s * 0.68f, s * 0.48f), CornerRadius(s * 0.07f)); drawRoundRect(GC.Red, Offset(cx - s * 0.34f, cy - s * 0.28f), Size(s * 0.68f, s * 0.16f), CornerRadius(s * 0.05f)); drawPath(star(cx, cy + s * 0.1f, s * 0.16f), GC.Gold) }
        GameIcon.BELL -> {
            val bell = Path().apply {
                moveTo(cx - s * 0.36f, cy + s * 0.2f)
                cubicTo(cx - s * 0.24f, cy + s * 0.08f, cx - s * 0.28f, cy - s * 0.32f, cx, cy - s * 0.32f)
                cubicTo(cx + s * 0.28f, cy - s * 0.32f, cx + s * 0.24f, cy + s * 0.08f, cx + s * 0.36f, cy + s * 0.2f)
                close()
            }
            drawCircle(ink, s * 0.1f, Offset(cx, cy + s * 0.28f))
            drawCircle(GC.GoldDeep, s * 0.065f, Offset(cx, cy + s * 0.28f))
            outlined(bell, Brush.verticalGradient(listOf(GC.Gold, GC.GoldDeep), cy - s * 0.32f, cy + s * 0.2f))
            drawCircle(ink, s * 0.06f, Offset(cx, cy - s * 0.36f))
        }
    }
}
