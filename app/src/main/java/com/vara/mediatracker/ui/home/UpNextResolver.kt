package com.vara.mediatracker.ui.home

import com.vara.mediatracker.data.badge.BadgeResult
import com.vara.mediatracker.data.badge.SmartBadge
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.TVSeasonEntity
import com.vara.mediatracker.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What the widget needs about the next thing to watch. */
data class UpNextItem(
    val mediaId: String,
    val title: String,
    val subtitle: String,
    val dateLabel: String,
    val posterUrl: String?,
    val accentHex: String?
)

/**
 * The database-only answer to "what is up next".
 *
 * The shell already has `HomeData` when it updates the launcher shortcut; the widget runs in a
 * different process and has no ViewModel, so this mirrors Home's own rules over Room:
 * `HomeEligibility.resumeCandidates` first, then the soonest Coming Soon title. Keeping the
 * decision here means the shortcut and the widget cannot disagree about what "up next" means.
 */
object UpNextResolver {

    suspend fun resolve(
        container: AppContainer,
        now: Date = Date()
    ): UpNextItem? = withContext(Dispatchers.IO) {
        val items = runCatching { container.mediaDao.getAllActiveMedia().first() }
            .getOrDefault(emptyList())
        if (items.isEmpty()) return@withContext null

        val episodesByShow = runCatching { container.mediaDao.getAllEpisodesFlow().first() }
            .getOrDefault(emptyList())
            .groupBy { it.showId }
        val badges = runCatching { container.database.badgeDao().getAllBadges() }
            .getOrDefault(emptyList())
            .mapNotNull { entity ->
                SmartBadge.fromLabel(entity.badgeLabel)?.let { badge ->
                    entity.mediaId to BadgeResult(badge, entity.isSparkle)
                }
            }
            .toMap()

        val seasonsByShow = runCatching { container.database.seasonDao().getAllSeasons() }
            .getOrDefault(emptyList())
            .groupBy { it.showId }

        resolveFrom(items, episodesByShow, badges, now, seasonsByShow)
    }

    /**
     * Pure body, so the widget's selection can be tested without a container. Internal because
     * callers should go through [resolve], which owns the Room queries.
     */
    internal fun resolveFrom(
        items: List<MediaItemEntity>,
        episodesByShow: Map<String, List<EpisodeEntity>>,
        badges: Map<String, BadgeResult?>,
        now: Date,
        seasonsByShow: Map<String, List<TVSeasonEntity>> = emptyMap()
    ): UpNextItem? {
        val resume = HomeEligibility
            .resumeCandidates(items, episodesByShow, badges, now, limit = 1, seasonsByShow = seasonsByShow)
            .firstOrNull()

        val item = resume ?: items.asSequence()
            .mapNotNull { candidate ->
                val episodes = if (candidate.type.contains("TV", ignoreCase = true)) {
                    episodesByShow[MediaIds.tvShowKey(candidate.id)].orEmpty()
                } else {
                    emptyList()
                }
                val instant = HomeEligibility.nextAiringInstant(candidate, episodes)
                if (HomeEligibility.isComingSoonAt(candidate, instant, now)) {
                    (instant?.time ?: Long.MAX_VALUE) to candidate
                } else {
                    null
                }
            }
            .minByOrNull { it.first }
            ?.second

        return item?.toUpNext(episodesByShow, now)
    }

    private fun MediaItemEntity.toUpNext(
        episodesByShow: Map<String, List<EpisodeEntity>>,
        now: Date
    ): UpNextItem {
        val isTv = type.contains("TV", ignoreCase = true)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now)
        val episodes = if (isTv) {
            episodesByShow[MediaIds.tvShowKey(id)].orEmpty()
        } else {
            emptyList()
        }
        val next = if (isTv) HomeEligibility.nextAiringEpisode(episodes, today) else null
        val instant = if (isTv) {
            next?.let { HomeEligibility.episodeInstant(this, it) }
        } else {
            HomeEligibility.nextAiringInstant(this, emptyList())
        }
        val dateLabel = when {
            instant == null -> ""
            instant.after(now) -> SimpleDateFormat("d MMM", Locale.getDefault()).format(instant)
            else -> "Ready now"
        }
        val subtitle = if (isTv && next != null) {
            "S${next.seasonNumber} E${next.episodeNumber}"
        } else if (isTv) {
            "New episode"
        } else {
            "Movie"
        }
        return UpNextItem(
            mediaId = id,
            title = title,
            subtitle = subtitle,
            dateLabel = dateLabel,
            posterUrl = posterUrl,
            accentHex = themeColorHex
        )
    }
}
