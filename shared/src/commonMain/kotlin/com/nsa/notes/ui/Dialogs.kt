package com.nsa.notes.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nsa.notes.data.FolderStyle
import kotlinx.coroutines.delay

/** Dimmed backdrop; tapping it dismisses. */
@Composable
fun Scrim(visible: Boolean, alpha: Float = 0.38f, onDismiss: () -> Unit) {
    AnimatedVisibility(visible, enter = fadeIn(tween(300)), exit = fadeOut(tween(200))) {
        Box(Modifier.fillMaxSize().background(Color(0xFF2B1A10).copy(alpha = alpha)).clickable(remember { MutableInteractionSource() }, null) { onDismiss() })
    }
}

/** Centered confirmation card (design: "Are you sure you want to delete this note?"). */
@Composable
fun ConfirmDialog(
    visible: Boolean, message: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit,
    cancelLabel: String = "Cancel", destructive: Boolean = true,
) {
    val c = N.c
    Scrim(visible, onDismiss = onDismiss)
    AnimatedVisibility(
        visible, Modifier.fillMaxSize(),
        enter = fadeIn(tween(300)) + scaleIn(tween(350, easing = SpringyOut), initialScale = 0.92f) + slideInVertically(tween(350, easing = SpringyOut)) { 14 },
        exit = fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.96f),
    ) {
        Box(Modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 420.dp).fillMaxWidth().shadow(24.dp, RoundedCornerShape(28.dp), ambientColor = c.shadow.copy(alpha = .25f), spotColor = c.shadow.copy(alpha = .25f))
                    .background(c.surface, RoundedCornerShape(28.dp)).clickable(remember { MutableInteractionSource() }, null) {}.padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                T(message, 16f, FontWeight.Normal, c.ink, align = TextAlign.Center, lineHeight = 1.5f)
                Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DialogButton(cancelLabel, c.ink, Modifier.weight(1f), onDismiss)
                    DialogButton(confirmLabel, if (destructive) c.danger else c.accent, Modifier.weight(1f), onConfirm)
                }
            }
        }
    }
}

@Composable
fun DialogButton(label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(N.c.peach).pressable(onClick = onClick), contentAlignment = Alignment.Center) {
        T(label, 16f, FontWeight.Medium, color)
    }
}

/** Card menu anchored under the top-right action (design: C3 "Note menu"). */
data class MenuItem(val icon: String, val label: String, val destructive: Boolean = false, val onClick: () -> Unit)

@Composable
fun NoteMenu(visible: Boolean, top: Dp, items: List<MenuItem>, onDismiss: () -> Unit) {
    val c = N.c
    Scrim(visible, alpha = 0.32f, onDismiss = onDismiss)
    AnimatedVisibility(
        visible, Modifier.fillMaxSize(),
        enter = fadeIn(tween(250)) + scaleIn(tween(300, easing = SpringyOut), initialScale = 0.85f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f)),
        exit = fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.9f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f)),
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier.align(Alignment.TopEnd).padding(end = 24.dp, top = top).width236()
                    .shadow(18.dp, RoundedCornerShape(22.dp), ambientColor = c.shadow.copy(alpha = .22f), spotColor = c.shadow.copy(alpha = .22f))
                    .background(c.surface, RoundedCornerShape(22.dp)).padding(vertical = 6.dp),
            ) {
                items.forEachIndexed { i, item ->
                    if (i > 0) Divider(Modifier.padding(start = 58.dp, end = 16.dp), c.divider)
                    Row(
                        Modifier.fillMaxWidth().height(52.dp).pressable(scaleDown = 0.98f) { item.onClick() }.padding(start = 16.dp, end = 18.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        SvgIcon(item.icon, size = 22.dp, tint = if (item.destructive) c.danger else c.ink, strokeWidth = 1.8f)
                        T(item.label, 16f, FontWeight.Normal, if (item.destructive) c.danger else c.ink)
                    }
                }
            }
        }
    }
}

private fun Modifier.width236(): Modifier = this.then(Modifier.widthIn(min = 236.dp, max = 236.dp))
private fun Modifier.width(w: Dp): Modifier = this.then(Modifier.widthIn(min = w, max = w))

/** Name + colour picker used by "New folder". */
@Composable
fun NewFolderDialog(visible: Boolean, onCreate: (String, String) -> Unit, onDismiss: () -> Unit) {
    val c = N.c
    var name by remember(visible) { mutableStateOf("") }
    var style by remember(visible) { mutableStateOf(FolderStyle.Personal.key) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(visible) { if (visible) { delay(250); runCatching { focus.requestFocus() } } }
    Scrim(visible, onDismiss = onDismiss)
    AnimatedVisibility(
        visible, Modifier.fillMaxSize(),
        enter = fadeIn(tween(300)) + scaleIn(tween(350, easing = SpringyOut), initialScale = 0.92f),
        exit = fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.96f),
    ) {
        Box(Modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 420.dp).fillMaxWidth().shadow(24.dp, RoundedCornerShape(28.dp), ambientColor = c.shadow.copy(alpha = .25f), spotColor = c.shadow.copy(alpha = .25f))
                    .background(c.surface, RoundedCornerShape(28.dp)).clickable(remember { MutableInteractionSource() }, null) {}.padding(20.dp),
            ) {
                T("New folder", 20f, FontWeight.Medium, c.ink, family = N.t.poppins, letterSpacing = -0.4f)
                Box(
                    Modifier.padding(top = 16.dp).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(18.dp)).background(c.cream)
                        .border(2.dp, c.accent, RoundedCornerShape(18.dp)).padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (name.isEmpty()) T("Folder name", 16f, FontWeight.Normal, c.hint)
                    BasicTextField(name, { if (it.length <= 24) name = it }, singleLine = true, textStyle = style(N.t.jakarta, 16f, FontWeight.Normal, c.ink), cursorBrush = SolidColor(c.accent), modifier = Modifier.fillMaxWidth().focusRequester(focus))
                }
                Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FolderStyle.all.forEach { st ->
                        val sel = st.key == style
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(c.tone(st.bg)).border(if (sel) 1.5.dp else 0.dp, st.accent, CircleShape).pressable { style = st.key },
                            contentAlignment = Alignment.Center,
                        ) { if (sel) SvgIcon(Ico.Check, size = 16.dp, tint = st.accent, strokeWidth = 3f) }
                    }
                }
                Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DialogButton("Cancel", c.ink, Modifier.weight(1f), onDismiss)
                    DialogButton("Create", if (name.isBlank()) c.muted else c.accent, Modifier.weight(1f)) { if (name.isNotBlank()) onCreate(name.trim(), style) }
                }
            }
        }
    }
}

/** Bottom toast pill used for feedback (replaces Android Toast so it also works on iOS). */
@Composable
fun Toast(message: String?, modifier: Modifier = Modifier) {
    val c = N.c
    AnimatedVisibility(
        message != null, modifier,
        enter = fadeIn(tween(220)) + slideInVertically(tween(300, easing = SpringyOut)) { it / 2 },
        exit = fadeOut(tween(200)) + slideOutVertically(tween(200)) { it / 2 },
    ) {
        var last by remember { mutableStateOf(message.orEmpty()) }
        if (message != null) last = message
        Box(Modifier.padding(horizontal = 24.dp).widthIn(max = 420.dp).shadow(12.dp, RoundedCornerShape(24.dp)).background(Color(0xFF2B1A10), RoundedCornerShape(24.dp)).padding(horizontal = 20.dp, vertical = 14.dp)) {
            T(last, 14f, FontWeight.SemiBold, Color(0xFFFFF8F0), align = TextAlign.Center)
        }
    }
}

/**
 * Asks for a backup password. With [confirm] it asks twice (creating a backup); otherwise once (opening one).
 * Nothing is sent anywhere: the password only derives the key that encrypts / decrypts the file.
 */
@Composable
fun PasswordDialog(
    visible: Boolean, title: String, message: String, confirmLabel: String, confirm: Boolean, busy: Boolean = false,
    onSubmit: (String) -> Unit, onDismiss: () -> Unit,
) {
    val c = N.c
    var pw by remember(visible) { mutableStateOf("") }
    var pw2 by remember(visible) { mutableStateOf("") }
    var show by remember(visible) { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(visible) { if (visible) { delay(250); runCatching { focus.requestFocus() } } }
    val error = when {
        !confirm || pw.isEmpty() -> null
        pw.length < 6 -> "Use at least 6 characters"
        pw2.isNotEmpty() && pw != pw2 -> "Passwords don't match"
        else -> null
    }
    val valid = if (confirm) pw.length >= 6 && pw == pw2 else pw.isNotEmpty()
    Scrim(visible, onDismiss = { if (!busy) onDismiss() })
    AnimatedVisibility(
        visible, Modifier.fillMaxSize(),
        enter = fadeIn(tween(300)) + scaleIn(tween(350, easing = SpringyOut), initialScale = 0.92f) + slideInVertically(tween(350, easing = SpringyOut)) { 14 },
        exit = fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.96f),
    ) {
        Box(Modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 420.dp).fillMaxWidth().shadow(24.dp, RoundedCornerShape(28.dp), ambientColor = c.shadow.copy(alpha = .25f), spotColor = c.shadow.copy(alpha = .25f))
                    .background(c.surface, RoundedCornerShape(28.dp)).clickable(remember { MutableInteractionSource() }, null) {}.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 20.dp),
            ) {
                T(title, 20f, FontWeight.SemiBold, c.ink, family = N.t.poppins)
                T(message, 14f, FontWeight.Normal, c.ink2, Modifier.padding(top = 8.dp), lineHeight = 1.45f)
                @Composable fun field(value: String, onChange: (String) -> Unit, hint: String, mod: Modifier) {
                    Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp)).background(c.peach).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) T(hint, 16f, FontWeight.Normal, c.hint)
                        BasicTextField(
                            value, onChange, mod.fillMaxWidth(), singleLine = true, cursorBrush = SolidColor(c.accent),
                            textStyle = style(N.t.jakarta, 16f, FontWeight.Normal, c.ink),
                            visualTransformation = if (show) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password, autoCorrectEnabled = false),
                        )
                    }
                }
                field(pw, { pw = it }, "Password", Modifier.focusRequester(focus))
                if (confirm) field(pw2, { pw2 = it }, "Repeat password", Modifier)
                Row(Modifier.padding(top = 10.dp).fillMaxWidth().clickable(remember { MutableInteractionSource() }, null) { show = !show }, verticalAlignment = Alignment.CenterVertically) {
                    T(if (show) "Hide password" else "Show password", 13f, FontWeight.Medium, c.accent)
                }
                if (error != null) T(error, 13f, FontWeight.Normal, c.danger, Modifier.padding(top = 8.dp))
                if (confirm) T("If you forget this password the backup can't be opened. We can't recover it.", 12f, FontWeight.Normal, c.muted, Modifier.padding(top = 10.dp), lineHeight = 1.4f)
                Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DialogButton("Cancel", c.ink, Modifier.weight(1f)) { if (!busy) onDismiss() }
                    DialogButton(if (busy) "Working…" else confirmLabel, if (valid && !busy) c.accent else c.hint, Modifier.weight(1f)) { if (valid && !busy) onSubmit(pw) }
                }
            }
        }
    }
}
