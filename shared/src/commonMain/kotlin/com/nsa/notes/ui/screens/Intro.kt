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
    val exit = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        coroutineScope {
            launch { logo.animateTo(1f, spring(dampingRatio = 0.52f, stiffness = 170f)) }
            launch { tilt.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 120f)) }
            launch { glow.animateTo(1f, tween(1100, easing = Out5)) }
            launch { delay(420); word.animateTo(1f, tween(650, easing = Out5)) }
            launch { delay(120); credit1.animateTo(1f, tween(450, easing = Out5)) }
            launch { delay(220); credit2.animateTo(1f, tween(450, easing = Out5)) }
            launch { delay(320); credit3.animateTo(1f, tween(450, easing = Out5)) }
        }
        delay(500)
        exit.animateTo(1f, tween(260))
        onDone()
    }
    Box(
        Modifier.fillMaxSize().background(
            if (c.dark) Brush.verticalGradient(0f to Color(0xFF120A05), 0.45f to Color(0xFF2E170B), 0.75f to Color(0xFF4A2410), 1f to Color(0xFF1A0E07))
            else Brush.verticalGradient(listOf(Color(0xFFFFF3E6), Color(0xFFFFE0C7), Color(0xFFFFD2AE))),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(420.dp).graphicsLayer { alpha = glow.value * (1f - exit.value); scaleX = 0.6f + 0.4f * glow.value; scaleY = 0.6f + 0.4f * glow.value }
                .background(Brush.radialGradient(listOf(if (c.dark) Color(0x80FF7A33) else Color(0x66FFB074), Color(0x00FFB074))), CircleShape),
        )
        Column(Modifier.graphicsLayer { alpha = 1f - exit.value; scaleX = 1f + 0.06f * exit.value; scaleY = 1f + 0.06f * exit.value }, horizontalAlignment = Alignment.CenterHorizontally) {
            BrandMark(Modifier.size(112.dp).graphicsLayer { scaleX = logo.value; scaleY = logo.value; rotationZ = tilt.value; alpha = (logo.value * 2f).coerceIn(0f, 1f) })
            T("Notes", 40f, FontWeight.ExtraBold, c.ink, Modifier.padding(top = 26.dp).graphicsLayer { alpha = word.value; translationY = (1f - word.value) * 22f }, letterSpacing = -1f, family = N.t.poppins)
        }
        androidx.compose.foundation.layout.Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 44.dp + com.nsa.notes.ui.navBottom()).graphicsLayer { alpha = 1f - exit.value },
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            val m = { a: Animatable<Float, *> -> Modifier.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 16f } }
            T("Designed", 13f, FontWeight.Medium, if (c.dark) Color(0xFFD3B9A6) else c.muted, m(credit1), letterSpacing = 0.6f, family = N.t.poppins)
            T("by", 13f, FontWeight.Medium, if (c.dark) Color(0xFFD3B9A6) else c.muted, m(credit2), letterSpacing = 0.6f, family = N.t.poppins)
            val shine = remember { Animatable(0f) }
            LaunchedEffect(Unit) { delay(500); shine.animateTo(1f, tween(800, easing = androidx.compose.animation.core.LinearEasing)) }
            val p = shine.value
            val base = if (c.dark) Color(0xFFFFB98A) else Color(0xFFB9560F)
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
