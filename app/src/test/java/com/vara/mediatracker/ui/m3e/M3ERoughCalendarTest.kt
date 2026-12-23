package com.vara.mediatracker.ui.m3e

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class M3ERoughCalendarTest {

    @Test
    fun `month cells start on Sunday like the Mac`() {
        // December 2026 starts on a Tuesday.
        val cells = monthCells(YearMonth.of(2026, 12))

        assertEquals(listOf(null, null), cells.take(2))
        assertEquals(LocalDate.of(2026, 12, 1), cells[2])
        // 31 days, two leading blanks, padded to whole weeks.
        assertEquals(35, cells.size)
        assertNull(cells.last())
    }

    @Test
    fun `month cells can start on Monday`() {
        val cells = monthCells(YearMonth.of(2026, 12), DayOfWeek.MONDAY)

        assertEquals(listOf(null), cells.take(1))
        assertEquals(LocalDate.of(2026, 12, 1), cells[1])
    }

    @Test
    fun `a month starting on the first day has no leading blanks`() {
        // November 2026 starts on a Sunday.
        val cells = monthCells(YearMonth.of(2026, 11))

        assertEquals(LocalDate.of(2026, 11, 1), cells.first())
    }

    @Test
    fun `media filter separates films from shows`() {
        assertTrue(CalendarMediaFilter.All.accepts(isTv = true))
        assertTrue(CalendarMediaFilter.All.accepts(isTv = false))

        assertFalse(CalendarMediaFilter.Movies.accepts(isTv = true))
        assertTrue(CalendarMediaFilter.Movies.accepts(isTv = false))

        assertTrue(CalendarMediaFilter.Shows.accepts(isTv = true))
        assertFalse(CalendarMediaFilter.Shows.accepts(isTv = false))
    }
}
