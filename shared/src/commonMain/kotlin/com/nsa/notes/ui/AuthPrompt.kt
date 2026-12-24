package com.nsa.notes.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nsa.notes.data.AuthKind
import com.nsa.notes.data.AuthResult
import com.nsa.notes.data.DeviceAuth
import com.nsa.notes.data.platformIsAndroid
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay

/** One "confirm it's you" question; [then] runs only after a yes. [biometricsOnly] leaves out the phone's PIN. */
class AuthRequest(val biometricsOnly: Boolean, val then: () -> Unit)

private enum class Step { Waiting, Failed, Done }

/**
 * The app's own card around the system's fingerprint / Face ID check: it shows what is about to be asked, then a tick or a "try again".
 * The check itself is always the system's; this card never decides anything.
 */
@Composable
fun AuthPrompt(request: AuthRequest?, auth: DeviceAuth, onClose: () -> Unit) {
    var last by remember { mutableStateOf(request) }
    if (request != null) last = request
    val cancel = { auth.cancel(); onClose() }
    Scrim(request != null, onDismiss = {})
    com.nsa.notes.PlatformBackHandler(request != null) { cancel() }   // after the scrim, so this one gets the back press
    AnimatedVisibility(
        request != null, Modifier.fillMaxSize(),
        enter = fadeIn(tween(250)) + scaleIn(tween(350, easing = FastOutSlowInEasing), initialScale = .94f),
        exit = fadeOut(tween(180)) + scaleOut(tween(180), targetScale = .96f),
    ) {
        // Centred; on Android it makes room while the system's sheet covers the lower half.
        var sheetUp by remember { mutableStateOf(false) }
        val lift by animateFloatAsState(if (platformIsAndroid && sheetUp) -.74f else 0f, tween(300, easing = FastOutSlowInEasing), label = "lift")
        Box(Modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = BiasAlignment(0f, lift)) {
            last?.let { r -> key(r) { AuthCard(r, auth, { sheetUp = it }, cancel, onClose) } }
        }
    }
}

@Composable
private fun AuthCard(request: AuthRequest, auth: DeviceAuth, onSheet: (Boolean) -> Unit, onCancel: () -> Unit, onClose: () -> Unit) {
    val c = N.c
    val kind = remember { auth.kind() }
    var step by remember { mutableStateOf(Step.Waiting) }
    var attempt by remember { mutableIntStateOf(0) }
    val close by rememberUpdatedState(onClose)
    val shake = remember { Animatable(0f) }
    val focus = LocalFocusManager.current
    LaunchedEffect(attempt) {
        focus.clearFocus(); onSheet(false)
        step = Step.Waiting
        delay(if (attempt == 0) 650 else 150)   // long enough to see what is being asked
        val answer = CompletableDeferred<AuthResult>()
        onSheet(true)
        if (request.biometricsOnly) auth.biometrics { answer.complete(it) } else auth.phoneLock { answer.complete(it) }
        val result = answer.await()
        onSheet(false)
        when (result) {
            AuthResult.Ok -> { step = Step.Done; delay(750); close(); request.then() }
            AuthResult.Cancelled -> close()
            AuthResult.Failed -> { step = Step.Failed; shake.animateTo(0f, keyframes { durationMillis = 360; 0f at 0; -9f at 60; 8f at 130; -6f at 200; 4f at 270; 0f at 360 }) }
        }
    }
    val retry = { if (step == Step.Failed) attempt++ }
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier.widthIn(max = 420.dp).fillMaxWidth().graphicsLayer { translationX = shake.value.dp.toPx() }
            .shadow(24.dp, shape, ambientColor = c.shadow.copy(alpha = .25f), spotColor = c.shadow.copy(alpha = .25f)).background(c.surface, shape).padding(top = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AuthGlyph(kind, step, retry)
        val (title, text) = when (step) {
            Step.Done -> "Confirmed" to "That's you. One moment."
            Step.Failed -> "That didn't work" to "We couldn't confirm it's you."
            Step.Waiting -> "Confirm it's you" to authText(kind, request.biometricsOnly)
        }
        Display(title, 21f, c.ink, Modifier.padding(top = 20.dp, start = 24.dp, end = 24.dp), 1.2f, -0.4f)
        T(text, 14.5f, FontWeight.Normal, c.ink2, Modifier.padding(top = 8.dp, start = 24.dp, end = 24.dp), align = TextAlign.Center, lineHeight = 1.55f)
        if (step == Step.Failed) {
            Divider(Modifier.padding(top = 22.dp), color = Line)
            CardButton("Try again", retry)
        }
        Divider(Modifier.padding(top = if (step == Step.Failed) 0.dp else 22.dp), color = Line)
        CardButton("Cancel", { if (step != Step.Done) onCancel() }, if (step == Step.Done) .35f else 1f)
    }
}

private val Line = Color(0xFFF5E6D8)

@Composable
private fun CardButton(text: String, onClick: () -> Unit, alpha: Float = 1f) =
    Box(Modifier.fillMaxWidth().height(56.dp).pressable(onClick = onClick), contentAlignment = Alignment.Center) { T(text, 16.5f, FontWeight.Medium, N.c.accentDark.copy(alpha = alpha)) }

private fun authText(kind: AuthKind, biometricsOnly: Boolean) = when (kind) {
    AuthKind.Fingerprint -> if (biometricsOnly) "Use your fingerprint to continue." else "Use your fingerprint or phone lock to continue."
    AuthKind.Face -> "Look at your phone to continue."
    AuthKind.Any -> if (biometricsOnly) "Use your fingerprint or face to continue." else "Use your fingerprint, face or phone lock to continue."
    AuthKind.None -> "Use your phone lock to continue."
}

/** "Use Face ID", "Use fingerprint"… for the button on the password page. */
fun biometricsLabel(kind: AuthKind): String = when (kind) {
    AuthKind.Fingerprint -> if (platformIsAndroid) "Use fingerprint" else "Use Touch ID"
    AuthKind.Face -> if (platformIsAndroid) "Use face unlock" else "Use Face ID"
    else -> "Use biometrics"
}

fun biometricsIcon(kind: AuthKind): String = when (kind) {
    AuthKind.Fingerprint, AuthKind.Any -> Ico.Fingerprint
    AuthKind.Face -> Ico.FaceScan
    AuthKind.None -> Ico.LockOpen
}

/** Peach circle with a pulse, a scan line and a fingerprint, a face or a padlock; it turns into a tick. */
@Composable
private fun AuthGlyph(kind: AuthKind, step: Step, onClick: () -> Unit) {
    val c = N.c
    val loop = rememberInfiniteTransition(label = "auth")
    val pulse by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(2000, easing = LinearOutSlowInEasing)), label = "pulse")
    val scan by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "scan")
    // The face looks a little left and right, and blinks once a round.
    val look by loop.animateFloat(0f, 0f, infiniteRepeatable(keyframes { durationMillis = 3200; 0f at 0; -1.4f at 600; -1.4f at 1100; 1.4f at 1700; 1.4f at 2200; 0f at 2700; 0f at 3200 }), label = "look")
    val blink by loop.animateFloat(1f, 1f, infiniteRepeatable(keyframes { durationMillis = 3200; 1f at 0; 1f at 2750; .1f at 2850; 1f at 2970; 1f at 3200 }, RepeatMode.Restart), label = "blink")
    val tick = remember { Animatable(0f) }
    LaunchedEffect(step) { if (step == Step.Done) tick.animateTo(1f, spring(.55f, 420f)) else tick.snapTo(0f) }
    val waiting = step == Step.Waiting
    val tint = if (step == Step.Failed) c.danger else c.accent
    val label = when (step) { Step.Done -> "Confirmed"; Step.Failed -> "Try again"; Step.Waiting -> "Waiting for you to confirm" }
    Box(Modifier.size(84.dp).pressable(enabled = step == Step.Failed, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        if (waiting) Box(Modifier.fillMaxSize().graphicsLayer { val k = .85f + .85f * pulse; scaleX = k; scaleY = k; alpha = .45f * (1f - pulse) }.background(c.accent, CircleShape))
        Box(Modifier.fillMaxSize().clip(CircleShape).background(if (step == Step.Failed) Color(0xFFFBE4E2) else c.peach), contentAlignment = Alignment.Center) {
            if (waiting) Box(Modifier.size(56.dp, 3.dp).graphicsLayer { translationY = (-16f + 32f * scan).dp.toPx(); alpha = .6f * (minOf(scan, 1f - scan) / .15f).coerceIn(0f, 1f) }.background(c.accent, RoundedCornerShape(2.dp)))
        }
        Box(Modifier.size(40.dp).graphicsLayer { alpha = 1f - tick.value.coerceIn(0f, 1f) }) {
            when (kind) {
                AuthKind.Face -> {
                    val on = if (waiting) 1f else 0f
                    SvgIcon(Ico.FaceFrame, Modifier.graphicsLayer { val k = 1f + .06f * scan * on; scaleX = k; scaleY = k }, 40.dp, tint, 1.8f)
                    SvgIcon(Ico.FaceSmile, Modifier.graphicsLayer { translationX = (look * on).dp.toPx() }, 40.dp, tint, 1.8f)
                    SvgIcon(Ico.FaceEyes, Modifier.graphicsLayer { translationX = (look * on).dp.toPx(); transformOrigin = TransformOrigin(.5f, 9.2f / 24f); scaleY = if (waiting) blink else 1f }, 40.dp, tint, 1.8f)
                }
                AuthKind.None -> SvgIcon(Ico.LockPlain, size = 40.dp, tint = tint, strokeWidth = 1.8f)
                else -> SvgIcon(Ico.Fingerprint, size = 40.dp, tint = tint, strokeWidth = 1.8f)
            }
        }
        if (step == Step.Done) Box(Modifier.fillMaxSize().graphicsLayer { val k = tick.value; scaleX = k; scaleY = k }.background(c.accent, CircleShape), contentAlignment = Alignment.Center) {
            SvgIcon(Ico.Check, size = 40.dp, tint = Color.White, strokeWidth = 2.6f)
        }
    }
}
