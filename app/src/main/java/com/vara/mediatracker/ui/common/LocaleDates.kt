package com.vara.mediatracker.ui.common

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * Region-aware date and time labels for the Reel UI.
 *
 * Patterns come from the locale's own CLDR ordering (via [DateTimeFormatterBuilder.getLocalizedDateTimePattern])
 * instead of hard-coded US patterns, so day/month order and month names follow the device language.
 * Times take the system 12/24-hour preference from the caller, keeping these helpers pure Java time
 * and testable on the JVM.
 */
object LocaleDates {

    /** Hour/minute only, parsed from the "HH:mm" strings stored on episodes. */
    fun time(hhmm: String?, is24Hour: Boolean, locale: Locale = Locale.getDefault()): String? {
        val parts = hhmm?.split(":")?.takeIf { it.size >= 2 } ?: return null
        val hour = parts[0].trim().toIntOrNull() ?: return null
        val minute = parts[1].trim().take(2).toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        val pattern = if (is24Hour) "H:mm" else "h:mm a"
        return DateTimeFormatter.ofPattern(pattern, locale)
            .format(java.time.LocalTime.of(hour, minute))
    }

    /** Settings digest time, stored as seconds since midnight. */
    fun timeOfDay(secondsOfDay: Int, is24Hour: Boolean, locale: Locale = Locale.getDefault()): String {
        val totalMinutes = (secondsOfDay / 60).coerceIn(0, 24 * 60 - 1)
        val hour = totalMinutes / 60
        val minute = totalMinutes % 60
        val pattern = if (is24Hour) "HH:mm" else "h:mm a"
        return DateTimeFormatter.ofPattern(pattern, locale).format(java.time.LocalTime.of(hour, minute))
    }

    /** [macWeekday] uses the digest preference convention: 1 = Sunday … 7 = Saturday. */
    fun weekdayName(macWeekday: Int, locale: Locale = Locale.getDefault()): String {
        val iso = if (macWeekday.coerceIn(1, 7) == 1) 7 else macWeekday.coerceIn(1, 7)
        return DayOfWeek.of(iso).getDisplayName(TextStyle.FULL, locale)
    }

    /** Medium-length localized date, e.g. "Feb 17, 2022" (US) / "17 Feb 2022" (GB). */
    fun mediumDate(date: LocalDate, locale: Locale = Locale.getDefault()): String =
        date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))

    /** Month + day with the locale's component order, e.g. "Feb 17" / "17 Feb" / "17.02.". */
    fun shortMonthDay(date: LocalDate, locale: Locale = Locale.getDefault()): String =
        date.format(DateTimeFormatter.ofPattern(monthDayPattern(locale), locale))

    fun shortMonthDay(iso: String?, locale: Locale = Locale.getDefault()): String? {
        val date = iso?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        return shortMonthDay(date, locale)
    }

    /** Localized short month name only, e.g. "Feb" / "févr.". */
    fun shortMonth(date: LocalDate, locale: Locale = Locale.getDefault()): String =
        date.month.getDisplayName(TextStyle.SHORT, locale)

    /** Month + year in the locale's order, e.g. "December 2026" (US) / "dezembro de 2026" (pt). */
    fun monthYear(month: YearMonth, locale: Locale = Locale.getDefault()): String =
        month.format(DateTimeFormatter.ofPattern(monthYearPattern(locale), locale))

    /** Weekday + month/day in the locale's order, e.g. "Thu, Jan 1" (US) / "Thu 1 Jan" (GB). */
    fun weekdayDate(
        date: LocalDate,
        separator: String = ", ",
        locale: Locale = Locale.getDefault(),
    ): String {
        val pattern = weekdayPrefixPattern(locale) + separator + monthDayPattern(locale)
        return date.format(DateTimeFormatter.ofPattern(pattern, locale))
    }

    fun weekdayDate(iso: String?, locale: Locale = Locale.getDefault()): String? {
        val date = iso?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        return weekdayDate(date, locale = locale)
    }

    fun firstDayOfWeek(locale: Locale = Locale.getDefault()): DayOfWeek =
        WeekFields.of(locale).firstDayOfWeek

    /** Seven narrow weekday initials rotated so the locale's first day of week comes first. */
    fun weekdayInitials(locale: Locale = Locale.getDefault()): List<String> {
        val first = firstDayOfWeek(locale)
        return (0L until 7L).map { offset ->
            first.plus(offset).getDisplayName(TextStyle.NARROW_STANDALONE, locale)
        }
    }

    internal fun monthDayPattern(locale: Locale): String {
        val medium = localizedDatePattern(FormatStyle.MEDIUM, locale)
        return stripYear(medium).ifBlank { "MMM d" }
    }

    internal fun monthYearPattern(locale: Locale): String {
        val long = localizedDatePattern(FormatStyle.LONG, locale)
        return stripDay(long).ifBlank { "MMMM y" }
    }

    private fun weekdayPrefixPattern(locale: Locale): String = "EEE"

    private fun localizedDatePattern(style: FormatStyle, locale: Locale): String =
        DateTimeFormatterBuilder.getLocalizedDateTimePattern(
            style,
            null,
            IsoChronology.INSTANCE,
            locale,
        )

    private data class Token(val text: String, val isPattern: Boolean)

    private fun tokenize(pattern: String): List<Token> {
        val out = mutableListOf<Token>()
        var i = 0
        while (i < pattern.length) {
            val ch = pattern[i]
            val isLetter = ch in 'A'..'Z' || ch in 'a'..'z'
            var j = i + 1
            while (j < pattern.length) {
                val nxt = pattern[j]
                val nxtIsLetter = nxt in 'A'..'Z' || nxt in 'a'..'z'
                if (nxtIsLetter != isLetter) break
                if (isLetter && nxt != ch) break
                j++
            }
            out.add(Token(pattern.substring(i, j), isLetter))
            i = j
        }
        return out
    }

    private fun tokenLetter(token: Token): Char? =
        if (token.isPattern && token.text.isNotEmpty()) token.text[0] else null

    /** Remove the year (and any literal left hanging at an edge). */
    private fun stripYear(pattern: String): String {
        val tokens = tokenize(pattern).filterNot { tokenLetter(it) == 'y' }.toMutableList()
        while (tokens.isNotEmpty() && !tokens.first().isPattern) tokens.removeAt(0)
        while (tokens.isNotEmpty() && !tokens.last().isPattern) tokens.removeAt(tokens.lastIndex)
        return tokens.joinToString("") { it.text }.trim()
    }

    /** Remove the day-of-month token and the literal separator attached to it. */
    private fun stripDay(pattern: String): String {
        val tokens = tokenize(pattern).toMutableList()
        val dayIndex = tokens.indexOfFirst { tokenLetter(it) == 'd' }
        if (dayIndex < 0) return pattern
        tokens.removeAt(dayIndex)
        if (dayIndex < tokens.size && !tokens[dayIndex].isPattern) {
            tokens.removeAt(dayIndex)
        } else if (dayIndex > 0 && dayIndex - 1 < tokens.size && !tokens[dayIndex - 1].isPattern) {
            tokens.removeAt(dayIndex - 1)
        }
        while (tokens.isNotEmpty() && !tokens.first().isPattern) tokens.removeAt(0)
        while (tokens.isNotEmpty() && !tokens.last().isPattern) tokens.removeAt(tokens.lastIndex)
        return tokens.joinToString("") { it.text }.trim()
    }
}

/** System 12/24-hour preference; recomposes when the Activity is recreated after a format change. */
@Composable
fun rememberIs24HourFormat(): Boolean {
    val context = LocalContext.current
    return remember(context) { DateFormat.is24HourFormat(context) }
}
