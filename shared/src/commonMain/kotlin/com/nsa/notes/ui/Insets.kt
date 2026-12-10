package com.nsa.notes.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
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
