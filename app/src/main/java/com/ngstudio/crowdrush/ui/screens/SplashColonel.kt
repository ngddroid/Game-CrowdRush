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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
// He stands alone in the centre: pops in with a bounce under slowly turning gold rays, breathes and
// sways, says "Form up, Legion!", then lunges with a glinting sabre and shouts "CHARGE!" as loading
// finishes.
// =====================================================================================================

/** Width / height of art_colonel.webp. */
private const val COLONEL_ASPECT = 665f / 760f
/** Where the cap sits in the art (share of width), for the bubble tail. */
private const val CAP_X = 0.3f
/** Room above him for the speech bubble. */
private val BUBBLE_ZONE = 62.dp
/** Bubble start padding to the tip of its tail (see [ColonelShout]). */
private val TAIL_X = 40.dp
/** Loading progress from which he shouts the charge. */
private const val CHARGE_AT = 0.6f

/** The splash hero, centred in [modifier]. [charge] is the loading progress (0..1). */
@Composable
fun ColonelSplash(charge: Float, modifier: Modifier) {
    val svc = LocalServices.current
    val loop = rememberInfiniteTransition(label = "colonel")
    val t by loop.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "t")
    val rays by loop.animateFloat(0f, 360f, infiniteRepeatable(tween(16000, easing = LinearEasing)), label = "rays")
    val enter = remember { Animatable(0f) }
    val lunge = remember { Animatable(0f) }
    val charging = charge >= CHARGE_AT
    LaunchedEffect(Unit) { delay(150); enter.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 160f)) }
    LaunchedEffect(charging) {
        if (!charging) return@LaunchedEffect
        svc.sounds.play("go_horn", 0.8f)
        svc.haptics.play(1)
        lunge.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 300f))
    }
    val line = when { enter.value < 0.7f -> null; !charging -> "Form up, Legion!"; else -> "CHARGE!" }

    BoxWithConstraints(modifier) {
        val heroH = maxHeight - BUBBLE_ZONE
        val heroW = heroH * COLONEL_ASPECT
        val heroLeft = (maxWidth - heroW) / 2
        // gold rays and aura behind him, brighter on the charge
        Canvas(Modifier.align(Alignment.BottomCenter).size(maxWidth, heroH).graphicsLayer { alpha = enter.value.coerceIn(0f, 1f) }) {
            val c = Offset(size.width / 2f, size.height * 0.48f)
            val r = size.height * 0.62f
            val boost = lunge.value
            rotate(rays + boost * 20f, c) {
                for (k in 0 until 12) {
                    val a0 = (k * PI / 6).toFloat(); val half = 0.11f
                    val ray = Path().apply {
                        moveTo(c.x, c.y)
                        lineTo(c.x + cos(a0 - half) * r, c.y + sin(a0 - half) * r)
                        lineTo(c.x + cos(a0 + half) * r, c.y + sin(a0 + half) * r)
                        close()
                    }
                    drawPath(ray, Brush.radialGradient(listOf(GC.Gold.copy(alpha = 0.22f + 0.18f * boost), Color.Transparent), c, r))
                }
            }
            val glow = 0.3f + (0.15f + 0.1f * sin(t * 3f)) * boost
            drawCircle(Brush.radialGradient(listOf(GC.Gold.copy(alpha = glow), Color.Transparent), c, r * 0.75f), r * 0.75f, c)
            drawOval(Color.Black.copy(alpha = 0.4f), Offset(c.x - heroW.toPx() * 0.36f, size.height * 0.95f), Size(heroW.toPx() * 0.72f, size.height * 0.06f))
        }
        Box(
            Modifier.align(Alignment.BottomCenter).size(heroW, heroH)
                .graphicsLayer {
                    val e = enter.value; val l = lunge.value
                    val breathe = 1f + 0.012f * sin(t * 2f)
                    // pops up from his boots with a bounce; on the charge he lunges and leans into the sabre
                    alpha = e.coerceIn(0f, 1f)
                    translationY = (1f - e) * 40.dp.toPx()
                    translationX = l * 8.dp.toPx()
                    rotationZ = sin(t) * 1.2f - l * 4f
                    scaleX = (0.55f + 0.45f * e) * (1f + 0.05f * l)
                    scaleY = scaleX * breathe
                    transformOrigin = TransformOrigin(0.45f, 0.99f)
                },
        ) {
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
        // speech bubble above his cap, tail pointing down at it
        if (line != null) ColonelShout(
            line,
            Modifier.align(Alignment.TopStart).offset(x = (heroLeft + heroW * CAP_X - TAIL_X).coerceAtLeast(0.dp))
                .height(BUBBLE_ZONE + heroH * 0.04f),
        )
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
