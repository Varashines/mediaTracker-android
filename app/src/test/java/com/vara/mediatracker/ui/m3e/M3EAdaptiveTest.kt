package com.vara.mediatracker.ui.m3e

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class M3EAdaptiveTest {

    @Test
    fun `phone keeps the requested poster columns`() {
        assertEquals(3, adaptivePosterColumns(390.dp, requested = 3))
        assertEquals(2, adaptivePosterColumns(390.dp, requested = 2))
    }

    @Test
    fun `wider windows add columns instead of stretching posters`() {
        // The thresholds are the five Material breakpoints.
        assertEquals(3, adaptivePosterColumns(599.dp, requested = 3))
        assertEquals(4, adaptivePosterColumns(600.dp, requested = 3))
        assertEquals(4, adaptivePosterColumns(839.dp, requested = 3))
        assertEquals(5, adaptivePosterColumns(840.dp, requested = 3))
        assertEquals(5, adaptivePosterColumns(1199.dp, requested = 3))
        assertEquals(7, adaptivePosterColumns(1200.dp, requested = 3))
        assertEquals(7, adaptivePosterColumns(1599.dp, requested = 3))
        assertEquals(9, adaptivePosterColumns(1600.dp, requested = 3))
    }

    @Test
    fun `a one column list view never becomes a grid`() {
        assertEquals(1, adaptivePosterColumns(1200.dp, requested = 1))
        assertEquals(1, adaptivePosterColumns(1600.dp, requested = 1))
    }

    @Test
    fun `window width maps to the five Material breakpoints`() {
        assertEquals(M3WindowSizeClass.COMPACT, windowSizeClassFor(599.dp))
        assertEquals(M3WindowSizeClass.MEDIUM, windowSizeClassFor(600.dp))
        assertEquals(M3WindowSizeClass.MEDIUM, windowSizeClassFor(839.dp))
        assertEquals(M3WindowSizeClass.EXPANDED, windowSizeClassFor(840.dp))
        assertEquals(M3WindowSizeClass.EXPANDED, windowSizeClassFor(1199.dp))
        assertEquals(M3WindowSizeClass.LARGE, windowSizeClassFor(1200.dp))
        assertEquals(M3WindowSizeClass.LARGE, windowSizeClassFor(1599.dp))
        assertEquals(M3WindowSizeClass.EXTRA_LARGE, windowSizeClassFor(1600.dp))
    }

    @Test
    fun `page margin is 16dp on compact and 24dp from medium up`() {
        assertEquals(16.dp, pageMarginFor(M3WindowSizeClass.COMPACT))
        assertEquals(24.dp, pageMarginFor(M3WindowSizeClass.MEDIUM))
        assertEquals(24.dp, pageMarginFor(M3WindowSizeClass.EXPANDED))
        assertEquals(24.dp, pageMarginFor(M3WindowSizeClass.LARGE))
        assertEquals(24.dp, pageMarginFor(M3WindowSizeClass.EXTRA_LARGE))
    }

    @Test
    fun `fixed primary pane follows the expanded and large breakpoints`() {
        assertEquals(360.dp, primaryPaneWidthFor(M3WindowSizeClass.COMPACT))
        assertEquals(360.dp, primaryPaneWidthFor(M3WindowSizeClass.MEDIUM))
        assertEquals(360.dp, primaryPaneWidthFor(M3WindowSizeClass.EXPANDED))
        assertEquals(412.dp, primaryPaneWidthFor(M3WindowSizeClass.LARGE))
        assertEquals(412.dp, primaryPaneWidthFor(M3WindowSizeClass.EXTRA_LARGE))
    }

    @Test
    fun `two panes only appear at expanded and wider when there is a supporting item`() {
        assertFalse(shouldUseTwoPanes(M3WindowSizeClass.COMPACT, hasSupportingPane = true))
        assertFalse(shouldUseTwoPanes(M3WindowSizeClass.MEDIUM, hasSupportingPane = true))
        assertFalse(shouldUseTwoPanes(M3WindowSizeClass.EXPANDED, hasSupportingPane = false))
        assertTrue(shouldUseTwoPanes(M3WindowSizeClass.EXPANDED, hasSupportingPane = true))
        assertTrue(shouldUseTwoPanes(M3WindowSizeClass.LARGE, hasSupportingPane = true))
        assertTrue(shouldUseTwoPanes(M3WindowSizeClass.EXTRA_LARGE, hasSupportingPane = true))
    }

    @Test
    fun `modal forms become dialogs from medium up`() {
        assertFalse(usesDialogSheet(M3WindowSizeClass.COMPACT))
        assertTrue(usesDialogSheet(M3WindowSizeClass.MEDIUM))
        assertTrue(usesDialogSheet(M3WindowSizeClass.EXPANDED))
        assertTrue(usesDialogSheet(M3WindowSizeClass.LARGE))
        assertTrue(usesDialogSheet(M3WindowSizeClass.EXTRA_LARGE))
    }
}
