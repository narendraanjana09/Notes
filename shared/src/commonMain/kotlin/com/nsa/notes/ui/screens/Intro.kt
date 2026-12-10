package com.nsa.notes.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nsa.notes.ui.N
import com.nsa.notes.ui.T
import com.nsa.notes.ui.style
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateFloat
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

private val Out5 = com.nsa.notes.ui.Out5

/** Draws the placeholder brand mark: an orange squircle holding a folded-corner page with a check and two lines. */
@Composable
fun BrandMark(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = size.width
        val r = s * 0.30f
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFF9A55), Color(0xFFED6A23), Color(0xFFD9511A)), Offset.Zero, Offset(s, s)), cornerRadius = CornerRadius(r))
        // soft top highlight
        drawRoundRect(Brush.verticalGradient(listOf(Color(0x33FFFFFF), Color(0x00FFFFFF)), endY = s * 0.55f), cornerRadius = CornerRadius(r))
        rotate(-7f, Offset(s / 2, s / 2)) { page(s) }
    }
}

private fun DrawScope.page(s: Float) {
    val x = s * 0.27f; val y = s * 0.20f; val w = s * 0.46f; val h = s * 0.58f; val fold = s * 0.14f
    val p = Path().apply {
        moveTo(x + s * 0.06f, y); lineTo(x + w - fold, y); lineTo(x + w, y + fold); lineTo(x + w, y + h - s * 0.06f)
        quadraticTo(x + w, y + h, x + w - s * 0.06f, y + h); lineTo(x + s * 0.06f, y + h); quadraticTo(x, y + h, x, y + h - s * 0.06f)
        lineTo(x, y + s * 0.06f); quadraticTo(x, y, x + s * 0.06f, y); close()
    }
    drawPath(p, Color(0xFFFFF8F0))
    val f = Path().apply { moveTo(x + w - fold, y); lineTo(x + w - fold, y + fold); lineTo(x + w, y + fold); close() }
    drawPath(f, Color(0xFFFFD9BC))
    val line = Color(0xFFF2B98F)
    val st = s * 0.035f
    drawLine(line, Offset(x + w * 0.18f, y + h * 0.62f), Offset(x + w * 0.82f, y + h * 0.62f), st, StrokeCap.Round)
    drawLine(line, Offset(x + w * 0.18f, y + h * 0.80f), Offset(x + w * 0.58f, y + h * 0.80f), st, StrokeCap.Round)
    val chk = Path().apply { moveTo(x + w * 0.20f, y + h * 0.36f); lineTo(x + w * 0.38f, y + h * 0.50f); lineTo(x + w * 0.72f, y + h * 0.22f) }
    drawPath(chk, Color(0xFFED6A23), style = Stroke(s * 0.055f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/**
 * Brand splash shown on every cold start: the logo springs in over a soft glow, the wordmark rises under it,
 * then [onDone] hands over to onboarding or home.
 */
@Composable
fun IntroScreen(onDone: () -> Unit) {
    val c = N.c
    val logo = remember { Animatable(0f) }
    val tilt = remember { Animatable(-14f) }
    val glow = remember { Animatable(0f) }
    val word = remember { Animatable(0f) }
    val credit1 = remember { Animatable(0f) }
    val credit2 = remember { Animatable(0f) }
    val credit3 = remember { Animatable(0f) }
    val fw = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        coroutineScope {
            launch { logo.animateTo(1f, spring(dampingRatio = 0.52f, stiffness = 170f)) }
            launch { tilt.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 120f)) }
            launch { glow.animateTo(1f, tween(1100, easing = Out5)) }
            launch { delay(420); word.animateTo(1f, tween(650, easing = Out5)) }
            launch { delay(450); credit1.animateTo(1f, tween(500, easing = Out5)) }
            launch { delay(600); credit2.animateTo(1f, tween(500, easing = Out5)) }
            launch { delay(750); credit3.animateTo(1f, tween(500, easing = Out5)) }
            launch { delay(800); fw.animateTo(1f, tween(2600, easing = androidx.compose.animation.core.LinearEasing)) }
        }
        delay(500)
        exit.animateTo(1f, tween(260))
        onDone()
    }
    Box(
        Modifier.fillMaxSize().background(
            if (c.dark) Brush.verticalGradient(listOf(Color(0xFF241309), Color(0xFF3A2112)))
            else Brush.verticalGradient(listOf(Color(0xFFFFF3E6), Color(0xFFFFE0C7), Color(0xFFFFD2AE))),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(420.dp).graphicsLayer { alpha = glow.value * (1f - exit.value); scaleX = 0.6f + 0.4f * glow.value; scaleY = 0.6f + 0.4f * glow.value }
                .background(Brush.radialGradient(listOf(Color(0x66FFB074), Color(0x00FFB074))), CircleShape),
        )
        Column(Modifier.graphicsLayer { alpha = 1f - exit.value; scaleX = 1f + 0.06f * exit.value; scaleY = 1f + 0.06f * exit.value }, horizontalAlignment = Alignment.CenterHorizontally) {
            BrandMark(Modifier.size(112.dp).graphicsLayer { scaleX = logo.value; scaleY = logo.value; rotationZ = tilt.value; alpha = (logo.value * 2f).coerceIn(0f, 1f) })
            T("Notes", 40f, FontWeight.ExtraBold, c.ink, Modifier.padding(top = 26.dp).graphicsLayer { alpha = word.value; translationY = (1f - word.value) * 22f }, letterSpacing = -1f, family = N.t.poppins)
        }
        Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - exit.value }) { fireworks(fw.value) }
        androidx.compose.foundation.layout.Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 44.dp + com.nsa.notes.ui.navBottom()).graphicsLayer { alpha = 1f - exit.value },
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            val m = { a: Animatable<Float, *> -> Modifier.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 16f } }
            T("Design", 13f, FontWeight.Medium, c.muted, m(credit1), letterSpacing = 0.6f, family = N.t.poppins)
            T("by", 13f, FontWeight.Medium, c.muted, m(credit2), letterSpacing = 0.6f, family = N.t.poppins)
            val shine = remember { Animatable(0f) }
            LaunchedEffect(Unit) { delay(1500); shine.animateTo(1f, tween(1400, easing = androidx.compose.animation.core.LinearEasing)) }
            val p = shine.value
            val base = if (c.dark) c.peach else Color(0xFFB9560F)
            val x = -160f + 520f * p
            androidx.compose.foundation.text.BasicText(
                "Nikita Aanjna",
                m(credit3),
                style = style(N.t.poppins, 14f, FontWeight.SemiBold, base, 0.4f).copy(
                    brush = Brush.linearGradient(listOf(base, base, Color(0xFFFFD9A8), Color(0xFFFFFFFF), Color(0xFFFFD9A8), base, base), Offset(x, 0f), Offset(x + 140f, 40f)),
                ),
            )
        }
    }
}



private val FireColors = listOf(Color(0xFFED6A23), Color(0xFFFFB074), Color(0xFFF2B93B), Color(0xFFD9511A))

/** Three small staggered bursts near the bottom of the screen; [t] runs 0..1 over the whole show. */
private fun DrawScope.fireworks(t: Float) {
    if (t <= 0f) return
    val bursts = listOf(Triple(0.2f, 0.85f, 0f), Triple(0.8f, 0.87f, 0.22f), Triple(0.5f, 0.8f, 0.45f))
    bursts.forEachIndexed { bi, (fx, fy, start) ->
        val local = ((t - start) / 0.45f).coerceIn(0f, 1f)
        if (local <= 0f || local >= 1f) return@forEachIndexed
        val e = 1f - (1f - local) * (1f - local) * (1f - local)
        val cx = size.width * fx; val cy = size.height * fy
        val n = 14
        for (i in 0 until n) {
            val a = (i.toFloat() / n) * 6.2831855f + bi * 0.3f
            val reach = (if (i % 2 == 0) 40.dp else 26.dp).toPx() * e
            val from = reach * 0.45f
            val col = FireColors[(i + bi) % FireColors.size].copy(alpha = (1f - local) * 0.95f)
            val dx = kotlin.math.cos(a); val dy = kotlin.math.sin(a)
            drawLine(col, Offset(cx + dx * from, cy + dy * from), Offset(cx + dx * reach, cy + dy * reach), 1.8.dp.toPx(), StrokeCap.Round)
            drawCircle(col, 1.4.dp.toPx() * (1f - local * 0.5f), Offset(cx + dx * (reach + 6.dp.toPx() * e), cy + dy * (reach + 6.dp.toPx() * e + 8.dp.toPx() * local)))
        }
    }
}
