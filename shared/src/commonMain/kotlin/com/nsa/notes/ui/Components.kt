package com.nsa.notes.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.blur
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

// ---------- text ----------

@Composable
fun T(
    text: String,
    size: Float = 16f,
    weight: FontWeight = FontWeight.Normal,
    color: Color = N.c.ink,
    modifier: Modifier = Modifier,
    family: FontFamily = N.t.jakarta,
    letterSpacing: Float = 0f,
    lineHeight: Float = 0f,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE,
    decoration: TextDecoration = TextDecoration.None,
) = BasicText(
    text = text,
    modifier = modifier,
    style = style(family, size, weight, color, letterSpacing, lineHeight).copy(textAlign = align, textDecoration = decoration),
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
)

/** Poppins display heading (Home title, "Folders", "Profile"…). */
@Composable
fun Display(text: String, size: Float = 38f, color: Color = N.c.ink, modifier: Modifier = Modifier, lineHeight: Float = 1.1f, letterSpacing: Float = -1.2f, align: TextAlign = TextAlign.Start) =
    T(text, size, FontWeight.Medium, color, modifier, N.t.poppins, letterSpacing, lineHeight, align)

/**
 * Small label over a big page title (Home, Folders, Profile). The title is placed from the text baselines, not from the line
 * boxes, so the visible gap between the letters is the same 8dp on every page and platform whatever padding the fonts carry.
 */
@Composable
fun PageTitle(modifier: Modifier = Modifier, label: @Composable () -> Unit, title: @Composable () -> Unit) =
    androidx.compose.ui.layout.Layout({ label(); title() }, modifier) { m, cons ->
        val loose = cons.copy(minWidth = 0, minHeight = 0)
        val a = m[0].measure(loose); val b = m[1].measure(loose)
        // descender of the 15sp label + 8dp + capital height of the 38sp title
        val step = LabelDescent.sp.toPx() + 8.dp.toPx() + (TitleCap + TitleShift).sp.toPx()
        val y = (a[androidx.compose.ui.layout.LastBaseline] + step - b[androidx.compose.ui.layout.FirstBaseline]).toInt().coerceAtLeast(0)
        layout(maxOf(a.width, b.width, cons.minWidth), y + b.height) { a.place(0, 0); b.place(0, y) }
    }
private const val LabelDescent = 0.22f * 15f
private const val TitleCap = 0.695f * 38f
/** iOS draws a line this tight 2sp above the baseline it reports. */
private val TitleShift = if (com.nsa.notes.data.platformIsAndroid) 0f else 2f

// ---------- animation helpers ----------

private val CssEase = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)
val SpringyOut = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
/** Gentle ease-out used for screen transitions. */
val Out5 = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/** Entrance micro-animations (fadeUp / pop) play only on the very first run; later launches show screens instantly. */
val LocalEntrance = androidx.compose.runtime.compositionLocalOf { true }

/**
 * Process-wide "already played" flags for screen entrance animations. Lives in a top-level object, so it survives
 * recomposition / configuration changes and resets only when the app process is closed and reopened.
 */
object EntrancePlayed {
    private val played = mutableMapOf<String, Boolean>()
    fun reset() = played.clear()
    /** True the first time [key] is claimed in this app session (play the animation); false afterwards (show directly). */
    fun claim(key: String): Boolean { if (played[key] == true) return false; played[key] = true; return true }
}

/**
 * Wraps a list so that only the cards it opens with play their entrance. Cards that are scrolled to are simply there:
 * fading each one in left the page empty while scrolling fast.
 */
@Composable
fun FirstCardsEnter(scrolling: () -> Boolean, content: @Composable () -> Unit) {
    val play = LocalEntrance.current
    var entering by remember { androidx.compose.runtime.mutableStateOf(play) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.withTimeoutOrNull(1500) { androidx.compose.runtime.snapshotFlow(scrolling).first { it } }
        entering = false
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalEntrance provides entering, content = content)
}

/** The design's `fade` keyframes: rises 14px while fading in, staggered by [delayMs]. */
@Composable
fun Modifier.fadeUp(delayMs: Int = 0, durationMs: Int = 600, distance: Dp = 14.dp): Modifier {
    val play = LocalEntrance.current
    val progress = remember { Animatable(if (play) 0f else 1f) }
    LaunchedEffect(play) { if (!play) { progress.snapTo(1f); return@LaunchedEffect }; delay(delayMs.toLong()); progress.animateTo(1f, tween(durationMs, easing = CssEase)) }
    val px = with(LocalDensity.current) { distance.toPx() }
    return this.graphicsLayer { alpha = progress.value; translationY = (1f - progress.value) * px }
}

/** Richer entrance for whole sections: fades in, rises 28dp and settles from 94% scale, staggered by [delayMs]. */
@Composable
fun Modifier.enterIn(delayMs: Int = 0, durationMs: Int = 720): Modifier {
    val play = LocalEntrance.current
    val progress = remember { Animatable(if (play) 0f else 1f) }
    LaunchedEffect(Unit) { if (!play) return@LaunchedEffect; delay(delayMs.toLong()); progress.animateTo(1f, tween(durationMs, easing = SpringyOut)) }
    val px = with(LocalDensity.current) { 28.dp.toPx() }
    return this.graphicsLayer {
        val p = progress.value
        alpha = (p * 1.6f).coerceIn(0f, 1f); translationY = (1f - p) * px
        val sc = 0.94f + 0.06f * p; scaleX = sc; scaleY = sc; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
    }
}

/** The design's `pop` keyframes (0 → 1.12 → 1) used by FABs and badges. */
@Composable
fun Modifier.pop(delayMs: Int = 800, durationMs: Int = 600, overshoot: Float = 1.12f): Modifier {
    val play = LocalEntrance.current
    val s = remember { Animatable(if (play) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (!play) return@LaunchedEffect
        delay(delayMs.toLong())
        s.animateTo(1f, keyframes { this.durationMillis = durationMs; 0f at 0; overshoot at (durationMs * 0.7f).toInt() using SpringyOut; 1f at durationMs using SpringyOut })
    }
    return this.graphicsLayer { scaleX = s.value; scaleY = s.value }
}

/** Tap target with a springy press-down scale and no ripple (micro-interaction used everywhere). */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun Modifier.pressable(enabled: Boolean = true, scaleDown: Float = 0.96f, onLongClick: (() -> Unit)? = null, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val s by androidx.compose.animation.core.animateFloatAsState(
        if (pressed) scaleDown else 1f, spring(dampingRatio = 0.55f, stiffness = 700f), label = "press",
    )
    return this
        .graphicsLayer { scaleX = s; scaleY = s }
        .then(if (onLongClick != null) Modifier.combinedClickable(interactionSource = source, indication = null, enabled = enabled, onLongClick = onLongClick, onClick = onClick)
        else Modifier.clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick))
}

// ---------- backdrop ----------

private val blobPaths = listOf(
    "M-20 0H270C262 52 214 84 160 92C104 100 62 128 18 176L-20 214Z",
    "M390 128C348 126 312 158 308 206C304 256 344 292 390 302Z",
    "M390 520C320 500 250 540 236 612C222 690 290 760 390 790Z",
    "M-20 640C48 604 126 640 150 710C172 776 120 844 -20 860Z",
)

/** The page backdrop: cream with a warm gradient wash and four soft blobs (the design's inline SVG). */
val LocalSkipBackdrop = androidx.compose.runtime.compositionLocalOf { false }

@Composable
fun Backdrop(modifier: Modifier = Modifier) {
    if (LocalSkipBackdrop.current) return
    val c = N.c
    val paths = remember { blobPaths.map { PathParser().parsePathString(it).toPath() } }
    // Dark mode: the blobs sit on their own blurred layer so their edges dissolve into the background.
    val blobMod = if (c.dark) Modifier.fillMaxSize().blur(20.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded) else Modifier.fillMaxSize()
    Canvas(modifier.fillMaxSize()) { drawRect(c.bg) }
    Canvas(blobMod) {
        // Uniform scale so the blobs keep their round shape on any window. Very wide windows draw the design twice (left and right edge)
        // instead of stretching it.
        val sx = size.width / 390f; val sy = size.height / 844f
        val s = if (sx <= sy * 1.3f) maxOf(sx, sy) else sy * 1.3f
        val wide = 390f * s < size.width - 1f
        drawRect(Brush.verticalGradient(listOf(c.blobE, c.bg.copy(alpha = 0f)), 0f, 460f * s), size = androidx.compose.ui.geometry.Size(size.width, 460f * s))
        // Left-edge blobs hug the left edge and right-edge blobs the right edge, so nothing is cut off or stretched on wide windows.
        withTransform({ scale(s, s, pivot = Offset.Zero) }) {
            drawPath(paths[0], c.blobA); drawPath(paths[3], c.blobD)
            if (!wide) { drawPath(paths[1], c.blobB); drawPath(paths[2], c.blobC) }
        }
        if (wide) withTransform({ translate(size.width - 390f * s, 0f); scale(s, s, pivot = Offset.Zero) }) {
            drawPath(paths[1], c.blobB); drawPath(paths[2], c.blobC)
        }
    }
}

// ---------- surfaces / buttons ----------

@Composable
fun Modifier.softShadow(shape: Shape, alpha: Float = 0.14f, elevation: Dp = 6.dp): Modifier =
    this.shadow(elevation, shape, clip = false, ambientColor = N.c.shadow.copy(alpha = alpha), spotColor = N.c.shadow.copy(alpha = alpha))

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, height: Dp = 60.dp, size: Float = 18f, weight: FontWeight = FontWeight.Bold, enabled: Boolean = true, trailing: (@Composable () -> Unit)? = null) {
    val c = N.c
    Row(
        modifier.fillMaxWidth().height(height).clip(CircleShape).background(c.accent.copy(alpha = if (enabled) 1f else 0.5f))
            .pressable(enabled = enabled, onClick = onClick).padding(horizontal = if (trailing != null) 8.dp else 0.dp).padding(start = if (trailing != null) 20.dp else 0.dp),
        horizontalArrangement = if (trailing != null) Arrangement.SpaceBetween else Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) { T(text, size, weight, c.onAccent); trailing?.invoke() }
}

@Composable
fun OutlineButton(onClick: () -> Unit, modifier: Modifier = Modifier, height: Dp = 56.dp, content: @Composable () -> Unit) {
    val c = N.c
    Row(
        modifier.fillMaxWidth().height(height).clip(CircleShape).background(c.surface).border(BorderStroke(1.5.dp, c.outline), CircleShape)
            .pressable(onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/** 44–52dp round or squircle icon button used for back/close actions. */
@Composable
fun IconButton(icon: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 44.dp, iconSize: Dp = 24.dp, tint: Color = N.c.ink, strokeWidth: Float = 2.2f, bg: Color = Color.Transparent, shape: Shape = CircleShape, description: String? = null) {
    Box(modifier.size(size).clip(shape).background(bg).pressable(onClick = onClick), contentAlignment = Alignment.Center) {
        SvgIcon(icon, size = iconSize, tint = tint, strokeWidth = strokeWidth)
    }
}

/** Rounded text field with the design's label, border and focus colour. */
/** Shows what is typed in capitals. The text itself stays as typed: changing it in the middle of fast typing loses letters. */
private val Capitals = VisualTransformation { t ->
    androidx.compose.ui.text.input.TransformedText(androidx.compose.ui.text.AnnotatedString(t.text.map { it.uppercaseChar() }.toCharArray().concatToString()), androidx.compose.ui.text.input.OffsetMapping.Identity)
}

@Composable
fun LabeledField(
    label: String, value: String, onValueChange: (String) -> Unit, placeholder: String,
    modifier: Modifier = Modifier, password: Boolean = false, keyboard: KeyboardOptions = KeyboardOptions.Default,
    enabled: Boolean = true, trailing: (@Composable () -> Unit)? = null, boldLabel: Boolean = true,
    onDone: (() -> Unit)? = null, singleLine: Boolean = true, capitals: Boolean = false,
) {
    val c = N.c
    var focused by remember { androidx.compose.runtime.mutableStateOf(false) }
    val borderColor by animateColorAsState(if (focused) Color(0xFFFF975E) else c.outline, tween(180), label = "b")
    Column(modifier) {
        T(label, 13f, if (boldLabel) FontWeight.Bold else FontWeight.Medium, c.ink2, Modifier.padding(start = 4.dp, bottom = 8.dp))
        Row(
            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(20.dp)).background(if (enabled) c.surface else c.cream)
                .border(BorderStroke(if (focused) 2.dp else 1.5.dp, borderColor), RoundedCornerShape(20.dp)).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) T(placeholder, 16f, FontWeight.SemiBold, Color(0xFFB09A8B).let { if (c.dark) c.hint else it })
                BasicTextField(
                    value, onValueChange, enabled = enabled, singleLine = singleLine,
                    textStyle = style(N.t.jakarta, 16f, FontWeight.SemiBold, c.ink),
                    cursorBrush = SolidColor(c.accent),
                    visualTransformation = if (password) androidx.compose.ui.text.input.PasswordVisualTransformation() else if (capitals) Capitals else VisualTransformation.None,
                    keyboardOptions = keyboard,
                    keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
                    modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
                )
            }
            trailing?.invoke()
        }
    }
}

@Composable
fun Dot(color: Color, size: Dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

@Composable
fun Divider(modifier: Modifier = Modifier, color: Color = N.c.divider) = Box(modifier.fillMaxWidth().height(1.dp).background(color))

/** Content column clamped to a readable width and centred, so phones, tablets and foldables all work. */
@Composable
fun BoxScope.Responsive(modifier: Modifier = Modifier, maxWidth: Dp = 560.dp, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(modifier.widthIn(max = maxWidth).fillMaxSize()) { content() }
    }
}
