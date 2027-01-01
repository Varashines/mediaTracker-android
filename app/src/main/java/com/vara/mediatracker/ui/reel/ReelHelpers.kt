package com.vara.mediatracker.ui.reel

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import com.vara.mediatracker.data.model.EpisodeEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import com.vara.mediatracker.ui.common.LocaleDates
import java.util.Locale

/** States in the order the Mac lists them. */
internal val TrackingStatuses = listOf(
    "Wishlist", "Active", "Completed", "On Hold", "Dropped", "Re-watching"
)

/** Which states the picker offers at a given progress (Mac `MediaItem.availableStates`). */
internal fun availableStatuses(progress: Double?): List<String> {
    val value = progress ?: 0.0
    return when {
        value >= 1.0 -> listOf("Completed", "Re-watching")
        value > 0.0 -> listOf("Active", "On Hold", "Dropped", "Re-watching", "Completed")
        else -> TrackingStatuses
    }
}

/** The season a show's detail opens on: the first with something unwatched, else the last. */
internal fun openingSeasonFor(episodes: List<EpisodeEntity>): Int {
    val bySeason = episodes.groupBy { it.seasonNumber }
    val active = bySeason.keys.filter { it > 0 }.sorted()
    if (active.isEmpty()) return bySeason.keys.minOrNull() ?: 1
    val allWatched = active.all { season -> bySeason[season].orEmpty().all { it.isWatched } }
    if (allWatched) return active.last()
    return active.firstOrNull { season -> bySeason[season].orEmpty().any { !it.isWatched } } ?: active.last()
}

/** Month cells for a Sunday-first grid, padded with nulls to whole weeks. */
internal fun monthCells(
    month: YearMonth,
    firstDay: DayOfWeek = com.vara.mediatracker.ui.common.LocaleDates.firstDayOfWeek(),
): List<LocalDate?> {
    val cells = mutableListOf<LocalDate?>()
    val leading = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
    repeat(leading) { cells.add(null) }
    for (day in 1..month.lengthOfMonth()) cells.add(month.atDay(day))
    while (cells.size % 7 != 0) cells.add(null)
    return cells
}

internal val ProviderRegions = listOf(
    "US", "GB", "IN", "CA", "AU", "DE", "FR", "ES", "IT", "NL", "SE", "NO", "DK",
    "FI", "PL", "PT", "IE", "CH", "AT", "BE", "JP", "KR", "CN", "HK", "TW", "SG",
    "PH", "ID", "TH", "VN", "MY", "BR", "MX", "AR", "TR", "AE", "SA", "ZA", "NZ"
)

internal fun regionDisplayName(code: String): String =
    Locale.Builder().setRegion(code).build().getDisplayCountry(Locale.ENGLISH)

/** True while a full-screen overlay sits above the tab tree (matches the old shell's contract). */
val LocalReelOverlayOpen = compositionLocalOf { false }

/** Back handler for in-screen steps that yields to an open overlay (old OverlayAwareBackHandler). */
@Composable
internal fun ReelBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled && !LocalReelOverlayOpen.current, onBack = onBack)
}

/** Region-formatted medium date for an ISO date or timestamp, or null when unparsable. */
internal fun mediumDate(iso: String?): String? {
    val date = iso?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
    return LocaleDates.mediumDate(date)
}

internal fun tasteEmoji(taste: String?): String = when {
    taste.equals("Love", ignoreCase = true) -> "\uD83D\uDE0D"
    taste.equals("Like", ignoreCase = true) -> "\uD83D\uDC4D"
    taste.equals("Dislike", ignoreCase = true) -> "\uD83D\uDC4E"
    else -> "\uD83D\uDE10"
}
