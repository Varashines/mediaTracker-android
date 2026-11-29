package com.vara.mediatracker.ui.m3e

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class M3EAdaptiveTest {

    @Test
    fun `phone keeps the requested poster columns`() {
        assertEquals(3, adaptivePosterColumns(390.dp, requested = 3))
        assertEquals(2, adaptivePosterColumns(390.dp, requested = 2))
    }

    @Test
    fun `wider windows add columns instead of stretching posters`() {
        assertEquals(4, adaptivePosterColumns(600.dp, requested = 3))
        assertEquals(5, adaptivePosterColumns(900.dp, requested = 3))
        assertEquals(7, adaptivePosterColumns(1200.dp, requested = 3))
    }

    @Test
    fun `a one column list view never becomes a grid`() {
        assertEquals(1, adaptivePosterColumns(1200.dp, requested = 1))
    }
}
