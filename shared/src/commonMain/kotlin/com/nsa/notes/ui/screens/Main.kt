package com.nsa.notes.ui.screens

import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import com.nsa.notes.ui.Adaptive
import com.nsa.notes.ui.LocalAdaptive
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nsa.notes.data.AppSettings
import com.nsa.notes.data.Block
import com.nsa.notes.data.FolderEntity
import com.nsa.notes.data.FolderStyle
import com.nsa.notes.data.NoteBody
import com.nsa.notes.data.NoteEntity
import com.nsa.notes.data.ViewMode
import com.nsa.notes.data.todayHeader
import com.nsa.notes.ui.Backdrop
import com.nsa.notes.ui.Display
import com.nsa.notes.ui.Ico
import com.nsa.notes.ui.N
import com.nsa.notes.ui.SvgIcon
import com.nsa.notes.ui.SvgImage
import com.nsa.notes.ui.PageTitle
import com.nsa.notes.ui.T
import com.nsa.notes.ui.fadeUp
import com.nsa.notes.ui.navBottom
import com.nsa.notes.ui.pop
import com.nsa.notes.ui.pressable
import com.nsa.notes.ui.safeTop
import com.nsa.notes.ui.tone
import com.nsa.notes.ui.toneAccent

// ---------- shared pieces ----------

/** Floating pill navigation (Home / Folders / Profile). */
@Composable
fun PillNav(selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = N.c
    val idx = com.nsa.notes.Nav.Tabs.toList().indexOf(selected).coerceAtLeast(0)
    val shape = RoundedCornerShape(36.dp)
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 16.dp + navBottom()).height(72.dp)
            .drawBehind {
                // Layered soft glow (a blur-free shadow that renders identically on Android and iOS): grows outwards, a bit heavier below.
                val steps = 8
                for (i in steps downTo 1) {
                    val grow = i * 1.5.dp.toPx()
                    drawRoundRect(
                        Color(0xFF8A3E0E).copy(alpha = (if (c.dark) 0.030f else 0.014f) * (1f - i / (steps + 2f)) * 2f),
                        topLeft = androidx.compose.ui.geometry.Offset(-grow, -grow * 0.55f + 6.dp.toPx()),
                        size = androidx.compose.ui.geometry.Size(size.width + grow * 2, size.height + grow * 1.5f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(36.dp.toPx() + grow),
                    )
                }
            }
            .background(c.nav, shape).padding(6.dp),
    ) {
        val gap = 6.dp
        val itemW = (maxWidth - gap * 2) / 3
        val x by androidx.compose.animation.core.animateDpAsState((itemW + gap) * idx, androidx.compose.animation.core.spring(dampingRatio = 0.78f, stiffness = 420f), label = "pill")
        Box(Modifier.offset(x = x).width(itemW).fillMaxSize().clip(RoundedCornerShape(28.dp)).background(c.peach))
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            NavItem("home", "Home", Ico.Home, selected == "home", onSelect, Modifier.weight(1f))
            NavItem("folders", "Folders", Ico.FolderNav, selected == "folders", onSelect, Modifier.weight(1f))
            NavItem("profile", "Profile", Ico.PersonNav, selected == "profile", onSelect, Modifier.weight(1f))
        }
    }
}

/** Wide windows (open foldable, tablets): a leading vertical rail replaces the bottom pill, as the HIG and Material guidelines prescribe for regular widths. */
@Composable
fun RailNav(selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    val c = N.c
    val shape = RoundedCornerShape(36.dp)
    Column(
        modifier.width(if (compact) 60.dp else 84.dp)
            .drawBehind {
                val steps = 8
                for (i in steps downTo 1) {
                    val grow = i * 1.5.dp.toPx()
                    drawRoundRect(
                        Color(0xFF8A3E0E).copy(alpha = (if (c.dark) 0.030f else 0.014f) * (1f - i / (steps + 2f)) * 2f),
                        topLeft = androidx.compose.ui.geometry.Offset(-grow, -grow * 0.55f + 6.dp.toPx()),
                        size = androidx.compose.ui.geometry.Size(size.width + grow * 2, size.height + grow * 1.5f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(36.dp.toPx() + grow),
                    )
                }
            }
            .background(c.nav, shape).padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        listOf(Triple("home", "Home", Ico.Home), Triple("folders", "Folders", Ico.FolderNav), Triple("profile", "Profile", Ico.PersonNav)).forEach { (r, l, i) ->
            Box(Modifier.fillMaxWidth().height(if (compact) 52.dp else 72.dp).clip(RoundedCornerShape(28.dp)).background(if (selected == r) c.peach else Color.Transparent).semantics { contentDescription = l }) {
                NavItem(r, l, i, selected == r, onSelect, Modifier.fillMaxSize(), iconOnly = compact)
            }
        }
    }
}

@Composable
private fun NavItem(route: String, label: String, icon: String, selected: Boolean, onSelect: (String) -> Unit, modifier: Modifier, iconOnly: Boolean = false) {
    val c = N.c
    val fg by animateColorAsState(if (selected) c.accent else c.ink, tween(260), label = "navfg")
    val lift by androidx.compose.animation.core.animateFloatAsState(if (selected) -2f else 0f, androidx.compose.animation.core.spring(0.5f, 500f), label = "lift")
    Column(
        modifier.fillMaxSize().clip(RoundedCornerShape(28.dp)).pressable(scaleDown = 0.94f) { onSelect(route) },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.graphicsLayer { translationY = lift * density }) { SvgIcon(icon, size = 26.dp, tint = fg, strokeWidth = 2f, filled = selected) }
        if (!iconOnly) T(label, 14f, FontWeight.Medium, fg)
    }
}

@Composable
fun FabButton(icon: String, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, iconSize: Int = 28, pulse: Boolean = false, size: Int = 64) {
    val c = N.c
    Box(modifier.size(size.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(size.dp).pop(800, 600).drawBehind {
                // Same light layered glow as the bottom bar (renders identically on Android and iOS).
                val steps = 8
                for (i in steps downTo 1) {
                    val grow = i * 1.4.dp.toPx()
                    drawCircle(Color(0xFF8A3E0E).copy(alpha = 0.016f * (1f - i / (steps + 2f)) * 2f), radius = this.size.minDimension / 2 + grow, center = center.copy(y = center.y + 3.dp.toPx()))
                }
            }
                .clip(CircleShape).background(c.accent).pressable(scaleDown = 0.9f, onClick = onClick).semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) { SvgIcon(icon, size = iconSize.dp, tint = Color.White, strokeWidth = 2.8f) }
    }
}

@Composable
internal fun BottomFade(height: Int) {
    val c = N.c
    // The fade is edge-to-edge: widen it over the side safe-area insets that the screen content is padded by.
    val (il, ir) = com.nsa.notes.ui.sideInsets()
    Box(
        Modifier.layout { m, cs ->
            val l = il.roundToPx(); val extra = l + ir.roundToPx()
            val w = cs.maxWidth + extra
            val p = m.measure(cs.copy(minWidth = w, maxWidth = w))
            layout(cs.maxWidth, p.height) { p.place(-l, 0) }
        }.height(height.dp + navBottom()).background(Brush.verticalGradient(0f to c.bg.copy(alpha = 0f), 0.34f to c.bg, 1f to c.bg))
    )
}

@Composable
fun SearchField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, height: Int = 56, iconTint: Color = N.c.accent, radius: Int = 28, strokeW: Float = 2.6f, animDelay: Int = 150) {
    val c = N.c
    Row(
        modifier.fadeUp(animDelay).fillMaxWidth().height(height.dp)
            .shadow(4.dp, RoundedCornerShape(radius.dp), ambientColor = c.shadow.copy(alpha = .10f), spotColor = c.shadow.copy(alpha = .10f))
            .background(c.surface, RoundedCornerShape(radius.dp)).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SvgIcon(Ico.Search, size = 20.dp, tint = iconTint, strokeWidth = strokeW)
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) T(placeholder, 16f, FontWeight.Normal, c.hint)
            BasicTextField(value, onValueChange, singleLine = true, textStyle = style(N.t.jakarta, 16f, FontWeight.Normal, c.ink), cursorBrush = SolidColor(c.accent), modifier = Modifier.fillMaxWidth())
        }
        if (value.isNotEmpty()) Box(Modifier.size(28.dp).clip(CircleShape).pressable { onValueChange("") }, contentAlignment = Alignment.Center) { SvgIcon(Ico.Close, size = 16.dp, tint = c.hint, strokeWidth = 2.6f) }
    }
}

private fun style(family: androidx.compose.ui.text.font.FontFamily, size: Float, weight: FontWeight, color: Color) = com.nsa.notes.ui.style(family, size, weight, color)

// ---------- home ----------

/** True inside the list pane of the list-detail layout, which is too narrow for two note columns. */
val LocalListPane = androidx.compose.runtime.compositionLocalOf { false }

fun columnsFor(widthDp: Float, settings: AppSettings): Int =
    if (settings.viewMode == ViewMode.List) 1 else Adaptive.of(widthDp).gridColumns

/** Pinned notes first, then the most recently edited. */
fun sortNotes(list: List<NoteEntity>): List<NoteEntity> =
    list.sortedWith(compareByDescending<NoteEntity> { it.pinned }.thenByDescending { it.updatedAt })

@Composable
fun HomeScreen(
    notes: List<NoteEntity>, folders: List<FolderEntity>, settings: AppSettings,
    onOpenNote: (Long) -> Unit, onNewNote: (Long?) -> Unit, showFab: Boolean = true, onFolderFilter: (Long?) -> Unit = {},
) {
    val c = N.c
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("all") }
    androidx.compose.runtime.LaunchedEffect(filter) { onFolderFilter(filter.removePrefix("f:").toLongOrNull()) }   // a new note goes in the folder being shown
    val folderById = remember(folders) { folders.associateBy { it.id } }
    val visible = remember(notes, query, filter, folders) {
        val q = query.trim().lowercase()
        val base = notes.filter { !it.locked }.filter {
            when {
                filter == "pinned" -> it.pinned
                filter == "tasks" -> NoteBody.isChecklist(it.body)
                filter.startsWith("f:") -> it.folderId == filter.removePrefix("f:").toLongOrNull()
                else -> true
            }
        }.filter { q.isEmpty() || it.title.lowercase().contains(q) || NoteBody.plain(it.body).lowercase().contains(q) }
        sortNotes(base)
    }
    val hasAnyNotes = notes.any { !it.locked }
    Box(Modifier.fillMaxSize()) {
        Backdrop()
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val cols = if (LocalListPane.current && maxWidth < 400.dp) 1 else columnsFor(maxWidth.value, settings)
            Column(Modifier.fillMaxSize()) {
                // Date + title scroll away with the list; search and filters stay pinned (collapsing top app bar).
                var headerOffset by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
                var headerH by remember { androidx.compose.runtime.mutableIntStateOf(0) }
                Column(
                    Modifier.padding(start = LocalAdaptive.current.margin, end = LocalAdaptive.current.margin, top = safeTop(48.dp) - 8.dp)
                        .clipToBounds()
                        .layout { m, cons ->
                            val pl = m.measure(cons); headerH = pl.height
                            val off = headerOffset.coerceIn(-pl.height.toFloat(), 0f)
                            layout(pl.width, (pl.height + off).toInt().coerceAtLeast(0)) { pl.placeRelative(0, off.toInt()) }
                        }
                        .graphicsLayer { alpha = if (headerH == 0) 1f else (1f + headerOffset / headerH).coerceIn(0f, 1f) },
                ) {
                    PageTitle(
                        label = { T(todayHeader(), 15f, FontWeight.SemiBold, c.ink2, Modifier.fadeUp(50)) },
                        title = { Display("Your notes", 38f, c.ink, Modifier.fadeUp(100, 700), 1.1f) },
                    )
                }
                androidx.compose.runtime.LaunchedEffect(visible.isEmpty()) { if (visible.isEmpty()) headerOffset = 0f }   // an empty list can't be scrolled back down
                // Nothing to search or filter until there is a note. (A search that finds nothing keeps both, so it can be cleared.)
                androidx.compose.runtime.LaunchedEffect(hasAnyNotes) { if (!hasAnyNotes) { query = ""; filter = "all" } }
                if (hasAnyNotes) SearchField(query, { query = it }, "Search notes", Modifier.padding(horizontal = LocalAdaptive.current.margin).padding(top = 14.dp))
                val headerConn = remember {
                    object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                        override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                            if (available.y < 0f && headerOffset > -headerH) {
                                val n = (headerOffset + available.y).coerceAtLeast(-headerH.toFloat()); val used = n - headerOffset; headerOffset = n; return Offset(0f, used)
                            }
                            return Offset.Zero
                        }
                        override fun onPostScroll(consumed: Offset, available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                            if (available.y > 0f && headerOffset < 0f) {
                                val n = (headerOffset + available.y).coerceAtMost(0f); val used = n - headerOffset; headerOffset = n; return Offset(0f, used)
                            }
                            return Offset.Zero
                        }
                    }
                }
                if (hasAnyNotes) LazyRow(
                    Modifier.padding(top = 7.dp).fadeUp(200), contentPadding = PaddingValues(start = LocalAdaptive.current.margin, end = LocalAdaptive.current.margin, top = 10.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item { FilterChip("All", Ico.GridAll, filter == "all", 2.2f) { filter = "all" } }
                    item { FilterChip("Pinned", Ico.Pin, filter == "pinned", 2.2f) { filter = "pinned" } }
                    item { FilterChip("Tasks", Ico.CheckCircle, filter == "tasks", 2.2f) { filter = "tasks" } }
                    items(folders.size) { i -> val f = folders[i]; FilterChip(f.name, "", filter == "f:${f.id}", 2.2f, f.style) { filter = "f:${f.id}" } }
                }
                Box(Modifier.weight(1f).fillMaxWidth().imePadding().padding(top = 5.dp).nestedScroll(headerConn)) {
                    if (visible.isEmpty()) {
                        EmptyNotes(hasAnyNotes)
                    } else {
                        LazyVerticalStaggeredGrid(
                            StaggeredGridCells.Fixed(cols), Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = LocalAdaptive.current.margin, end = LocalAdaptive.current.margin, bottom = com.nsa.notes.ui.listBottomPad() + navBottom()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalItemSpacing = 12.dp,
                        ) {
                            items(visible.size, key = { visible[it].id }) { i ->
                                val n = visible[i]
                                NoteCard(n, folderById[n.folderId], i, { onOpenNote(n.id) })
                            }
                        }
                    }
                }
            }
            if (com.nsa.notes.ui.LocalBottomNav.current) Box(Modifier.align(Alignment.BottomCenter)) { BottomFade(150) }
            if (showFab) FabButton(Ico.Plus, "New note", { onNewNote(filter.removePrefix("f:").toLongOrNull()) }, Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = com.nsa.notes.ui.fabBottomPad() + navBottom()), pulse = !hasAnyNotes && query.isEmpty())
        }
    }
}

@Composable
private fun FilterChip(label: String, icon: String, selected: Boolean, strokeW: Float, folderStyle: String? = null, onClick: () -> Unit) {
    val c = N.c
    val bg by animateColorAsState(if (selected) c.accent else c.peach2, tween(220), label = "chipbg")
    val fg by animateColorAsState(if (selected) Color.White else c.ink, tween(220), label = "chipfg")
    Row(
        Modifier.height(44.dp).shadow(7.dp, RoundedCornerShape(22.dp), ambientColor = Color(0xFF8A4A1E).copy(alpha = .38f), spotColor = Color(0xFF8A4A1E).copy(alpha = .38f)).clip(RoundedCornerShape(22.dp)).background(bg).pressable(onClick = onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (folderStyle != null) {
            val own by animateColorAsState(if (selected) Color.White else c.toneAccent(FolderStyle.of(folderStyle).solid), tween(220), label = "chipicon")
            com.nsa.notes.ui.FolderIcon(folderStyle, 20.dp, tint = own)
        } else SvgIcon(icon, size = 18.dp, tint = fg, strokeWidth = strokeW)
        T(label, 15f, FontWeight.Normal, fg, maxLines = 1)
    }
}

@Composable
private fun EmptyNotes(filtered: Boolean) {
    val c = N.c
    val float = rememberInfiniteTransition(label = "float")
    val dy by float.animateFloat(0f, -10f, infiniteRepeatable(tween(1600, easing = androidx.compose.animation.core.FastOutSlowInEasing), RepeatMode.Reverse), "dy")
    val tw = rememberInfiniteTransition(label = "tw")
    val spark by tw.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = androidx.compose.animation.core.FastOutSlowInEasing), RepeatMode.Reverse), "spark")
    val dot by tw.animateFloat(0f, 1f, infiniteRepeatable(tween(1900, easing = androidx.compose.animation.core.LinearEasing), RepeatMode.Reverse), "dot")
    val tilt by tw.animateFloat(-1.5f, 1.5f, infiniteRepeatable(tween(2400, easing = androidx.compose.animation.core.FastOutSlowInEasing), RepeatMode.Reverse), "tilt")
    // While searching, the keyboard covers the tab bar, so no room is kept for it; the picture shrinks when little height is left.
    val typing = androidx.compose.foundation.layout.WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val room = maxHeight - (if (typing) 0.dp else com.nsa.notes.ui.listBottomPad() + navBottom()) - 116.dp
    val art = (room / 186.dp).coerceIn(0f, 1f)
    Column(Modifier.fillMaxSize().padding(start = LocalAdaptive.current.margin, end = LocalAdaptive.current.margin, bottom = if (typing) 0.dp else com.nsa.notes.ui.listBottomPad() + navBottom()).fadeUp(250), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        if (art > 0.3f) Box(Modifier.size(220.dp * art, 186.dp * art).graphicsLayer { translationY = dy.dp.toPx() }) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val k = size.width / 220f
                val orange = Color(0xFFED6A23); val peach = Color(0xFFFFB98A); val brown = Color(0xFF5A3420)
                drawOval(Color(0xFFF5A465).copy(alpha = 0.3f - 0.08f * (dy / -10f)), Offset(46f * k, 168f * k), Size(128f * k, 16f * k))
                drawCircle(if (c.dark) Color(0xFF3B281B) else Color(0xFFFFE3CB), 82f * k, Offset(110f * k, 96f * k))
                rotate(-8f + tilt, Offset(110f * k, 96f * k)) {
                    drawRoundRect(if (c.dark) Color(0xFFEADCCD) else Color(0xFFFFF8F0), Offset(66f * k, 40f * k), Size(88f * k, 108f * k), androidx.compose.ui.geometry.CornerRadius(16f * k))
                    drawRoundRect(brown, Offset(66f * k, 40f * k), Size(88f * k, 108f * k), androidx.compose.ui.geometry.CornerRadius(16f * k), style = androidx.compose.ui.graphics.drawscope.Stroke(4f * k))
                    for ((y, x2) in listOf(70f to 138f, 90f to 138f, 110f to 114f))
                        drawLine(Color(0xFFD9A57E), Offset(82f * k, y * k), Offset(x2 * k, y * k), 4.5f * k, androidx.compose.ui.graphics.StrokeCap.Round)
                    val fold = androidx.compose.ui.graphics.Path().apply {
                        moveTo(154f * k, 120f * k); lineTo(154f * k, 136f * k); arcTo(androidx.compose.ui.geometry.Rect(124f * k, 121f * k, 154f * k, 151f * k), 0f, 90f, false)
                        lineTo(121f * k, 151f * k); cubicTo(140f * k, 149f * k, 153f * k, 137f * k, 154f * k, 120f * k); close()
                    }
                    drawPath(fold, orange); drawPath(fold, brown, style = androidx.compose.ui.graphics.drawscope.Stroke(3.5f * k, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                }
                // sparks pulse outward from the card corner
                val sc = 0.85f + 0.3f * spark
                val o = Offset(190f * k, 48f * k)
                for ((a, b) in listOf<Pair<Offset, Offset>>(Offset(176f, 28f) to Offset(184f, 16f), Offset(192f, 42f) to Offset(206f, 36f), Offset(196f, 64f) to Offset(210f, 67f))) {
                    fun sp(p: Offset) = Offset(190f + (p.x - 190f) * sc, 48f + (p.y - 48f) * sc) * k
                    drawLine(orange.copy(alpha = 0.55f + 0.45f * spark), sp(a), sp(b), 4.5f * k, androidx.compose.ui.graphics.StrokeCap.Round)
                }
                // twinkling dots
                drawCircle(peach, (6f + 1.2f * dot) * k, Offset(30f * k, 70f * k))
                drawCircle(orange.copy(alpha = 0.6f + 0.4f * (1f - dot)), (4f + 1f * (1f - dot)) * k, Offset(44f * k, 30f * k))
                drawCircle(peach, (5f + 1f * dot) * k, Offset(196f * k, 140f * k))
            }
        }
        Column(Modifier.padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Display(if (filtered) "Nothing here" else "No notes yet", 24f, c.ink, lineHeight = 1.2f, letterSpacing = -0.6f, align = TextAlign.Center)
            T(if (filtered) "Try a different search or filter." else "Capture your first idea. Tap the + button to create a note.", 15f, FontWeight.Normal, c.ink2, Modifier.padding(top = 10.dp).widthIn(max = 260.dp), align = TextAlign.Center, lineHeight = 1.5f)
        }
    }
    }
}

// ---------- notes list (folder / pinned / shared / locked / deleted) ----------

/**
 * [showFolder] is false when the list is a folder: its notes needn't repeat its name.
 * [picked] is null unless notes are being selected; the back arrow is then a cross.
 */
@Composable
fun NotesListScreen(
    title: String, notes: List<NoteEntity>, folders: List<FolderEntity>, settings: AppSettings,
    emptyText: String, onBack: () -> Unit, onOpenNote: (Long) -> Unit, subtitle: String? = null, showFolder: Boolean = true,
    picked: List<Long>? = null, onLongPress: ((Long) -> Unit)? = null, trailing: (@Composable () -> Unit)? = null,
) {
    val c = N.c
    val folderById = remember(folders) { folders.associateBy { it.id } }
    val sorted = remember(notes) { sortNotes(notes) }
    Box(Modifier.fillMaxSize()) {
        Backdrop()
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val cols = columnsFor(maxWidth.value, settings)
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.padding(start = LocalAdaptive.current.margin, end = LocalAdaptive.current.margin, top = com.nsa.notes.ui.titleBarTop()).height(56.dp).fadeUp(50), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(Modifier.size(52.dp).clip(RoundedCornerShape(18.dp)).background(c.peach).pressable(onClick = onBack).semantics { contentDescription = if (picked != null) "Cancel selection" else "Back" }, contentAlignment = Alignment.Center) {
                        SvgIcon(if (picked != null) Ico.Close else Ico.ChevronLeftBold, size = 24.dp, tint = c.ink, strokeWidth = 2.2f)
                    }
                    Column(Modifier.weight(1f)) {
                        Display(title, if (trailing != null) 24f else 28f, c.ink, lineHeight = 1.15f, letterSpacing = -0.8f)
                        if (subtitle != null) T(subtitle, 13f, FontWeight.SemiBold, c.ink2)
                    }
                    trailing?.invoke()
                }
                Box(Modifier.weight(1f).fillMaxWidth().padding(top = 16.dp)) {
                    if (sorted.isEmpty()) {
                        Column(Modifier.fillMaxSize().padding(24.dp).fadeUp(150), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.padding(top = 40.dp).size(180.dp)) { SvgImage(Ico.EmptyIllustration, Modifier.fillMaxSize()) }
                            T(emptyText, 15f, FontWeight.Normal, c.ink2, Modifier.padding(top = 16.dp).widthIn(max = 260.dp), align = TextAlign.Center, lineHeight = 1.5f)
                        }
                    } else LazyVerticalStaggeredGrid(
                        StaggeredGridCells.Fixed(cols), Modifier.fillMaxSize().then(if (picked != null) Modifier.clearBottom(84.dp + navBottom()) else Modifier),
                        contentPadding = PaddingValues(start = LocalAdaptive.current.margin, end = LocalAdaptive.current.margin, bottom = (if (picked != null) 124.dp else 40.dp) + navBottom()),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalItemSpacing = 12.dp,
                    ) {
                        items(sorted.size, key = { sorted[it].id }) { i ->
                            val n = sorted[i]
                            NoteCard(n, folderById[n.folderId], i, { onOpenNote(n.id) }, onLongClick = onLongPress?.let { { it(n.id) } }, showFolder = showFolder, selected = picked?.contains(n.id))
                        }
                    }
                }
            }
        }
    }
}

// ---------- folders ----------

@Composable
fun FoldersScreen(
    folders: List<FolderEntity>, notes: List<NoteEntity>, trashCount: Int, onOpenFolder: (String) -> Unit, onNewFolder: () -> Unit, showFab: Boolean = true,
) {
    val c = N.c
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(folders, query) { folders.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) } }
    val counts = remember(notes) { notes.filter { !it.locked }.groupingBy { it.folderId }.eachCount() }
    Box(Modifier.fillMaxSize()) {
        Backdrop()
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val cols = maxOf(2, ((maxWidth.value - 48f + 10f) / 170f).toInt()).coerceAtMost(5)
            val grid = androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState()
            LazyVerticalStaggeredGrid(
                StaggeredGridCells.Fixed(cols), Modifier.fillMaxSize().imePadding().fadeEdges(com.nsa.notes.ui.statusTop() + 8.dp, 0.dp, 30.dp) { if (grid.firstVisibleItemIndex > 0) 1000 else grid.firstVisibleItemScrollOffset }, state = grid,
                contentPadding = PaddingValues(start = LocalAdaptive.current.margin, end = LocalAdaptive.current.margin, top = safeTop(40.dp), bottom = com.nsa.notes.ui.listBottomPad() + navBottom()),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalItemSpacing = 10.dp,
            ) {
                item(span = StaggeredGridItemSpan.FullLine) {
                    Column {
                        PageTitle(
                            Modifier.padding(top = 4.dp),
                            label = { T("Organize your", 15f, FontWeight.SemiBold, c.ink2, Modifier.fadeUp(100)) },
                            title = { Display("Folders", 38f, c.ink, Modifier.fadeUp(50, 700), 1.1f) },
                        )
                        SearchField(query, { query = it }, "Search folders...", Modifier.padding(top = 14.dp, bottom = 12.dp))
                    }
                }
                items(shown.size, key = { "f${shown[it].id}" }) { i ->
                    val f = shown[i]
                    FolderTile(f.name, f.style, counts[f.id] ?: 0, 200 + i * 100) { onOpenFolder("folder/${f.id}") }
                }
                val pinned = notes.count { it.pinned && !it.locked }; val shared = notes.count { it.sharedAt != null && !it.locked }
                item(span = StaggeredGridItemSpan.FullLine) {
                    Column(Modifier.padding(top = 14.dp)) {
                        T("Collections", 19f, FontWeight.SemiBold, c.ink, Modifier.fadeUp(750).padding(bottom = 12.dp), letterSpacing = -0.3f)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CollectionCard("Pinned", pinned, Color(0xFFFFE3CB), Ico.Pin, c.accent, true, 800, Modifier.weight(1f)) { onOpenFolder("list/pinned") }
                            CollectionCard("Shared", shared, Color(0xFFEDE3F5), Ico.ShareNodes, Color(0xFF6B3FA0), false, 900, Modifier.weight(1f)) { onOpenFolder("list/shared") }
                            CollectionCard("Trash", trashCount, Color(0xFFFBE4E2), Ico.Trash, Color(0xFFB3363C), false, 1000, Modifier.weight(1f)) { onOpenFolder("list/deleted") }
                        }
                    }
                }
            }
            if (com.nsa.notes.ui.LocalBottomNav.current) Box(Modifier.align(Alignment.BottomCenter)) { BottomFade(110) }
            if (showFab) FabButton(Ico.FolderPlus, "New folder", onNewFolder, Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = com.nsa.notes.ui.fabBottomPad() + navBottom()), iconSize = 34)
        }
    }
}

@Composable
private fun FolderTile(name: String, style: String, count: Int, delay: Int, onClick: () -> Unit) {
    val c = N.c
    val st = FolderStyle.of(style)
    Box(
        Modifier.fadeUp(delay).fillMaxWidth().height(92.dp).clip(RoundedCornerShape(24.dp)).background(c.tone(st.bg)).pressable(onClick = onClick),
    ) {
        Box(Modifier.align(Alignment.BottomEnd).offset(26.dp, 30.dp).size(96.dp).background(if (c.dark) st.blob.copy(alpha = st.blob.alpha * 0.55f) else st.blob, CircleShape))
        Box(Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 14.dp).defaultMin(28).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = if (c.dark) 0.14f else 0.7f)).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
            T(count.toString(), 12f, FontWeight.Normal, c.ink)
        }
        Box(Modifier.padding(start = 16.dp, top = 16.dp).size(36.dp), contentAlignment = Alignment.Center) { com.nsa.notes.ui.FolderIcon(style, 32.dp) }
        T(name, 17f, FontWeight.Normal, c.ink, Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 16.dp), letterSpacing = -0.3f, maxLines = 1)
        SvgIcon(Ico.ChevronRight, Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 16.dp), size = 18.dp, tint = c.ink, strokeWidth = 2.6f)
    }
}

private fun Modifier.defaultMin(h: Int): Modifier = this.defaultMinSize(minWidth = h.dp, minHeight = h.dp)

@Composable
private fun CollectionCard(title: String, count: Int, bg: Color, icon: String, tint: Color, filled: Boolean, delay: Int, modifier: Modifier, onClick: () -> Unit) {
    val c = N.c
    Column(
        modifier.fadeUp(delay).height(136.dp).clip(RoundedCornerShape(24.dp)).background(c.tone(bg)).pressable(onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = if (c.dark) 0.12f else 0.7f)), contentAlignment = Alignment.Center) {
            SvgIcon(icon, size = 20.dp, tint = c.toneAccent(tint), strokeWidth = 1.8f, filled = filled)
        }
        Column {
            T(count.toString(), 26f, FontWeight.Normal, c.ink, letterSpacing = -0.5f)
            T(title, 13f, FontWeight.Normal, c.ink2, Modifier.padding(top = 2.dp), maxLines = 1)
        }
    }
}

// ---------- recently deleted ----------

@Composable
fun TrashScreen(
    trash: List<NoteEntity>, folders: List<FolderEntity>, settings: AppSettings, onBack: () -> Unit,
    onRecover: (List<Long>) -> Unit, onDelete: (List<Long>) -> Unit, onEmpty: () -> Unit, onOpened: () -> Unit = {},
) {
    val c = N.c
    androidx.compose.runtime.LaunchedEffect(Unit) { onOpened() }
    var tapped by rememberSaveable { mutableStateOf<Long?>(null) }
    var menu by rememberSaveable { mutableStateOf(false) }
    var confirmAll by rememberSaveable { mutableStateOf(false) }
    var confirmPicked by rememberSaveable { mutableStateOf(false) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var chosen by rememberSaveable { mutableStateOf(listOf<Long>()) }
    val picked = remember(chosen, trash) { chosen.filter { id -> trash.any { it.id == id } } }   // a note may leave the trash meanwhile
    val stop = { selecting = false; chosen = emptyList() }
    val toggle = { id: Long -> chosen = if (id in picked) picked - id else picked + id }
    androidx.compose.runtime.LaunchedEffect(trash.isEmpty()) { if (trash.isEmpty()) stop() }
    com.nsa.notes.PlatformBackHandler(selecting) { stop() }
    Box(Modifier.fillMaxSize()) {
        // The cards' usual menu (pin, lock, share…) is not for deleted notes: a long press starts selecting instead.
        androidx.compose.runtime.CompositionLocalProvider(LocalNoteActions provides null) {
            NotesListScreen(
                "Recently deleted", trash, folders, settings, "Nothing in the trash.", { if (selecting) stop() else onBack() }, { if (selecting) toggle(it) else tapped = it },
                subtitle = if (selecting) "Select notes" else "Removed after 30 days",
                picked = if (selecting) picked else null, onLongPress = { if (selecting) toggle(it) else { selecting = true; chosen = listOf(it) } },
                trailing = when {
                    trash.isEmpty() -> null
                    selecting -> ({
                        Box(
                            Modifier.height(44.dp).defaultMinSize(minWidth = 44.dp).clip(CircleShape).background(c.peach).padding(horizontal = 14.dp).clearAndSetSemantics { contentDescription = "${picked.size} selected" },
                            contentAlignment = Alignment.Center,
                        ) { T("${picked.size}", 16f, FontWeight.Bold, c.accentDark) }
                    })
                    else -> ({
                        Box(Modifier.size(44.dp).pressable { menu = true }.semantics { contentDescription = "More" }, contentAlignment = Alignment.Center) { SvgIcon(Ico.Palette, size = 22.dp, tint = c.ink, strokeWidth = 1.8f) }
                    })
                },
            )
        }
        androidx.compose.animation.AnimatedVisibility(
            selecting, Modifier.align(Alignment.BottomCenter),
            enter = androidx.compose.animation.fadeIn(tween(200)) + androidx.compose.animation.slideInVertically(tween(260)) { it / 2 },
            exit = androidx.compose.animation.fadeOut(tween(150)) + androidx.compose.animation.slideOutVertically(tween(200)) { it / 2 },
        ) {
            Row(
                Modifier.padding(start = LocalAdaptive.current.margin, end = LocalAdaptive.current.margin, bottom = 24.dp + navBottom()).widthIn(max = 480.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TrashButton("Recover", Ico.RestoreFromTrash, c.accentDark, c.accent, picked.isNotEmpty(), Modifier.weight(1f)) { onRecover(picked); stop() }
                TrashButton("Delete", Ico.DeleteOutlined, c.danger, c.danger, picked.isNotEmpty(), Modifier.weight(1f)) { confirmPicked = true }
            }
        }
        com.nsa.notes.ui.NoteMenu(
            menu, com.nsa.notes.ui.titleBarTop() + 54.dp,
            listOf(
                com.nsa.notes.ui.MenuItem(Ico.CheckCircle, "Select") { menu = false; selecting = true },
                com.nsa.notes.ui.MenuItem(Ico.Trash, "Delete all", destructive = true) { menu = false; confirmAll = true },
            ),
            onDismiss = { menu = false },
        )
        com.nsa.notes.ui.ConfirmDialog(tapped != null, "Recover this note to your notes?", "Recover", { tapped?.let { onRecover(listOf(it)) }; tapped = null }, { tapped = null }, destructive = false)
        com.nsa.notes.ui.ConfirmDialog(confirmAll, "Permanently delete all notes in the trash?", "Delete", { onEmpty(); confirmAll = false }, { confirmAll = false })
        com.nsa.notes.ui.ConfirmDialog(
            confirmPicked, if (picked.size == 1) "Permanently delete this note?" else "Permanently delete these ${picked.size} notes?", "Delete",
            { confirmPicked = false; onDelete(picked); stop() }, { confirmPicked = false },
        )
    }
}

/** Outline only; the notes scrolling behind it fade out first, see [clearBottom]. */
@Composable
private fun TrashButton(label: String, icon: String, color: Color, line: Color, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ink = if (enabled) color else color.copy(alpha = .4f)
    Row(
        modifier.height(56.dp).clip(CircleShape).border(1.5.dp, if (enabled) line else line.copy(alpha = .3f), CircleShape).pressable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        SvgIcon(icon, size = 22.dp, tint = ink)
        T(label, 16f, FontWeight.Medium, ink, maxLines = 1)
    }
}

/** Leaves the last [height] empty for floating buttons, fading what scrolls into it. */
private fun Modifier.clearBottom(height: androidx.compose.ui.unit.Dp): Modifier =
    graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val end = size.height - height.toPx()
        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = end - 36.dp.toPx(), endY = end), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    }
