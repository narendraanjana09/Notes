package com.nsa.notes.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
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
import com.nsa.notes.ui.N
import com.nsa.notes.ui.SvgIcon
import com.nsa.notes.ui.T
import com.nsa.notes.ui.fadeUp
import com.nsa.notes.ui.pressable
import com.nsa.notes.ui.tone
import com.nsa.notes.ui.toneAccent

@Composable
fun NoteCard(
    note: NoteEntity, folder: FolderEntity?, showPreview: Boolean, index: Int,
    onClick: () -> Unit, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null,
) {
    val c = N.c
    val style = FolderStyle.of(note.color ?: folder?.style ?: "personal")
    val shape = RoundedCornerShape(24.dp)
    val accent = c.toneAccent(style.accent)
    val blocks = androidx.compose.runtime.remember(note.body) { NoteBody.parse(note.body) }
    val checks = blocks.filterIsInstance<Block.Check>()
    Column(
        modifier.fadeUp(delayMs = 250 + (index.coerceAtMost(8)) * 50, durationMs = 600).clip(shape).background(c.tone(style.bg))
            .pressable(onClick = onClick).padding(16.dp),
    ) {
        Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 22.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.clip(RoundedCornerShape(9.dp)).background(Color.White.copy(alpha = if (c.dark) 0.12f else 0.65f)).padding(horizontal = 9.dp, vertical = 4.dp)) {
                T(folder?.name ?: "Notes", 11f, FontWeight.Bold, accent, maxLines = 1)
            }
            if (note.pinned) SvgIcon(Ico.Pin, size = 16.dp, tint = c.accent, strokeWidth = 2f, filled = true)
            else if (note.locked) SvgIcon(Ico.Lock, size = 16.dp, tint = accent, strokeWidth = 2f)
        }
        T(note.title.ifBlank { "Untitled" }, 17f, FontWeight.ExtraBold, c.ink, Modifier.padding(top = 10.dp), letterSpacing = -0.3f, lineHeight = 1.2f, maxLines = 3)
        if (showPreview && !note.locked) {
            blocks.firstOrNull { it is Block.Image || it is Block.Drawing }?.let { b ->
                Box(Modifier.padding(top = 10.dp)) {
                    if (b is Block.Image) NoteImage(b.name, Modifier.fillMaxWidth().height(96.dp), fixedHeight = true)
                    else if (b is Block.Drawing) DrawingView(b.data, radius = 10)
                }
            }
            if (checks.isNotEmpty()) {
                Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    checks.take(4).forEach { MiniCheck(it.text, it.done) }
                }
            } else {
                val preview = NoteBody.plain(note.body).lines().filter { it != "[Image]" && it != "[Drawing]" }.joinToString("\n").trim()
                if (preview.isNotBlank()) T(preview, 13f, FontWeight.SemiBold, c.ink2, Modifier.padding(top = 8.dp), lineHeight = 1.45f, maxLines = 6)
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
