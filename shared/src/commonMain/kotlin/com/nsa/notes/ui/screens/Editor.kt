package com.nsa.notes.ui.screens

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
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

private fun spanTransformation(fmt: String): androidx.compose.ui.text.input.VisualTransformation {
    val spans = parseSpans(fmtSpans(fmt))
    if (spans.isEmpty()) return androidx.compose.ui.text.input.VisualTransformation.None
    return androidx.compose.ui.text.input.VisualTransformation { t ->
        androidx.compose.ui.text.input.TransformedText(
            androidx.compose.ui.text.buildAnnotatedString {
                append(t.text)
                spans.forEach { r ->
                    val a = r.a.coerceIn(0, t.length); val b = r.b.coerceIn(a, t.length)
                    addStyle(if (r.flag == 'b') androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold) else androidx.compose.ui.text.SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic), a, b)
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
 * The note editor (screens 9-12): title, folder chip, block-based body with checklist/bullets/headings,
 * a floating formatting toolbar, the note menu and the delete confirmation. Edits autosave.
 */
@Composable
fun EditorScreen(
    noteId: Long?, initialFolderId: Long?, folders: List<FolderEntity>, onClose: () -> Unit,
    load: suspend (Long) -> NoteEntity?, save: suspend (NoteEntity) -> Long,
    onTrash: (Long) -> Unit, onDuplicate: (Long) -> Unit, onShared: (Long) -> Unit, toast: (String) -> Unit, onExport: (Long) -> Unit = {},
) {
    val c = N.c
    val scope = rememberCoroutineScope()
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    var loaded by rememberSaveable { mutableStateOf(noteId == null) }
    var id by rememberSaveable { mutableLongStateOf(noteId ?: 0L) }
    var title by rememberSaveable { mutableStateOf("") }
    var savedBody by rememberSaveable { mutableStateOf("") }
    var folderId by rememberSaveable { mutableStateOf(initialFolderId ?: -1L) }
    var pinned by rememberSaveable { mutableStateOf(false) }
    var locked by rememberSaveable { mutableStateOf(false) }
    var createdAt by rememberSaveable { mutableLongStateOf(0L) }
    var sharedAt by rememberSaveable { mutableLongStateOf(0L) }
    var legacyKey by rememberSaveable { mutableStateOf("") }
    var colorKey by rememberSaveable { mutableStateOf("") }
    var colorSheet by remember { mutableStateOf(false) }
    var nextId by remember { mutableLongStateOf(1L) }
    val lines = remember { mutableStateListOf<Line>() }
    val undoStack = remember { mutableStateListOf<String>() }
    val redoStack = remember { mutableStateListOf<String>() }
    var lastRecorded by remember { mutableStateOf<String?>(null) }
    var applying by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var baselineSet by remember { mutableStateOf(false) }
    var dirty by remember { mutableStateOf(false) }
    var focusedLine by remember { mutableLongStateOf(-1L) }
    var focusRequest by remember { mutableLongStateOf(-1L) }
    var menu by remember { mutableStateOf(false) }
    var folderMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var drawing by remember { mutableStateOf<Long?>(null) }   // null = closed, 0 = new drawing, else line id being edited
    val isNew = noteId == null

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
        if (isNew && title.isEmpty()) { /* keyboard opens on the title */ }
    }
    val defaultFolder = folders.firstOrNull()
    val folder = folders.firstOrNull { it.id == folderId } ?: defaultFolder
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
        val at = indexOfFocusedOrNeg()
        if (b != bodyNow) applying = true; lastRecorded = b; rebuild(b)
        if (hadFocus) lines.indices.reversed().firstOrNull { it <= at.coerceAtLeast(0) && lines[it].kind.isText }?.let { focusRequest = lines[it].id }
            ?: lines.firstOrNull { it.kind.isText }?.let { focusRequest = it.id }
    }
    fun flushHistory() { val prev = lastRecorded; if (prev != null && prev != bodyNow) { undoStack.add(prev); lastRecorded = bodyNow; redoStack.clear() } }
    fun undo() { flushHistory(); if (undoStack.isEmpty()) return; val cur = bodyNow; redoStack.add(cur); applyBody(undoStack.removeAt(undoStack.lastIndex)) }
    fun redo() { if (redoStack.isEmpty()) return; flushHistory(); undoStack.add(bodyNow); applyBody(redoStack.removeAt(redoStack.lastIndex)) }

    fun snapshot(): NoteEntity {
        val t = nowMillis()
        return NoteEntity(
            id = id, title = title.trim(), body = lines.toList().serialize(), folderId = folder?.id, pinned = pinned, locked = locked,
            createdAt = if (createdAt == 0L) t else createdAt, updatedAt = t, sharedAt = sharedAt.takeIf { it != 0L }, legacyKey = legacyKey.ifEmpty { null }, color = colorKey.ifEmpty { null },
        )
    }

    suspend fun persist() {
        val n = snapshot()
        if (n.title.isBlank() && n.body.isBlank() && id == 0L) return   // never save an empty new note
        id = save(n); if (createdAt == 0L) createdAt = n.createdAt
        saved = true
    }

    // Debounced autosave.
    LaunchedEffect(title, bodyNow, folderId, pinned, locked, colorKey, loaded) {
        if (!loaded || lines.isEmpty()) return@LaunchedEffect
        if (!baselineSet) { baselineSet = true; return@LaunchedEffect }
        dirty = true; saved = false; delay(350); persist()
    }
    fun close() { scope.launch { if (dirty) persist(); onClose() } }

    // Focus handling: new lines ask for focus through `focusRequest`.
    val requesters = remember { HashMap<Long, FocusRequester>() }
    fun requester(lineId: Long) = requesters.getOrPut(lineId) { FocusRequester() }
    LaunchedEffect(focusRequest) {
        if (focusRequest >= 0) { delay(30); runCatching { requester(focusRequest).requestFocus() }; focusRequest = -1 }
    }

    fun indexOfFocused(): Int = lines.indexOfFirst { it.id == focusedLine }.let { if (it < 0) lines.lastIndex else it }

    var styleMode by remember { mutableStateOf(false) }
    /** Where Normal/Bold/Italic apply: the selection when there is one, otherwise all the text of the note. */
    fun styleTargets(): List<Triple<Line, Int, Int>> {
        val f = lines.firstOrNull { it.id == focusedLine }
        val sel = f?.value?.selection
        return if (f != null && f.kind.isText && sel != null && !sel.collapsed) listOf(Triple(f, sel.min, sel.max))
        else lines.filter { it.kind.isText && it.text.isNotEmpty() }.map { Triple(it, 0, it.text.length) }
    }
    fun isStyled(flag: Char): Boolean { val t = styleTargets(); return t.isNotEmpty() && t.all { (l, a, b) -> covers(l.spans, flag, a, b) } }
    fun applyStyle(flag: Char) {
        val t = styleTargets(); val on = !isStyled(flag)
        t.forEach { (l, a, b) -> l.setSpans(if (on) addRange(l.spans, flag, a, b) else removeRange(l.spans, flag, a, b)) }
    }
    fun clearStyle() {
        val whole = lines.firstOrNull { it.id == focusedLine }?.value?.selection?.collapsed != false
        styleTargets().forEach { (l, a, b) ->
            l.setSpans(removeRange(removeRange(l.spans, 'b', a, b), 'i', a, b))
            if (whole && l.kind == Kind.Heading) l.kind = Kind.Para
        }
    }

    fun toggleKind(kind: Kind) {
        val i = indexOfFocused().takeIf { it >= 0 } ?: return
        val l = lines[i]; if (!l.kind.isText) return
        l.kind = if (l.kind == kind) Kind.Para else kind
    }

    fun toggleFmt(flag: Char) {
        val l = lines.getOrNull(indexOfFocused()) ?: return
        if (!l.kind.isText) return
        val fl = fmtFlags(l.fmt); l.fmt = joinFmt(if (flag in fl) fl.replace(flag.toString(), "") else (fl + flag).toList().sorted().joinToString(""), fmtSpans(l.fmt))
    }

    /** Inserts a non-text block (divider, image, drawing) after the focused line and moves the caret below it. */
    fun insertBlock(kind: Kind, payload: String = "") {
        val i = indexOfFocused().coerceAtLeast(0)
        val cur = lines.getOrNull(i)
        val at = if (cur != null && cur.kind == Kind.Para && cur.text.isEmpty()) i else i + 1
        if (at == i) { cur!!.kind = kind; cur.value = TextFieldValue(payload) } else lines.add(at, Line(nextId++, kind, payload))
        val nl = Line(nextId++, Kind.Para, ""); lines.add(at + 1, nl); focusRequest = nl.id
    }
    fun insertDivider() = insertBlock(Kind.Divider)
    val pickImage = com.nsa.notes.data.rememberImagePicker { name -> insertBlock(Kind.Image, name) }

    fun onLineChange(i: Int, v: TextFieldValue) {
        val line = lines[i]
        if (v.text.contains('\n')) {
            val cut = v.text.indexOf('\n')
            val before = v.text.substring(0, cut); val after = v.text.substring(cut + 1).replace("\n", "")
            if (before.isEmpty() && after.isEmpty() && (line.kind == Kind.Check || line.kind == Kind.Bullet)) {
                line.kind = Kind.Para; line.value = TextFieldValue(""); return
            }
            val oldSpans = line.spans
            line.value = TextFieldValue(before, TextRange(before.length))
            line.setSpans(clipSpans(oldSpans, 0, before.length))
            val nextKind = if (line.kind == Kind.Heading) Kind.Para else line.kind
            val nl = Line(nextId++, nextKind, after)
            nl.value = TextFieldValue(after, TextRange(0))
            nl.setSpans(clipSpans(oldSpans, cut + 1, cut + 1 + after.length))
            lines.add(i + 1, nl); focusRequest = nl.id
        } else { line.fmt = shiftFmt(line.fmt, line.text, v.text); line.value = v }
    }

    fun onBackspaceAtStart(i: Int): Boolean {
        val line = lines[i]
        if (line.kind != Kind.Para) { line.kind = Kind.Para; return true }
        if (i == 0) return false
        val prev = lines[i - 1]
        if (!prev.kind.isText) { lines.removeAt(i - 1); return true }
        val joinAt = prev.text.length
        val joined = prev.spans + line.spans.map { Rng(it.flag, it.a + joinAt, it.b + joinAt) }
        prev.value = TextFieldValue(prev.text + line.text, TextRange(joinAt))
        prev.setSpans(joined)
        lines.removeAt(i); focusRequest = prev.id
        return true
    }

    fun shareNote() {
        val n = snapshot()
        platformShareText((n.title.ifBlank { "Note" }) + "\n\n" + NoteBody.plain(n.body))
        if (id != 0L) onShared(id)
    }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        val tint by animateColorAsState(if (colorKey.isEmpty()) Color.Transparent else c.tone(FolderStyle.of(colorKey).bg).copy(alpha = 0.7f), tween(350), label = "tint")
        Box(Modifier.fillMaxSize().background(tint))
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 720.dp).fillMaxSize().imePadding()) {
                // top bar
                Row(Modifier.padding(horizontal = 24.dp).padding(top = safeTop(36.dp)).height(64.dp).fadeUp(50), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.offset((-8).dp).size(44.dp).pressable(onClick = ::close), contentAlignment = Alignment.Center) { SvgIcon(Ico.ChevronLeft, size = 24.dp, tint = c.ink, strokeWidth = 2.2f) }
                    Box(Modifier.weight(1f))
                    Row(Modifier.offset(10.dp)) {
                        if (isNew) Box(Modifier.size(44.dp).pressable { focusManager.clearFocus(); folderMenu = true }, contentAlignment = Alignment.Center) { SvgIcon(Ico.TagIcon, size = 22.dp, tint = if (folderId != -1L) c.accent else c.ink, strokeWidth = 1.8f, filled = folderId != -1L) }
                        else Box(Modifier.size(44.dp).pressable(onClick = ::shareNote), contentAlignment = Alignment.Center) { SvgIcon(Ico.Share, size = 22.dp, tint = c.ink, strokeWidth = 1.8f) }
                        Box(Modifier.size(44.dp).pressable { focusManager.clearFocus(); menu = true }, contentAlignment = Alignment.Center) { SvgIcon(Ico.Palette, size = 22.dp, tint = c.ink, strokeWidth = 1.8f) }
                    }
                }
                // content
                Column(
                    Modifier.fillMaxSize().padding(top = safeTop(36.dp) + 64.dp - 4.dp, bottom = 96.dp).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).fadeUp(100),
                ) {
                    val st = FolderStyle.of(folder?.style ?: "personal")
                    if (!isNew || folderId != -1L) Row(
                        Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(c.peach).pressable { folderMenu = true }.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SvgIcon(Ico.Folder, size = 18.dp, tint = c.ink, strokeWidth = 2f)
                        T(folder?.name ?: "Personal", 15f, FontWeight.Normal, c.ink)
                        SvgIcon(Ico.ChevronDown, size = 16.dp, tint = c.ink, strokeWidth = 2.2f)
                    }
                    // Title
                    Box(Modifier.padding(top = 24.dp).fillMaxWidth()) {
                        if (title.isEmpty()) T("Title", 30f, FontWeight.Medium, Color(0xFFB8A090).let { if (c.dark) c.hint else it }, family = N.t.poppins, letterSpacing = -0.8f, lineHeight = 1.2f)
                        BasicTextField(
                            title, { title = it.replace("\n", "") }, textStyle = style(N.t.poppins, 30f, FontWeight.Medium, c.ink, -0.8f, 1.2f), cursorBrush = SolidColor(c.accent),
                            modifier = Modifier.fillMaxWidth().then(if (isNew && title.isEmpty()) Modifier.focusRequester(remember { FocusRequester() }.also { r -> LaunchedEffect(Unit) { delay(350); runCatching { r.requestFocus() } } }) else Modifier),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        )
                    }
                    // Body
                    Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        lines.forEachIndexed { i, line ->
                            androidx.compose.runtime.key(line.id) {
                                LineRow(
                                    line, i == 0 && lines.size == 1 && line.text.isEmpty(), requester(line.id),
                                    onChange = { v -> lines.indexOf(line).let { at -> if (at >= 0) onLineChange(at, v) } }, onFocus = { focusedLine = line.id },
                                    onBackspace = { lines.indexOf(line).let { at -> at >= 0 && onBackspaceAtStart(at) } }, onToggleDone = { line.done = !line.done },
                                    onEdit = { drawing = line.id }, onRemove = { lines.remove(line); if (lines.isEmpty()) lines.add(Line(nextId++, Kind.Para, "")) },
                                )
                            }
                        }
                        // Tap the empty area under the note to add/continue a line
                        Box(Modifier.fillMaxWidth().height(160.dp).pressable(scaleDown = 1f) {
                            val last = lines.lastOrNull()
                            if (last == null || last.text.isNotEmpty() || !last.kind.isText) { val nl = Line(nextId++, Kind.Para, ""); lines.add(nl); focusRequest = nl.id } else focusRequest = last.id
                        })
                    }
                }
                // toolbar
                Toolbar(
                    Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp).padding(bottom = 24.dp + navBottom()).fadeUp(250),
                    active = lines.getOrNull(indexOfFocused())?.let { it.fmt + (if (styleMode) "A" else "") + (if (it.kind == Kind.Check) "C" else "") + (if (it.kind == Kind.Bullet) "L" else "") }.orEmpty(),
                    canUndo = undoStack.isNotEmpty() || (lastRecorded != null && lastRecorded != bodyNow), canRedo = redoStack.isNotEmpty(), onUndo = ::undo, onRedo = ::redo,
                    styleMode = styleMode, boldOn = styleMode && isStyled('b'), italicOn = styleMode && isStyled('i'),
                    onText = { styleMode = !styleMode }, onBold = { applyStyle('b') }, onItalic = { applyStyle('i') }, onNormal = ::clearStyle, onCloseStyle = { styleMode = false }, onCheck = { toggleKind(Kind.Check) }, onList = { toggleKind(Kind.Bullet) },
                    onHighlight = { toggleFmt('h') }, onUnderline = { toggleFmt('u') }, onStrike = { toggleFmt('s') },
                    onDivider = ::insertDivider,
                    onImage = pickImage, onDraw = { focusManager.clearFocus(); drawing = 0L },
                )
            }
        }
        // Menus & dialogs
        NoteMenu(
            menu, safeTop(36.dp) + 56.dp,
            listOf(
                MenuItem(Ico.Sparkle, "Note color") { menu = false; focusManager.clearFocus(); colorSheet = true },
                MenuItem(Ico.Pin, if (pinned) "Unpin note" else "Pin note") { pinned = !pinned; menu = false; toast(if (pinned) "Note pinned" else "Note unpinned") },
                MenuItem(Ico.Share, "Share") { menu = false; shareNote() },
                MenuItem(Ico.Upload, "Export note") { menu = false; scope.launch { persist(); if (id != 0L) onExport(id) else toast("Write something first") } },
                MenuItem(Ico.Folder, "Move to folder") { menu = false; folderMenu = true },
                MenuItem(Ico.Lock, if (locked) "Unlock note" else "Lock note") { locked = !locked; menu = false; toast(if (locked) "Locked. Find it in Folders > Locked notes" else "Note unlocked") },
                MenuItem(Ico.Duplicate, "Duplicate") { menu = false; scope.launch { persist(); if (id != 0L) onDuplicate(id) } },
                MenuItem(Ico.Trash, "Delete note", destructive = true) { menu = false; confirmDelete = true },
            ),
            onDismiss = { menu = false },
        )
        NoteMenu(
            folderMenu, safeTop(36.dp) + 56.dp,
            folders.map { f -> MenuItem(Ico.Folder, f.name) { folderId = f.id; folderMenu = false } },
            onDismiss = { folderMenu = false },
        )
        ColorSheet(colorSheet, colorKey, { colorKey = it }, { colorSheet = false })
        androidx.compose.animation.AnimatedVisibility(drawing != null, enter = androidx.compose.animation.fadeIn(tween(200)) + androidx.compose.animation.slideInVertically(tween(300)) { it / 10 }, exit = androidx.compose.animation.fadeOut(tween(160))) {
            val target = drawing
            val existing = lines.firstOrNull { it.id == target }
            DrawSheet(
                initial = existing?.text.orEmpty(),
                onCancel = { drawing = null },
                onDone = { data ->
                    if (existing != null) { if (data.isEmpty()) lines.remove(existing) else existing.value = TextFieldValue(data) }
                    else if (data.isNotEmpty()) insertBlock(Kind.Drawing, data)
                    drawing = null
                },
            )
        }
        ConfirmDialog(
            confirmDelete, "Are you sure you want to delete this note? You can't undo this action.", "Delete",
            onConfirm = { confirmDelete = false; scope.launch { if (id != 0L) onTrash(id); onClose() } }, onDismiss = { confirmDelete = false },
        )
    }
}


@Composable
private fun LineRow(
    line: Line, showHint: Boolean, requester: FocusRequester, onChange: (TextFieldValue) -> Unit, onFocus: () -> Unit,
    onBackspace: () -> Boolean, onToggleDone: () -> Unit, onEdit: () -> Unit = {}, onRemove: () -> Unit = {},
) {
    val c = N.c
    if (line.kind == Kind.Divider) { Box(Modifier.padding(vertical = 10.dp).fillMaxWidth().height(2.dp).clip(CircleShape).background(c.outline)); return }
    if (line.kind == Kind.Image || line.kind == Kind.Drawing) {
        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            if (line.kind == Kind.Image) NoteImage(line.text, Modifier.fillMaxWidth())
            else DrawingView(line.text, Modifier.pressable(scaleDown = 0.98f, onClick = onEdit))
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(32.dp).clip(CircleShape).background(c.surface.copy(alpha = 0.92f)).pressable(scaleDown = 0.85f, onClick = onRemove), contentAlignment = Alignment.Center) {
                SvgIcon(Ico.Close, size = 16.dp, tint = c.ink, strokeWidth = 2.4f)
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
    val deco = buildList { if ('u' in line.fmt) add(TextDecoration.Underline); if ('s' in line.fmt || (line.kind == Kind.Check && line.done)) add(TextDecoration.LineThrough) }
    val styled = textStyle.copy(
        textDecoration = if (deco.isEmpty()) TextDecoration.None else TextDecoration.combine(deco),
        background = if ('h' in line.fmt) (if (c.dark) Color(0x66FFB74D) else Color(0xFFFFE08A)) else Color.Unspecified,
    )
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        when (line.kind) {
            Kind.Check -> {
                val bg by animateColorAsState(if (line.done) c.accent else Color.Transparent, tween(200), label = "cb")
                Box(
                    Modifier.padding(top = 2.dp).size(22.dp).clip(RoundedCornerShape(7.dp)).background(bg)
                        .border(if (line.done) 0.dp else 2.dp, c.checkBorder, RoundedCornerShape(7.dp)).pressable(scaleDown = 0.85f, onClick = onToggleDone),
                    contentAlignment = Alignment.Center,
                ) { if (line.done) SvgIcon(Ico.Check, size = 14.dp, tint = Color.White, strokeWidth = 3.5f) }
            }
            Kind.Bullet -> Box(Modifier.padding(start = 8.dp, end = 0.dp, top = 11.dp).size(6.dp).clip(CircleShape).background(c.accent))
            else -> {}
        }
        Box(Modifier.weight(1f)) {
            if (line.text.isEmpty() && showHint) T("Start writing your note...", 17f, FontWeight.Normal, c.hint, lineHeight = 1.6f)
            BasicTextField(
                line.value, onChange, textStyle = styled, cursorBrush = SolidColor(c.accent), visualTransformation = remember(line.fmt) { spanTransformation(line.fmt) },
                modifier = Modifier.fillMaxWidth().focusRequester(requester).onFocusChanged { if (it.isFocused) onFocus() }
                    .onPreviewKeyEvent { e ->
                        if (e.type == KeyEventType.KeyDown && e.key == Key.Backspace && line.value.selection.collapsed && line.value.selection.start == 0) onBackspace() else false
                    },
            )
        }
    }
}

@Composable
private fun Toolbar(
    modifier: Modifier, active: String, canUndo: Boolean, canRedo: Boolean, onUndo: () -> Unit, onRedo: () -> Unit, onText: () -> Unit, onCheck: () -> Unit, onList: () -> Unit, onHighlight: () -> Unit,
    onUnderline: () -> Unit, onStrike: () -> Unit, onDivider: () -> Unit, onImage: () -> Unit, onDraw: () -> Unit,
    styleMode: Boolean = false, boldOn: Boolean = false, italicOn: Boolean = false, onBold: () -> Unit = {}, onItalic: () -> Unit = {}, onNormal: () -> Unit = {}, onCloseStyle: () -> Unit = {},
) {
    val c = N.c
    val shape = RoundedCornerShape(30.dp)
    val base = modifier.fillMaxWidth().height(60.dp).shadow(8.dp, shape, ambientColor = c.accent.copy(alpha = .10f), spotColor = c.accent.copy(alpha = .10f))
        .background(c.nav, shape).border(BorderStroke(1.dp, if (c.dark) c.outlineSoft else Color(0xFFF3DFD0)), shape).clip(shape)
    if (styleMode) {
        Row(base.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            ToolLabel("Normal", "Normal text", false, onNormal, FontWeight.Normal, false)
            ToolLabel("B", "Bold", boldOn, onBold, FontWeight.Bold, false)
            ToolLabel("I", "Italic", italicOn, onItalic, FontWeight.Normal, true)
            ToolIcon(Ico.Close, false, onCloseStyle)
        }
        return
    }
    Row(base.androidxHScroll().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        ToolIcon(Ico.TextA, 'A' in active, onText); ToolIcon(Ico.Checklist, 'C' in active, onCheck); ToolIcon(Ico.ListBullets, 'L' in active, onList)
        ToolIcon(Ico.Image, false, onImage); ToolIcon(Ico.Draw, false, onDraw); ToolIcon(Ico.Pen, 'h' in active, onHighlight); ToolIcon(Ico.Underline, 'u' in active, onUnderline)
        ToolIcon(Ico.Strike, 's' in active, onStrike); ToolIcon(Ico.DividerLine, false, onDivider)
        ToolIcon(Ico.Undo, false, onUndo, enabled = canUndo); ToolIcon(Ico.Redo, false, onRedo, enabled = canRedo)
    }
}

@Composable
private fun ToolLabel(text: String, desc: String, on: Boolean, onClick: () -> Unit, weight: FontWeight, italic: Boolean) {
    val c = N.c
    val bg by animateColorAsState(if (on) c.peach else Color.Transparent, tween(180), label = "tl")
    Box(Modifier.semantics { contentDescription = desc }.size(width = 76.dp, height = 44.dp).clip(RoundedCornerShape(16.dp)).background(bg).pressable(scaleDown = 0.88f, onClick = onClick), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.text.BasicText(
            text, style = style(N.t.jakarta, 17f, if (text == "B") FontWeight.Bold else weight, if (on) c.accent else c.ink)
                .copy(fontStyle = if (italic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal),
        )
    }
}

@Composable
private fun ToolIcon(icon: String, on: Boolean, onClick: () -> Unit, enabled: Boolean = true) {
    val label = when (icon) { Ico.Undo -> "Undo"; Ico.Redo -> "Redo"; Ico.TextA -> "Text style"; Ico.Close -> "Close"; Ico.Checklist -> "Checklist"; Ico.ListBullets -> "Bullets"; Ico.Image -> "Insert image"; Ico.Draw -> "Draw"; Ico.Pen -> "Highlight"; Ico.Underline -> "Underline"; Ico.Strike -> "Strikethrough"; Ico.DividerLine -> "Divider"; else -> icon }
    val c = N.c
    val bg by animateColorAsState(if (on) c.peach else Color.Transparent, tween(180), label = "tb")
    Box(Modifier.semantics { contentDescription = label }.size(width = 56.dp, height = 44.dp).clip(RoundedCornerShape(16.dp)).background(bg).pressable(enabled = enabled, scaleDown = 0.82f, onClick = onClick), contentAlignment = Alignment.Center) {
        SvgIcon(icon, size = 20.dp, tint = if (on) c.accent else if (enabled) c.ink else c.hint, strokeWidth = 1.8f)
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
