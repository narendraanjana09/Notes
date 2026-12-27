package com.nsa.notes.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Status-bar height, with a floor so layouts keep the design's breathing room on any device. */
@Composable
fun statusTop(): Dp = maxOf(WindowInsets.statusBars.asPaddingValues().calculateTopPadding(), 24.dp)

/** The design places elements from the very top of a 390x844 frame; keep at least the status bar clear. */
@Composable
fun safeTop(designTop: Dp): Dp = maxOf(designTop, statusTop() + 8.dp)

/** Height of an icon-only top bar (editor, drawing page, About). Place it at [barTop]. */
val EditorBar = 48.dp

/**
 * Where an icon-only top bar starts. The system's status-bar inset is taller than the clock and icons drawn in it, and
 * the bar has 12dp of empty space above its icons, so starting right at the inset, as Scaffold does, leaves a wide gap.
 * On tall status bars the bar overlaps a little of that empty strip; the icons themselves stay below the inset.
 */
@Composable
fun barTop(): Dp {
    val inset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return statusTop() - when { inset <= 0.dp -> 0.dp; inset <= 36.dp -> 2.dp; else -> 8.dp }
}

/** Where a top bar with a large title or filled buttons starts: just clear of the status bar, if there is one. */
@Composable
fun titleBarTop(): Dp =
    if (WindowInsets.statusBars.asPaddingValues().calculateTopPadding() > 0.dp) statusTop() + 8.dp else statusTop()

/** Room under something at the bottom of a page with `imePadding`: [rest] normally, less over the keyboard, which already covers the page's edge. */
@Composable
fun bottomGap(rest: Dp): Dp {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val keyboard = with(density) { WindowInsets.ime.getBottom(density).toDp() }
    return maxOf(minOf(rest, 16.dp), rest + navBottom() - keyboard)
}

/** Puts the keyboard away on a tap beside the fields and, with [onScroll], when the list is scrolled. */
@Composable
fun Modifier.hidesKeyboard(onScroll: Boolean = false): Modifier {
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val scroll = androidx.compose.runtime.remember(focus) { object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source == NestedScrollSource.UserInput) focus.clearFocus()
            return Offset.Zero
        }
    } }
    return pointerInput(focus) { detectTapGestures { focus.clearFocus() } }.then(if (onScroll) Modifier.nestedScroll(scroll) else Modifier)
}

@Composable
fun navBottom(): Dp {
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Gesture bars (Android) and the iOS home indicator hug the very edge, so the design's own 16/24dp gap already clears them;
    // only a taller three-button bar needs extra room.
    return if (inset > 34.dp) inset else 0.dp
}

/**
 * Left and right safe-area insets (cutouts, the foldable iPhone's sensor housing, rounded corners).
 * They can differ from each other, so always read them per side rather than assuming symmetry.
 */
@Composable
fun sideInsets(): Pair<Dp, Dp> {
    val ld = LocalLayoutDirection.current
    val p = WindowInsets.safeDrawing.asPaddingValues()
    val l = p.calculateLeftPadding(ld); val r = p.calculateRightPadding(ld)
    // Wide windows (open foldable, tablets) centre their content, so use the larger inset on both sides to keep it
    // visually centred. Narrow windows can't spare the room, so they keep the real per-side values.
    return if (LocalAdaptive.current.cls != WindowClass.Compact) maxOf(l, r).let { it to it } else l to r
}

/** Pads a screen by the side safe-area insets from [sideInsets]. */
@Composable
fun Modifier.safeSides(): Modifier { val (l, r) = sideInsets(); return this.padding(start = l, end = r) }

/** The real left / right safe-area insets, never symmetrised. */
@Composable
fun rawSideInsets(): Pair<Dp, Dp> {
    val ld = LocalLayoutDirection.current
    val p = WindowInsets.safeDrawing.asPaddingValues()
    return p.calculateLeftPadding(ld) to p.calculateRightPadding(ld)
}

/** False when navigation is a side rail / vertical bar, so screens don't reserve room for a bottom bar. */
val LocalBottomNav = androidx.compose.runtime.compositionLocalOf { true }

@Composable fun listBottomPad(): Dp = if (LocalBottomNav.current) 190.dp else 56.dp
@Composable fun fabBottomPad(): Dp = if (LocalBottomNav.current) 104.dp else 32.dp
