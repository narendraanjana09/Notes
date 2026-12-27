package com.nsa.notes.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.nsa.notes.data.Block
import com.nsa.notes.data.FolderEntity
import com.nsa.notes.data.FolderStyle
import com.nsa.notes.data.NoteBody
import com.nsa.notes.data.NoteEntity
import com.nsa.notes.data.friendlyDate
import com.nsa.notes.ui.Ico
import com.nsa.notes.ui.MenuItem
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.shadow
import com.nsa.notes.ui.N
import com.nsa.notes.ui.SvgIcon
import com.nsa.notes.ui.T
import com.nsa.notes.ui.fadeUp
import com.nsa.notes.ui.pressable
import com.nsa.notes.ui.tone
import com.nsa.notes.ui.toneAccent

/** Actions offered by the long-press menu on a note card; provided once by App. */
class NoteActions(
    val pin: (NoteEntity) -> Unit, val lock: (NoteEntity) -> Unit, val duplicate: (NoteEntity) -> Unit,
    val share: (NoteEntity) -> Unit, val delete: (NoteEntity) -> Unit,
)
val LocalNoteActions = androidx.compose.runtime.staticCompositionLocalOf<NoteActions?> { null }

@Composable
private fun NoteCardMenu(note: NoteEntity, actions: NoteActions, onDismiss: () -> Unit) {
    val c = N.c
    val pos = androidx.compose.runtime.remember {
        object : androidx.compose.ui.window.PopupPositionProvider {
            override fun calculatePosition(anchorBounds: androidx.compose.ui.unit.IntRect, windowSize: androidx.compose.ui.unit.IntSize, layoutDirection: androidx.compose.ui.unit.LayoutDirection, popupContentSize: androidx.compose.ui.unit.IntSize): androidx.compose.ui.unit.IntOffset {
                val x = (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(8, (windowSize.width - popupContentSize.width - 8).coerceAtLeast(8))
                val below = anchorBounds.top + 40
                val y = if (below + popupContentSize.height < windowSize.height - 16) below else (windowSize.height - popupContentSize.height - 16).coerceAtLeast(16)
                return androidx.compose.ui.unit.IntOffset(x, y)
            }
        }
    }
    val items = listOf(
        MenuItem(Ico.Pin, if (note.pinned) "Unpin" else "Pin") { actions.pin(note) },
        MenuItem(Ico.Lock, if (note.locked) "Unlock" else "Lock") { actions.lock(note) },
        MenuItem(Ico.Duplicate, "Duplicate") { actions.duplicate(note) },
        MenuItem(Ico.Share, "Share") { actions.share(note) },
        MenuItem(Ico.Trash, "Delete", destructive = true) { actions.delete(note) },
    )
    androidx.compose.ui.window.Popup(pos, onDismissRequest = onDismiss) {
        Column(
            Modifier.width(200.dp).shadow(16.dp, RoundedCornerShape(18.dp), ambientColor = c.shadow.copy(alpha = .22f), spotColor = c.shadow.copy(alpha = .22f))
                .background(c.surface, RoundedCornerShape(18.dp)).padding(vertical = 6.dp),
        ) {
            items.forEach { item ->
                Row(
                    Modifier.fillMaxWidth().height(46.dp).pressable(scaleDown = 0.98f) { onDismiss(); item.onClick() }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SvgIcon(item.icon, size = 20.dp, tint = if (item.destructive) c.danger else c.ink, strokeWidth = 1.8f)
                    T(item.label, 15f, FontWeight.Normal, if (item.destructive) c.danger else c.ink)
                }
            }
        }
    }
}

@Composable
fun NoteCard(
    note: NoteEntity, folder: FolderEntity?, index: Int,
    onClick: () -> Unit, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null, showFolder: Boolean = true,
    selected: Boolean? = null,   // null unless notes are being picked
) {
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current   // the menu must not open behind the keyboard
    val c = N.c
    val actions = LocalNoteActions.current
    var menuOpen by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val style = FolderStyle.of(note.color ?: folder?.style ?: "personal")
    val shape = RoundedCornerShape(24.dp)
    val accent = c.toneAccent(style.accent)
    val blocks = androidx.compose.runtime.remember(note.body) { NoteBody.parse(note.body) }
    val checks = androidx.compose.runtime.remember(blocks) { blocks.filterIsInstance<Block.Check>() }
    Column(
        modifier.fadeUp(delayMs = index.coerceAtMost(8) * 30, durationMs = 350).clip(shape).background(c.tone(style.bg))
            .then(if (selected == true) Modifier.border(2.dp, c.accent, shape) else Modifier)
            .then(if (selected != null) Modifier.semantics { this.selected = selected } else Modifier)
            .pressable(onLongClick = if (actions != null) ({ focusManager.clearFocus(); menuOpen = true }) else onLongClick, onClick = onClick).padding(16.dp),
    ) {
        if (menuOpen && actions != null) NoteCardMenu(note, actions) { menuOpen = false }
        val mark: @Composable () -> Unit = {
            if (selected != null) Box(
                Modifier.size(22.dp).clip(CircleShape).background(if (selected) c.accent else Color.White.copy(alpha = .65f)).border(1.5.dp, if (selected) c.accent else accent.copy(alpha = .5f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { if (selected) SvgIcon(Ico.Check, size = 13.dp, tint = Color.White, strokeWidth = 3f) }
            else if (note.pinned) SvgIcon(Ico.Pin, size = 16.dp, tint = c.accent, strokeWidth = 2f, filled = true)
            else if (note.locked) SvgIcon(Ico.Lock, size = 16.dp, tint = accent, strokeWidth = 2f)
        }
        val tag = folder?.name?.takeIf { showFolder }   // a note without a folder has no tag
        if (tag != null) Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 22.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.clip(RoundedCornerShape(9.dp)).background(Color.White.copy(alpha = if (c.dark) 0.12f else 0.65f)).padding(horizontal = 9.dp, vertical = 4.dp)) {
                T(tag, 11f, FontWeight.Bold, accent, maxLines = 1)
            }
            mark()
        }
        // A note without a title starts with whatever is in it.
        val titled = note.title.isNotBlank(); val markHere = tag == null && (selected != null || note.pinned || note.locked)
        if (titled || markHere) Row(Modifier.fillMaxWidth().padding(top = if (tag != null) 10.dp else 0.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            if (titled) T(note.title, 17f, FontWeight.ExtraBold, c.ink, Modifier.weight(1f), letterSpacing = -0.3f, lineHeight = 1.2f, maxLines = 3)
            if (markHere) Box(Modifier.padding(top = 2.dp)) { mark() }
        }
        val first = !titled && !markHere && tag == null   // nothing above the content, so no gap either
        val media = blocks.any { it is Block.Image || it is Block.Drawing }
        if (!note.locked) {
            blocks.firstOrNull { it is Block.Image || it is Block.Drawing }?.let { b ->
                Box(Modifier.padding(top = if (first) 0.dp else 10.dp)) {
                    if (b is Block.Image) NoteImage(b.name, Modifier.fillMaxWidth().aspectRatio(330f / 233f), fixedHeight = true)
                    else if (b is Block.Drawing) DrawingView(b.data, radius = 10)
                    val pictures = blocks.count { it is Block.Image }
                    if (b is Block.Image && pictures > 1) {
                        Row(
                            Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            SvgIcon(Ico.Image, size = 14.dp, tint = Color.White, strokeWidth = 2f)
                            T(pictures.toString(), 12f, FontWeight.Bold, Color.White)
                        }
                    }
                }
            }
            if (checks.isNotEmpty()) {
                Column(Modifier.padding(top = if (first && !media) 0.dp else 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    checks.take(4).forEach { MiniCheck(it.text, it.done) }
                }
            } else {
                val preview = androidx.compose.runtime.remember(note.body) { NoteBody.plain(note.body).lines().filter { it != "[Image]" && it != "[Drawing]" }.joinToString("\n").trim() }
                if (preview.isNotBlank()) T(preview, 13f, FontWeight.SemiBold, c.ink2, Modifier.padding(top = if (first && !media) 0.dp else 8.dp), lineHeight = 1.45f, maxLines = 6)
            }
        }
        T(friendlyDate(note.updatedAt), 11f, FontWeight.Bold, c.muted, Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun MiniCheck(text: String, done: Boolean) {
    val c = N.c
    Row(Modifier.alpha(if (done) 0.6f else 1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (done) Box(Modifier.size(16.dp).clip(RoundedCornerShape(5.dp)).background(c.accent), contentAlignment = Alignment.Center) { SvgIcon(Ico.Check, size = 10.dp, tint = Color.White, strokeWidth = 4f) }
        else Box(Modifier.size(16.dp).clip(RoundedCornerShape(5.dp)).androidxBorder(c.checkBorder))
        T(text, 13f, FontWeight.SemiBold, c.ink2, decoration = if (done) TextDecoration.LineThrough else TextDecoration.None, maxLines = 1)
    }
}

private fun Modifier.androidxBorder(color: Color): Modifier =
    this.border(androidx.compose.foundation.BorderStroke(1.8.dp, color), RoundedCornerShape(5.dp))
