package com.vara.mediatracker.ui.library

import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.ui.common.LibraryCore
import com.vara.mediatracker.ui.home.HomeEligibility
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale

/** The day a title lands: an air date for a show, a release date for a movie. */
internal fun releaseDay(item: MediaItemEntity): String? =
    item.nextAiringInstant?.take(10) ?: item.releaseDate?.take(10)

/**
 * The next episode of a show: the first unwatched one, or — for a rail about what is coming — the
 * first one still to air. Both the Continue watching and Coming soon rails show this rather than a
 * watched count, because the episode is the thing you would actually do next.
 */
internal fun nextEpisodeFor(
    item: MediaItemEntity,
    core: LibraryCore,
    futureOnly: Boolean
): EpisodeEntity? {
    if (!item.type.contains("TV", ignoreCase = true)) return null
    val episodes = core.episodesByShow[MediaIds.tvShowKey(item.id)].orEmpty()
        .sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
    if (!futureOnly) return episodes.firstOrNull { !it.isWatched }
    val now = java.util.Date()
    return episodes.firstOrNull {
        !it.isWatched && HomeEligibility.episodeInstant(item, it)?.after(now) == true
    }
}

internal fun episodeCode(episode: EpisodeEntity): String =
    "S${episode.seasonNumber} E${episode.episodeNumber}"

/** "S2 E5", or null for a film or a show with nothing left to watch. */
internal fun nextEpisodeSubtitle(item: MediaItemEntity, core: LibraryCore): String? =
    nextEpisodeFor(item, core, futureOnly = false)?.let { episodeCode(it) }

/** "S2 E5 · Tonight · 21:00" — card wording that never repeats the date tile. */
internal fun comingSoonSubtitle(item: MediaItemEntity, core: LibraryCore): String? {
    val code = nextEpisodeFor(item, core, futureOnly = true)?.let { episodeCode(it) }
    val timing = comingSoonTiming(item, core)
    return when {
        code != null && timing != null -> "$code · $timing"
        code != null -> code
        else -> timing
    }
}

/**
 * The relative timing shown beside a Coming soon date tile: "Tonight · 21:00", "In 3 days", etc.
 * The tile already owns the calendar date, so this deliberately omits it.
 */
internal fun comingSoonTiming(item: MediaItemEntity, core: LibraryCore): String? {
    val key = if (item.type.contains("TV", ignoreCase = true)) MediaIds.tvShowKey(item.id) else null
    val episodes = key?.let { core.episodesByShow[it] }.orEmpty()
    val instant = HomeEligibility.nextAiringInstant(item, episodes)
    if (instant != null) {
        val zoned = instant.toInstant().atZone(ZoneId.systemDefault())
        val today = LocalDate.now()
        val days = ChronoUnit.DAYS.between(today, zoned.toLocalDate())
        val dayLabel = when {
            days == 0L -> "Tonight"
            days == 1L -> "Tomorrow"
            days > 1L -> "In $days days"
            else -> return null
        }
        val time = zoned.toLocalTime()
        val known = time.hour != 0 || time.minute != 0
        val timeLabel = if (known) String.format(Locale.US, "%02d:%02d", time.hour, time.minute) else null
        return listOfNotNull(dayLabel, timeLabel).joinToString(" · ")
    }
    val date = releaseDay(item)?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
    val days = ChronoUnit.DAYS.between(LocalDate.now(), date)
    return when {
        days == 0L -> "Tonight"
        days == 1L -> "Tomorrow"
        days > 1L -> "In $days days"
        else -> null
    }
}

/**
 * When a Coming soon title lands, from its resolved air instant rather than its date.
 *
 * Used by the generic “See all” rows (Continue watching etc.). Dates are formatted for humans
 * ("Fri, Dec 27") or described relatively — never raw ISO dates.
 */
internal fun arrivalLabel(item: MediaItemEntity, core: LibraryCore): String? {
    val key = if (item.type.contains("TV", ignoreCase = true)) MediaIds.tvShowKey(item.id) else null
    val episodes = key?.let { core.episodesByShow[it] }.orEmpty()
    val instant = HomeEligibility.nextAiringInstant(item, episodes)
        ?: return releaseDay(item)?.let { raw ->
            val parsed = runCatching { LocalDate.parse(raw.take(10)) }.getOrNull()
            if (parsed != null) "Arrives ${parsed.format(HUMAN_DATE)}" else null
        }

    val zoned = instant.toInstant().atZone(ZoneId.systemDefault())
    val today = LocalDate.now()
    val dayLabel = when (zoned.toLocalDate()) {
        today -> "today"
        today.plusDays(1) -> "tomorrow"
        else -> zoned.toLocalDate().format(HUMAN_DATE)
    }
    val time = zoned.toLocalTime()
    val known = time.hour != 0 || time.minute != 0
    return if (known) {
        "Arrives $dayLabel · " + String.format(Locale.US, "%02d:%02d", time.hour, time.minute)
    } else {
        "Arrives $dayLabel"
    }
}

private val HUMAN_DATE: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
