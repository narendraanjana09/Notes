package com.nsa.notes.ui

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
