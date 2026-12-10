package com.nsa.notes.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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

/** A picture stored in the note; shows a quiet placeholder if the file isn't on this device (e.g. synced from elsewhere). */
@Composable
fun NoteImage(name: String, modifier: Modifier = Modifier, fixedHeight: Boolean = false) {
    val c = N.c
    val bmp by produceState<ImageBitmap?>(null, name) { value = loadStoredImage(name) }
    val shape = RoundedCornerShape(if (fixedHeight) 10.dp else 18.dp)
    val b = bmp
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

/** Read-only rendering of a drawing block. */
@Composable
fun DrawingView(data: String, modifier: Modifier = Modifier, radius: Int = 18) {
    val c = N.c
    val strokes = remember(data) { Strokes.decode(data) }
    Canvas(
        modifier.fillMaxWidth().aspectRatio(Strokes.W / Strokes.H.toFloat()).clip(RoundedCornerShape(radius.dp))
            .background(if (c.dark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.6f))
            .border(1.dp, c.outlineSoft, RoundedCornerShape(radius.dp)),
    ) { drawStrokes(strokes, c.ink) }
}

/** Full-screen pen canvas. [onDone] receives the encoded strokes (empty string when everything was cleared). */
@Composable
fun DrawSheet(initial: String, onDone: (String) -> Unit, onCancel: () -> Unit) {
    val c = N.c
    val strokes = remember { mutableStateListOf<Stroke>().also { it.addAll(Strokes.decode(initial)) } }
    var current by remember { mutableStateOf<List<Pair<Int, Int>>>(emptyList()) }
    var color by remember { mutableStateOf(PenColors[0]) }
    var width by remember { mutableStateOf(6) }
    Box(Modifier.fillMaxSize().background(c.bg).pressable(scaleDown = 1f) {}, contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxSize().padding(horizontal = 20.dp).padding(top = safeTop(36.dp), bottom = 24.dp + navBottom())) {
            Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).pressable(onClick = onCancel), contentAlignment = Alignment.Center) { SvgIcon(Ico.Close, size = 22.dp, tint = c.ink, strokeWidth = 2.2f) }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { T("Draw", 18f, FontWeight.Bold, c.ink) }
                Box(Modifier.size(44.dp).pressable { onDone(Strokes.encode(strokes.toList())) }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(38.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) { SvgIcon(Ico.Check, size = 20.dp, tint = Color.White, strokeWidth = 3f) }
                }
            }
            Canvas(
                Modifier.padding(top = 12.dp).fillMaxWidth().aspectRatio(Strokes.W / Strokes.H.toFloat()).clip(RoundedCornerShape(24.dp))
                    .background(if (c.dark) Color.White.copy(alpha = 0.08f) else Color.White).border(1.dp, c.outlineSoft, RoundedCornerShape(24.dp))
                    .pointerInput(color, width) {
                        fun pt(o: Offset) = (o.x / size.width * Strokes.W).toInt().coerceIn(0, Strokes.W) to (o.y / size.width * Strokes.W).toInt().coerceIn(0, Strokes.H)
                        awaitEachGesture {
                            val down = awaitFirstDown(); down.consume()
                            var pts = listOf(pt(down.position)); current = pts
                            drag(down.id) { ch -> ch.consume(); pts = pts + pt(ch.position); current = pts }
                            strokes.add(Stroke(color, width, pts)); current = emptyList()
                        }
                    },
            ) {
                drawStrokes(strokes.toList(), c.ink)
                if (current.isNotEmpty()) drawStrokes(listOf(Stroke(color, width, current)), c.ink)
            }
            Row(Modifier.padding(top = 20.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                PenColors.forEach { col ->
                    val sel = col == color
                    Box(
                        Modifier.size(38.dp).clip(CircleShape).background(if (col == InkRaw) c.ink else Color(col.toInt()))
                            .border(if (sel) 3.dp else 0.dp, c.accent.copy(alpha = if (sel) 1f else 0f), CircleShape).padding(if (sel) 3.dp else 0.dp)
                            .pressable(scaleDown = 0.85f) { color = col },
                    )
                }
            }
            Row(Modifier.padding(top = 20.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(4 to 6.dp, 8 to 10.dp, 16 to 16.dp).forEach { (w, d) ->
                    Box(Modifier.size(44.dp).clip(CircleShape).background(if (width == w) c.peach else Color.Transparent).pressable(scaleDown = 0.88f) { width = w }, contentAlignment = Alignment.Center) {
                        Box(Modifier.size(d).clip(CircleShape).background(c.ink))
                    }
                }
                Box(Modifier.weight(1f))
                Box(
                    Modifier.size(width = 56.dp, height = 44.dp).clip(RoundedCornerShape(16.dp)).background(c.peach).pressable(enabled = strokes.isNotEmpty()) { strokes.removeAt(strokes.lastIndex) },
                    contentAlignment = Alignment.Center,
                ) { SvgIcon(Ico.Undo, size = 20.dp, tint = if (strokes.isNotEmpty()) c.ink else c.hint, strokeWidth = 1.8f) }
                Box(
                    Modifier.size(width = 56.dp, height = 44.dp).clip(RoundedCornerShape(16.dp)).background(c.peach).pressable(enabled = strokes.isNotEmpty()) { strokes.clear() },
                    contentAlignment = Alignment.Center,
                ) { SvgIcon(Ico.Trash, size = 20.dp, tint = if (strokes.isNotEmpty()) c.danger else c.hint, strokeWidth = 1.8f) }
            }
        }
    }
}
