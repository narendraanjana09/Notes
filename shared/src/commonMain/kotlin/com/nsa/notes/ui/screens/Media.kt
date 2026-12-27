package com.nsa.notes.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nsa.notes.data.Stroke
import com.nsa.notes.data.Strokes
import com.nsa.notes.data.loadStoredImage
import com.nsa.notes.ui.Ico
import com.nsa.notes.ui.N
import com.nsa.notes.ui.SvgIcon
import com.nsa.notes.ui.T
import com.nsa.notes.ui.navBottom
import com.nsa.notes.ui.pressable
import com.nsa.notes.ui.safeTop

/** Pictures already in memory, for drawing a note in one go (sharing it as an image) without waiting for each to load. */
val LocalReadyImages = androidx.compose.runtime.compositionLocalOf<Map<String, ImageBitmap>> { emptyMap() }

/** A picture stored in the note; shows a quiet placeholder if the file isn't on this device (e.g. synced from elsewhere). */
@Composable
fun NoteImage(name: String, modifier: Modifier = Modifier, fixedHeight: Boolean = false) {
    val c = N.c
    val rev by com.nsa.notes.data.ImageRevision.value.collectAsState()
    val dim = if (fixedHeight) 480 else 1200
    val bmp by produceState(remember(name) { com.nsa.notes.data.ImageCache.peek(name, dim) }, name, rev) { value = com.nsa.notes.data.ImageCache.load(name, dim) }
    val shape = RoundedCornerShape(if (fixedHeight) 14.dp else 18.dp)
    val b = LocalReadyImages.current[name] ?: bmp
    if (b != null) {
        Image(
            b, null, modifier.clip(shape).then(if (fixedHeight) Modifier else Modifier.aspectRatio(b.width.toFloat() / b.height)),
            contentScale = if (fixedHeight) ContentScale.Crop else ContentScale.FillWidth,
        )
    } else {
        Box(modifier.clip(shape).background(c.peach).then(if (fixedHeight) Modifier else Modifier.height(120.dp)), contentAlignment = Alignment.Center) {
            SvgIcon(Ico.Image, size = 28.dp, tint = c.muted, strokeWidth = 1.8f)
        }
    }
}

/** Palette for the pen. The first entry follows the theme's ink colour. */
val PenColors = listOf(0xFF2B1A10L, 0xFFEC6B23L, 0xFF2F6FED, 0xFF2F9E6BL, 0xFFD63C6AL, 0xFF8A5CF6L)
private const val InkRaw = 0xFF2B1A10L

private fun DrawScope.drawStrokes(strokes: List<Stroke>, ink: Color) {
    val k = size.width / Strokes.W
    strokes.forEach { s ->
        val col = if (s.argb == InkRaw) ink else Color(s.argb.toInt())
        val w = s.width * k
        if (s.pts.size == 1) { drawCircle(col, w / 2f, Offset(s.pts[0].first * k, s.pts[0].second * k)); return@forEach }
        val p = Path()
        s.pts.forEachIndexed { i, pt -> if (i == 0) p.moveTo(pt.first * k, pt.second * k) else p.lineTo(pt.first * k, pt.second * k) }
        drawPath(p, col, style = DrawStroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Height of a drawing in drawing units: never less than the default canvas, taller when the strokes reach further down. */
fun drawingHeight(strokes: List<Stroke>): Int {
    val maxY = strokes.maxOfOrNull { s -> s.pts.maxOfOrNull { it.second } ?: 0 } ?: 0
    return maxOf(Strokes.H, ((maxY + 40 + 49) / 50) * 50).coerceAtMost(MaxDrawH)
}
private const val MaxDrawH = 1600

/** Read-only rendering of a drawing block. */
@Composable
fun DrawingView(data: String, modifier: Modifier = Modifier, radius: Int = 18) {
    val c = N.c
    val strokes = remember(data) { Strokes.decode(data) }
    val h = remember(strokes) { drawingHeight(strokes) }
    Canvas(
        modifier.fillMaxWidth().aspectRatio(Strokes.W / h.toFloat()).clip(RoundedCornerShape(radius.dp))
            .background(if (c.dark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.6f))
            .border(1.dp, c.outlineSoft, RoundedCornerShape(radius.dp)),
    ) { drawStrokes(strokes, c.ink) }
}

@Composable
private fun GradientSlider(value: Float, colors: List<Color>, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    val c = N.c
    Box(
        modifier.fillMaxWidth().height(30.dp)
            .pointerInput(Unit) { detectTapGestures { onChange((it.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) { detectHorizontalDragGestures { ch, _ -> ch.consume(); onChange((ch.position.x / size.width).coerceIn(0f, 1f)) } },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val trackH = 14.dp.toPx(); val top = (size.height - trackH) / 2f
            drawRoundRect(Brush.horizontalGradient(colors), Offset(0f, top), androidx.compose.ui.geometry.Size(size.width, trackH), androidx.compose.ui.geometry.CornerRadius(trackH / 2f))
            val cx = value * size.width
            drawCircle(Color.White, 13.dp.toPx(), Offset(cx, size.height / 2f))
            drawCircle(c.outline, 13.dp.toPx(), Offset(cx, size.height / 2f), style = DrawStroke(1.5.dp.toPx()))
        }
    }
}

/** Full-screen pen canvas. [onDone] receives the encoded strokes (empty string when everything was cleared); [onOpen] a way to read them while drawing. */
@Composable
fun DrawSheet(initial: String, onDone: (String) -> Unit, onCancel: () -> Unit, onOpen: (() -> String) -> Unit = {}) {
    val c = N.c
    // Saved, so an unfinished drawing survives rotating, unfolding or a theme change.
    val strokes = androidx.compose.runtime.saveable.rememberSaveable(saver = androidx.compose.runtime.saveable.Saver<androidx.compose.runtime.snapshots.SnapshotStateList<Stroke>, String>(
        save = { Strokes.encode(it.toList()) }, restore = { s -> mutableStateListOf<Stroke>().also { it.addAll(Strokes.decode(s)) } },
    )) { mutableStateListOf<Stroke>().also { it.addAll(Strokes.decode(initial)) } }
    val redo = remember { mutableStateListOf<Stroke>() }
    LaunchedEffect(strokes) { onOpen { Strokes.encode(strokes.toList()) } }
    var current by remember { mutableStateOf<List<Pair<Int, Int>>>(emptyList()) }
    var color by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(PenColors[0]) }
    var width by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(8) }
    var canvasH by remember { mutableStateOf(drawingHeight(strokes.toList()).coerceIn(Strokes.H, MaxDrawH)) }
    var picker by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var hue by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0.06f) }
    var sat by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0.85f) }
    var bright by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0.93f) }
    /** The pen draws with the colour of the sliders, not with one of [PenColors]. */
    var fromPicker by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val pickedColor = Color.hsv(hue * 360f, sat, bright)
    // Opening the picker or moving a slider changes the pen at once; there is nothing to confirm.
    fun usePicked() { fromPicker = true; color = Color.hsv(hue * 360f, sat, bright).toArgb().toLong() and 0xFFFFFFFFL }
    com.nsa.notes.PlatformBackHandler(true) { if (picker) picker = false else onDone(Strokes.encode(strokes.toList())) }   // back keeps the drawing, like notes do
    BoxWithConstraints(Modifier.fillMaxSize().pressable(scaleDown = 1f) {}, contentAlignment = Alignment.TopCenter) {
        val short = maxHeight < 520.dp   // a phone on its side: pens and sizes share one row to leave room for the canvas
        Column(Modifier.widthIn(max = 720.dp).fillMaxSize().padding(horizontal = 20.dp).padding(top = com.nsa.notes.ui.barTop(), bottom = 20.dp + navBottom())) {
            Row(Modifier.fillMaxWidth().height(com.nsa.notes.ui.EditorBar), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).pressable(onClick = onCancel).semantics { contentDescription = "Close" }, contentAlignment = Alignment.Center) { SvgIcon(Ico.Close, size = 22.dp, tint = c.ink, strokeWidth = 2.2f) }
                Box(Modifier.weight(1f))
                Box(Modifier.size(44.dp).pressable(enabled = strokes.isNotEmpty()) { redo.add(strokes.removeAt(strokes.lastIndex)) }.semantics { contentDescription = "Undo stroke" }, contentAlignment = Alignment.Center) {
                    SvgIcon(Ico.Undo, size = 22.dp, tint = if (strokes.isNotEmpty()) c.ink else c.hint, strokeWidth = 1.8f)
                }
                Box(Modifier.size(44.dp).pressable(enabled = redo.isNotEmpty()) { strokes.add(redo.removeAt(redo.lastIndex)) }.semantics { contentDescription = "Redo stroke" }, contentAlignment = Alignment.Center) {
                    SvgIcon(Ico.Redo, size = 22.dp, tint = if (redo.isNotEmpty()) c.ink else c.hint, strokeWidth = 1.8f)
                }
                Box(Modifier.size(44.dp).pressable(enabled = strokes.isNotEmpty()) { strokes.clear(); redo.clear() }.semantics { contentDescription = "Clear" }, contentAlignment = Alignment.Center) {
                    SvgIcon(Ico.Trash, size = 22.dp, tint = if (strokes.isNotEmpty()) c.danger else c.hint, strokeWidth = 1.8f)
                }
                Box(Modifier.size(44.dp).pressable { onDone(Strokes.encode(strokes.toList())) }.semantics { contentDescription = "Done" }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(38.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) { SvgIcon(Ico.Check, size = 20.dp, tint = Color.White, strokeWidth = 3f) }
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
                // The canvas always fits what is left between the bars: full width when it can, otherwise narrower at the same proportions.
                val room = (maxHeight - 36.dp).coerceAtLeast(40.dp)
                val canvasW = minOf(maxWidth, room * (Strokes.W / canvasH.toFloat()))
                val wPx = with(androidx.compose.ui.platform.LocalDensity.current) { canvasW.toPx() }
                val fitH = maxOf((room / maxWidth * Strokes.W).toInt().coerceIn(Strokes.H, MaxDrawH), drawingHeight(strokes.toList()))
                val shape = RoundedCornerShape(24.dp)
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(
                    Modifier.width(canvasW).aspectRatio(Strokes.W / canvasH.toFloat()).clip(shape)
                        .background(if (c.dark) Color.White.copy(alpha = 0.08f) else Color.White).border(1.dp, c.outlineSoft, shape)
                        .pointerInput(color, width, canvasH) {
                            fun pt(o: Offset) = (o.x / size.width * Strokes.W).toInt().coerceIn(0, Strokes.W) to (o.y / size.width * Strokes.W).toInt().coerceIn(0, canvasH)
                            awaitEachGesture {
                                val down = awaitFirstDown(); down.consume()
                                var pts = listOf(pt(down.position)); current = pts
                                drag(down.id) { ch -> ch.consume(); pts = pts + pt(ch.position); current = pts }
                                strokes.add(Stroke(color, width, pts)); redo.clear(); current = emptyList()
                            }
                        },
                ) {
                    drawStrokes(strokes.toList(), c.ink)
                    if (current.isNotEmpty()) drawStrokes(listOf(Stroke(color, width, current)), c.ink)
                }
                // Drag handle on the bottom edge: pull down to make the canvas taller, up to shrink it.
                Box(
                    Modifier.fillMaxWidth().height(36.dp).semantics { contentDescription = "Resize canvas" }.pointerInput(fitH, wPx) {
                        detectVerticalDragGestures { ch, dy -> ch.consume(); canvasH = (canvasH + dy / wPx * Strokes.W).toInt().coerceIn(Strokes.H, fitH) }
                    },
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(width = 44.dp, height = 5.dp).clip(CircleShape).background(c.outline)) }
                }
            }
            androidx.compose.animation.AnimatedVisibility(picker) {
                Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    GradientSlider(hue, List(7) { Color.hsv(it * 60f, 1f, 1f) }, { hue = it; usePicked() })
                    GradientSlider(sat, listOf(Color.hsv(hue * 360f, 0f, bright), Color.hsv(hue * 360f, 1f, bright)), { sat = it; usePicked() })
                    GradientSlider(bright, listOf(Color.Black, Color.hsv(hue * 360f, sat, 1f)), { bright = it; usePicked() })
                }
            }
            val sizes = @Composable {
                listOf(4 to 6.dp, 8 to 10.dp, 16 to 16.dp).forEach { (w, d) ->
                    Box(Modifier.size(44.dp).clip(CircleShape).background(if (width == w) c.peach else Color.Transparent).pressable(scaleDown = 0.88f) { width = w }, contentAlignment = Alignment.Center) {
                        Box(Modifier.size(d).clip(CircleShape).background(c.ink))
                    }
                }
            }
            Row(Modifier.padding(top = 14.dp).fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                PenColors.forEach { col ->
                    val sel = !fromPicker && col == color
                    // Selected: a 2dp accent ring, a 1dp gap, then the colour, so it stays visible even when the colour equals the ring's.
                    Box(
                        Modifier.size(38.dp).border(if (sel) 2.dp else 0.dp, c.accent.copy(alpha = if (sel) 1f else 0f), CircleShape).padding(if (sel) 3.dp else 0.dp)
                            .pressable(scaleDown = 0.85f) { color = col; fromPicker = false; picker = false },
                    ) { Box(Modifier.fillMaxSize().clip(CircleShape).background(if (col == InkRaw) c.ink else Color(col.toInt()))) }
                }
                // The rainbow circle opens the sliders; while in use it is simply the picked colour, selected like the others.
                Box(
                    Modifier.size(38.dp).border(if (fromPicker) 2.dp else 0.dp, c.accent.copy(alpha = if (fromPicker) 1f else 0f), CircleShape).padding(if (fromPicker) 3.dp else 0.dp)
                        .pressable(scaleDown = 0.85f) { if (fromPicker) picker = !picker else { usePicked(); picker = true } }.semantics { contentDescription = "Color picker"; selected = fromPicker },
                ) {
                    Box(Modifier.fillMaxSize().clip(CircleShape).then(if (fromPicker) Modifier.background(pickedColor) else Modifier.background(Brush.sweepGradient(List(7) { Color.hsv(it * 60f, 1f, 1f) }))))
                }
                if (short) sizes()
            }
            if (!short) Row(Modifier.padding(top = 14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { sizes() }
        }
    }
}

/** Full-screen picture viewer: swipe between the note's pictures, pinch / double-tap to zoom, save to the gallery. */
@Composable
fun ImageViewer(names: List<String>, start: Int, onClose: () -> Unit, toast: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(start.coerceIn(0, (names.size - 1).coerceAtLeast(0))) { names.size }
    var scale by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(1f) }
    androidx.compose.runtime.LaunchedEffect(pager.currentPage) { scale = 1f }
    Box(Modifier.fillMaxSize().background(Color(0xFF120A05)).pressable(scaleDown = 1f) {}) {
        HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = scale <= 1.01f) { page ->
            ZoomImage(names[page], page == pager.currentPage, scale) { scale = it }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = com.nsa.notes.ui.titleBarTop()).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0x33FFFFFF)).pressable(scaleDown = 0.88f, onClick = onClose).semantics { contentDescription = "Close" }, contentAlignment = Alignment.Center) {
                SvgIcon(Ico.Close, size = 22.dp, tint = Color.White, strokeWidth = 2.4f)
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { if (names.size > 1) T("${pager.currentPage + 1} / ${names.size}", 15f, FontWeight.SemiBold, Color.White) }
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(Color(0x33FFFFFF)).pressable(scaleDown = 0.88f) {
                    scope.launch { toast(if (com.nsa.notes.data.saveImageToGallery(names[pager.currentPage])) "Saved to gallery" else "Couldn't save the image") }
                }.semantics { contentDescription = "Download image" },
                contentAlignment = Alignment.Center,
            ) { SvgIcon(Ico.Download, size = 22.dp, tint = Color.White, strokeWidth = 2.2f) }
        }
    }
}

@Composable
private fun ZoomImage(name: String, active: Boolean, scale: Float, onScale: (Float) -> Unit) {
    val rev by com.nsa.notes.data.ImageRevision.value.collectAsState()
    val bmp by produceState<ImageBitmap?>(null, name, rev) { value = com.nsa.notes.data.ImageCache.load(name, 0) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val nowScale by androidx.compose.runtime.rememberUpdatedState(scale)
    androidx.compose.runtime.LaunchedEffect(scale) { if (scale <= 1f) offset = Offset.Zero }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val b = bmp
        // Opens centred with room around it, clear of the buttons; zooming can fill the whole screen.
        val side = if (maxWidth >= 600.dp) maxWidth * 0.14f else 20.dp
        val above = minOf(safeTop(36.dp) + 72.dp, maxHeight * 0.18f)
        val density = androidx.compose.ui.platform.LocalDensity.current
        val win = with(density) { androidx.compose.ui.geometry.Size(maxWidth.toPx(), maxHeight.toPx()) }
        var shown by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
        /** A zoomed picture can be moved up to its edges, not off the screen. */
        fun hold(o: Offset, s: Float): Offset {
            val x = ((shown.width * s - win.width) / 2).coerceAtLeast(0f); val y = ((shown.height * s - win.height) / 2).coerceAtLeast(0f)
            return Offset(o.x.coerceIn(-x, x), o.y.coerceIn(-y, y))
        }
        val state = androidx.compose.foundation.gestures.rememberTransformableState { zoom, pan, _ ->
            if (active) { val s = (scale * zoom).coerceIn(1f, 5f); onScale(s); offset = if (s <= 1f) Offset.Zero else hold(offset + pan, s) }
        }
        Box(
            Modifier.fillMaxSize().transformable(state, canPan = { nowScale > 1.01f })
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { onScale(if (nowScale > 1.01f) 1f else 2.5f) }) },
            contentAlignment = Alignment.Center,
        ) {
            if (b != null) Image(
                b, null,
                Modifier.padding(horizontal = side, vertical = above).aspectRatio(b.width.toFloat() / b.height).onSizeChanged { shown = it }
                    .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y }.clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Fit,
            )
        }
    }
}
