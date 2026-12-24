package com.vara.mediatracker.ui.m3e

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Material 3 breakpoints (window size classes).
 *
 * Widths follow the Material 3 layout guidance:
 *
 *  - Compact: under 600dp
 *  - Medium: 600–839dp
 *  - Expanded: 840–1199dp
 *  - Large: 1200–1599dp
 *  - Extra-large: 1600dp and up
 *
 * These are the one source of truth for adaptive decisions in the app (margins, panes, dialog
 * sheets, poster columns), so every screen changes at the same window widths.
 */
enum class M3WindowSizeClass {
    COMPACT,
    MEDIUM,
    EXPANDED,
    LARGE,
    EXTRA_LARGE
}

/** Maps an available width (in dp) to its Material 3 window size class. */
fun windowSizeClassFor(width: Dp): M3WindowSizeClass = when {
    width >= 1600.dp -> M3WindowSizeClass.EXTRA_LARGE
    width >= 1200.dp -> M3WindowSizeClass.LARGE
    width >= 840.dp -> M3WindowSizeClass.EXPANDED
    width >= 600.dp -> M3WindowSizeClass.MEDIUM
    else -> M3WindowSizeClass.COMPACT
}

/**
 * Horizontal page margin for a breakpoint.
 *
 * Material uses 16dp margins on compact layouts and 24dp on medium, expanded, large and
 * extra-large layouts.
 */
fun pageMarginFor(sizeClass: M3WindowSizeClass): Dp =
    if (sizeClass == M3WindowSizeClass.COMPACT) 16.dp else 24.dp

/**
 * Default width of the fixed (list) pane when a two-pane layout is shown.
 *
 * Material's fixed-and-flexible layout uses a 360dp fixed pane at expanded widths and 412dp at
 * large and extra-large widths; the supporting pane takes the remaining space.
 */
fun primaryPaneWidthFor(sizeClass: M3WindowSizeClass): Dp = when {
    sizeClass >= M3WindowSizeClass.LARGE -> 412.dp
    else -> 360.dp
}

/**
 * Poster columns for the available width, not for the device class.
 *
 * The thresholds are the Material 3 breakpoints. A phone in portrait keeps its requested columns;
 * larger windows add columns instead of stretching posters. One column is a list view and always
 * stays one — widening a list does not make it a grid.
 */
fun adaptivePosterColumns(availableWidth: Dp, requested: Int): Int = when {
    requested <= 1 -> 1
    availableWidth >= 1600.dp -> maxOf(requested, 9)
    availableWidth >= 1200.dp -> maxOf(requested, 7)
    availableWidth >= 840.dp -> maxOf(requested, 5)
    availableWidth >= 600.dp -> maxOf(requested, 4)
    else -> requested
}

/**
 * Whether the shell should split into a primary and a supporting pane.
 *
 * Material recommends two panes at expanded, large and extra-large widths. When nothing is open
 * for the supporting pane the primary content simply keeps the full window, so the content is not
 * squeezed next to an empty placeholder.
 */
fun shouldUseTwoPanes(sizeClass: M3WindowSizeClass, hasSupportingPane: Boolean): Boolean =
    sizeClass >= M3WindowSizeClass.EXPANDED && hasSupportingPane

/**
 * Whether modal sheets should be presented as centered dialogs instead of bottom sheets.
 *
 * Material's layout guidance keeps bottom sheets to compact layouts; on larger windows modal
 * content is shown in a dialog so it does not stretch across the whole window.
 */
fun usesDialogSheet(sizeClass: M3WindowSizeClass): Boolean =
    sizeClass >= M3WindowSizeClass.MEDIUM

/**
 * The current window size class, provided once by the app shell so every screen reads the same
 * value and adapts in step.
 */
val LocalWindowSizeClass = compositionLocalOf { M3WindowSizeClass.COMPACT }

/** The horizontal page margin derived from [LocalWindowSizeClass]. */
val LocalPageMargin = compositionLocalOf { pageMarginFor(M3WindowSizeClass.COMPACT) }
