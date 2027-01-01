package com.vara.mediatracker.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

class LocaleDatesTest {
    private val date = LocalDate.of(2022, 2, 17) // Thursday

    @Test
    fun `medium date follows regional order and month names`() {
        assertEquals("Feb 17, 2022", LocaleDates.mediumDate(date, Locale.US))
        assertEquals("17 Feb 2022", LocaleDates.mediumDate(date, Locale.UK))
        assertEquals("17.02.2022", LocaleDates.mediumDate(date, Locale.GERMANY))
    }

    @Test
    fun `short month-day follows regional order`() {
        assertEquals("Feb 17", LocaleDates.shortMonthDay(date, Locale.US))
        assertEquals("17 Feb", LocaleDates.shortMonthDay(date, Locale.UK))
        assertEquals("17.02", LocaleDates.shortMonthDay(date, Locale.GERMANY))
    }

    @Test
    fun `month-year title is localized and has no day`() {
        val month = YearMonth.of(2022, 2)
        assertEquals("February 2022", LocaleDates.monthYear(month, Locale.US))
        assertEquals("Februar 2022", LocaleDates.monthYear(month, Locale.GERMANY))
    }

    @Test
    fun `weekday date follows regional order`() {
        assertEquals("Thu, Feb 17", LocaleDates.weekdayDate(date, locale = Locale.US))
        assertEquals("Thu 17 Feb", LocaleDates.weekdayDate(date, separator = " ", locale = Locale.UK))
    }

    @Test
    fun `week starts on the locale's first day`() {
        assertEquals(DayOfWeek.SUNDAY, LocaleDates.firstDayOfWeek(Locale.US))
        assertEquals(DayOfWeek.MONDAY, LocaleDates.firstDayOfWeek(Locale.UK))
        assertEquals(
            listOf("S", "M", "T", "W", "T", "F", "S"),
            LocaleDates.weekdayInitials(Locale.US),
        )
        assertEquals(
            listOf("M", "T", "W", "T", "F", "S", "S"),
            LocaleDates.weekdayInitials(Locale.UK),
        )
    }

    @Test
    fun `time respects the system 12 or 24 hour preference`() {
        assertEquals("8:05 PM", LocaleDates.time("20:05", is24Hour = false, locale = Locale.US))
        assertEquals("20:05", LocaleDates.time("20:05", is24Hour = true, locale = Locale.US))
        assertEquals("12:05 AM", LocaleDates.time("00:05", is24Hour = false, locale = Locale.US))
        assertEquals("08:05", LocaleDates.timeOfDay(8 * 3600 + 5 * 60, is24Hour = true, locale = Locale.US))
        assertEquals("8:05 AM", LocaleDates.timeOfDay(8 * 3600 + 5 * 60, is24Hour = false, locale = Locale.US))
        assertEquals(null, LocaleDates.time("bad", is24Hour = false))
    }

    @Test
    fun `weekday names are localized`() {
        assertEquals("Sunday", LocaleDates.weekdayName(1, Locale.US))
        assertEquals("Sonntag", LocaleDates.weekdayName(1, Locale.GERMANY))
    }
}
