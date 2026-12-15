package com.vara.mediatracker.ui.detail

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.util.WireTime
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date
import java.util.Locale

internal fun isoDay(iso: String?): LocalDate? =
    runCatching { LocalDate.parse(iso?.take(10)) }.getOrNull()

/**
 * When it lands, in the words the Coming soon list already uses.
 *
 * Today and tomorrow are named, because that is how a person reads a radar — "in 1 day" is not what
 * anyone says. Past that the date is a date, and the time is shown whenever the app knows one, so
 * "Today · 21:00" is a fact rather than an approximation.
 */
internal fun landingLabel(iso: String?, instant: Date?): String? {
    val zoned = instant?.toInstant()?.atZone(ZoneId.systemDefault())
    val day = zoned?.toLocalDate() ?: isoDay(iso) ?: return null
    val today = LocalDate.now()
    val name = when (day) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> day.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()))
    }
    val time = zoned?.toLocalTime()
    return if (time != null && (time.hour != 0 || time.minute != 0)) {
        "$name · " + String.format(Locale.US, "%02d:%02d", time.hour, time.minute)
    } else {
        name
    }
}

/** An ISO instant from the watch ledger as a local date, in the device locale. */
internal fun localDateLabel(instant: String?): String? =
    WireTime.parseInstant(instant)
        ?.toInstant()
        ?.atZone(ZoneId.systemDefault())
        ?.toLocalDate()
        ?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

internal fun indianDate(iso: String?): String? {
    val raw = iso?.take(10) ?: return null
    val parts = raw.split("-")
    if (parts.size != 3) return raw
    return "${parts[2]}-${parts[1]}-${parts[0]}"
}

/**
 * The Mac's stored hex as a colour, or null when there is none to use.
 *
 * Stored without the leading `#` (`E83B0A`), which `parseColor` does not accept, so it is added —
 * and tolerated if a future writer includes it. Anything unparseable returns null rather than
 * throwing: a bad value should cost the tint, not the screen.
 */
/**
 * [accent] mixed into [base], for a page that leans towards a title without leaving the palette.
 *
 * A flat tint at this strength would wash the whole screen and fight whatever palette the user
 * chose; a blend keeps the palette's own value and only bends it.
 */
internal fun mix(accent: Color, base: Color, amount: Float = 0.12f): Color = Color(
    red = base.red + (accent.red - base.red) * amount,
    green = base.green + (accent.green - base.green) * amount,
    blue = base.blue + (accent.blue - base.blue) * amount,
    alpha = base.alpha
)

/**
 * The poster's colour, made fit to carry text in this scheme.
 *
 * The Mac does this in OKLCH — perceptual lightness and chroma — which is the better space for it.
 * This works in HSV, which Android converts to and from natively: the intent is the same (vivid and
 * bright on a dark page, deep and saturated on a light one) but the numbers are not identical, so a
 * poster can land on a slightly different shade here than on the Mac.
 *
 * A near-grey has no hue worth pushing, so it goes to a legible neutral instead of being forced into
 * a colour that was never in the artwork.
 */
internal fun highContrastAccent(color: Color, isDark: Boolean): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(color.toArgb(), hsv)
    val (hue, saturation, value) = hsv
    if (saturation < 0.05f) {
        return if (isDark) Color(0xFFEDEDED) else Color(0xFF2B2B2B)
    }
    val adjusted = if (isDark) {
        floatArrayOf(hue, maxOf(saturation, 0.55f), maxOf(value, 0.92f))
    } else {
        floatArrayOf(hue, maxOf(saturation, 0.50f), minOf(value, 0.55f))
    }
    return Color(android.graphics.Color.HSVToColor(adjusted))
}

internal fun themeColor(hex: String?): Color? {
    val raw = hex?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return runCatching {
        Color(android.graphics.Color.parseColor(if (raw.startsWith("#")) raw else "#$raw"))
    }.getOrNull()
}

/**
 * The season to open on, the Mac's rule exactly: the first season still holding an unwatched
 * episode; if every season is finished, the last one. Specials only win when there is nothing else,
 * because a show with real seasons is never opened on season 0.
 *
 * The two branches are one rule — a finished show has no season with an unwatched episode, so it
 * falls through to the last — but they are written separately because that is how they read.
 */
internal fun openingSeasonFor(episodes: List<EpisodeEntity>): Int {
    val bySeason = episodes.groupBy { it.seasonNumber }
    val active = bySeason.keys.filter { it > 0 }.sorted()
    if (active.isEmpty()) return bySeason.keys.minOrNull() ?: 1

    val allWatched = active.all { season -> bySeason[season].orEmpty().all { it.isWatched } }
    if (allWatched) return active.last()

    return active.firstOrNull { season -> bySeason[season].orEmpty().any { !it.isWatched } }
        ?: active.last()
}
