package com.vara.mediatracker.ui.library

import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.ui.common.LibraryCore
import com.vara.mediatracker.ui.home.HomeEligibility
import java.time.LocalDate
import java.time.ZoneId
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

/** "S2 E5 · Arrives today · 21:00" — the episode, and when it lands. */
internal fun comingSoonSubtitle(item: MediaItemEntity, core: LibraryCore): String? {
    val code = nextEpisodeFor(item, core, futureOnly = true)?.let { episodeCode(it) }
    val when_ = arrivalLabel(item, core)
    return when {
        code != null && when_ != null -> "$code · $when_"
        code != null -> code
        else -> when_
    }
}

/**
 * When a Coming soon title lands, from its resolved air instant rather than its date.
 *
 * A date cannot tell a premiere that airs at 21:00 from one that lands at midnight, and it cannot
 * tell whether today has already passed — an instant can. Today and tomorrow are named because
 * that is how a person reads a radar, and the local time is shown whenever the app knows one, so
 * "Arrives today · 21:00" is a fact rather than an approximation.
 */
internal fun arrivalLabel(item: MediaItemEntity, core: LibraryCore): String? {
    val key = if (item.type.contains("TV", ignoreCase = true)) MediaIds.tvShowKey(item.id) else null
    val episodes = key?.let { core.episodesByShow[it] }.orEmpty()
    val instant = HomeEligibility.nextAiringInstant(item, episodes)
        ?: return releaseDay(item)?.let { "Arrives $it" }

    val zoned = instant.toInstant().atZone(ZoneId.systemDefault())
    val today = LocalDate.now()
    val dayLabel = when (zoned.toLocalDate()) {
        today -> "today"
        today.plusDays(1) -> "tomorrow"
        else -> zoned.toLocalDate().toString()
    }
    val time = zoned.toLocalTime()
    val known = time.hour != 0 || time.minute != 0
    return if (known) {
        "Arrives $dayLabel · " + String.format(Locale.US, "%02d:%02d", time.hour, time.minute)
    } else {
        "Arrives $dayLabel"
    }
}
