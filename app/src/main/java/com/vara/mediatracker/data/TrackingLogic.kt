package com.vara.mediatracker.data

import androidx.room.withTransaction
import com.vara.mediatracker.data.db.MediaDao
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.TVSeasonEntity
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.ui.common.AppToast
import com.vara.mediatracker.util.AirTimeResolver
import com.vara.mediatracker.util.WireTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Date
import java.util.Locale

/**
 * Centralized tracking logic for episode completion, season completion, and automatic state progression.
 *
 * Rules:
 * 1. Marking an episode watched:
 *    - Updates episode isWatched and watchedDate.
 *    - Updates the show's lastInteractionDate to the current timestamp.
 *    - Syncs the watch event to Supabase.
 *    - Automatic state progression:
 *      - If the show is currently in "Wishlist", auto-moves it to "Active" ("In Progress")
 *        because the user has started watching.
 *      - If all episodes for this show are now watched, auto-moves it to "Completed"
 *        and triggers a celebratory toast.
 *      - If marking unwatched and the show was "Completed", auto-moves it back to "Active".
 *
 * 2. Marking a season watched/unwatched:
 *    - Updates all episodes in that season in a single atomic database query.
 *    - Pushes watch updates to sync.
 *    - Updates show lastInteractionDate.
 *    - Automatic state progression (Wishlist -> Active, or Completed if entire show is watched).
 */
object TrackingLogic {

    fun isoNow(): String = WireTime.now()

    /** Local calendar date, the shape `airDate` is stored in (`yyyy-MM-dd`). */
    private fun localToday(): String =
        java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    /**
     * Whether an episode is available to watch: its air date has arrived, or we do not know it.
     *
     * Unknown counts as aired on purpose. A show whose episode metadata has not been enriched yet
     * would otherwise ignore "mark season watched" completely, which is a worse failure than
     * treating an unknown episode as available — and it is what the Mac does
     * (`TVEpisode.isAvailable`).
     */
    private fun EpisodeEntity.hasAired(today: String): Boolean =
        airDate?.take(10)?.let { it <= today } ?: true

    /** Watched and total episode counts for a season or a whole show. */
    data class ShowProgress(val watched: Int, val total: Int) {
        val fraction: Double get() = if (total > 0) watched.toDouble() / total.toDouble() else 0.0
    }

    /**
     * One season's counts, matching macOS `TVShowDetails.calculateProgress`:
     * `max(declared episodeCount, loaded rows)`, except Thai shows where TMDB announces
     * episodes TVMaze has not scheduled yet, so the declared count wins.
     */
    fun seasonProgress(
        episodes: List<EpisodeEntity>,
        declared: List<TVSeasonEntity>,
        seasonNumber: Int,
        language: String? = null,
    ): ShowProgress {
        val rows = episodes.filter { it.seasonNumber == seasonNumber }
        val declaredCount = declared.firstOrNull { it.seasonNumber == seasonNumber }?.episodeCount ?: 0
        val isThai = language.equals("th", ignoreCase = true)
        val total = if (isThai && declaredCount > 0) declaredCount else maxOf(declaredCount, rows.size)
        return ShowProgress(rows.count { it.isWatched }, total)
    }

    /** Whole-show counts across regular seasons, matching macOS `calculateProgress`. */
    fun showProgress(
        episodes: List<EpisodeEntity>,
        declared: List<TVSeasonEntity>,
        language: String? = null,
    ): ShowProgress {
        val regular = episodes.filter { it.seasonNumber > 0 }
        val numbers = (regular.map { it.seasonNumber } +
            declared.filter { it.seasonNumber > 0 }.map { it.seasonNumber }).distinct()
        var watched = 0
        var total = 0
        for (season in numbers) {
            val p = seasonProgress(regular, declared, season, language)
            watched += p.watched
            total += p.total
        }
        return ShowProgress(watched, total)
    }

    /**
     * The state a user edit to an episode's watched flag should leave behind.
     *
     * Mirrors macOS `MediaItem.syncTVProperties`'s auto-advance chain:
     *  - every counted episode watched (including unaired ones that exist as rows)
     *    completes the show unless it is On hold, Dropped or already Completed;
     *  - partial progress promotes Wishlist or Completed to Active;
     *  - zero progress returns Active or Completed to Wishlist.
     * Re-watching only leaves when the pass completes; On hold and Dropped never move
     * on their own.
     */
    @Suppress("UNUSED_PARAMETER")
    internal fun nextShowStateAfterWatching(
        currentState: String,
        episodes: List<EpisodeEntity>,
        declared: List<TVSeasonEntity>,
        today: String,
        language: String? = null,
    ): String? {
        val progress = showProgress(episodes, declared, language)
        if (progress.total <= 0) return null
        val state = currentState.lowercase(Locale.US)
        val fraction = progress.fraction
        return when {
            fraction >= 1.0 && state != "completed" && state != "on hold" && state != "dropped" -> "Completed"
            fraction > 0.0 && fraction < 1.0 && (state == "wishlist" || state == "completed") -> "Active"
            fraction <= 0.0 && (state == "active" || state == "completed") -> "Wishlist"
            else -> null
        }
    }

    /**
     * Whether a Completed show should return to Active because an unwatched episode
     * is scheduled after the completion.
     *
     * Mirrors the Mac's `TVShowDetails.hasUnwatchedEpisodeAfterCompletion`: any
     * unwatched episode whose air instant is after `lastStateChangeDate` counts,
     * whether it has aired already or belongs to an announced new season. A
     * Completed show with progress below 100% is therefore never left Completed;
     * only an old backfilled gap (aired before completion) keeps it there.
     */
    fun shouldReopenCompletedShow(
        show: MediaItemEntity,
        episodes: List<EpisodeEntity>,
        @Suppress("UNUSED_PARAMETER") now: Date = Date()
    ): Boolean {
        if (!show.state.equals("Completed", ignoreCase = true)) return false
        val completedAt = WireTime.parseExact(show.lastStateChangeDate) ?: return false
        return episodes.any { ep ->
            ep.seasonNumber > 0 && !ep.isWatched &&
                episodeAirInstant(show, ep)?.after(completedAt) == true
        }
    }

    /**
     * Reopens every Completed show that has an unwatched episode dated after it
     * was completed (aired or upcoming). `updateState` stamps the interaction/state-change dates and marks
     * the row `syncDirty`, so the next cloud sync pushes the reopened state.
     */
    suspend fun reopenCompletedShowsIfNewEpisodeAired(
        dao: MediaDao,
        items: List<MediaItemEntity>,
        episodesByShow: Map<String, List<EpisodeEntity>>,
        now: Date = Date()
    ): Int {
        var reopened = 0
        val stamp = WireTime.now()
        for (item in items) {
            if (item.isSoftDeleted || !item.type.contains("TV", ignoreCase = true)) continue
            val episodes = episodesByShow[MediaIds.tvShowKey(item.id)]
                ?: episodesByShow[item.id]
                ?: continue
            if (!shouldReopenCompletedShow(item, episodes, now)) continue
            dao.updateState(item.id, "Active", stamp)
            reopened += 1
        }
        return reopened
    }

    private fun episodeAirInstant(show: MediaItemEntity, ep: EpisodeEntity): Date? =
        AirTimeResolver.resolveAirInstant(
            dateString = ep.airDate?.take(10),
            time = ep.airTime,
            airstamp = ep.airstamp,
            timezone = show.timezone,
            serviceName = AirTimeResolver.serviceHint(show.network, show.studios, show.genres)
        )

    /**
     * The next episode to mark watched, in season/episode order.
     *
     * A season that declares more episodes than are loaded is *unknown*, not finished,
     * so this stops there instead of jumping to a later season. That mirrors macOS's
     * `TVShowDetails.nextUnwatchedEpisode()`; without it a partially synced show marked
     * watched from the wrong season.
     */
    fun nextUnwatchedEpisode(
        episodes: List<EpisodeEntity>,
        seasons: List<TVSeasonEntity>
    ): EpisodeEntity? {
        for (season in seasons.filter { it.seasonNumber > 0 }.sortedBy { it.seasonNumber }) {
            val rows = episodes
                .filter { it.seasonNumber == season.seasonNumber }
                .sortedBy { it.episodeNumber }
            if (rows.isEmpty()) {
                if (season.episodeCount > 0) return null
                continue
            }
            rows.firstOrNull { !it.isWatched }?.let { return it }
            if (rows.size < season.episodeCount) return null
        }
        return null
    }

    /**
     * Mark a single episode watched or unwatched with intelligent show state progression.
     */
    suspend fun markEpisodeWatched(
        container: AppContainer,
        episode: EpisodeEntity,
        watched: Boolean,
        onShowUpdated: ((MediaItemEntity) -> Unit)? = null
    ) = withContext(Dispatchers.IO) {
        val now = isoNow()
        val dao = container.mediaDao
        val historyDao = container.database.watchHistoryDao()
        var updatedShow: MediaItemEntity? = null
        var pushedState: String? = null
        var message = ""
        val extraMarked = mutableListOf<EpisodeEntity>()

        // Projection, history, and automatic show state are one durable local edit.
        container.database.withTransaction {
            dao.setEpisodeWatched(episode.uniqueId, watched, if (watched) now else null)
            dao.updateLastInteractionDate(episode.showId, now)

            if (watched) {
                WatchHistoryRecorder.recordWatch(
                    dao = historyDao,
                    mediaId = episode.showId,
                    kind = WatchHistoryRecorder.KIND_TV,
                    episodeId = episode.uniqueId,
                    watchedAt = now,
                    runtimeMinutes = episode.runtime
                )
            } else {
                WatchHistoryRecorder.voidWatch(historyDao, episode.showId, episode.uniqueId, now)
            }

            val show = dao.getMediaById(episode.showId)
            if (show != null) {
                val allEpisodes = dao.getEpisodesListForShow(episode.showId)
                val nextState = nextShowStateAfterWatching(
                    currentState = show.state,
                    episodes = allEpisodes,
                    declared = container.database.seasonDao().getDeclaredCountsForShow(episode.showId),
                    today = localToday(),
                    language = show.language
                )

                if (nextState != null && !nextState.equals(show.state, ignoreCase = true)) {
                    dao.updateState(show.id, nextState, now)
                    if (nextState == "Completed") {
                        WatchHistoryRecorder.completeCycle(historyDao, show.id, now)
                        message = "Show Completed! 🎉"
                    } else {
                        if (show.state.equals("Completed", ignoreCase = true)) {
                            WatchHistoryRecorder.reopenCycle(historyDao, show.id, now)
                        }
                        message = when (nextState) {
                            "Active" -> "Moved \"${show.title}\" to In Progress"
                            "Wishlist" -> "Moved \"${show.title}\" to Wishlist"
                            else -> "Marked S${episode.seasonNumber} E${episode.episodeNumber} ${if (watched) "watched" else "unwatched"}"
                        }
                    }
                    updatedShow = show.copy(
                        state = nextState,
                        lastStateChangeDate = now,
                        lastInteractionDate = now,
                        updatedAt = now
                    )
                    pushedState = nextState
                } else {
                    message = "Marked S${episode.seasonNumber} E${episode.episodeNumber} ${if (watched) "watched" else "unwatched"}"
                }

                // Mac auto-mark: once the show is Completed, finish any remaining aired episodes.
                val completedNow = nextState == "Completed" || show.state.equals("Completed", ignoreCase = true)
                if (watched && completedNow && container.preferences.autoMarkEpisodesWatched) {
                    val today = localToday()
                    for (ep in allEpisodes) {
                        if (ep.seasonNumber > 0 && !ep.isWatched && ep.hasAired(today)) {
                            dao.setEpisodeWatched(ep.uniqueId, true, now)
                            WatchHistoryRecorder.recordWatch(
                                dao = historyDao,
                                mediaId = episode.showId,
                                kind = WatchHistoryRecorder.KIND_TV,
                                episodeId = ep.uniqueId,
                                watchedAt = now,
                                runtimeMinutes = ep.runtime
                            )
                            extraMarked += ep
                        }
                    }
                }
            }
        }

        // Network work follows the commit; the durable outbox retries any failure.
        val syncManager = container.syncManager()
        val showTmdbId = MediaIds.tmdbIdOf(episode.showId).toString()
        syncManager.pushEpisodeWatch(showTmdbId, episode.seasonNumber, episode.episodeNumber, watched)
        extraMarked.forEach { ep -> syncManager.pushEpisodeWatch(showTmdbId, ep.seasonNumber, ep.episodeNumber, true) }
        val stateToPush = pushedState
        val showToPush = updatedShow
        if (stateToPush != null && showToPush != null) {
            syncManager.pushMediaUpdate(showToPush.id, showToPush.type, stateToPush, showToPush.taste)
        }
        updatedShow?.let { onShowUpdated?.invoke(it) }
        if (message.isNotEmpty()) AppToast.show(message)
    }

    /**
     * Mark an entire season as watched or unwatched in batch.
     */
    suspend fun markSeasonWatched(
        container: AppContainer,
        showId: String,
        seasonNumber: Int,
        seasonEpisodes: List<EpisodeEntity>,
        watched: Boolean,
        onShowUpdated: ((MediaItemEntity) -> Unit)? = null
    ) = withContext(Dispatchers.IO) {
        val now = isoNow()
        val dao = container.mediaDao
        val historyDao = container.database.watchHistoryDao()
        val today = localToday()
        val affected = if (watched) seasonEpisodes.filter { it.hasAired(today) } else seasonEpisodes
        var updatedShow: MediaItemEntity? = null
        var pushedState: String? = null
        var message = ""
        val extraMarked = mutableListOf<EpisodeEntity>()

        // Episodes, ledger, and auto show state are one durable local edit.
        container.database.withTransaction {
            for (ep in affected) {
                dao.setEpisodeWatched(ep.uniqueId, watched, if (watched) now else null)
            }
            dao.updateLastInteractionDate(showId, now)
            for (ep in affected) {
                if (watched) {
                    WatchHistoryRecorder.recordWatch(
                        dao = historyDao,
                        mediaId = showId,
                        kind = WatchHistoryRecorder.KIND_TV,
                        episodeId = ep.uniqueId,
                        watchedAt = now,
                        runtimeMinutes = ep.runtime
                    )
                } else {
                    WatchHistoryRecorder.voidWatch(historyDao, showId, ep.uniqueId, now)
                }
            }
            val show = dao.getMediaById(showId)
            if (show != null) {
                val allEpisodes = dao.getEpisodesListForShow(showId)
                val nextState = nextShowStateAfterWatching(
                    currentState = show.state,
                    episodes = allEpisodes,
                    declared = container.database.seasonDao().getDeclaredCountsForShow(showId),
                    today = today,
                    language = show.language
                )
                if (nextState != null && !nextState.equals(show.state, ignoreCase = true)) {
                    dao.updateState(show.id, nextState, now)
                    if (nextState == "Completed") {
                        WatchHistoryRecorder.completeCycle(historyDao, show.id, now)
                        message = "Season $seasonNumber & Entire Show Completed! 🎉"
                    } else {
                        if (show.state.equals("Completed", ignoreCase = true)) {
                            WatchHistoryRecorder.reopenCycle(historyDao, show.id, now)
                        }
                        message = when (nextState) {
                            "Active" -> "Season $seasonNumber watched • In Progress"
                            "Wishlist" -> "Season $seasonNumber unwatched • Back to Wishlist"
                            else -> "Season $seasonNumber marked as ${if (watched) "watched" else "unwatched"}"
                        }
                    }
                    updatedShow = show.copy(
                        state = nextState,
                        lastStateChangeDate = now,
                        lastInteractionDate = now,
                        updatedAt = now
                    )
                    pushedState = nextState
                } else {
                    message = "Season $seasonNumber marked as ${if (watched) "watched" else "unwatched"}"
                }

                val completedNow = nextState == "Completed" || show.state.equals("Completed", ignoreCase = true)
                if (watched && completedNow && container.preferences.autoMarkEpisodesWatched) {
                    for (ep in allEpisodes) {
                        if (ep.seasonNumber > 0 && !ep.isWatched && ep.hasAired(today)) {
                            dao.setEpisodeWatched(ep.uniqueId, true, now)
                            WatchHistoryRecorder.recordWatch(
                                dao = historyDao,
                                mediaId = showId,
                                kind = WatchHistoryRecorder.KIND_TV,
                                episodeId = ep.uniqueId,
                                watchedAt = now,
                                runtimeMinutes = ep.runtime
                            )
                            extraMarked += ep
                        }
                    }
                }
            }
        }

        // Network work follows the commit; the durable outbox retries failures.
        val syncManager = container.syncManager()
        val showTmdbId = MediaIds.tmdbIdOf(showId).toString()
        for (ep in affected) {
            syncManager.pushEpisodeWatch(showTmdbId, ep.seasonNumber, ep.episodeNumber, watched)
        }
        extraMarked.forEach { ep -> syncManager.pushEpisodeWatch(showTmdbId, ep.seasonNumber, ep.episodeNumber, true) }
        val stateToPush = pushedState
        val showToPush = updatedShow
        if (stateToPush != null && showToPush != null) {
            syncManager.pushMediaUpdate(showToPush.id, showToPush.type, stateToPush, showToPush.taste)
        }
        updatedShow?.let { onShowUpdated?.invoke(it) }
        if (message.isNotEmpty()) AppToast.show(message)
    }

    /**
     * One-time repair for shows the old auto-complete rule marked Completed after every
     * *aired* episode was watched while unaired episodes remained. macOS completes only
     * at watched == total, so those rows are reopened to Active (or Wishlist at 0).
     */
    suspend fun repairMistakenlyCompletedShows(container: AppContainer): Int = withContext(Dispatchers.IO) {
        val dao = container.mediaDao
        val seasonDao = container.database.seasonDao()
        val now = isoNow()
        val today = localToday()
        var repaired = 0
        val completed = dao.getAllMediaList().filter {
            !it.isSoftDeleted && it.type.contains("TV", ignoreCase = true) &&
                it.state.equals("Completed", ignoreCase = true)
        }
        for (show in completed) {
            val showKey = MediaIds.tvShowKey(show.id)
            val episodes = runCatching { dao.getEpisodesListForShow(showKey) }.getOrDefault(emptyList())
            if (episodes.isEmpty()) continue
            val declared = runCatching { seasonDao.getDeclaredCountsForShow(showKey) }.getOrDefault(emptyList())
            val progress = showProgress(episodes, declared, show.language)
            if (progress.total <= 0 || progress.fraction >= 1.0) continue
            val aired = episodes.filter { it.seasonNumber > 0 && it.hasAired(today) }
            // The old rule's signature: everything aired is watched, something unaired remains.
            if (aired.isEmpty() || aired.any { !it.isWatched }) continue
            val next = if (progress.watched > 0) "Active" else "Wishlist"
            dao.updateState(show.id, next, now)
            repaired++
        }
        repaired
    }

    /**
     * Toggle a movie between Completed and Active.
     */
    suspend fun toggleMovieWatched(
        container: AppContainer,
        movie: MediaItemEntity,
        onMovieUpdated: ((MediaItemEntity) -> Unit)? = null
    ) = withContext(Dispatchers.IO) {
        val now = isoNow()
        val completed = movie.state.equals("Completed", ignoreCase = true)
        val nextState = if (completed) "Active" else "Completed"

        container.mediaDao.updateState(movie.id, nextState, now)
        container.syncManager().pushMediaUpdate(movie.id, movie.type, nextState, movie.taste)

        // Watch history: completing logs the viewing and closes the run; un-completing voids
        // it and re-opens the run.
        val historyDao = container.database.watchHistoryDao()
        if (completed) {
            WatchHistoryRecorder.voidWatch(historyDao, movie.id, null, now)
            WatchHistoryRecorder.reopenCycle(historyDao, movie.id, now)
        } else {
            WatchHistoryRecorder.recordWatch(
                dao = historyDao,
                mediaId = movie.id,
                kind = WatchHistoryRecorder.KIND_MOVIE,
                episodeId = null,
                watchedAt = now,
                // No runtime on the entity (the detail reads it from the TMDB cache), so the
                // movie's minutes are left to the Mac, which has cachedRuntime.
                runtimeMinutes = null
            )
            WatchHistoryRecorder.completeCycle(historyDao, movie.id, now)
        }

        val updated = movie.copy(
            state = nextState,
            lastStateChangeDate = now,
            lastInteractionDate = now,
            updatedAt = now
        )
        onMovieUpdated?.invoke(updated)

        if (completed) {
            AppToast.show("Marked \"${movie.title}\" as In Progress")
        } else {
            AppToast.show("Marked \"${movie.title}\" as Completed! 🎉")
        }
    }

    /**
     * The one "mark watched" answer used outside the detail screen — notifications today, the
     * widget action later.
     *
     * For a show that means the next unwatched episode, the same rule the detail screen uses.
     * For a movie it means completing it, but only if it is not already complete: a notification
     * action must not toggle a finished film back to In Progress. Returns true when something
     * changed.
     */
    suspend fun markWatched(container: AppContainer, mediaId: String): Boolean =
        withContext(Dispatchers.IO) {
            val item = container.mediaDao.getMediaById(mediaId)
                ?: return@withContext false

            if (item.type.contains("TV", ignoreCase = true)) {
                val next = container.mediaDao.getEpisodesListForShow(MediaIds.tvShowKey(item.id))
                    .filter { it.seasonNumber > 0 && !it.isWatched }
                    .minWithOrNull(compareBy({ it.seasonNumber }, { it.episodeNumber }))
                    ?: return@withContext false
                markEpisodeWatched(container, next, true)
                true
            } else {
                if (item.state.equals("Completed", ignoreCase = true)) {
                    return@withContext false
                }
                toggleMovieWatched(container, item)
                true
            }
        }

    /**
     * Formats runtime into clean human readable strings e.g. "2h 15m" or "45m".
     */
    fun formatRuntime(minutes: Int?, isTV: Boolean): String {
        if (minutes == null || minutes <= 0) return "NA"
        return if (isTV) {
            "${minutes}m"
        } else {
            val h = minutes / 60
            val m = minutes % 60
            if (h > 0 && m > 0) "${h}h ${m}m"
            else if (h > 0) "${h}h"
            else "${m}m"
        }
    }
}
