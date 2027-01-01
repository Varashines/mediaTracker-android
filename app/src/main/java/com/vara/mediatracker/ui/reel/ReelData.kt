package com.vara.mediatracker.ui.reel

import com.vara.mediatracker.data.TrackingLogic
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.Taste
import com.vara.mediatracker.ui.common.LibraryCore
import com.vara.mediatracker.ui.common.LocaleDates
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

internal fun MediaItemEntity.isTv(): Boolean = type.contains("TV", ignoreCase = true)

internal fun episodesOf(item: MediaItemEntity, core: LibraryCore): List<EpisodeEntity> {
    if (!item.isTv()) return emptyList()
    return core.episodesByShow[MediaIds.tvShowKey(item.id)]
        ?: core.episodesByShow[item.id]
        ?: emptyList()
}

internal fun nextEpisode(item: MediaItemEntity, core: LibraryCore): EpisodeEntity? =
    episodesOf(item, core).firstOrNull { !it.isWatched && it.seasonNumber > 0 }

internal fun watchedCount(item: MediaItemEntity, core: LibraryCore): Int =
    episodesOf(item, core).count { it.isWatched }

/** Watched fraction for a show, or null for a film / a show with no episode rows. */
internal fun watchProgress(item: MediaItemEntity, core: LibraryCore): Float? {
    val eps = episodesOf(item, core)
    if (eps.isEmpty()) return null
    return eps.count { it.isWatched }.toFloat() / eps.size.toFloat()
}

internal fun episodeCode(ep: EpisodeEntity): String = "S${ep.seasonNumber} E${ep.episodeNumber}"

internal fun runtimeText(minutes: Int?): String? {
    val m = minutes?.takeIf { it > 0 } ?: return null
    if (m >= 60) {
        val h = m / 60
        val rest = m % 60
        return if (rest == 0) "${h}H" else "${h}H ${rest}M"
    }
    return "${m} MIN"
}

internal fun yearOf(item: MediaItemEntity): String? {
    val raw = item.releaseDate?.take(4) ?: return null
    return raw.takeIf { it.length == 4 && it.all(Char::isDigit) }
}

/** Region-formatted month/day, uppercase for the meta pill (e.g. "JAN 19" / "19 JAN"). */
internal fun shortDate(iso: String?): String? =
    LocaleDates.shortMonthDay(iso)?.uppercase(Locale.getDefault())

/** The sub-line under a poster: "S2 E5 · 13/19" for shows, "FILM · LOVED" for films. */
internal fun posterSubtitle(item: MediaItemEntity, core: LibraryCore): String? {
    if (item.isTv()) {
        val eps = episodesOf(item, core)
        if (eps.isEmpty()) return "TV"
        val next = nextEpisode(item, core)
        val counts = "${eps.count { it.isWatched }}/${eps.size}"
        return if (next != null) "${episodeCode(next)} · $counts" else counts
    }
    val parts = mutableListOf("Film")
    if (Taste.isLove(item.taste)) parts += "Loved"
    else yearOf(item)?.let { parts += it }
    return parts.joinToString(" · ").uppercase(Locale.getDefault())
}

/** "S2 · 19 JAN" for a coming-soon rail card. */
internal fun comingSoonLabel(item: MediaItemEntity, core: LibraryCore): String? {
    val date = shortDate(item.nextAiringInstant?.take(10) ?: item.releaseDate)
        ?: shortDate(episodesOf(item, core).firstOrNull { !it.isWatched }?.airDate)
    if (item.isTv()) {
        val next = episodesOf(item, core).firstOrNull { !it.isWatched && it.seasonNumber > 0 }
        val season = next?.let { "S${it.seasonNumber}" }
        return listOfNotNull(season, date).joinToString(" · ")
    }
    return listOfNotNull("Film", date).joinToString(" · ")
}

internal fun watchedLabel(count: Int, total: Int): String = "$count of $total watched"

internal fun todayLabel(): String = LocaleDates.weekdayDate(LocalDate.now(), separator = " · ")
internal fun dayTitle(date: LocalDate): String = LocaleDates.weekdayDate(date, separator = " ")
internal fun monthTitle(month: java.time.YearMonth): String = LocaleDates.monthYear(month)

/** Air time in the locale's order and the system's 12/24-hour preference. */
internal fun airTimeLabel(hhmm: String?, is24Hour: Boolean): String? =
    LocaleDates.time(hhmm, is24Hour)

internal fun isoDateOf(date: LocalDate): String = date.toString()

internal fun nowIso(): String = TrackingLogic.isoNow()

@Suppress("unused")
private fun keepLocalDateTimeImport(): LocalDateTime? = null

/** The date a coming-soon title next lands: a show's next airing, or a film's release date. */
internal fun nextReleaseLocalDate(item: MediaItemEntity, core: LibraryCore): LocalDate? {
    val today = LocalDate.now()
    fun parse(iso: String?): LocalDate? = iso?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
    if (item.isTv()) {
        parse(item.nextAiringInstant)?.let { return it }
        val future = episodesOf(item, core).mapNotNull { ep ->
            parse(ep.airstamp ?: ep.airDate)
        }.filter { it >= today }.minOrNull()
        return future ?: parse(item.releaseDate)
    }
    return parse(item.nextAiringInstant ?: item.releaseDate)
}

internal fun releaseDayParts(item: MediaItemEntity, core: LibraryCore): Pair<String, String>? {
    val date = nextReleaseLocalDate(item, core) ?: return null
    return date.dayOfMonth.toString() to LocaleDates.shortMonth(date).uppercase(Locale.getDefault())
}
