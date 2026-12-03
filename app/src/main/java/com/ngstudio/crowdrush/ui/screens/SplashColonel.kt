package com.ngstudio.crowdrush.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ngstudio.crowdrush.R
import com.ngstudio.crowdrush.app.LocalServices
import com.ngstudio.crowdrush.ui.kit.GameText
import com.ngstudio.crowdrush.ui.theme.GC
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// =====================================================================================================
// The Colonel on the splash screen (art: res/drawable-nodpi/art_colonel.webp, 665x760, transparent).
// He leads your legion from the front-left of the Army clash: slides in, breathes and sways, says
// "Form up, Legion!", then lunges with a glinting sabre and shouts "CHARGE!" as loading finishes.
// =====================================================================================================

/** Width / height of art_colonel.webp. */
private const val COLONEL_ASPECT = 665f / 760f
/** Colonel height as a share of the clash area. */
private const val COLONEL_HEIGHT = 0.62f
/** Loading progress from which he shouts the charge. */
private const val CHARGE_AT = 0.6f

/**
 * Overlay for the Army clash box: place it with `Modifier.matchParentSize()` above the armies and below the VS badge.
 * [charge] is the loading progress (0..1) that also drives the armies.
 */
@Composable
fun ColonelHero(charge: Float, modifier: Modifier) {
    val svc = LocalServices.current
    val loop = rememberInfiniteTransition(label = "colonel")
    val t by loop.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "t")
    val slide = remember { Animatable(0f) }
    val lunge = remember { Animatable(0f) }
    val charging = charge >= CHARGE_AT
    LaunchedEffect(Unit) { delay(200); slide.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 170f)) }
    LaunchedEffect(charging) {
        if (!charging) return@LaunchedEffect
        svc.sounds.play("go_horn", 0.8f)
        svc.haptics.play(1)
        lunge.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 300f))
    }
    val line = when { slide.value < 0.6f -> null; !charging -> "Form up, Legion!"; else -> "CHARGE!" }

    BoxWithConstraints(modifier) {
        val heroH = maxHeight * COLONEL_HEIGHT
        val heroW = heroH * COLONEL_ASPECT
        Box(
            Modifier.align(Alignment.BottomStart).padding(start = 2.dp, bottom = 2.dp).size(heroW, heroH)
                .graphicsLayer {
                    val l = lunge.value
                    val breathe = 1f + 0.012f * sin(t * 2f)
                    // slides in from the left; on the charge he lunges forward and leans into the sabre
                    translationX = (1f - slide.value) * -heroW.toPx() * 1.2f + l * 8.dp.toPx()
                    rotationZ = sin(t) * 1.2f - l * 4f
                    scaleX = 1f + 0.05f * l
                    scaleY = scaleX * breathe
                    transformOrigin = TransformOrigin(0.45f, 0.99f)
                },
        ) {
            // gold aura (brighter on the charge) and the ground shadow
            Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
                val w = size.width; val h = size.height
                val glow = 0.22f + (0.18f + 0.1f * sin(t * 3f)) * lunge.value
                drawCircle(Brush.radialGradient(listOf(GC.Gold.copy(alpha = glow), Color.Transparent), Offset(w * 0.45f, h * 0.5f), w * 0.65f), w * 0.65f, Offset(w * 0.45f, h * 0.5f))
                drawOval(Color.Black.copy(alpha = 0.35f), Offset(w * 0.12f, h * 0.94f), Size(w * 0.68f, h * 0.07f))
            }
            Image(painterResource(R.drawable.art_colonel), "Colonel", Modifier.fillMaxWidth().fillMaxHeight(), contentScale = ContentScale.Fit)
            // a star glint on the sabre tip once he shouts the charge
            if (lunge.value > 0.05f) Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
                val tip = Offset(size.width * 0.975f, size.height * 0.02f)
                val r = size.width * 0.11f * lunge.value * (0.8f + 0.2f * sin(t * 8f))
                drawCircle(Color.White.copy(alpha = 0.35f * lunge.value), r * 0.6f, tip)
                rotate(t * 57.3f, tip) {
                    for (k in 0 until 4) {
                        val a = k * (PI / 2).toFloat()
                        val len = if (k % 2 == 0) r else r * 0.6f
                        drawLine(Color.White, tip, Offset(tip.x + cos(a) * len, tip.y + sin(a) * len), size.width * 0.012f, StrokeCap.Round)
                    }
                }
            }
        }
        // speech bubble just above his cap
        if (line != null) ColonelShout(line, Modifier.align(Alignment.TopStart).fillMaxWidth(0.62f).fillMaxHeight(1f - COLONEL_HEIGHT + 0.01f))
    }
}

/** The Colonel's speech bubble, bottom-anchored with its tail pointing down at him; pops in on every new [line]. */
@Composable
private fun ColonelShout(line: String, modifier: Modifier) {
    val pop = remember(line) { Animatable(0.3f) }
    LaunchedEffect(line) { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 420f)) }
    val loud = line == "CHARGE!"
    val shape = RoundedCornerShape(14.dp)
    val bg = Color(0xF00A0E1C)
    Column(modifier.padding(start = 6.dp), verticalArrangement = Arrangement.Bottom) {
        Column(
            Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; transformOrigin = TransformOrigin(0.15f, 1f) }
                .background(bg, shape).border(2.dp, GC.Gold, shape).padding(horizontal = 11.dp, vertical = 4.dp),
        ) {
            GameText("COLONEL", 10.sp, color = GC.Gold, align = TextAlign.Start, maxLines = 1)
            GameText(line, if (loud) 26.sp else 16.sp, color = if (loud) GC.Gold else Color.White, outlineWidth = 2.dp, align = TextAlign.Start, maxLines = 1)
        }
        Canvas(Modifier.padding(start = 30.dp).size(18.dp, 12.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }) {
            val tail = Path().apply { moveTo(0f, -2f); lineTo(size.width, -2f); lineTo(size.width * 0.25f, size.height); close() }
            drawPath(tail, bg)
            drawLine(GC.Gold, Offset(0f, 0f), Offset(size.width * 0.25f, size.height), 2.dp.toPx())
            drawLine(GC.Gold, Offset(size.width, 0f), Offset(size.width * 0.25f, size.height), 2.dp.toPx())
        }
    }
}
