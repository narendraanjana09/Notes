package com.nsa.notes.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nsa.notes.ui.Backdrop
import com.nsa.notes.ui.Display
import com.nsa.notes.ui.Ico
import com.nsa.notes.ui.IconButton
import com.nsa.notes.ui.N
import com.nsa.notes.ui.OutlineButton
import com.nsa.notes.ui.SpringyOut
import com.nsa.notes.ui.SvgIcon
import com.nsa.notes.ui.SvgImage
import com.nsa.notes.ui.T
import com.nsa.notes.ui.fadeUp
import com.nsa.notes.ui.pressable
import com.nsa.notes.ui.safeTop
import com.nsa.notes.ui.softShadow
import kotlinx.coroutines.delay

private val Ink = Color(0xFF2B1A10)
private val Cream = Color(0xFFFFF8F0)
private val Orange = Color(0xFFED6A23)
private val HeroGradientDark = Brush.verticalGradient(
    0f to Color(0xFF4A2A18), 0.34f to Color(0xFF8A4620), 0.58f to Color(0xFFB4501C), 0.78f to Color(0xFF3F1F0E), 1f to Color(0xFF140B05),
)
private val HeroGradient = Brush.verticalGradient(
    0f to Color(0xFFFFD2A8), 0.34f to Color(0xFFF5A465), 0.58f to Color(0xFFED6A23), 0.78f to Color(0xFF7A3A14), 1f to Color(0xFF241309),
)

/** Full-bleed warm gradient with drifting blobs shared by both onboarding pages. */
@Composable
private fun HeroBackground(blobsFlipped: Boolean, content: @Composable BoxScopeStage.() -> Unit) {
    val drift = rememberInfiniteTransition(label = "drift")
    val a by drift.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = FastOutSlowInEasing), RepeatMode.Reverse), "a")
    val b by drift.animateFloat(0f, 1f, infiniteRepeatable(tween(12000, easing = FastOutSlowInEasing), RepeatMode.Reverse), "b")
    val heroDark = N.c.dark
    Box(Modifier.fillMaxSize().background(if (heroDark) HeroGradientDark else HeroGradient)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = maxWidth; val h = maxHeight
            val (il, ir) = com.nsa.notes.ui.sideInsets()
            val avail = w - il - ir
            val stageW = minOf(avail, 480.dp)
            val left = il + (avail - stageW) / 2
            // Drifting blurred blobs
            val b1x = if (blobsFlipped) w - 130.dp else (-40).dp
            val b2x = if (blobsFlipped) (-40).dp else w - 170.dp
            Box(Modifier.offset(b1x + 18.dp * a, 70.dp - 22.dp * a).size(170.dp).background(Brush.radialGradient(listOf(if (heroDark) Color(0x33FFC9A0) else Color(0x66FFFFFF), Color(0x00FFFFFF))), CircleShape))
            Box(Modifier.offset(b2x - 18.dp * b, 340.dp + 22.dp * b).size(200.dp).background(Brush.radialGradient(listOf(if (heroDark) Color(0x40FF9A55) else Color(0x70FFE2BE), Color(0x00FFE2BE))), CircleShape))
            // Dark fade into the bottom text block
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(520.dp).background(Brush.verticalGradient(0f to (if (heroDark) Color(0x00140B05) else Color(0x00241309)), 0.6f to (if (heroDark) Color(0xFF140B05) else Color(0xFF241309)))))
            // Content stage: design is 390 wide; wider screens centre it
            Box(Modifier.offset(left, 0.dp).width(stageW).fillMaxSize()) { BoxScopeStage(this, stageW, h).content() }
        }
    }
}

/** Fades a group of overlapping cards as ONE layer so they never show through each other while appearing. */
@Composable
private fun GroupFade(delayMs: Int, durationMs: Int, content: @Composable () -> Unit) {
    val g = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(delayMs.toLong()); g.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing)) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = g.value; compositingStrategy = CompositingStrategy.Offscreen }) { content() }
}

/** Like fadeUp but turns opaque almost immediately, so a card never looks see-through against the card behind it. */
@Composable
private fun Modifier.riseIn(delayMs: Int, durationMs: Int, distance: Dp = 60.dp, quick: Boolean = true): Modifier {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(delayMs.toLong()); p.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing)) }
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { distance.toPx() }
    return this.graphicsLayer {
        alpha = if (quick) (p.value * 5f).coerceAtMost(1f) else p.value; translationY = (1f - p.value) * px
        compositingStrategy = CompositingStrategy.ModulateAlpha // keeps the card's soft shadow from being cut to a rectangle
    }
}

/**
 * Soft drop shadow drawn as stacked rounded rects. Unlike Modifier.shadow it follows the card's rounded
 * shape exactly and fades cleanly with the card, so no rectangular box can show while a card animates in.
 */
private fun Modifier.glow(radius: Dp, spread: Dp): Modifier = drawBehind {
    val steps = 20
    for (i in steps downTo 1) {
        val grow = spread.toPx() * i / steps
        drawRoundRect(
            Color(0xFF3C1400).copy(alpha = 0.024f * (1f - i / (steps + 1f))),
            topLeft = Offset(-grow, -grow * 0.55f + spread.toPx() * 0.35f),
            size = androidx.compose.ui.geometry.Size(size.width + grow * 2, size.height + grow * 1.5f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius.toPx() + grow),
        )
    }
}

class BoxScopeStage(val box: androidx.compose.foundation.layout.BoxScope, val width: Dp, val height: Dp)

@Composable
private fun DotsIndicator(active: Int, count: Int = 2) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val w by androidx.compose.animation.core.animateDpAsState(if (i == active) 28.dp else 8.dp, tween(300, easing = SpringyOut), label = "dot")
            Box(Modifier.width(w).height(8.dp).clip(RoundedCornerShape(4.dp)).background(if (i == active) Cream else Color(0x59FFF8F0)))
        }
    }
}

/** Onboarding page 1: "Every idea starts with a note". */
@Composable
fun SplashScreen(onNext: () -> Unit, onSkip: () -> Unit) {
    HeroBackground(blobsFlipped = false) {
        with(box) {
            // Skip
            // Skip lines up with the content column (max 480dp) instead of the far screen edge on wide windows.
            Box(Modifier.align(Alignment.TopCenter).widthIn(max = 480.dp).fillMaxWidth()) {
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = (-14).dp, y = safeTop(28.dp)).defaultMinSize(72.dp, 44.dp)
                    .clip(RoundedCornerShape(22.dp)).background(if (N.c.dark) Color(0x33FFE9D6) else Color(0x99FFF8F0)).pressable(onClick = onSkip).padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center,
            ) { T("Skip", 15f, FontWeight.Bold, if (N.c.dark) Color(0xFFFFE9D6) else Ink) }
            }

            val dy = ((height - 844.dp) * 0.45f).coerceAtLeast(0.dp)
            // Back card (blurred, tilted)
            // Short windows (landscape / half-open foldables): shrink the card group so it never sits on the heading.
            val fit = ((height - 340.dp - com.nsa.notes.ui.navBottom()) / (98.dp + dy + 350.dp)).coerceIn(0.5f, 1f)
            Box(Modifier.fillMaxSize().graphicsLayer { scaleX = fit; scaleY = fit; transformOrigin = TransformOrigin(0.5f, 0f) }) {
            GroupFade(150, 700) {
                TiltedCard((width - 226.dp).coerceIn(40.dp, 180.dp), 130.dp + dy, 210.dp, 280.dp, 11f, Color(0xFFFFE3CB).copy(alpha = 0.75f), 30.dp, Modifier.blur(3.dp))
                FloatingNoteCard(Modifier.offset(62.dp, 98.dp + dy))
            }
            }
            BottomCopy(
                title = "Every idea starts\nwith a note", body = "Write it down in seconds and pin what matters, so nothing slips away.", width = width,
                modifier = Modifier.align(Alignment.BottomStart),
            ) {
                Row(Modifier.fillMaxWidth().padding(top = 28.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    DotsIndicator(0)
                    Box(
                        Modifier.size(68.dp).clip(CircleShape).background(Orange).pressable(onClick = onNext),
                        contentAlignment = Alignment.Center,
                    ) { SvgIcon(Ico.ArrowRight, size = 26.dp, tint = Color.White, strokeWidth = 2.6f) }
                }
            }
        }
    }
}

@Composable
private fun BottomCopy(title: String, body: String, width: Dp, modifier: Modifier, extraTop: Dp = 0.dp, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, bottom = 40.dp + com.nsa.notes.ui.navBottom())) {
        Display(title, 38f, Cream, Modifier.fadeUp(200, 700), lineHeight = 1.08f)
        T(body, 15f, FontWeight.SemiBold, Color(0xE0FFF8F0), Modifier.padding(top = 12.dp).widthIn(max = 320.dp).fadeUp(350, 700), lineHeight = 1.5f)
        content()
    }
}

/** The tilted sample note whose lines "type themselves" in. */
@Composable
private fun FloatingNoteCard(modifier: Modifier) {
    val sway = rememberInfiniteTransition(label = "sway")
    val t by sway.animateFloat(0f, 1f, infiniteRepeatable(tween(4400, delayMillis = 1300, easing = FastOutSlowInEasing), RepeatMode.Reverse), "t")
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(250); rise.animateTo(1f, tween(1000, easing = SpringyOut)) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    Box(
        modifier.graphicsLayer {
            val p = rise.value
            translationY = (1f - p) * 60.dp.toPx() + (-8.dp.toPx() * t)
            rotationZ = -8f + 4f * p + (-1.5f * t)
        }.size(262.dp, 340.dp)
            .glow(30.dp, 40.dp)
            .background(Cream, RoundedCornerShape(30.dp)).padding(24.dp),
    ) {
        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFE3CB)).padding(horizontal = 12.dp, vertical = 6.dp)) { T("Personal", 12f, FontWeight.Bold, Color(0xFF8A3E0E)) }
                Box(Modifier.size(34.dp).clip(CircleShape).background(Orange), contentAlignment = Alignment.Center) { SvgIcon(Ico.Pin, size = 16.dp, tint = Color.White, strokeWidth = 2.4f) }
            }
            T("Weekend trip", 25f, FontWeight.ExtraBold, Ink, Modifier.padding(top = 22.dp), letterSpacing = -0.5f, lineHeight = 1.15f)
            Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                LineBar(1f, 900, Color(0xFFF0CBB0)); LineBar(0.88f, 1200, Color(0xFFF0CBB0)); LineBar(0.94f, 1500, Color(0xFFF0CBB0)); LineBar(0.6f, 1800, Color(0xFFF0CBB0))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LineBar(1f, 2100, Orange, Modifier.width((262.dp - 48.dp) * 0.36f))
                    Caret(2800)
                }
            }
            T("Just now", 12f, FontWeight.SemiBold, Color(0xFF6B5445), Modifier.padding(top = 28.dp))
        }
    }
}

@Composable
private fun LineBar(fraction: Float, delayMs: Int, color: Color, modifier: Modifier = Modifier) {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(delayMs.toLong()); p.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    Box(
        modifier.fillMaxWidth(fraction).height(10.dp)
            .graphicsLayer { scaleX = p.value; transformOrigin = TransformOrigin(0f, 0.5f) }
            .background(color, RoundedCornerShape(5.dp)),
    )
}

@Composable
private fun Caret(startDelay: Int) {
    var on by remember { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(startDelay.toLong()); while (true) { on = !on; delay(500) } }
    Box(Modifier.padding(start = 4.dp).size(2.dp, 18.dp).background(if (on) Orange else Color.Transparent))
}

/** Onboarding page 2: "Find any note in a flash". */
@Composable
fun OrganiseScreen(onGetStarted: () -> Unit) {
    HeroBackground(blobsFlipped = true) {
        with(box) {
            val dy = ((height - 844.dp) * 0.4f).coerceAtLeast(0.dp)
            TiltedCard(150.dp.coerceAtMost(width - 120.dp), 208.dp + dy, 230.dp, 250.dp, 10f, Color(0xFFFFE3CB).copy(alpha = 0.55f), 30.dp, Modifier.fadeUp(100, 1000, 60.dp).blur(3.dp))
            // Search pill with typing animation
            var typed by remember { mutableIntStateOf(0) }
            LaunchedEffect(Unit) { delay(1400); repeat(4) { typed = it + 1; delay(175) } }
            Row(
                Modifier.offset(36.dp, 98.dp + dy).width(width - 72.dp).height(56.dp).riseIn(200, 800, quick = false)
                    .glow(28.dp, 24.dp)
                    .background(Cream, RoundedCornerShape(28.dp)).padding(start = 20.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SvgIcon(Ico.Search, size = 20.dp, tint = Orange, strokeWidth = 2.6f)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    T("trip".take(typed), 16f, FontWeight.Bold, Ink)
                    CaretBlink()
                }
            }
            // Folder picker card
            val selected = remember { Animatable(0f) }
            LaunchedEffect(Unit) { delay(1900); selected.animateTo(1f, tween(400)) }
            Column(
                Modifier.offset(36.dp, 182.dp + dy).width(width - 72.dp).riseIn(400, 900)
                    .glow(30.dp, 40.dp)
                    .background(Cream, RoundedCornerShape(30.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FolderTile("Personal", "personal", Modifier.weight(1f))
                    FolderTile("Work", "work", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FolderTile("Study", "study", Modifier.weight(1f))
                    FolderTile("Travel", "travel", Modifier.weight(1f), highlight = selected.value)
                }
            }
            // Result card, bobbing
            val bob = rememberInfiniteTransition(label = "bob")
            val bobT by bob.animateFloat(0f, 1f, infiniteRepeatable(tween(3000, delayMillis = 3000, easing = FastOutSlowInEasing), RepeatMode.Reverse), "bob")
            Column(
                Modifier.offset(36.dp, 362.dp + dy).width(width - 72.dp).riseIn(2100, 900).graphicsLayer { translationY = -7.dp.toPx() * bobT }
                    .glow(22.dp, 30.dp)
                    .background(Cream, RoundedCornerShape(22.dp)).padding(horizontal = 18.dp, vertical = 16.dp),
            ) {
                Row {
                    T("Weekend ", 16f, FontWeight.Normal, Ink)
                    Box(Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFFFFD2AE)).padding(horizontal = 3.dp)) { T("trip", 16f, FontWeight.Normal, Ink) }
                }
                T("Travel, pinned", 12f, FontWeight.SemiBold, Color(0xFF6B5445), Modifier.padding(top = 3.dp))
            }
            BottomCopy(
                title = "Find any note\nin a flash", body = "Folders and search keep every note one tap away, whenever you need it.", width = width,
                modifier = Modifier.align(Alignment.BottomStart),
            ) {
                Row(
                    Modifier.padding(top = 24.dp).fillMaxWidth().height(64.dp).clip(RoundedCornerShape(32.dp)).background(Orange)
                        .pressable(scaleDown = 0.97f, onClick = onGetStarted).padding(start = 28.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    T("Get started", 18f, FontWeight.Bold, Color.White)
                    Box(Modifier.size(48.dp).clip(CircleShape).background(Ink), contentAlignment = Alignment.Center) { SvgIcon(Ico.ArrowRight, size = 22.dp, tint = Cream, strokeWidth = 2.6f) }
                }
            }
        }
    }
}

@Composable
private fun CaretBlink() {
    var on by remember { androidx.compose.runtime.mutableStateOf(true) }
    LaunchedEffect(Unit) { while (true) { delay(500); on = !on } }
    Box(Modifier.size(2.dp, 20.dp).background(if (on) Orange else Color.Transparent))
}

@Composable
private fun FolderTile(label: String, style: String, modifier: Modifier, highlight: Float = 0f) {
    val st = com.nsa.notes.data.FolderStyle.of(style)
    val bg = androidx.compose.ui.graphics.lerp(Color.White, Color(0xFFFFD2AE), highlight)
    Row(
        modifier.clip(RoundedCornerShape(18.dp)).background(bg).padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(11.dp)).background(st.bg), contentAlignment = Alignment.Center) { com.nsa.notes.ui.FolderIcon(style, 20.dp, tint = st.solid) }
        T(label, 15f, FontWeight.Normal, Ink)
    }
}

/** Welcome / sign-in prompt (screen 3). */
@Composable
fun WelcomeScreen(busy: Boolean, onBack: () -> Unit, onGoogle: () -> Unit, onApple: () -> Unit, onSkip: () -> Unit, onTerms: () -> Unit, onPrivacy: () -> Unit, showSkip: Boolean = true) {
    val c = N.c
    Box(Modifier.fillMaxSize()) {
        Backdrop()
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val (il, ir) = com.nsa.notes.ui.sideInsets()
            val availW = maxWidth - il - ir
            val stageW = minOf(availW, 480.dp)
            val stageLeft = il + (availW - stageW) / 2
            val dy = ((maxHeight - 844.dp) * 0.3f).coerceAtLeast(0.dp) + (safeTop(28.dp) - 28.dp).coerceAtLeast(0.dp) * 0.6f
            Box(Modifier.align(Alignment.TopStart).offset(stageLeft).width(stageW).fillMaxSize()) {
                IconButton(Ico.BackBold, onBack, Modifier.offset(16.dp, safeTop(28.dp)).semantics { contentDescription = "Back" }, 44.dp, 22.dp, c.ink, 2.6f, if (c.dark) c.peach else Color(0xFFF6E7D8))
                if (showSkip) Box(Modifier.align(Alignment.TopEnd).offset(x = (-16).dp, y = safeTop(28.dp)).height(44.dp).clip(RoundedCornerShape(22.dp)).pressable(onClick = onSkip).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    T("Skip", 15f, FontWeight.Bold, c.accentDark)
                }
                Column(Modifier.offset(24.dp, safeTop(28.dp) + 76.dp).width(stageW - 48.dp)) {
                    Display("Keep every note\nsafe and synced", 38f, c.ink, Modifier.fadeUp(100, 700), 1.08f)
                    T("Continue with your Google account to back up your notes and open them on any device.", 15f, FontWeight.SemiBold, c.ink2, Modifier.padding(top = 12.dp).widthIn(max = 320.dp).fadeUp(200, 700), lineHeight = 1.5f)
                }
                // Illustration: two tinted cards behind a white sample note
                val spread = remember { Animatable(0f) }
                LaunchedEffect(Unit) { delay(500); spread.animateTo(1f, tween(900, easing = SpringyOut)) }
                // Short windows: shrink the illustration into the gap between the heading and the buttons.
                val boxH = this@BoxWithConstraints.maxHeight
                val gap = boxH - 230.dp - com.nsa.notes.ui.navBottom() - (262.dp + dy)
                val fit = (gap / 250.dp).coerceIn(0.45f, 1f)
                val pivotY = (308.dp + dy) / boxH
                Box(Modifier.fillMaxSize().graphicsLayer { scaleX = fit; scaleY = fit; transformOrigin = TransformOrigin(0.5f, pivotY); if (fit < 1f) translationY = -46.dp.toPx() * (1f - fit) / 0.55f }) {
                GroupFade(150, 600) {
                    TiltedCard(150.dp, 312.dp + dy, 170.dp, 228.dp, 4f, Color(0xFFF5A465), 26.dp, Modifier, { spread.value })
                    TiltedCard(69.dp, 308.dp + dy, 170.dp, 228.dp, -4f, Color(0xFFFFE3CB), 26.dp, Modifier, { spread.value })
                    WelcomeCard(Modifier.offset(96.dp, 318.dp + dy))
                }
                }
                var active by remember { androidx.compose.runtime.mutableStateOf("") }
                LaunchedEffect(busy) { if (!busy) active = "" }
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp + com.nsa.notes.ui.navBottom()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // The two sign-in buttons sit side by side as a 2-column grid; narrow screens use the short labels.
                    val twoUp = com.nsa.notes.auth.AppleSignIn.available
                    val longLabels = stageW >= 480.dp
                    val fs = if (twoUp && longLabels) 15f else 17f
                    val googleBtn: @Composable (Modifier) -> Unit = { m ->
                        OutlineButton({ if (!busy) { active = "google"; onGoogle() } }, m.fadeUp(600, 600), 60.dp) {
                            if (busy && active == "google") T("Signing in…", fs, FontWeight.Bold, c.ink) else {
                                SvgIcon(Ico.Google, size = 22.dp, strokeWidth = 0f); Box(Modifier.width(if (twoUp) 8.dp else 12.dp)); T(if (twoUp && !longLabels) "Google" else "Continue with Google", fs, FontWeight.Bold, c.ink, maxLines = 1)
                            }
                        }
                    }
                    val appleBtn: @Composable (Modifier) -> Unit = { m ->
                        Row(
                            m.fadeUp(650, 600).fillMaxWidth().height(60.dp).clip(CircleShape).background(if (c.dark) Color.White else Color.Black).pressable(onClick = { if (!busy) { active = "apple"; onApple() } }),
                            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val fg = if (c.dark) Color.Black else Color.White
                            if (busy && active == "apple") T("Signing in…", fs, FontWeight.Bold, fg) else { AppleLogo(22.dp, fg); Box(Modifier.width(if (twoUp) 8.dp else 10.dp)); T(if (twoUp && !longLabels) "Apple" else "Continue with Apple", fs, FontWeight.Bold, fg, maxLines = 1) }
                        }
                    }
                    if (twoUp) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        googleBtn(Modifier.weight(1f)); appleBtn(Modifier.weight(1f))
                    } else {
                        googleBtn(Modifier)
                        if (com.nsa.notes.auth.AppleSignIn.available) appleBtn(Modifier)
                    }
                    androidx.compose.foundation.text.BasicText(androidx.compose.ui.text.buildAnnotatedString {
                        val look = androidx.compose.ui.text.TextLinkStyles(androidx.compose.ui.text.SpanStyle(color = Color(0xFFB9560F)), pressedStyle = androidx.compose.ui.text.SpanStyle(color = Color(0xFFB9560F).copy(alpha = .5f)))
                        fun link(text: String, open: () -> Unit) { pushLink(androidx.compose.ui.text.LinkAnnotation.Clickable(text, look) { open() }); append(text); pop() }
                        append("By continuing, you agree to our "); link("Terms", onTerms); append(" and "); link("Privacy Policy", onPrivacy)
                    }, Modifier.align(Alignment.CenterHorizontally).widthIn(max = 340.dp).padding(bottom = 8.dp).fadeUp(700, 600), style = com.nsa.notes.ui.style(N.t.jakarta, 12f, FontWeight.SemiBold, c.muted, lineHeight = 1.5f).copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center))
                }
            }
        }
    }
}

@Composable
private fun WelcomeCard(modifier: Modifier) {
    val sway = rememberInfiniteTransition(label = "sway")
    val t by sway.animateFloat(0f, 1f, infiniteRepeatable(tween(4400, delayMillis = 1300, easing = FastOutSlowInEasing), RepeatMode.Reverse), "t")
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(300); rise.animateTo(1f, tween(1000, easing = SpringyOut)) }
    Column(
        modifier.graphicsLayer { translationY = (1f - rise.value) * 40.dp.toPx() - 8.dp.toPx() * t; rotationZ = -10f * (1f - rise.value) - 4.5f - 3.5f * t }
            .size(188.dp, 228.dp).background(Color.White, RoundedCornerShape(26.dp)).padding(18.dp),
    ) {
        Box(Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFFFFE3CB)).padding(horizontal = 10.dp, vertical = 5.dp)) { T("Personal", 11f, FontWeight.Bold, Color(0xFF8A3E0E)) }
        T("Weekend trip", 20f, FontWeight.ExtraBold, Ink, Modifier.padding(top = 14.dp), letterSpacing = -0.4f)
        Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            LineBar2(1f, 900, Color(0xFFF6E0CE)); LineBar2(0.84f, 1100, Color(0xFFF6E0CE)); LineBar2(0.92f, 1300, Color(0xFFF6E0CE)); LineBar2(0.56f, 1500, Orange)
        }
    }
}

@Composable
private fun LineBar2(fraction: Float, delayMs: Int, color: Color) {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(delayMs.toLong()); p.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    Box(Modifier.fillMaxWidth(fraction).height(9.dp).graphicsLayer { scaleX = p.value; transformOrigin = TransformOrigin(0f, 0.5f) }.background(color, RoundedCornerShape(5.dp)))
}


/**
 * A rotated rounded card drawn inside an inflated node so the rotation is never clipped to the
 * unrotated bounds (graphicsLayer rotation + alpha clips to the node on Skia/iOS and Android).
 */
@Composable
fun TiltedCard(x: androidx.compose.ui.unit.Dp, y: androidx.compose.ui.unit.Dp, w: androidx.compose.ui.unit.Dp, h: androidx.compose.ui.unit.Dp, angle: Float, color: Color, radius: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, progress: () -> Float = { 1f }) {
    val pad = 80.dp
    Box(
        Modifier.offset(x - pad, y - pad).size(w + pad * 2, h + pad * 2).then(modifier).drawBehind {
            val p = pad.toPx()
            rotate(angle * progress(), pivot = androidx.compose.ui.geometry.Offset(size.width / 2, size.height / 2)) {
                drawRoundRect(color, androidx.compose.ui.geometry.Offset(p, p), androidx.compose.ui.geometry.Size(w.toPx(), h.toPx()), androidx.compose.ui.geometry.CornerRadius(radius.toPx()))
            }
        },
    )
}


private const val APPLE_PATH = "M12.152 6.896c-.948 0-2.415-1.078-3.96-1.04-2.04.027-3.91 1.183-4.961 3.014-2.117 3.675-.546 9.103 1.519 12.09 1.013 1.454 2.208 3.09 3.792 3.039 1.52-.065 2.09-.987 3.935-.987 1.831 0 2.35.987 3.96.948 1.637-.026 2.676-1.48 3.676-2.948 1.156-1.688 1.636-3.325 1.662-3.415-.039-.013-3.182-1.221-3.22-4.857-.026-3.04 2.48-4.494 2.597-4.559-1.429-2.09-3.623-2.324-4.39-2.376-2-.156-3.675 1.09-4.61 1.09zM15.53 3.83c.843-1.012 1.4-2.427 1.245-3.83-1.207.052-2.662.805-3.532 1.818-.78.896-1.454 2.338-1.273 3.714 1.338.104 2.715-.688 3.559-1.701"

@Composable
private fun AppleLogo(size: androidx.compose.ui.unit.Dp, color: Color) {
    val path = remember { androidx.compose.ui.graphics.vector.PathParser().parsePathString(APPLE_PATH).toPath() }
    androidx.compose.foundation.Canvas(Modifier.size(size)) {
        val k = this.size.width / 24f
        scale(k, k, pivot = androidx.compose.ui.geometry.Offset.Zero) { drawPath(path, color) }
    }
}
