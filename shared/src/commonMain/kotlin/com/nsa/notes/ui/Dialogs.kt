package com.nsa.notes.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nsa.notes.data.FolderIconNames
import com.nsa.notes.data.FolderStyle
import kotlinx.coroutines.delay

/** Dimmed backdrop; tapping it dismisses. */
@Composable
fun Scrim(visible: Boolean, alpha: Float = 0.38f, onDismiss: () -> Unit) {
    com.nsa.notes.PlatformBackHandler(visible) { onDismiss() }   // back closes the menu or dialog, not the page under it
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
data class MenuItem(val icon: String, val label: String, val destructive: Boolean = false, val folderStyle: String? = null, val onClick: () -> Unit)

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
                        if (item.folderStyle != null) FolderIcon(item.folderStyle, 22.dp)
                        else SvgIcon(item.icon, size = 22.dp, tint = if (item.destructive) c.danger else c.ink, strokeWidth = 1.8f)
                        T(item.label, 16f, FontWeight.Normal, if (item.destructive) c.danger else c.ink)
                    }
                }
            }
        }
    }
}

private fun Modifier.width236(): Modifier = this.then(Modifier.widthIn(min = 236.dp, max = 236.dp))
private fun Modifier.width(w: Dp): Modifier = this.then(Modifier.widthIn(min = w, max = w))

/** Name, colour and icon for a new folder, with a live preview beside the name. */
@Composable
fun NewFolderDialog(visible: Boolean, onCreate: (String, String) -> Unit, onDismiss: () -> Unit) {
    val c = N.c
    var name by rememberSaveable(visible) { mutableStateOf("") }
    var style by rememberSaveable(visible) { mutableStateOf(FolderStyle.Personal.key) }
    var icon by rememberSaveable(visible) { mutableStateOf(Ico.Folder) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(visible) { if (visible) { delay(250); runCatching { focus.requestFocus() } } }
    val create = { if (name.isNotBlank()) onCreate(name.trim(), FolderStyle.withIcon(style, icon)) }
    val tint by animateColorAsState(c.toneAccent(FolderStyle.of(style).solid), tween(220), label = "tint")
    val soft by animateColorAsState(c.tone(FolderStyle.of(style).bg), tween(220), label = "soft")
    Scrim(visible, onDismiss = onDismiss)
    AnimatedVisibility(
        visible, Modifier.fillMaxSize(),
        enter = fadeIn(tween(300)) + scaleIn(tween(350, easing = SpringyOut), initialScale = 0.92f),
        exit = fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.96f),
    ) {
        // Sits above the keyboard, and scrolls when what is left is too short for it (a phone on its side).
        Box(Modifier.fillMaxSize().imePadding().padding(horizontal = 24.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 420.dp).fillMaxWidth().shadow(24.dp, RoundedCornerShape(28.dp), ambientColor = c.shadow.copy(alpha = .25f), spotColor = c.shadow.copy(alpha = .25f))
                    .background(c.surface, RoundedCornerShape(28.dp)).pointerInput(Unit) { detectTapGestures {} }   // keeps taps off the page behind
                    .verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 16.dp),
            ) {
                T("New folder", 20f, FontWeight.Medium, c.ink, family = N.t.poppins, letterSpacing = -0.4f)
                Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(56.dp).background(soft, RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
                        SvgIcon(DuoIcons.id(icon), size = 32.dp, tint = tint)
                    }
                    Box(
                        Modifier.weight(1f).height(56.dp).background(c.surface, RoundedCornerShape(18.dp))
                            .border(2.dp, c.accent, RoundedCornerShape(18.dp)).padding(horizontal = 16.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (name.isEmpty()) T("Folder name", 16f, FontWeight.Normal, c.hint)
                        BasicTextField(
                            name, { if (it.length <= 24) name = it }, singleLine = true, textStyle = style(N.t.jakarta, 16f, FontWeight.Medium, c.ink), cursorBrush = SolidColor(c.accent),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { create() }),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        )
                    }
                }
                T("Color", 13f, FontWeight.Medium, c.ink2, Modifier.padding(top = 18.dp, bottom = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FolderStyle.all.forEach { st ->
                        val sel = st.key == style
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(c.tone(st.bg)).border(if (sel) 1.5.dp else 0.dp, st.accent, CircleShape).pressable { style = st.key }
                                .semantics { contentDescription = FolderStyle.names[st.key].orEmpty(); selected = sel },
                            contentAlignment = Alignment.Center,
                        ) { if (sel) SvgIcon(Ico.Check, size = 16.dp, tint = st.accent, strokeWidth = 3f) }
                    }
                }
                T("Icon", 13f, FontWeight.Medium, c.ink2, Modifier.padding(top = 16.dp, bottom = 8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FolderStyle.iconChoices.chunked(6).forEachIndexed { r, rowIcons ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowIcons.forEachIndexed { i, ic ->
                                val sel = ic == icon
                                Box(
                                    Modifier.weight(1f).aspectRatio(1f).pressable { icon = ic }.semantics { contentDescription = FolderIconNames[r * 6 + i]; selected = sel }
                                        .background(if (sel) soft else c.bg, RoundedCornerShape(14.dp)).border(2.dp, if (sel) tint else Color.Transparent, RoundedCornerShape(14.dp)),
                                    contentAlignment = Alignment.Center,
                                ) { SvgIcon(DuoIcons.id(ic), size = 26.dp, tint = tint) }
                            }
                        }
                    }
                }
                Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).height(50.dp).clip(CircleShape).pressable(onClick = onDismiss), contentAlignment = Alignment.Center) { T("Cancel", 16f, FontWeight.Medium, c.ink2) }
                    PrimaryButton("Create", { create() }, Modifier.weight(1f), 50.dp, 16f, enabled = name.isNotBlank())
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
