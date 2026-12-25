package com.nsa.notes.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nsa.notes.ui.Backdrop
import com.nsa.notes.ui.Display
import com.nsa.notes.ui.Ico
import com.nsa.notes.ui.LabeledField
import com.nsa.notes.ui.N
import com.nsa.notes.ui.SvgIcon
import com.nsa.notes.ui.T
import com.nsa.notes.ui.fadeUp
import com.nsa.notes.ui.pressable

private const val WORD = "DELETE"

/** Erases everything, once the word DELETE has been typed and [onClear]'s dialog confirmed. */
@Composable
fun ClearDataScreen(signedIn: Boolean, onBack: () -> Unit, onClear: () -> Unit) {
    val c = N.c
    var typed by rememberSaveable { mutableStateOf("") }
    val ready = typed.trim().equals(WORD, ignoreCase = true)
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val go = { if (ready) { focus.clearFocus(force = true); keyboard?.hide(); onClear() } }
    BarPage("Clear Data", onBack, bottom = {
        Row(
            Modifier.fadeUp(350).fillMaxWidth().height(56.dp).clip(CircleShape).background(c.danger.copy(alpha = if (ready) 1f else .4f))
                .semantics { if (!ready) disabled() }.pressable(enabled = ready, onClick = go),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) { T("Clear Data", 17f, FontWeight.SemiBold, Color.White) }
    }) {
        InfoCard(
            Ico.Warning,
            if (signedIn) "Your notes, folders, pictures and settings will be deleted from this device and the cloud. Your account will be deleted too, and you will be signed out."
            else "Your notes, folders, pictures and settings will be deleted from this device.",
            c.danger, Modifier.fadeUp(100),
        )
        LabeledField(
            "Type DELETE to continue", typed, { typed = it }, WORD, Modifier.padding(top = 24.dp).fadeUp(180), boldLabel = false, onDone = go, capitals = true,
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
        )
    }
}

/** Covers the whole app while the data is being deleted; it can't be left. */
@Composable
fun ClearingScreen(visible: Boolean) {
    val c = N.c
    com.nsa.notes.PlatformBackHandler(visible) {}
    AnimatedVisibility(visible, enter = fadeIn(tween(220)), exit = fadeOut(tween(200))) {
        Box(Modifier.fillMaxSize().background(c.bg).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }, contentAlignment = Alignment.Center) {
            Backdrop()
            val spin by rememberInfiniteTransition(label = "clear").animateFloat(0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "spin")
            Column(Modifier.padding(horizontal = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(88.dp).background(c.peach, CircleShape), contentAlignment = Alignment.Center) {
                    SvgIcon(Ico.Sync, Modifier.graphicsLayer { rotationZ = spin }, size = 38.dp, tint = c.accent, strokeWidth = 2.2f)
                }
                Display("Clearing your data", 26f, c.ink, Modifier.padding(top = 24.dp), 1.2f, -0.6f, TextAlign.Center)
                T("Please keep the app open. It will start again when this is done.", 15f, FontWeight.Normal, c.ink2, Modifier.padding(top = 10.dp).widthIn(max = 280.dp), align = TextAlign.Center, lineHeight = 1.5f)
            }
        }
    }
}
