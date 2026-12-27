package com.nsa.notes.ui.screens

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Hold an item of a note (a line, picture, drawing or divider), then drag it to another place, like the folders on the Folders page.
 * A tall item shrinks around the finger while it is held. Its place in the note stays as large as it was, so nothing else moves on lifting it.
 */
@Stable
internal class NoteDrag(private val scroll: ScrollState, private val scope: CoroutineScope, private val haptics: HapticFeedback, density: Density) {
    var held by mutableStateOf<Long?>(null); private set
    /** The order while dragging; the note itself changes once, on letting go. */
    var order by mutableStateOf<List<Long>?>(null); private set
    /** 0 = in the page, 1 = lifted. */
    var lift by mutableFloatStateOf(0f); private set

    internal var ids: () -> List<Long> = { emptyList() }
    internal var canLift: (Long) -> Boolean = { false }
    internal var isPicture: (Long) -> Boolean = { false }
    internal var onLift: () -> Unit = {}
    internal var onArrange: (List<Long>) -> Unit = {}
    /** The space that the bars cover, in pixels. */
    internal var topSpace = 0f
    internal var bottomSpace = 0f

    private val gap = with(density) { 10.dp.toPx() }
    private val tallest = with(density) { 120.dp.toPx() }
    private val inset = with(density) { 4.dp.toPx() }   // the room above and below a picture
    private val edge = with(density) { 56.dp.toPx() }
    private val step = with(density) { 7.dp.toPx() }

    private val tops = HashMap<Long, Float>()      // where each item belongs, in the body's own coordinates
    private val heights = HashMap<Long, Float>()   // full heights
    private var bodyTop by mutableFloatStateOf(0f)
    private var finger by mutableFloatStateOf(0f)  // in the page's window
    private var grab = 0f                          // which part of the item is under the finger, 0 = top, 1 = bottom
    private var dropping by mutableStateOf(false)
    private var dropFrom = 0f; private var dropLift = 1f
    private var before: Map<Long, Float>? = null   // where the items were drawn when the order last changed
    private val away = HashMap<Long, Float>()
    private var glide by mutableFloatStateOf(1f)
    private var lifting: Job? = null; private var gliding: Job? = null

    private fun small(id: Long, full: Float) = if (isPicture(id)) minOf(full - 2 * inset, tallest) else minOf(full, tallest)
    private fun height(id: Long): Float { val full = heights[id] ?: return 0f; return if (id == held) full + (small(id, full) - full) * lift else full }
    /** Where the held item is drawn, in the body's coordinates. */
    private fun heldTop(id: Long): Float = finger - grab * height(id) - (topSpace + bodyTop - scroll.value)

    private fun hit(y: Float): Long? {
        val at = y - (topSpace + bodyTop - scroll.value)
        return ids().firstOrNull { id -> val t = tops[id] ?: return@firstOrNull false; at >= t && at < t + (heights[id] ?: 0f) }
    }

    private fun start(id: Long, y: Float) {
        lifting?.cancel(); gliding?.cancel(); before = null; away.clear(); glide = 1f
        lift = 0f; dropping = false; finger = y
        val t = topSpace + bodyTop + (tops[id] ?: return) - scroll.value
        grab = ((y - t) / (heights[id] ?: return).coerceAtLeast(1f)).coerceIn(0f, 1f)
        onLift()
        order = ids(); held = id
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        lifting = scope.launch { animate(0f, 1f, animationSpec = tween(200)) { v, _ -> lift = v } }
    }

    /** Moves the held item past each neighbour whose middle its leading edge has crossed. Tall neighbours can't make it jump back and forth. */
    private fun swap() {
        val id = held ?: return
        var now = order ?: return; val h = height(id); val top = heldTop(id); var moved = false
        while (true) {
            var y = 0f; val at = HashMap<Long, Float>()
            now.forEach { at[it] = y; y += (heights[it] ?: 0f) + gap }
            val i = now.indexOf(id)
            fun middle(n: Long) = at.getValue(n) + (heights[n] ?: 0f) / 2f
            val to = when {
                i < now.lastIndex && top + h > middle(now[i + 1]) -> i + 1
                i > 0 && top < middle(now[i - 1]) -> i - 1
                else -> break
            }
            now = (now - id).toMutableList().apply { add(to, id) }; moved = true
        }
        if (!moved) return
        before = now.filter { it != id }.associateWith { (tops[it] ?: 0f) + (away[it] ?: 0f) * (1f - glide) }
        glide = 0f; order = now
        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        gliding?.cancel()
        gliding = scope.launch { animate(0f, 1f, animationSpec = tween(220)) { v, _ -> glide = v } }
    }

    private fun drop() {
        val id = held ?: return
        lifting?.cancel()
        dropFrom = heldTop(id) - (tops[id] ?: 0f); dropLift = lift.coerceAtLeast(0.01f); dropping = true
        order?.let { if (it != ids()) onArrange(it) }
        lifting = scope.launch {
            animate(lift, 0f, animationSpec = tween(200)) { v, _ -> lift = v }
            held = null; order = null; dropping = false
        }
    }

    /** Scrolls while the held item is near the top or bottom of the page. */
    internal suspend fun scrollAtEdges(viewport: () -> Int) {
        while (held != null && !dropping) {
            withFrameNanos { }
            val id = held ?: break
            if (lift < 1f) continue
            val top = finger - grab * height(id)
            val by = when {
                top < topSpace + edge / 2 -> -step
                top + height(id) > viewport() - bottomSpace - edge / 2 -> step
                else -> continue
            }
            if (scroll.scrollBy(by) != 0f) swap()
        }
    }

    fun move(id: Long, by: Int) {
        val now = ids(); val to = now.indexOf(id) + by
        if (to in now.indices) onArrange((now - id).toMutableList().apply { add(to, id) })
    }

    /** Goes on the page's window, outside its scrolling. It looks at touches first, so a held item isn't clicked and doesn't scroll the page. */
    fun gestures(enabled: Boolean): Modifier = if (!enabled) Modifier else Modifier.pointerInput(this) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val id = hit(down.position.y)?.takeIf(canLift) ?: return@awaitEachGesture
            val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    if (e.changes.size > 1 || e.changes.any { !it.pressed || (it.position - down.position).getDistance() > viewConfiguration.touchSlop }) break
                }
                true
            }
            if (ended != null) return@awaitEachGesture
            start(id, down.position.y)
            try {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    val c = e.changes.firstOrNull { it.id == down.id }
                    e.changes.forEach { it.consume() }
                    if (c == null || !c.pressed) break
                    finger = c.position.y
                    if (lift == 1f) swap()
                }
            } finally { drop() }
        }
    }

    /** On an item's content: its height, cut down while it is held. A picture keeps its middle, a text its beginning. */
    fun fit(id: Long): Modifier = Modifier.layout { m, c ->
        val p = m.measure(c)
        heights[id] = p.height.toFloat()
        val h = if (id == held) height(id).roundToInt() else p.height
        layout(p.width, h) { p.place(0, if (isPicture(id)) (h - p.height) / 2 else 0) }
    }

    /** Fades out the last line of a text that has been cut down. */
    fun fadeCut(id: Long): Modifier = if (held != id || isPicture(id) || (heights[id] ?: 0f) <= tallest) Modifier else
        Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; clip = true }.drawWithContent {
            drawContent()
            val b = 40.dp.toPx() * lift; if (b < 1f) return@drawWithContent
            drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height - b, size.height), Offset(0f, size.height - b), Size(size.width, b), blendMode = BlendMode.DstIn)
        }

    /** The note's items under each other. Each child has its item's id as its layoutId; a child without one just comes last. */
    @Composable
    fun Items(modifier: Modifier, content: @Composable () -> Unit) = Layout(content, modifier.onGloballyPositioned { bodyTop = it.positionInParent().y }) { ms, c ->
        val items = ms.map { (it.layoutId as? Long) to it.measure(c.copy(minHeight = 0)) }
        var total = 0f; val ys = items.map { (id, p) -> total.also { total += (if (id != null && id == held) heights[id] ?: 0f else p.height.toFloat()) + gap } }
        layout(c.maxWidth, (total - gap).coerceAtLeast(0f).roundToInt()) {
            val from = before
            if (from != null) { away.clear(); items.forEachIndexed { i, (id, _) -> if (id != null) from[id]?.let { away[id] = it - ys[i] } }; before = null }
            tops.clear()
            items.forEachIndexed { i, (id, p) ->
                if (id != null) tops[id] = ys[i]
                val y = when {
                    id == null -> ys[i]
                    id != held -> ys[i] + (away[id] ?: 0f) * (1f - glide)
                    dropping -> ys[i] + dropFrom * lift / dropLift
                    else -> heldTop(id)
                }
                p.place(0, y.roundToInt(), if (id != null && id == held) 1f else 0f)
            }
        }
    }
}
