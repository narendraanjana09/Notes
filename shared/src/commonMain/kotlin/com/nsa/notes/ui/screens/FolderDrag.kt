package com.nsa.notes.ui.screens

import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridItemInfo
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import com.nsa.notes.data.FolderEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Hold a folder on the Folders page, then drag it to another place. */
@Stable
class FolderDrag(private val grid: LazyStaggeredGridState, private val scope: CoroutineScope, private val haptics: HapticFeedback) {
    var held by mutableStateOf<Long?>(null); private set
    /** The order while dragging and until the saved one comes back. */
    var order by mutableStateOf<List<Long>?>(null); private set
    internal var folders: List<FolderEntity> = emptyList()
    internal var onArrange: (List<Long>) -> Unit = {}
    private var at by mutableStateOf(Offset.Zero)   // where the held folder is drawn, in the grid's own coordinates
    private var settling: Job? = null

    fun arrange(all: List<FolderEntity>): List<FolderEntity> = order?.let { o -> all.sortedBy { f -> o.indexOf(f.id).let { if (it < 0) Int.MAX_VALUE else it } } } ?: all

    internal fun saved() { if (held == null) order = null }

    private fun tile(id: Long) = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "f$id" }
    private fun LazyStaggeredGridItemInfo.has(p: Offset) = p.x >= offset.x && p.x < offset.x + size.width && p.y >= offset.y && p.y < offset.y + size.height

    private fun start(id: Long) {
        val t = tile(id) ?: return
        settling?.cancel()
        at = t.offset.toOffset(); held = id
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    /** Takes the place of the folder that the middle of the held one is over. */
    private fun swap() {
        val id = held ?: return; val me = tile(id) ?: return
        val middle = at + Offset(me.size.width / 2f, me.size.height / 2f)
        val ids = arrange(folders).map { it.id }
        val over = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key != me.key && it.has(middle) } ?: return
        val to = ids.indexOfFirst { "f$it" == over.key }; if (to < 0) return
        // The grid holds on to its first visible tile, so moving that one would scroll the page along.
        if (grid.firstVisibleItemIndex > 0) grid.requestScrollToItem(grid.firstVisibleItemIndex, grid.firstVisibleItemScrollOffset)
        order = (ids - id).toMutableList().apply { add(to, id) }
        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
    }

    private fun drop() {
        val id = held ?: return
        order?.let { o -> if (o != folders.map { it.id }) onArrange(o) }
        settling = scope.launch {
            tile(id)?.let { animate(Offset.VectorConverter, at, it.offset.toOffset(), animationSpec = tween(180)) { v, _ -> at = v } }
            held = null
            if (order == folders.map { it.id }) order = null
        }
    }

    /** Scrolls while the held folder is near the top or bottom of the page. */
    internal suspend fun scrollAtEdges(edge: Float, step: Float) {
        while (held != null) {
            withFrameNanos { }
            if (settling?.isActive == true) continue
            val me = held?.let(::tile) ?: continue
            val info = grid.layoutInfo; val top = at.y - info.viewportStartOffset
            val by = when {
                top < edge -> -step
                top + me.size.height > info.viewportSize.height - edge -> step
                else -> continue
            }
            if (grid.scrollBy(by) != 0f) swap()
        }
    }

    private fun move(id: Long, by: Int) {
        val ids = arrange(folders).map { it.id }; val to = ids.indexOf(id) + by
        if (to in ids.indices) onArrange((ids - id).toMutableList().apply { add(to, id) })
    }

    /** Goes after the tile's own click, so that letting go of a held folder doesn't open it. */
    fun handle(id: Long): Modifier = Modifier
        .semantics {
            // The same for screen readers, which can't drag.
            customActions = listOf(CustomAccessibilityAction("Move earlier") { move(id, -1); true }, CustomAccessibilityAction("Move later") { move(id, 1); true })
        }
        .pointerInput(id) {
            detectDragGesturesAfterLongPress(onDragStart = { start(id) }, onDragEnd = ::drop, onDragCancel = ::drop) { change, by ->
                change.consume()
                if (held == id) { at += by; swap() }
            }
        }

    fun lifted(id: Long): Modifier = Modifier.graphicsLayer {
        tile(id)?.let { translationX = at.x - it.offset.x; translationY = at.y - it.offset.y }
        scaleX = 1.05f; scaleY = 1.05f
        shadowElevation = 12.dp.toPx(); shape = RoundedCornerShape(24.dp)
    }
}

@Composable
fun rememberFolderDrag(grid: LazyStaggeredGridState, folders: List<FolderEntity>, onArrange: (List<Long>) -> Unit): FolderDrag {
    val scope = rememberCoroutineScope(); val haptics = LocalHapticFeedback.current
    val drag = remember(grid) { FolderDrag(grid, scope, haptics) }
    SideEffect { drag.folders = folders; drag.onArrange = onArrange }
    LaunchedEffect(folders) { drag.saved() }
    val edge = with(LocalDensity.current) { 110.dp.toPx() }; val step = with(LocalDensity.current) { 7.dp.toPx() }
    LaunchedEffect(drag.held) { if (drag.held != null) drag.scrollAtEdges(edge, step) }
    return drag
}
