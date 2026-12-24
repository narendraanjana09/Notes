package com.nsa.notes.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.zIndex
import androidx.compose.runtime.mutableIntStateOf
import com.nsa.notes.ui.NewFolderDialog
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import com.nsa.notes.data.Block
import com.nsa.notes.data.FolderEntity
import com.nsa.notes.data.FolderStyle
import com.nsa.notes.data.NoteBody
import com.nsa.notes.data.NoteEntity
import com.nsa.notes.data.nowMillis
import com.nsa.notes.data.platformShareText
import com.nsa.notes.ui.Backdrop
import com.nsa.notes.ui.ConfirmDialog
import com.nsa.notes.ui.Ico
import com.nsa.notes.ui.MenuItem
import com.nsa.notes.ui.N
import com.nsa.notes.ui.NoteMenu
import com.nsa.notes.ui.SvgIcon
import com.nsa.notes.ui.T
import com.nsa.notes.ui.fadeUp
import com.nsa.notes.ui.navBottom
import com.nsa.notes.ui.pressable
import com.nsa.notes.ui.safeTop
import com.nsa.notes.ui.style
import com.nsa.notes.ui.tone
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

private enum class Kind { Para, Heading, Check, Bullet, Divider, Image, Drawing }
private val Kind.isText get() = this != Kind.Divider && this != Kind.Image && this != Kind.Drawing

/** One editable line of the note body. */
private class Line(val id: Long, kind: Kind, text: String, done: Boolean = false, fmt: String = "") {
    var fmt by mutableStateOf(fmt)
    var kind by mutableStateOf(kind)
    var value by mutableStateOf(TextFieldValue(text))
    var done by mutableStateOf(done)
    val text get() = value.text
    val spans get() = parseSpans(fmtSpans(fmt))
    fun setSpans(l: List<Rng>) { fmt = joinFmt(fmtFlags(fmt), spansString(l.map { Rng(it.flag, it.a.coerceIn(0, text.length), it.b.coerceIn(0, text.length)) })) }
}


// ---- Bold / italic ranges. A line's fmt string is "<flags>[;<spans>]", e.g. "u;b0-5,i2-4" (end exclusive). ----
private fun fmtFlags(f: String) = f.substringBefore(';')
private fun fmtSpans(f: String) = f.substringAfter(';', "")
private fun joinFmt(flags: String, spans: String) = if (spans.isEmpty()) flags else "$flags;$spans"
private class Rng(val flag: Char, val a: Int, val b: Int)
private fun parseSpans(s: String): List<Rng> = if (s.isEmpty()) emptyList() else s.split(',').mapNotNull { t ->
    runCatching { val (x, y) = t.substring(1).split('-'); Rng(t[0], x.toInt(), y.toInt()) }.getOrNull()
}
private fun mergeSpans(l: List<Rng>): List<Rng> = l.filter { it.b > it.a }.groupBy { it.flag }.flatMap { (f, rs) ->
    val out = ArrayList<Rng>()
    rs.sortedBy { it.a }.forEach { r -> val last = out.lastOrNull(); if (last != null && r.a <= last.b) out[out.lastIndex] = Rng(f, last.a, maxOf(last.b, r.b)) else out.add(r) }
    out
}
private fun spansString(l: List<Rng>) = mergeSpans(l).sortedWith(compareBy({ it.flag }, { it.a })).joinToString(",") { "${it.flag}${it.a}-${it.b}" }
private fun covers(l: List<Rng>, flag: Char, a: Int, b: Int) = a >= b || mergeSpans(l).any { it.flag == flag && it.a <= a && it.b >= b }
private fun addRange(l: List<Rng>, flag: Char, a: Int, b: Int) = l + Rng(flag, a, b)
private fun removeRange(l: List<Rng>, flag: Char, a: Int, b: Int) = l.flatMap { r ->
    if (r.flag != flag || r.b <= a || r.a >= b) listOf(r) else listOf(Rng(flag, r.a, minOf(r.b, a)), Rng(flag, maxOf(r.a, b), r.b))
}
private fun clipSpans(l: List<Rng>, from: Int, to: Int) = l.map { Rng(it.flag, maxOf(it.a, from) - from, minOf(it.b, to) - from) }.filter { it.b > it.a }

/** Keeps bold/italic ranges attached to the right characters when the text of a line is edited. */
private fun shiftFmt(fmt: String, old: String, new: String): String {
    val sp = fmtSpans(fmt); if (sp.isEmpty() || old == new) return fmt
    val m = minOf(old.length, new.length)
    var p = 0; while (p < m && old[p] == new[p]) p++
    var s = 0; while (s < m - p && old[old.length - 1 - s] == new[new.length - 1 - s]) s++
    val oldEnd = old.length - s; val delta = new.length - old.length
    fun map(x: Int) = if (x >= oldEnd) x + delta else if (x < p) x else p
    return joinFmt(fmtFlags(fmt), spansString(parseSpans(sp).map { Rng(it.flag, map(it.a), map(it.b)) }.map { Rng(it.flag, it.a.coerceIn(0, new.length), it.b.coerceIn(0, new.length)) }))
}

/**
 * Every line's text field carries an invisible leading character so that Backspace at the very start still changes the
 * field's text. Without it, soft keyboards (notably iOS) send nothing at all for Backspace in an empty / caret-at-start field.
 */
private const val Guard = "\u200B"
private fun guarded(v: TextFieldValue) = TextFieldValue(
    Guard + v.text, TextRange(v.selection.start + 1, v.selection.end + 1), v.composition?.let { TextRange(it.start + 1, it.end + 1) },
)
private fun unguard(nv: TextFieldValue, old: TextFieldValue, onChange: (TextFieldValue) -> Unit, onBackspace: () -> Boolean) {
    if (nv.text.startsWith(Guard)) {
        onChange(TextFieldValue(nv.text.substring(1), TextRange((nv.selection.start - 1).coerceAtLeast(0), (nv.selection.end - 1).coerceAtLeast(0)), nv.composition?.let { TextRange((it.start - 1).coerceAtLeast(0), (it.end - 1).coerceAtLeast(0)) }))
    } else if (nv.text == old.text && old.selection.collapsed && old.selection.start == 0) {
        onBackspace()
    } else {
        onChange(TextFieldValue(nv.text, TextRange(nv.selection.start.coerceIn(0, nv.text.length), nv.selection.end.coerceIn(0, nv.text.length))))
    }
}

private fun spanTransformation(fmt: String, highlight: Color): androidx.compose.ui.text.input.VisualTransformation {
    val spans = parseSpans(fmtSpans(fmt))
    if (spans.isEmpty()) return androidx.compose.ui.text.input.VisualTransformation.None
    return androidx.compose.ui.text.input.VisualTransformation { t ->
        val len = t.text.length
        val cuts = (spans.flatMap { listOf((it.a + 1).coerceIn(0, len), (it.b + 1).coerceIn(0, len)) } + 0 + len).distinct().sorted()
        androidx.compose.ui.text.input.TransformedText(
            androidx.compose.ui.text.buildAnnotatedString {
                append(t.text)
                for (k in 0 until cuts.size - 1) {
                    val x = cuts[k]; val y = cuts[k + 1]
                    val on = spans.filter { it.a + 1 <= x && it.b + 1 >= y }.map { it.flag }.toSet()
                    if (on.isEmpty()) continue
                    val deco = buildList { if ('u' in on) add(TextDecoration.Underline); if ('s' in on) add(TextDecoration.LineThrough) }
                    addStyle(
                        androidx.compose.ui.text.SpanStyle(
                            fontWeight = if ('b' in on) FontWeight.Bold else null,
                            fontStyle = if ('i' in on) androidx.compose.ui.text.font.FontStyle.Italic else null,
                            textDecoration = if (deco.isEmpty()) null else TextDecoration.combine(deco),
                            background = if ('h' in on) highlight else Color.Unspecified,
                        ), x, y,
                    )
                }
            },
            androidx.compose.ui.text.input.OffsetMapping.Identity,
        )
    }
}

private fun Block.toLine(id: Long): Line = when (this) {
    is Block.Paragraph -> Line(id, Kind.Para, text, fmt = fmt)
    is Block.Heading -> Line(id, Kind.Heading, text, fmt = fmt)
    is Block.Check -> Line(id, Kind.Check, text, done, fmt)
    is Block.Bullet -> Line(id, Kind.Bullet, text, fmt = fmt)
    Block.Divider -> Line(id, Kind.Divider, "")
    is Block.Image -> Line(id, Kind.Image, name)
    is Block.Drawing -> Line(id, Kind.Drawing, data)
}

private fun Line.toBlock(): Block = when (kind) {
    Kind.Para -> Block.Paragraph(text, fmt); Kind.Heading -> Block.Heading(text, fmt)
    Kind.Check -> Block.Check(text, done, fmt); Kind.Bullet -> Block.Bullet(text, fmt); Kind.Divider -> Block.Divider
    Kind.Image -> Block.Image(text); Kind.Drawing -> Block.Drawing(text)
}

private fun List<Line>.serialize(): String = NoteBody.serialize(map { it.toBlock() }).let { s -> if (all { it.kind == Kind.Para && it.text.isEmpty() }) "" else s }

/**
 * The note editor: title, folder chip, block-based body (text, checklist, bullets, headings, dividers, pictures,
 * drawings), a compact floating toolbar, rearrange mode, note menu, share sheet and the delete confirmation.
 * Edits autosave silently.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
/** What the editor writes to the database, used to tell a real edit from a redraw. */
private data class NoteContent(val title: String, val body: String, val folderId: Long, val pinned: Boolean, val locked: Boolean, val color: String)

/** True when the note sits in the detail pane of a list-detail layout: view only, no back button, and a pencil that opens it on its own page. */
val LocalEditorEmbedded = androidx.compose.runtime.compositionLocalOf { false }

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun EditorScreen(
    noteId: Long?, initialFolderId: Long?, folders: List<FolderEntity>, onClose: () -> Unit,
    load: suspend (Long) -> NoteEntity?, save: suspend (NoteEntity) -> Long,
    onTrash: (Long) -> Unit, onDuplicate: (Long) -> Unit, onShared: (Long) -> Unit, toast: (String) -> Unit, onExport: (Long) -> Unit = {},
    onCreateFolder: (String, String, (Long) -> Unit) -> Unit = { _, _, _ -> }, notes: List<NoteEntity> = emptyList(), onEdit: () -> Unit = {}, onViewImage: (List<String>, Int) -> Unit = { _, _ -> },
    /** Asks the app to lock or unlock the saved note; the first lock of all goes through the setup pages. */
    onLock: (Long, Boolean) -> Unit = { _, _ -> },
) {
    val viewOnly = LocalEditorEmbedded.current
    val c = N.c
    val scope = rememberCoroutineScope()
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    var loaded by rememberSaveable { mutableStateOf(noteId == null) }
    var id by rememberSaveable { mutableLongStateOf(noteId ?: 0L) }
    var title by rememberSaveable { mutableStateOf("") }
    var savedBody by rememberSaveable { mutableStateOf("") }
    var folderId by rememberSaveable { mutableLongStateOf(initialFolderId ?: -1L) }
    var pinned by rememberSaveable { mutableStateOf(false) }
    var locked by rememberSaveable { mutableStateOf(false) }
    var createdAt by rememberSaveable { mutableLongStateOf(0L) }
    var sharedAt by rememberSaveable { mutableLongStateOf(0L) }
    var legacyKey by rememberSaveable { mutableStateOf("") }
    var colorKey by rememberSaveable { mutableStateOf("") }
    var colorSheet by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var nextId by remember { mutableLongStateOf(1L) }
    val lines = remember { mutableStateListOf<Line>() }
    val undoStack = remember { mutableStateListOf<String>() }
    val redoStack = remember { mutableStateListOf<String>() }
    var lastRecorded by remember { mutableStateOf<String?>(null) }
    var applying by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    var focusedLine by remember { mutableLongStateOf(-1L) }
    var titleFocused by remember { mutableStateOf(false) }
    var focusRequest by remember { mutableLongStateOf(-1L) }
    var menu by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var folderMenu by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var newFolderDialog by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var confirmDelete by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var shareSheet by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var drawing by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Int?>(null) }   // null = closed, -1 = new drawing, else index of the line being edited (ids change when the screen is recreated)
    var elementMenu by remember { mutableStateOf<Long?>(null) }
    var pendingRemove by remember { mutableStateOf<Long?>(null) }
    var rearrange by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val isNew = noteId == null
    val density = androidx.compose.ui.platform.LocalDensity.current
    val imeVisible = androidx.compose.foundation.layout.WindowInsets.ime.getBottom(density) > 0

    fun indexOfFocusedOrNeg(): Int = lines.indexOfFirst { it.id == focusedLine }

    fun rebuild(body: String) {
        lines.clear()
        val blocks = NoteBody.parse(body).ifEmpty { listOf(Block.Paragraph("")) }
        blocks.forEach { lines.add(it.toLine(nextId++)) }
    }

    // Load once (existing note) or start a blank one.
    LaunchedEffect(Unit) {
        if (!loaded) {
            val n = noteId?.let { load(it) }
            if (n != null) {
                title = n.title; savedBody = n.body; folderId = n.folderId ?: -1L; pinned = n.pinned; locked = n.locked
                createdAt = n.createdAt; sharedAt = n.sharedAt ?: 0L; legacyKey = n.legacyKey.orEmpty(); colorKey = n.color.orEmpty()
            }
            loaded = true
        }
        rebuild(savedBody)
    }
    val folder = folders.firstOrNull { it.id == folderId }
    val bodyNow by androidx.compose.runtime.remember { androidx.compose.runtime.derivedStateOf { lines.toList().serialize() } }

    LaunchedEffect(bodyNow, loaded) {
        if (!loaded || lines.isEmpty()) return@LaunchedEffect
        if (lastRecorded == null) { lastRecorded = bodyNow; return@LaunchedEffect }
        if (applying) { applying = false; return@LaunchedEffect }
        delay(400)
        val prev = lastRecorded
        if (prev != null && prev != bodyNow) { undoStack.add(prev); if (undoStack.size > 100) undoStack.removeAt(0); redoStack.clear(); lastRecorded = bodyNow }
    }
    fun applyBody(b: String) {
        val hadFocus = focusedLine >= 0
        if (b != bodyNow) applying = true; lastRecorded = b
        val blocks = NoteBody.parse(b).ifEmpty { listOf(Block.Paragraph("")) }
        val fresh = blocks.map { it.toLine(-1L) }
        val sameShape = fresh.size == lines.size && fresh.indices.all { fresh[it].kind == lines[it].kind }
        var target = -1; var cursor = 0
        if (sameShape) {
            // Update in place: ids stay, so the focused field (and the keyboard) is untouched.
            for (i in fresh.indices) {
                val old = lines[i]; val nw = fresh[i]
                if (old.kind.isText && old.text != nw.text) {
                    var p = 0; val m = minOf(old.text.length, nw.text.length)
                    while (p < m && old.text[p] == nw.text[p]) p++
                    var sfx = 0
                    while (sfx < m - p && old.text[old.text.length - 1 - sfx] == nw.text[nw.text.length - 1 - sfx]) sfx++
                    target = i; cursor = nw.text.length - sfx
                } else if (target < 0 && old.kind.isText && (old.fmt != nw.fmt || old.done != nw.done)) { target = i; cursor = old.value.selection.end.coerceAtMost(nw.text.length) }
                old.fmt = nw.fmt; old.done = nw.done
                old.value = TextFieldValue(nw.text, if (i == target) TextRange(cursor) else TextRange(old.value.selection.end.coerceAtMost(nw.text.length)))
            }
        } else {
            val before = lines.map { it.text to it.kind }
            lines.clear(); blocks.forEach { lines.add(it.toLine(nextId++)) }
            target = lines.indices.firstOrNull { i -> before.getOrNull(i) != (lines[i].text to lines[i].kind) } ?: 0
            if (!lines[target].kind.isText) target = lines.indices.firstOrNull { lines[it].kind.isText } ?: -1
            if (target >= 0) { cursor = lines[target].text.length; lines[target].value = lines[target].value.copy(selection = TextRange(cursor)) }
        }
        if (hadFocus && !rearrange && target >= 0 && lines[target].id != focusedLine) focusRequest = lines[target].id
    }
    fun flushHistory() { val prev = lastRecorded; if (prev != null && prev != bodyNow) { undoStack.add(prev); lastRecorded = bodyNow; redoStack.clear() } }
    fun undo() { flushHistory(); if (undoStack.isEmpty()) return; val cur = bodyNow; redoStack.add(cur); applyBody(undoStack.removeAt(undoStack.lastIndex)) }
    fun redo() { if (redoStack.isEmpty()) return; flushHistory(); undoStack.add(bodyNow); applyBody(redoStack.removeAt(redoStack.lastIndex)) }

    fun snapshot(): NoteEntity {
        val t = nowMillis()
        return NoteEntity(
            id = id, title = title.trim(), body = lines.toList().serialize(), folderId = folderId.takeIf { it != -1L }, pinned = pinned, locked = locked,
            createdAt = if (createdAt == 0L) t else createdAt, updatedAt = t, sharedAt = sharedAt.takeIf { it != 0L }, legacyKey = legacyKey.ifEmpty { null }, color = colorKey.ifEmpty { null },
        )
    }

    /** Everything a save writes; compared so that only real edits are saved (reopening or rotating must not change "last edited"). */
    fun content() = NoteContent(title.trim(), lines.toList().serialize(), folderId, pinned, locked, colorKey)
    var savedContent by remember { mutableStateOf<NoteContent?>(null) }
    var gone by remember { mutableStateOf(false) }   // deleted or closing: never save it again
    val saveLock = remember { kotlinx.coroutines.sync.Mutex() }
    fun unsaved() = !gone && loaded && lines.isNotEmpty() && savedContent != null && savedContent != content()
    // One save at a time and never cut off half way, so a new note can't be inserted twice.
    suspend fun persist() = kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
        saveLock.withLock {
            val now = content(); val n = snapshot()
            if (now == savedContent || (n.title.isBlank() && n.body.isBlank() && id == 0L)) return@withLock   // never save an empty new note
            id = save(n); if (createdAt == 0L) createdAt = n.createdAt
            savedContent = now
        }
    }
    // Debounced autosave.
    LaunchedEffect(title, bodyNow, folderId, pinned, locked, colorKey, loaded) {
        if (!loaded || lines.isEmpty()) return@LaunchedEffect
        if (savedContent == null) {
            // Just opened: this is what is stored. A rebuilt screen compares with the database, as its last edit may not be in there yet.
            val stored = if (id == 0L) null else load(id)
            savedContent = when {
                stored != null -> NoteContent(stored.title.trim(), NoteBody.parse(stored.body).ifEmpty { listOf(Block.Paragraph("")) }.map { it.toLine(-1L) }.serialize(), stored.folderId ?: -1L, stored.pinned, stored.locked, stored.color.orEmpty())
                id == 0L -> NoteContent("", "", folderId, pinned, locked, colorKey)
                else -> content()
            }
        }
        savedBody = lines.toList().serialize()   // what a recreated screen (rotation, theme change, unfolding) is rebuilt from
        if (!unsaved()) return@LaunchedEffect
        delay(350); persist()
    }
    fun close() {
        if (closing) return
        closing = true
        scope.launch { focusManager.clearFocus(); if (unsaved()) persist(); delay(60); onClose() }
    }
    if (!LocalEditorEmbedded.current) com.nsa.notes.PlatformBackHandler(true) { close() }

    // In the two-pane layout the same note can be pinned, locked or deleted from its card while it is open here.
    val live = notes.firstOrNull { it.id == id }
    LaunchedEffect(live?.pinned, live?.locked) {
        if (live == null || !loaded) return@LaunchedEffect
        pinned = live.pinned; locked = live.locked
        savedContent = savedContent?.copy(pinned = live.pinned, locked = live.locked)
    }
    var wasLive by remember { mutableStateOf(false) }
    LaunchedEffect(live == null) {
        if (live != null) wasLive = true else if (wasLive && !gone && !closing) { gone = true; onClose() }
    }

    // Focus handling: new lines ask for focus through `focusRequest`.
    val requesters = remember { HashMap<Long, FocusRequester>() }
    fun requester(lineId: Long) = requesters.getOrPut(lineId) { FocusRequester() }
    LaunchedEffect(focusRequest) {
        if (focusRequest < 0) return@LaunchedEffect
        // The new line may not be on screen yet (requestFocus then throws), so keep asking until it really has the caret.
        val target = focusRequest
        for (attempt in 0 until 60) {
            androidx.compose.runtime.withFrameNanos { }
            runCatching { requester(target).requestFocus() }
            if (focusedLine == target) break
        }
        focusRequest = -1
    }

    fun indexOfFocused(): Int = lines.indexOfFirst { it.id == focusedLine }.let { if (it < 0) lines.lastIndex else it }

    var styleMode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    fun selectionLine(): Triple<Line, Int, Int>? {
        val f = lines.firstOrNull { it.id == focusedLine } ?: return null
        val sel = f.value.selection
        return if (f.kind.isText && !sel.collapsed) Triple(f, sel.min, sel.max) else null
    }
    /** Where Bold/Italic/Normal apply: the selection when there is one, otherwise all the text of the note. */
    fun styleTargets(): List<Triple<Line, Int, Int>> =
        selectionLine()?.let { listOf(it) } ?: lines.filter { it.kind.isText && it.text.isNotEmpty() }.map { Triple(it, 0, it.text.length) }
    fun isStyled(flag: Char): Boolean { val t = styleTargets(); return t.isNotEmpty() && t.all { (l, a, b) -> covers(l.spans, flag, a, b) } }
    fun applyStyle(flag: Char) {
        val t = styleTargets(); val on = !isStyled(flag)
        t.forEach { (l, a, b) -> l.setSpans(if (on) addRange(l.spans, flag, a, b) else removeRange(l.spans, flag, a, b)) }
    }
    fun clearStyle() {
        val whole = selectionLine() == null
        styleTargets().forEach { (l, a, b) ->
            var sp = l.spans
            "biush".forEach { f -> sp = removeRange(sp, f, a, b) }
            l.setSpans(sp)
            if (whole) { l.fmt = joinFmt("", fmtSpans(l.fmt)); if (l.kind == Kind.Heading) l.kind = Kind.Para }
        }
    }
    /** Underline / strike / highlight: only the selected text when there is a selection, otherwise the whole current line. */
    fun isMarked(flag: Char): Boolean {
        val sel = selectionLine()
        if (sel != null) return covers(sel.first.spans, flag, sel.second, sel.third)
        return lines.getOrNull(indexOfFocused())?.let { flag in fmtFlags(it.fmt) } == true
    }
    fun toggleMark(flag: Char) {
        val sel = selectionLine()
        if (sel != null) {
            val (l, a, b) = sel
            l.setSpans(if (covers(l.spans, flag, a, b)) removeRange(l.spans, flag, a, b) else addRange(l.spans, flag, a, b))
            return
        }
        val l = lines.getOrNull(indexOfFocused()) ?: return
        if (!l.kind.isText) return
        val fl = fmtFlags(l.fmt); l.fmt = joinFmt(if (flag in fl) fl.replace(flag.toString(), "") else (fl + flag).toList().sorted().joinToString(""), fmtSpans(l.fmt))
    }

    fun toggleKind(kind: Kind) {
        if (titleFocused) {
            // Cursor is in the title: the list item goes on the first body line and the cursor moves there.
            val first = lines.firstOrNull()?.takeIf { it.kind.isText } ?: Line(nextId++, Kind.Para, "").also { lines.add(0, it) }
            first.kind = if (first.kind == kind) Kind.Para else kind
            focusedLine = first.id; focusRequest = first.id
            return
        }
        val i = indexOfFocused().takeIf { it >= 0 } ?: return
        val l = lines[i]; if (!l.kind.isText) return
        l.kind = if (l.kind == kind) Kind.Para else kind
    }

    /** Inserts non-text blocks (divider, pictures, drawing) after the focused line and moves the caret below them. */
    fun insertBlocks(kind: Kind, payloads: List<String>) {
        val i = indexOfFocused().coerceAtLeast(0)
        val cur = lines.getOrNull(i)
        var at = i + 1
        payloads.forEachIndexed { k, p ->
            if (k == 0 && cur != null && cur.kind == Kind.Para && cur.text.isEmpty()) { cur.kind = kind; cur.value = TextFieldValue(p); at = i + 1 }
            else { lines.add(at, Line(nextId++, kind, p)); at++ }
        }
        val nl = Line(nextId++, Kind.Para, ""); lines.add(at, nl); focusRequest = nl.id
    }
    fun insertBlock(kind: Kind, payload: String = "") = insertBlocks(kind, listOf(payload))

    var openDrawing by remember { mutableStateOf<(() -> String)?>(null) }   // reads the strokes of the drawing page while it is open
    fun finishDrawing(data: String) {
        val existing = drawing?.let { lines.getOrNull(it) }?.takeIf { it.kind == Kind.Drawing }
        if (existing != null) { if (data.isEmpty()) lines.remove(existing) else existing.value = TextFieldValue(data) }
        else if (data.isNotEmpty()) insertBlock(Kind.Drawing, data)
        drawing = null
    }

    // Leaving in any way (back gesture, another note, another tab) keeps what was typed or drawn since the last autosave.
    // When Android rebuilds the screen (theme change), the new one takes a note that was never saved over, so saving it here would make a second one.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            if (id == 0L && lifecycle.currentState == androidx.lifecycle.Lifecycle.State.DESTROYED) return@onDispose
            if (!gone && drawing != null) openDrawing?.let { finishDrawing(it()) }
            if (unsaved()) kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch { persist() }
        }
    }

    val pickImage = com.nsa.notes.data.rememberImagePicker { names -> insertBlocks(Kind.Image, names) }

    fun removeLine(lineId: Long) {
        lines.removeAll { it.id == lineId }
        if (lines.isEmpty()) lines.add(Line(nextId++, Kind.Para, ""))
    }

    fun onLineChange(i: Int, v: TextFieldValue) {
        val line = lines[i]
        if (v.text.contains('\n')) {
            val parts = v.text.split('\n')
            val before = parts[0]; val after = parts.drop(1).joinToString("")
            if (before.isEmpty() && after.isEmpty() && (line.kind == Kind.Check || line.kind == Kind.Bullet)) {
                line.kind = Kind.Para; line.value = TextFieldValue(""); return
            }
            // Bold / italic ranges in the new text's positions, then cut up line by line (Enter makes two lines, a paste can make many).
            val spans = parseSpans(fmtSpans(shiftFmt(line.fmt, line.text, v.text)))
            line.value = TextFieldValue(before, TextRange(before.length))
            line.setSpans(clipSpans(spans, 0, before.length))
            val nextKind = if (line.kind == Kind.Heading) Kind.Para else line.kind
            var start = before.length + 1
            parts.drop(1).forEachIndexed { k, part ->
                val nl = Line(nextId++, nextKind, part)
                nl.value = TextFieldValue(part, TextRange((v.selection.end - start).coerceIn(0, part.length)))
                nl.setSpans(clipSpans(spans, start, start + part.length))
                lines.add(i + 1 + k, nl); focusRequest = nl.id
                start += part.length + 1
            }
        } else { line.fmt = shiftFmt(line.fmt, line.text, v.text); line.value = v }
    }

    /**
     * Backspace at the very start of a line. First press removes the list/checkbox/heading styling, the next joins the
     * line into the one above (the caret lands at the end of that text). Before a picture/drawing it asks first.
     */
    fun onBackspaceAtStart(i: Int): Boolean {
        val line = lines.getOrNull(i) ?: return true // already joined by the key press before this one
        if (line.kind != Kind.Para) { line.kind = Kind.Para; return true }
        if (i == 0) return false
        val prev = lines[i - 1]
        if (!prev.kind.isText) {
            if (prev.kind == Kind.Divider) lines.removeAt(i - 1) else pendingRemove = prev.id
            return true
        }
        val joinAt = prev.text.length
        val joined = prev.spans + line.spans.map { Rng(it.flag, it.a + joinAt, it.b + joinAt) }
        prev.value = TextFieldValue(prev.text + line.text, TextRange(joinAt))
        prev.setSpans(joined)
        // Out of the list first: moving the caret can deliver a pending key press for this very line.
        lines.remove(line); focusRequest = prev.id
        runCatching { requester(prev.id).requestFocus() }
        return true
    }

    fun imageNames() = lines.filter { it.kind == Kind.Image }.map { it.text }
    fun shareNote() {
        val n = snapshot()
        platformShareText((n.title.ifBlank { "Note" }) + "\n\n" + NoteBody.plain(n.body))
        if (id != 0L) onShared(id)
    }
    var shot by remember { mutableStateOf<NoteShot?>(null) }   // set while the note is being turned into a picture
    fun shareAsImage() {
        if (shot != null) return
        // Copies, so typing meanwhile can't change the picture. Empty lines at the end are left out.
        val body = lines.toList().dropLastWhile { it.kind.isText && it.text.isBlank() }.mapIndexed { i, l -> l.toBlock().toLine(i.toLong()) }
        if (body.isEmpty() && title.isBlank()) { toast("Write something first"); return }
        val heading = title.trim(); val color = colorKey
        scope.launch {
            val pictures = body.filter { it.kind == Kind.Image }.map { it.text }.distinct().mapNotNull { n -> com.nsa.notes.data.loadStoredImage(n, 1200)?.let { n to it } }.toMap()
            shot = NoteShot(heading, body, color, pictures)
        }
    }
    fun elementMenuItems(el: Line): List<MenuItem> = buildList {
        if (el.kind == Kind.Image) {
            add(MenuItem(Ico.Image, "View") { val names = imageNames(); onViewImage(names, names.indexOf(el.text).coerceAtLeast(0)); elementMenu = null })
            add(MenuItem(Ico.ShareImage, "Share") { elementMenu = null; com.nsa.notes.data.platformShareImages(listOf(el.text)); if (id != 0L) onShared(id) })
        }
        if (el.kind == Kind.Drawing) add(MenuItem(Ico.Draw, "Edit") { drawing = lines.indexOf(el); elementMenu = null })
        add(MenuItem(Ico.Trash, "Delete", destructive = true) {
            elementMenu = null
            if (el.kind == Kind.Divider) removeLine(el.id) else pendingRemove = el.id
        })
    }
    fun enterRearrange() { focusManager.clearFocus(); flushHistory(); styleMode = false; elementMenu = null; menu = false; rearrange = true }

    // Drag-to-reorder state (rearrange mode).
    val tops = remember { androidx.compose.runtime.mutableStateMapOf<Long, Float>() }
    val heights = remember { androidx.compose.runtime.mutableStateMapOf<Long, Float>() }
    var dragId by remember { mutableLongStateOf(-1L) }
    var dragStartTop by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0f) }
    var dragY by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0f) }
    /** Rearrange works on blocks: a run of consecutive text lines is one text box; a divider, picture or drawing is its own block. */
    fun blockRanges(): List<IntRange> {
        val r = mutableListOf<IntRange>(); var i = 0
        while (i < lines.size) { var j = i; if (lines[i].kind.isText) while (j + 1 < lines.size && lines[j + 1].kind.isText) j++; r.add(i..j); i = j + 1 }
        return r
    }
    fun reorderStep() {
        val bs = blockRanges(); val bi = bs.indexOfFirst { r -> r.any { lines[it].id == dragId } }; if (bi < 0) return
        val b = bs[bi]; val h = heights[lines[b.first].id] ?: return
        val center = dragStartTop + dragY + h / 2f
        fun move(to: Int) { val moved = lines.subList(b.first, b.last + 1).toList(); repeat(moved.size) { lines.removeAt(b.first) }; lines.addAll(to, moved) }
        bs.getOrNull(bi + 1)?.let { d -> val t = tops[lines[d.first].id]; val dh = heights[lines[d.first].id]; if (t != null && dh != null && center > t + dh / 2f) { move(b.first + (d.last - d.first + 1)); return } }
        bs.getOrNull(bi - 1)?.let { u -> val t = tops[lines[u.first].id]; val uh = heights[lines[u.first].id]; if (t != null && uh != null && center < t + uh / 2f) move(u.first) }
    }

    // Continuous in the keyboard height (not a boolean switch) so the toolbar never steps when the keyboard finishes hiding.
    val imeDp = with(density) { androidx.compose.foundation.layout.WindowInsets.ime.getBottom(density).toDp() }
    val kbFrac = (imeDp / 90.dp).coerceIn(0f, 1f)
    val restGap = 24.dp + navBottom()
    val gap = restGap + (8.dp - restGap) * kbFrac
    androidx.compose.runtime.CompositionLocalProvider(LocalToolHint provides toast) {
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } }) {
        val tint by animateColorAsState(if (colorKey.isEmpty()) Color.Transparent else c.tone(FolderStyle.of(colorKey).bg).copy(alpha = 0.7f), tween(350), label = "tint")
        val embedded = LocalEditorEmbedded.current
        val (insetL, insetR) = com.nsa.notes.ui.rawSideInsets()
        Box(Modifier.fillMaxSize().let { if (embedded) it.padding(horizontal = 8.dp, vertical = 14.dp).clip(RoundedCornerShape(32.dp)) else it }.drawBehind {
            // Full-screen notes colour the side safe areas too, so no differently coloured strip shows beside the page.
            val l = if (embedded) 0f else insetL.toPx(); val r = if (embedded) 0f else insetR.toPx()
            drawRect(tint, topLeft = androidx.compose.ui.geometry.Offset(-l, 0f), size = androidx.compose.ui.geometry.Size(size.width + l + r, size.height))
        })
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            // The drawing page takes the note's place: hide the note so nothing shows through behind it.
            val noteAlpha by androidx.compose.animation.core.animateFloatAsState(if (drawing != null) 0f else 1f, tween(160), label = "noteAlpha")
            Box(Modifier.widthIn(max = 720.dp).fillMaxSize().imePadding().graphicsLayer { alpha = noteAlpha }) {
                // top bar
                Row(Modifier.zIndex(1f).padding(horizontal = 24.dp).padding(top = com.nsa.notes.ui.barTop()).height(com.nsa.notes.ui.EditorBar).fadeUp(50), verticalAlignment = Alignment.CenterVertically) {
                    if (rearrange) {
                        Box(Modifier.weight(1f))
                        Box(Modifier.offset(8.dp).size(44.dp).pressable { rearrange = false; flushHistory(); toast("Arrangement saved") }.semantics { contentDescription = "Save arrangement" }, contentAlignment = Alignment.Center) {
                            Box(Modifier.size(38.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) { SvgIcon(Ico.Check, size = 20.dp, tint = Color.White, strokeWidth = 3f) }
                        }
                    } else {
                        if (LocalEditorEmbedded.current) Box(Modifier.size(44.dp))
                        else Box(Modifier.offset((-8).dp).size(44.dp).pressable(onClick = ::close), contentAlignment = Alignment.Center) { SvgIcon(Ico.ChevronLeft, size = 24.dp, tint = c.ink, strokeWidth = 2.2f) }
                        Box(Modifier.weight(1f))
                        Row(Modifier.offset(10.dp)) {
                            if (!imeVisible) Box(Modifier.size(44.dp).pressable { focusManager.clearFocus(); shareSheet = true }.semantics { contentDescription = "Share" }, contentAlignment = Alignment.Center) { SvgIcon(Ico.Share, size = 22.dp, tint = c.ink, strokeWidth = 1.8f) }
                            if (viewOnly) Box(Modifier.size(44.dp).pressable { focusManager.clearFocus(); onEdit() }.semantics { contentDescription = "Edit note" }, contentAlignment = Alignment.Center) { SvgIcon(Ico.Edit, size = 24.dp, tint = c.ink) }
                            if (folder == null && !viewOnly) Box(Modifier.size(44.dp).pressable { focusManager.clearFocus(); folderMenu = true }.semantics { contentDescription = "Choose folder" }, contentAlignment = Alignment.Center) { SvgIcon(Ico.TagIcon, size = 22.dp, tint = c.ink, strokeWidth = 1.8f) }
                            Box(Modifier.size(44.dp).pressable { focusManager.clearFocus(); menu = true }.semantics { contentDescription = "More" }, contentAlignment = Alignment.Center) { SvgIcon(Ico.Palette, size = 22.dp, tint = c.ink, strokeWidth = 1.8f) }
                        }
                    }
                }
                // content
                // The note scrolls edge to edge, fading out under the top bar and status bar and behind the floating toolbar.
                // `topSpace` and `barSpace` keep its first line, last line and the focused line clear of both.
                val paneEdge = if (embedded) 14.dp else 0.dp
                val noteScroll = rememberScrollState()
                val topSpace = com.nsa.notes.ui.barTop() + com.nsa.notes.ui.EditorBar - paneEdge
                val barSpace = if (viewOnly) 24.dp else gap + 52.dp + 20.dp - paneEdge
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides clearOfBars(topSpace, barSpace)) {
                Column(
                    Modifier.fillMaxSize().padding(vertical = paneEdge).fadeEdges(topSpace, barSpace) { noteScroll.value }
                        .verticalScroll(noteScroll).padding(horizontal = 24.dp).padding(top = topSpace, bottom = barSpace).fadeUp(100),
                ) {
                    if (folder != null) Row(
                        Modifier.height(40.dp).shadow(7.dp, RoundedCornerShape(20.dp), ambientColor = Color(0xFF8A4A1E).copy(alpha = .38f), spotColor = Color(0xFF8A4A1E).copy(alpha = .38f)).clip(RoundedCornerShape(20.dp)).background(if (colorKey.isEmpty()) c.peach else c.tone(FolderStyle.of(colorKey).bg).copy(alpha = 0.9f).compositeOver(c.surface)).pressable(enabled = !rearrange && !viewOnly) { focusManager.clearFocus(); folderMenu = true }.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        com.nsa.notes.ui.FolderIcon(folder.style, 20.dp)
                        T(folder.name, 15f, FontWeight.Normal, c.ink)
                        if (!viewOnly) SvgIcon(Ico.ChevronDown, size = 16.dp, tint = c.ink, strokeWidth = 2.2f)
                    }
                    // Title
                    Box(Modifier.padding(top = 14.dp).fillMaxWidth()) {
                        if (title.isEmpty()) T(if (viewOnly) "Untitled" else "Title", 30f, FontWeight.Medium, Color(0xFFB8A090).let { if (c.dark) c.hint else it }, family = N.t.poppins, letterSpacing = -0.8f, lineHeight = 1.2f)
                        BasicTextField(
                            title, { title = it.replace("\n", "") }, enabled = !rearrange, readOnly = viewOnly, textStyle = style(N.t.poppins, 30f, FontWeight.Medium, c.ink, -0.8f, 1.2f), cursorBrush = SolidColor(c.accent),
                            modifier = Modifier.fillMaxWidth().onFocusChanged { titleFocused = it.isFocused; if (it.isFocused) focusedLine = -1L }.then(if (isNew && title.isEmpty()) Modifier.focusRequester(remember { FocusRequester() }.also { r -> LaunchedEffect(Unit) { delay(350); runCatching { r.requestFocus() } } }) else Modifier),
                            keyboardOptions = KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                        )
                    }
                    // Body
                    Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val wobble by androidx.compose.animation.core.rememberInfiniteTransition(label = "wobble").animateFloat(
                            -1f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(230, easing = androidx.compose.animation.core.FastOutSlowInEasing), androidx.compose.animation.core.RepeatMode.Reverse), label = "w",
                        )
                        if (rearrange) blockRanges().forEachIndexed { bi, r ->
                            val first = lines[r.first]
                            androidx.compose.runtime.key(first.id) {
                                val dragging = r.any { lines[it].id == dragId }
                                Box(
                                    Modifier.onGloballyPositioned { tops[first.id] = it.positionInParent().y; heights[first.id] = it.size.height.toFloat() }
                                        .zIndex(if (dragging) 1f else 0f)
                                        .graphicsLayer {
                                            translationY = if (dragging) dragStartTop + dragY - (tops[first.id] ?: dragStartTop) else 0f
                                            val sc = if (dragging) 1.03f else 1f; scaleX = sc; scaleY = sc
                                            rotationZ = if (dragging) 0f else wobble * 0.45f * (if (bi % 2 == 0) 1f else -1f)   // tiny "jiggle" while rearranging
                                        }
                                        .pointerInput(first.id) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = { dragId = first.id; dragStartTop = tops[first.id] ?: 0f; dragY = 0f },
                                                onDrag = { ch, amount -> ch.consume(); dragY += amount.y; reorderStep() },
                                                onDragEnd = { dragId = -1L; dragY = 0f },
                                                onDragCancel = { dragId = -1L; dragY = 0f },
                                            )
                                        },
                                ) {
                                    if (first.kind.isText) {
                                        Row(
                                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (dragging) c.peach else c.surface.copy(alpha = if (c.dark) 0.08f else 0.6f))
                                                .border(1.dp, if (dragging) c.accent else c.outline, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        ) {
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                r.forEach { ix -> val ln = lines[ix]; androidx.compose.runtime.key(ln.id) { LineRow(ln, false, requester(ln.id), true, dragging, {}, {}, { false }, {}, grouped = true) } }
                                            }
                                            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { SvgIcon(Ico.Grip, size = 20.dp, tint = c.muted, strokeWidth = 2f) }
                                        }
                                    } else LineRow(first, false, requester(first.id), true, dragging, {}, {}, { false }, {})
                                }
                            }
                        } else lines.forEachIndexed { i, line ->
                            androidx.compose.runtime.key(line.id) {
                                val dragging = dragId == line.id
                                Box(
                                    Modifier.onGloballyPositioned { tops[line.id] = it.positionInParent().y; heights[line.id] = it.size.height.toFloat() }
                                        .then(
                                            if (!rearrange) Modifier else Modifier.zIndex(if (dragging) 1f else 0f)
                                                .graphicsLayer { translationY = if (dragging) dragStartTop + dragY - (tops[line.id] ?: dragStartTop) else 0f; val sc = if (dragging) 1.03f else 1f; scaleX = sc; scaleY = sc }
                                                .pointerInput(line.id) {
                                                    detectDragGesturesAfterLongPress(
                                                        onDragStart = { dragId = line.id; dragStartTop = tops[line.id] ?: 0f; dragY = 0f },
                                                        onDrag = { ch, amount -> ch.consume(); dragY += amount.y; reorderStep() },
                                                        onDragEnd = { dragId = -1L; dragY = 0f },
                                                        onDragCancel = { dragId = -1L; dragY = 0f },
                                                    )
                                                },
                                        ),
                                ) {
                                    LineRow(
                                        line, i == 0 && lines.size == 1 && line.text.isEmpty() && !rearrange && !viewOnly, requester(line.id), rearrange, dragging,
                                        onChange = { v -> lines.indexOf(line).let { at -> if (at >= 0) onLineChange(at, v) } }, onFocus = { focusedLine = line.id; titleFocused = false },
                                        onBackspace = { lines.indexOf(line).let { at -> at >= 0 && onBackspaceAtStart(at) } }, onToggleDone = { line.done = !line.done },
                                        onEdit = { drawing = lines.indexOf(line) },
                                        onOpenImage = { focusManager.clearFocus(); val names = imageNames(); onViewImage(names, names.indexOf(line.text).coerceAtLeast(0)) },
                                        onElementMenu = { focusManager.clearFocus(); elementMenu = line.id },
                                        menuItems = if (elementMenu == line.id) elementMenuItems(line) else null, onDismissMenu = { elementMenu = null },
                                        onRemove = { pendingRemove = line.id },
                                        onDividerLongPress = { enterRearrange() },
                                    )
                                }
                            }
                        }
                        // Tap the empty area under the note to add/continue a line
                        if (!rearrange && !viewOnly) Box(Modifier.fillMaxWidth().height(160.dp).pressable(scaleDown = 1f) {
                            val last = lines.lastOrNull()
                            if (last == null || last.text.isNotEmpty() || !last.kind.isText) { val nl = Line(nextId++, Kind.Para, ""); lines.add(nl); focusRequest = nl.id } else focusRequest = last.id
                        })
                    }
                }
                }
                // hide-keyboard button
                androidx.compose.animation.AnimatedVisibility(
                    imeVisible && !rearrange, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = gap + 52.dp + 10.dp),
                    enter = androidx.compose.animation.fadeIn(tween(160)) + androidx.compose.animation.scaleIn(tween(200), 0.8f), exit = androidx.compose.animation.fadeOut(tween(120)) + androidx.compose.animation.scaleOut(tween(120), 0.8f),
                ) {
                    Box(
                        Modifier.size(44.dp).shadow(6.dp, CircleShape, ambientColor = c.accent.copy(alpha = .15f), spotColor = c.accent.copy(alpha = .15f)).background(c.nav, CircleShape)
                            .border(BorderStroke(1.dp, if (c.dark) c.outlineSoft else Color(0xFFF3DFD0)), CircleShape).clip(CircleShape)
                            .pressable(scaleDown = 0.88f) { focusManager.clearFocus() }.semantics { contentDescription = "Hide keyboard" },
                        contentAlignment = Alignment.Center,
                    ) { SvgIcon(Ico.KeyboardHide, size = 22.dp, tint = c.ink, strokeWidth = 1.8f) }
                }
                // toolbar
                val bar = Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp).padding(bottom = gap)
                if (rearrange) RearrangeBar(bar, undoStack.isNotEmpty() || (lastRecorded != null && lastRecorded != bodyNow), redoStack.isNotEmpty(), ::undo, ::redo)
                else if (!viewOnly) Toolbar(
                    bar, tint = if (colorKey.isEmpty()) null else c.tone(FolderStyle.of(colorKey).bg),
                    active = lines.getOrNull(indexOfFocused())?.let { it.fmt + (if (styleMode) "A" else "") + (if (it.kind == Kind.Check) "C" else "") + (if (it.kind == Kind.Bullet) "L" else "") }.orEmpty(),
                    canUndo = undoStack.isNotEmpty() || (lastRecorded != null && lastRecorded != bodyNow), canRedo = redoStack.isNotEmpty(), onUndo = ::undo, onRedo = ::redo,
                    styleMode = styleMode, boldOn = styleMode && isStyled('b'), italicOn = styleMode && isStyled('i'),
                    underlineOn = styleMode && isMarked('u'), strikeOn = styleMode && isMarked('s'), highlightOn = styleMode && isMarked('h'),
                    onText = { styleMode = !styleMode }, onBold = { applyStyle('b') }, onItalic = { applyStyle('i') }, onNormal = ::clearStyle, onCloseStyle = { styleMode = false },
                    onUnderline = { toggleMark('u') }, onStrike = { toggleMark('s') }, onHighlight = { toggleMark('h') },
                    onCheck = { toggleKind(Kind.Check) }, onList = { toggleKind(Kind.Bullet) }, onDivider = { insertBlock(Kind.Divider) },
                    onImage = pickImage, onDraw = { focusManager.clearFocus(); drawing = -1 }, onColor = { focusManager.clearFocus(); colorSheet = true },
                )
            }
        }
        // Menus & dialogs
        NoteMenu(
            menu, com.nsa.notes.ui.barTop() + com.nsa.notes.ui.EditorBar - 2.dp,
            listOf(
                MenuItem(Ico.Pin, if (pinned) "Unpin note" else "Pin note") { pinned = !pinned; menu = false; toast(if (pinned) "Note pinned" else "Note unpinned") },
                MenuItem(Ico.Share, "Share") { menu = false; shareSheet = true },
                MenuItem(Ico.Lock, if (locked) "Unlock note" else "Lock note") {
                    menu = false
                    scope.launch {
                        focusManager.clearFocus(); if (unsaved()) persist()   // a new note has to exist before it can be locked
                        if (id == 0L) toast("Write something first") else onLock(id, !locked)
                    }
                },
                MenuItem(Ico.Trash, "Delete note", destructive = true) { menu = false; confirmDelete = true },
            ),
            onDismiss = { menu = false },
        )
        NoteMenu(
            folderMenu, com.nsa.notes.ui.barTop() + com.nsa.notes.ui.EditorBar - 2.dp,
            folders.map { f -> MenuItem("", f.name, folderStyle = f.style) { folderId = f.id; folderMenu = false } } +
                MenuItem(Ico.PlusIcon, "New folder") { folderMenu = false; newFolderDialog = true },
            onDismiss = { folderMenu = false },
        )
        NewFolderDialog(newFolderDialog, { n, st -> newFolderDialog = false; onCreateFolder(n, st) { fid -> folderId = fid } }, { newFolderDialog = false })
        ColorSheet(colorSheet, colorKey, { colorKey = it }, { colorSheet = false })
        ActionSheet(
            shareSheet, "Share note", { shareSheet = false },
            listOf(
                MenuItem(Ico.ShareText, "Share as text") { shareSheet = false; shareNote() },
                MenuItem(Ico.ShareImage, "Share as image") { shareSheet = false; shareAsImage() },
            ),
        )
        shot?.let { sh ->
            NotePicture(sh) { ok ->
                shot = null
                if (!ok) toast("Couldn't make the image. Please try again.") else if (id != 0L) onShared(id)
            }
        }
        androidx.compose.animation.AnimatedVisibility(drawing != null, enter = androidx.compose.animation.fadeIn(tween(200)) + androidx.compose.animation.slideInVertically(tween(300)) { it / 10 }, exit = androidx.compose.animation.fadeOut(tween(160))) {
            val target = drawing
            val existing = target?.let { lines.getOrNull(it) }?.takeIf { it.kind == Kind.Drawing }
            DrawSheet(
                initial = existing?.text.orEmpty(),
                onCancel = { drawing = null },
                onDone = ::finishDrawing,
                onOpen = { openDrawing = it },
            )
        }
        com.nsa.notes.PlatformBackHandler(rearrange) { rearrange = false; flushHistory() }
        val pr = lines.firstOrNull { it.id == pendingRemove }
        ConfirmDialog(
            pr != null, if (pr?.kind == Kind.Drawing) "Delete this drawing? You can't undo this action." else "Delete this image? You can't undo this action.", "Delete",
            onConfirm = { pr?.let { removeLine(it.id) }; pendingRemove = null }, onDismiss = { pendingRemove = null },
        )
        ConfirmDialog(
            confirmDelete, "Are you sure you want to delete this note? You can restore it from Trash for 30 days.", "Delete",
            onConfirm = { confirmDelete = false; gone = true; closing = true; scope.launch { if (id != 0L) onTrash(id); onClose() } }, onDismiss = { confirmDelete = false },
        )
    }
    }
}

/** What goes into the picture of a note. */
private class NoteShot(val title: String, val body: List<Line>, val colorKey: String, val pictures: Map<String, androidx.compose.ui.graphics.ImageBitmap>)

private const val ShotWidth = 390          // phone width, so the picture looks like the note on a phone
private const val ShotPixels = 20_000_000f // very long notes get a smaller scale instead of running out of memory
private const val ShotMaxSide = 60_000f    // the tallest a JPEG can be is about 65,000
private const val ShotStrip = 2048         // graphics chips can't draw one very tall picture, so it is made in strips

/** Lays the whole note out off screen, draws it into a picture and opens the share sheet. Nothing shows on the page. */
@Composable
private fun NotePicture(shot: NoteShot, onDone: (Boolean) -> Unit) {
    val c = N.c
    var scale by remember { mutableStateOf(3f) }
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    var strip by remember { mutableStateOf(-1) }   // the strip being drawn
    val layer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    LaunchedEffect(shot) {
        suspend fun frames(n: Int) = repeat(n) { androidx.compose.runtime.withFrameNanos { } }
        val ok = try {
            frames(3)
            val tall = size.height / scale   // in dp
            val fit = minOf(3f, kotlin.math.sqrt(ShotPixels / (ShotWidth * tall)), ShotMaxSide / tall)
            if (fit < scale) { scale = fit; frames(3) }
            val full = size
            val picture = com.nsa.notes.data.TallPicture(full.width, full.height)
            // One strip per pass: once Android has turned a strip into a bitmap it forgets what was inside, so the next needs a fresh drawing.
            for (i in 0 until (full.height + ShotStrip - 1) / ShotStrip) { strip = i; frames(2); picture.add(layer.toImageBitmap(), i * ShotStrip) }
            picture.share(shot.title)
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) {
            com.nsa.notes.CrashReporter.record("share note as image", e); false
        }
        onDone(ok)
    }
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(scale, 1f), LocalEditorEmbedded provides true, LocalReadyImages provides shot.pictures,
    ) {
        val tint = if (shot.colorKey.isEmpty()) Color.Transparent else c.tone(FolderStyle.of(shot.colorKey).bg).copy(alpha = 0.7f)
        Column(
            Modifier.clearAndSetSemantics { }
                .layout { m, _ ->
                    val p = m.measure(androidx.compose.ui.unit.Constraints.fixedWidth(ShotWidth.dp.roundToPx()))
                    size = androidx.compose.ui.unit.IntSize(p.width, p.height)
                    layout(0, 0) { p.place(0, 0) }
                }
                .drawWithContent {
                    // Drawn into the strip only, never on screen.
                    val h = this.size.height.toInt(); val w = this.size.width.toInt(); val top = strip * ShotStrip
                    if (top in 0 until h) layer.record(androidx.compose.ui.unit.IntSize(w, minOf(ShotStrip, h - top))) {
                        drawContext.canvas.save(); drawContext.canvas.translate(0f, -top.toFloat())
                        this@drawWithContent.drawContent()
                        drawContext.canvas.restore()
                    }
                }
                .drawBehind {
                    drawRect(c.bg); drawRect(Brush.verticalGradient(listOf(c.blobE, c.bg.copy(alpha = 0f)), 0f, 460.dp.toPx())); drawRect(tint)
                }
                .padding(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 36.dp),
        ) {
            if (shot.title.isNotEmpty()) T(shot.title, 30f, FontWeight.Medium, c.ink, family = N.t.poppins, letterSpacing = -0.8f, lineHeight = 1.2f)
            if (shot.body.isNotEmpty()) Column(Modifier.padding(top = if (shot.title.isEmpty()) 0.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                shot.body.forEach { l -> androidx.compose.runtime.key(l.id) { LineRow(l, false, remember { FocusRequester() }, false, false, {}, {}, { false }, {}) } }
            }
        }
    }
}

/** Apple-Notes style horizontal pill of actions that pops up above (or below) the tapped element. */
@Composable
private fun ElementDropdown(items: List<MenuItem>, onDismiss: () -> Unit) {
    val c = N.c
    val pos = remember {
        object : androidx.compose.ui.window.PopupPositionProvider {
            override fun calculatePosition(anchorBounds: androidx.compose.ui.unit.IntRect, windowSize: androidx.compose.ui.unit.IntSize, layoutDirection: androidx.compose.ui.unit.LayoutDirection, popupContentSize: androidx.compose.ui.unit.IntSize): androidx.compose.ui.unit.IntOffset {
                val x = (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(8, (windowSize.width - popupContentSize.width - 8).coerceAtLeast(8))
                val above = anchorBounds.top - popupContentSize.height - 8
                val y = if (above >= 24) above else (anchorBounds.top + 12).coerceAtLeast(24)
                return androidx.compose.ui.unit.IntOffset(x, y)
            }
        }
    }
    androidx.compose.ui.window.Popup(pos, onDismissRequest = onDismiss) {
        Row(
            Modifier.shadow(14.dp, RoundedCornerShape(16.dp), ambientColor = c.shadow.copy(alpha = .25f), spotColor = c.shadow.copy(alpha = .25f))
                .background(c.surface, RoundedCornerShape(16.dp)).padding(horizontal = 4.dp),
        ) {
            items.forEachIndexed { i, item ->
                if (i > 0) Box(Modifier.align(Alignment.CenterVertically).size(1.dp, 22.dp).background(c.divider))
                Box(Modifier.height(44.dp).clip(RoundedCornerShape(12.dp)).pressable(scaleDown = 0.95f) { item.onClick() }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    T(item.label, 15f, FontWeight.Medium, if (item.destructive) c.danger else c.ink)
                }
            }
        }
    }
}

/** Bottom sheet with a title and tappable rows (share options, element actions). */
@Composable
private fun ActionSheet(visible: Boolean, title: String, onDismiss: () -> Unit, items: List<MenuItem>) {
    val c = N.c
    com.nsa.notes.ui.Scrim(visible, alpha = 0.32f, onDismiss = onDismiss)
    androidx.compose.animation.AnimatedVisibility(
        visible, Modifier.fillMaxSize(),
        enter = androidx.compose.animation.slideInVertically(tween(360, easing = com.nsa.notes.ui.SpringyOut)) { it } + androidx.compose.animation.fadeIn(tween(200)),
        exit = androidx.compose.animation.slideOutVertically(tween(220)) { it } + androidx.compose.animation.fadeOut(tween(180)),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().shadow(24.dp, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .background(c.surface, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).androidxNoClick()
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp + navBottom()),
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp, 4.dp).clip(CircleShape).background(c.outline))
                T(title, 18f, FontWeight.Bold, c.ink, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp, start = 4.dp))
                items.forEach { item ->
                    Row(
                        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(16.dp)).pressable(scaleDown = 0.98f) { item.onClick() }.padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        SvgIcon(item.icon, size = 24.dp, tint = if (item.destructive) c.danger else c.ink, strokeWidth = 1.8f)
                        T(item.label, 16f, FontWeight.Medium, if (item.destructive) c.danger else c.ink)
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun LineRow(
    line: Line, showHint: Boolean, requester: FocusRequester, rearrange: Boolean, dragging: Boolean, onChange: (TextFieldValue) -> Unit, onFocus: () -> Unit,
    onBackspace: () -> Boolean, onToggleDone: () -> Unit, onEdit: () -> Unit = {}, onOpenImage: () -> Unit = {}, onElementMenu: () -> Unit = {}, onRemove: () -> Unit = {}, grouped: Boolean = false, onDividerLongPress: () -> Unit = {},
    menuItems: List<MenuItem>? = null, onDismissMenu: () -> Unit = {},
) {
    val c = N.c
    val viewOnly = LocalEditorEmbedded.current
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    if (line.kind == Kind.Divider) {
        Box(
            Modifier.fillMaxWidth().height(28.dp).combinedClickable(src, null, enabled = !rearrange && !viewOnly, onLongClick = onDividerLongPress, onClick = onElementMenu).semantics { contentDescription = "Divider" },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.fillMaxWidth().height(2.dp).clip(CircleShape).background(if (dragging) c.accent else c.outline))
            if (menuItems != null) ElementDropdown(menuItems, onDismissMenu)
        }
        return
    }
    if (line.kind == Kind.Image || line.kind == Kind.Drawing) {
        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            if (menuItems != null) ElementDropdown(menuItems, onDismissMenu)
            Box(
                if (viewOnly) Modifier.combinedClickable(src, null, enabled = line.kind == Kind.Image, onClick = onOpenImage)
                else Modifier.combinedClickable(src, null, enabled = !rearrange, onLongClick = onDividerLongPress, onClick = onElementMenu),
            ) {
                if (rearrange) {
                    // Compact tiles while rearranging so blocks are short and easy to move around.
                    if (line.kind == Kind.Image) NoteImage(line.text, Modifier.fillMaxWidth().height(76.dp), fixedHeight = true)
                    else Row(
                        Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(14.dp)).background(c.surface.copy(alpha = if (c.dark) 0.08f else 0.6f)).border(1.dp, c.outlineSoft, RoundedCornerShape(14.dp)).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) { SvgIcon(Ico.DrawPen2, size = 22.dp, tint = c.accent, strokeWidth = 1.8f); T("Drawing", 15f, FontWeight.Medium, c.ink2) }
                } else if (line.kind == Kind.Image) NoteImage(line.text, Modifier.fillMaxWidth()) else DrawingView(line.text)
            }
            if (viewOnly) Unit else if (!rearrange) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(32.dp).clip(CircleShape).background(c.surface.copy(alpha = 0.92f)).pressable(scaleDown = 0.85f, onClick = onRemove).semantics { contentDescription = "Delete" }, contentAlignment = Alignment.Center) {
                SvgIcon(Ico.Close, size = 16.dp, tint = c.ink, strokeWidth = 2.4f)
            } else Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(32.dp).clip(CircleShape).background(c.surface.copy(alpha = 0.92f)), contentAlignment = Alignment.Center) {
                SvgIcon(Ico.Grip, size = 18.dp, tint = c.muted, strokeWidth = 2f)
            }
        }
        return
    }
    val textStyle = when (line.kind) {
        Kind.Heading -> style(N.t.jakarta, 17f, FontWeight.SemiBold, c.accentDark)
        Kind.Check -> style(N.t.jakarta, 17f, FontWeight.Normal, if (line.done) c.muted else c.ink, 0f, 1.3f).copy(textDecoration = if (line.done) TextDecoration.LineThrough else TextDecoration.None)
        Kind.Bullet -> style(N.t.jakarta, 16f, FontWeight.Normal, c.ink, 0f, 1.4f)
        else -> style(N.t.jakarta, 17f, FontWeight.Normal, c.ink, 0f, 1.6f)
    }
    val hl = if (c.dark) Color(0x66FFB74D) else Color(0xFFFFE08A)
    val deco = buildList { if ('u' in line.fmt.substringBefore(';')) add(TextDecoration.Underline); if ('s' in line.fmt.substringBefore(';') || (line.kind == Kind.Check && line.done)) add(TextDecoration.LineThrough) }
    val styled = textStyle.copy(
        textDecoration = if (deco.isEmpty()) TextDecoration.None else TextDecoration.combine(deco),
        background = if ('h' in line.fmt.substringBefore(';')) hl else Color.Unspecified,
    )
    val boxMod = if (rearrange && !grouped) Modifier.clip(RoundedCornerShape(16.dp)).background(if (dragging) c.peach else c.surface.copy(alpha = if (c.dark) 0.08f else 0.6f))
        .border(1.dp, if (dragging) c.accent else c.outline, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 8.dp) else Modifier
    Row(Modifier.fillMaxWidth().then(boxMod), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        when (line.kind) {
            Kind.Check -> {
                val bg by animateColorAsState(if (line.done) c.accent else Color.Transparent, tween(200), label = "cb")
                Box(
                    Modifier.padding(top = 2.dp).size(22.dp).clip(RoundedCornerShape(7.dp)).background(bg)
                        .border(if (line.done) 0.dp else 2.dp, c.checkBorder, RoundedCornerShape(7.dp)).pressable(enabled = !rearrange && !viewOnly, scaleDown = 0.85f, onClick = onToggleDone),
                    contentAlignment = Alignment.Center,
                ) { if (line.done) SvgIcon(Ico.Check, size = 14.dp, tint = Color.White, strokeWidth = 3.5f) }
            }
            Kind.Bullet -> Box(Modifier.padding(start = 8.dp, end = 0.dp, top = 11.dp).size(6.dp).clip(CircleShape).background(c.accent))
            else -> {}
        }
        Box(Modifier.weight(1f)) {
            if (line.text.isEmpty() && showHint) T("Start writing your note...", 17f, FontWeight.Normal, c.hint, lineHeight = 1.6f)
            BasicTextField(
                guarded(line.value), { nv -> unguard(nv, line.value, onChange, onBackspace) }, enabled = !rearrange, readOnly = viewOnly, keyboardOptions = KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences), textStyle = styled, cursorBrush = SolidColor(c.accent), visualTransformation = remember(line.fmt, hl) { spanTransformation(line.fmt, hl) },
                modifier = Modifier.fillMaxWidth().focusRequester(requester).onFocusChanged { if (it.isFocused) onFocus() }
                    .onPreviewKeyEvent { e ->
                        if (!viewOnly && e.type == KeyEventType.KeyDown && e.key == Key.Backspace && line.value.selection.collapsed && line.value.selection.start == 0) onBackspace() else false
                    },
            )
        }
        if (rearrange && !grouped) Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { SvgIcon(Ico.Grip, size = 20.dp, tint = c.muted, strokeWidth = 2f) }
    }
}

/** Fades the content to nothing over its [top] and [bottom] edges, whatever is drawn behind it. */
internal fun Modifier.fadeEdges(top: androidx.compose.ui.unit.Dp, bottom: androidx.compose.ui.unit.Dp, lead: androidx.compose.ui.unit.Dp = 46.dp, scroll: () -> Int): Modifier =
    graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val b = bottom.toPx()
        // The fade reaches a little below the bar once the page is scrolled, never over its first line at rest.
        val past = scroll().toFloat()
        val from = (top - lead).toPx(); val to = top.toPx() + minOf(past, 56.dp.toPx())
        // Smoothstep stops: no visible start or end line.
        val stops = Array(13) { i -> val x = i / 12f; x to Color.Black.copy(alpha = x * x * (3f - 2f * x)) }
        drawRect(
            Brush.verticalGradient(*stops, startY = from, endY = to),
            size = androidx.compose.ui.geometry.Size(size.width, to), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
        )
        if (b > 0f) drawRect(
            Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - b, endY = size.height),
            topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - b), size = androidx.compose.ui.geometry.Size(size.width, b),
            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
        )
    }

/** Scrolls the focused line clear of the [top] and [bottom] space that the bars cover. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun clearOfBars(top: androidx.compose.ui.unit.Dp, bottom: androidx.compose.ui.unit.Dp): androidx.compose.foundation.gestures.BringIntoViewSpec {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val topPx = with(density) { top.toPx() }; val bottomPx = with(density) { bottom.toPx() }
    return remember(topPx, bottomPx) {
        object : androidx.compose.foundation.gestures.BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val lo = topPx; val hi = (containerSize - bottomPx).coerceAtLeast(lo)
                val end = offset + size
                return when {
                    offset >= lo && end <= hi -> 0f
                    offset < lo && end > hi -> 0f
                    offset < lo || size > hi - lo -> offset - lo
                    else -> end - hi
                }
            }
        }
    }
}

/** Compact floating toolbar: nine tools that fit one row, plus a text-style row (Normal, B, I, U, S, highlight, close). */
@Composable
private fun Toolbar(
    modifier: Modifier, active: String, canUndo: Boolean, canRedo: Boolean, onUndo: () -> Unit, onRedo: () -> Unit, onText: () -> Unit, onCheck: () -> Unit, onList: () -> Unit,
    onHighlight: () -> Unit, onUnderline: () -> Unit, onStrike: () -> Unit, onDivider: () -> Unit, onImage: () -> Unit, onDraw: () -> Unit, onColor: () -> Unit,
    tint: Color? = null, styleMode: Boolean = false, boldOn: Boolean = false, italicOn: Boolean = false, underlineOn: Boolean = false, strikeOn: Boolean = false, highlightOn: Boolean = false,
    onBold: () -> Unit = {}, onItalic: () -> Unit = {}, onNormal: () -> Unit = {}, onCloseStyle: () -> Unit = {},
) {
    val c = N.c
    val shape = RoundedCornerShape(28.dp)
    val bg = tint?.copy(alpha = 0.55f)?.compositeOver(c.nav) ?: c.nav
    // Hugs its buttons: full width on phones, capped on wide windows so the pill is never padded with empty space.
    val base = modifier.widthIn(max = 500.dp).fillMaxWidth().height(52.dp)
        .background(bg, shape).border(BorderStroke(1.dp, if (c.dark) c.outlineSoft else Color(0xFFF3DFD0)), shape).clip(shape)
    BoxWithConstraints(base) {
        if (styleMode) {
            Row(Modifier.fillMaxSize().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                ToolLabel("Normal", "Normal text", false, onNormal, Modifier.weight(1.9f), FontWeight.Normal, false, TextDecoration.None, 14f)
                ToolLabel("B", "Bold", boldOn, onBold, Modifier.weight(1f), FontWeight.Bold, false, TextDecoration.None)
                ToolLabel("I", "Italic", italicOn, onItalic, Modifier.weight(1f), FontWeight.Normal, true, TextDecoration.None)
                ToolLabel("U", "Underline", underlineOn, onUnderline, Modifier.weight(1f), FontWeight.Normal, false, TextDecoration.Underline)
                ToolLabel("S", "Strikethrough", strikeOn, onStrike, Modifier.weight(1f), FontWeight.Normal, false, TextDecoration.LineThrough)
                ToolIcon(Ico.Marker, highlightOn, onHighlight, Modifier.weight(1f), label = "Highlight")
                Box(
                    Modifier.weight(1f).height(40.dp).padding(horizontal = 2.dp).clip(CircleShape).background(c.peach).pressable(scaleDown = 0.88f, onClick = onCloseStyle).semantics { contentDescription = "Close" },
                    contentAlignment = Alignment.Center,
                ) { SvgIcon(Ico.Close, size = 18.dp, tint = c.accent, strokeWidth = 2.6f) }
            }
        } else {
            val itemW = 54.dp
            val sc = rememberScrollState()
            Row(Modifier.fillMaxSize().horizontalScroll(sc).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                ToolIcon(Ico.TextA, 'A' in active, onText, Modifier.width(itemW), label = "Text style")
                ToolIcon(Ico.Checklist, 'C' in active, onCheck, Modifier.width(itemW), label = "Checklist")
                ToolIcon(Ico.ListBullets, 'L' in active, onList, Modifier.width(itemW), label = "Bullets")
                ToolIcon(Ico.Image, false, onImage, Modifier.width(itemW), label = "Insert images")
                ToolIcon(Ico.DrawPen2, false, onDraw, Modifier.width(itemW), label = "Draw")
                ToolIcon(Ico.Separator, false, onDivider, Modifier.width(itemW), label = "Divider")
                ToolIcon(Ico.PaletteColor, false, onColor, Modifier.width(itemW), label = "Note color")
                ToolIcon(Ico.Undo, false, onUndo, Modifier.width(itemW), enabled = canUndo, label = "Undo")
                ToolIcon(Ico.Redo, false, onRedo, Modifier.width(itemW), enabled = canRedo, label = "Redo")
            }
            // Soft fades at the edges that still have icons to scroll to.
            val fadeL by animateFloatAsState(if (sc.value > 4) 1f else 0f, tween(150), label = "fl")
            val fadeR by animateFloatAsState(if (sc.value < sc.maxValue - 4) 1f else 0f, tween(150), label = "fr")
            Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().width(26.dp).graphicsLayer { alpha = fadeL }.background(Brush.horizontalGradient(listOf(bg, Color.Transparent))))
            Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(26.dp).graphicsLayer { alpha = fadeR }.background(Brush.horizontalGradient(listOf(Color.Transparent, bg))))
        }
    }
}

/** Shown instead of the toolbar while rearranging: just undo / redo. */
@Composable
private fun RearrangeBar(modifier: Modifier, canUndo: Boolean, canRedo: Boolean, onUndo: () -> Unit, onRedo: () -> Unit) {
    val c = N.c
    val shape = RoundedCornerShape(28.dp)
    Row(
        modifier.height(52.dp).shadow(8.dp, shape, ambientColor = c.accent.copy(alpha = .10f), spotColor = c.accent.copy(alpha = .10f))
            .background(c.nav, shape).border(BorderStroke(1.dp, if (c.dark) c.outlineSoft else Color(0xFFF3DFD0)), shape).clip(shape).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        T("Hold and drag to reorder", 13f, FontWeight.Medium, c.muted, modifier = Modifier.padding(horizontal = 10.dp))
        ToolIcon(Ico.Undo, false, onUndo, Modifier.width(48.dp), enabled = canUndo, label = "Undo")
        ToolIcon(Ico.Redo, false, onRedo, Modifier.width(48.dp), enabled = canRedo, label = "Redo")
    }
}

/** Long-pressing a toolbar button tells the user what it does. */
private val LocalToolHint = androidx.compose.runtime.compositionLocalOf<(String) -> Unit> { {} }

private val toolHints = mapOf(
    "Text style" to "Text style: bold, italic, underline, strikethrough and highlight for the selected text",
    "Checklist" to "Checklist: turn this line into a to-do item",
    "Bullets" to "Bullets: turn this line into a bullet point",
    "Insert images" to "Insert images: add one or more pictures from your gallery",
    "Draw" to "Draw: sketch or handwrite on a canvas inside the note",
    "Divider" to "Divider: add a line to separate sections",
    "Note color" to "Note colour: choose a background colour for this note",
    "Undo" to "Undo: reverse your last change",
    "Redo" to "Redo: bring back the change you undid",
    "Highlight" to "Highlight: mark the selected text with a highlighter",
    "Normal text" to "Normal: remove bold, italic and other styling",
    "Bold" to "Bold: make the selected text bold",
    "Italic" to "Italic: slant the selected text",
    "Underline" to "Underline: underline the selected text",
    "Strikethrough" to "Strikethrough: cross out the selected text",
)

@Composable
private fun ToolLabel(text: String, desc: String, on: Boolean, onClick: () -> Unit, modifier: Modifier, weight: FontWeight, italic: Boolean, deco: TextDecoration, size: Float = 17f) {
    val c = N.c
    val bg by animateColorAsState(if (on) c.peach else Color.Transparent, tween(180), label = "tl")
    val hint = LocalToolHint.current
    Box(modifier.semantics { contentDescription = desc }.height(40.dp).padding(horizontal = 2.dp).clip(RoundedCornerShape(14.dp)).background(bg).pressable(scaleDown = 0.88f, onLongClick = { hint(toolHints[desc] ?: desc) }, onClick = onClick), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.text.BasicText(
            text, style = style(N.t.jakarta, size, weight, if (on) c.accent else c.ink)
                .copy(fontStyle = if (italic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal, textDecoration = deco),
        )
    }
}

@Composable
private fun ToolIcon(icon: String, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, label: String = icon) {
    val c = N.c
    val bg by animateColorAsState(if (on) c.peach else Color.Transparent, tween(180), label = "tb")
    val hint = LocalToolHint.current
    Box(modifier.semantics { contentDescription = label }.height(40.dp).padding(horizontal = 2.dp).clip(RoundedCornerShape(14.dp)).background(bg).pressable(enabled = enabled, scaleDown = 0.82f, onLongClick = { hint(toolHints[label] ?: label) }, onClick = onClick), contentAlignment = Alignment.Center) {
        SvgIcon(icon, size = 22.dp, tint = if (on) c.accent else if (enabled) c.ink else c.hint, strokeWidth = 1.8f)
    }
}

/** Bottom sheet with every colour a note can use. */
@Composable
private fun ColorSheet(visible: Boolean, selected: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val c = N.c
    com.nsa.notes.ui.Scrim(visible, alpha = 0.001f, onDismiss = onDismiss)
    androidx.compose.animation.AnimatedVisibility(
        visible, Modifier.fillMaxSize(),
        enter = androidx.compose.animation.slideInVertically(tween(380, easing = com.nsa.notes.ui.SpringyOut)) { it } + androidx.compose.animation.fadeIn(tween(200)),
        exit = androidx.compose.animation.slideOutVertically(tween(240)) { it } + androidx.compose.animation.fadeOut(tween(200)),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().shadow(24.dp, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .background(c.surface, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .androidxNoClick().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 28.dp + navBottom()),
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp, 4.dp).clip(CircleShape).background(c.outline))
                Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    FolderStyle.noteColors.chunked(5).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            row.forEach { st ->
                                val sel = st.key == selected
                                Box(
                                    Modifier.size(48.dp).clip(CircleShape).background(c.tone(st.bg))
                                        .border(if (sel) 2.dp else 1.dp, if (sel) c.accent else c.outlineSoft, CircleShape)
                                        .pressable(scaleDown = 0.88f) { onPick(st.key) },
                                    contentAlignment = Alignment.Center,
                                ) { if (sel) SvgIcon(Ico.Check, size = 20.dp, tint = c.accent, strokeWidth = 3f) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.androidxNoClick(): Modifier = this.then(Modifier.clickable(remember0, null) {})
private val remember0 = androidx.compose.foundation.interaction.MutableInteractionSource()

@Composable
private fun Modifier.androidxHScroll(): Modifier = this.horizontalScroll(rememberScrollState())
