package com.nsa.notes.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Window size classes and layout tokens following Material 3 adaptive guidelines
 * (compact < 600dp, medium 600–839dp, expanded >= 840dp) which line up with Apple's
 * compact / regular size classes on iPhone and iPad.
 * Compact keeps the exact 390dp design metrics; larger classes widen margins and
 * content columns and add grid columns instead of stretching elements.
 */
enum class WindowClass { Compact, Medium, Expanded }

data class Adaptive(
    val cls: WindowClass,
    val margin: Dp,          // screen edge margin
    val listWidth: Dp,       // max width of grid/list screens (Home, Folders, lists)
    val formWidth: Dp,       // max width of single-column screens (editor, profile, forms)
    val gridColumns: Int,    // note grid columns (card view)
    val folderColumns: Int,
) {
    companion object {
        fun of(widthDp: Float): Adaptive = when {
            widthDp >= 840f -> Adaptive(WindowClass.Expanded, 40.dp, 960.dp, 600.dp, 4, 4)
            widthDp >= 600f -> Adaptive(WindowClass.Medium, 32.dp, 720.dp, 560.dp, 3, 3)
            else -> Adaptive(WindowClass.Compact, 24.dp, Dp.Infinity, Dp.Infinity, 2, 2)
        }
    }
}

val LocalAdaptive = compositionLocalOf { Adaptive.of(390f) }

/** True inside the right-hand page of a two-pane layout. */
val LocalPane = compositionLocalOf { false }
/** True when that page has nothing to go back to, so it shows no back button. */
val LocalPaneRoot = compositionLocalOf { false }
