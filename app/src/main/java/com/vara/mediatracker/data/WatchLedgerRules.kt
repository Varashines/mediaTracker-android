package com.vara.mediatracker.data

import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.WatchCycleEntity
import com.vara.mediatracker.data.model.WatchEventEntity
import com.vara.mediatracker.util.WireTime

/**
 * The cycle rules the Mac's `WatchHistoryCoordinator` applies, kept pure so they can be
 * tested on the JVM.
 *
 * The Room columns already exist (`scopeEpisodeIds`, `isBackfilled`); these are the
 * decisions the recorder makes with them. Episode ids are compared canonically: the Mac
 * stores `{tmdb}_{season}_{episode}` and this device stores
 * `tv_{tmdb}_s{season}_e{episode}`, and a cycle pulled from the cloud carries the Mac's
 * spelling.
 */
internal object WatchLedgerRules {

    private fun canonical(id: String?): String? = MediaIds.canonicalEpisodeIdOrNull(id)

    /**
     * Scope after marking [episodeId] watched.
     *
     * A first-watch cycle adopts every episode it is handed; a rewatch keeps the scope it
     * was opened with, so a second pass does not silently grow to include episodes that
     * aired after it started.
     */
    fun scopeAfterWatch(
        cycle: WatchCycleEntity,
        episodeId: String?,
        isWatched: Boolean
    ): List<String> {
        if (!isWatched || cycle.isRewatch) return cycle.scopeEpisodeIds
        val wanted = canonical(episodeId) ?: return cycle.scopeEpisodeIds
        if (cycle.scopeEpisodeIds.any { canonical(it) == wanted }) return cycle.scopeEpisodeIds
        return cycle.scopeEpisodeIds + wanted
    }

    /** A scoped rewatch ignores episodes that were not in the show when it was opened. */
    fun isOutsideScope(cycle: WatchCycleEntity, episodeId: String?): Boolean {
        if (!cycle.isRewatch || cycle.scopeEpisodeIds.isEmpty()) return false
        val wanted = canonical(episodeId) ?: return false
        return cycle.scopeEpisodeIds.none { canonical(it) == wanted }
    }

    /**
     * The live event for the same episode at the same viewing, if one exists.
     *
     * Across the title's cycles, not just one: a bulk pass and the automatic writer can
     * record the same viewing in two different cycles. The Mac's `isSameWatch` window
     * decides what "the same viewing" means.
     */
    fun matchingLiveEvent(
        events: List<WatchEventEntity>,
        episodeId: String?,
        watchedAt: String
    ): WatchEventEntity? {
        val wanted = canonical(episodeId)
        val at = WireTime.parseExact(watchedAt)
        return events.firstOrNull { event ->
            if (canonical(event.episodeId) != wanted) return@firstOrNull false
            val eventAt = WireTime.parseExact(event.watchedAt)
            if (at == null || eventAt == null) event.watchedAt == watchedAt
            else WireTime.isSameWatch(eventAt, at)
        }
    }

    /** True when every scoped episode has a live event; an unscoped cycle needs at least one. */
    fun coveredEveryEpisode(
        scope: List<String>,
        liveEpisodeIds: Collection<String?>
    ): Boolean {
        val live = liveEpisodeIds.mapNotNull { canonical(it) }.toSet()
        val expected = scope.mapNotNull { canonical(it) }.toSet()
        return if (expected.isEmpty()) live.isNotEmpty() else live.containsAll(expected)
    }

    /**
     * Settles a superseded open cycle: a rewatch that covered its whole scope is recorded
     * as a completed rewatch, anything else is archived as a partial attempt.
     */
    fun settled(
        cycle: WatchCycleEntity,
        liveEpisodeIds: Collection<String?>,
        now: String
    ): WatchCycleEntity =
        if (cycle.isRewatch && coveredEveryEpisode(cycle.scopeEpisodeIds, liveEpisodeIds)) {
            cycle.copy(
                isComplete = true,
                state = "completed",
                completedAt = cycle.completedAt ?: now,
                updatedAt = now
            )
        } else {
            cycle.copy(
                state = "archived",
                completedAt = cycle.completedAt ?: now,
                updatedAt = now
            )
        }
}
