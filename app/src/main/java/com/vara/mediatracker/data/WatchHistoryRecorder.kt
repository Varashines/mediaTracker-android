package com.vara.mediatracker.data

import com.vara.mediatracker.data.db.WatchHistoryDao
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.WatchCycleEntity
import com.vara.mediatracker.data.model.WatchEventEntity
import java.util.UUID

/**
 * Records watch history on Android, mirroring the core of macOS's `WatchHistoryCoordinator`:
 * one open [WatchCycleEntity] per title at a time (a new one after completion counts as a
 * rewatch) and one immutable [WatchEventEntity] per watch — voided, never deleted, when
 * un-watched.
 *
 * The cycle rules themselves live in [WatchLedgerRules] (scope, same-watch dedupe,
 * settling), mirroring the Mac's decisions. Still not ported from the Mac: paused rewatch
 * runs and ledger backfill. It exists so this device produces *real* history — the
 * media/episode state still syncs separately and history never drives it.
 */
object WatchHistoryRecorder {

    const val KIND_TV = "tvShow"
    const val KIND_MOVIE = "movie"

    /** Cycle states that can still accept events (the Mac's `openCycles`). */
    private val OPEN_STATES = setOf("active", "paused")

    /**
     * Marks one episode — or a movie, when [episodeId] is null — watched.
     *
     * Idempotent: the same viewing of the same episode is reused rather than duplicated.
     * Returns null when the episode is outside a scoped rewatch's scope (the Mac's
     * `recordEpisodeMutation` ignores it too).
     */
    suspend fun recordWatch(
        dao: WatchHistoryDao,
        mediaId: String,
        kind: String,
        episodeId: String?,
        watchedAt: String,
        runtimeMinutes: Int?,
        timezone: String? = null,
        source: String = "manual"
    ): WatchEventEntity? {
        val open = ensureOpenCycle(dao, mediaId, kind, watchedAt)
        // A first-watch cycle adopts what it is handed; a rewatch keeps the scope it was
        // opened with, so a second pass cannot silently grow to include later episodes.
        val scope = WatchLedgerRules.scopeAfterWatch(open, episodeId, isWatched = true)
        val cycle = if (scope == open.scopeEpisodeIds) {
            open
        } else {
            open.copy(scopeEpisodeIds = scope, updatedAt = watchedAt)
                .also { dao.upsertCycles(listOf(it)) }
        }
        if (WatchLedgerRules.isOutsideScope(cycle, episodeId)) return null
        // Canonical, not literal, and across the title's cycles rather than only this one:
        // one viewing can be recorded in two cycles (the backfill's and the automatic writer's),
        // and the Mac's same-watch window is what still lets a rewatch in a later cycle record.
        WatchLedgerRules.matchingLiveEvent(dao.getLiveEvents(mediaId), episodeId, watchedAt)
            ?.let { return it }

        val event = WatchEventEntity(
            id = UUID.randomUUID().toString(),
            cycleId = cycle.id,
            mediaId = mediaId,
            episodeId = episodeId,
            watchedAt = watchedAt,
            source = source,
            timezoneIdentifier = timezone,
            runtimeMinutes = runtimeMinutes,
            // Canonical, like the lookup above. The Mac writes `{show}_{season}_{episode}` and this
            // device `tv_{show}_s{season}_e{episode}`; keyed on the raw string the two spellings
            // were two different events, so the cloud merge kept both and one viewing appeared
            // twice in the history.
            // Lower-case the cycle id, like the Mac: both devices build this key from a UUID's
            // string form, and one side upper-cased it — so the same viewing got two keys and the
            // cloud merge kept both, which is why history had duplicates differing only in case.
            deduplicationKey = "${cycle.id.lowercase()}:${MediaIds.canonicalEpisodeIdOrNull(episodeId) ?: "movie"}",
            updatedAt = watchedAt
        )
        dao.upsertEvents(listOf(event))
        return event
    }

    /** Un-watches: voids the live event (history is append-only, so sync can propagate it). */
    suspend fun voidWatch(dao: WatchHistoryDao, mediaId: String, episodeId: String?, at: String) {
        // Canonical here too, or un-watching would silently do nothing to an event the Mac wrote.
        val wanted = MediaIds.canonicalEpisodeIdOrNull(episodeId)
        // The newest live event, not the first: with a rewatch there can be one per cycle, and
        // un-marking means undoing the most recent viewing rather than an old run's.
        val existing = dao.getLiveEvents(mediaId)
            .filter { MediaIds.canonicalEpisodeIdOrNull(it.episodeId) == wanted }
            .maxByOrNull { it.watchedAt }
            ?: return
        dao.upsertEvents(listOf(existing.copy(voidedAt = at, updatedAt = at)))
    }

    /**
     * Starts a rewatch run: the open cycle is archived and a new rewatch cycle opens.
     *
     * The caller clears the episode projection (it owns the show id). The cycle is what
     * carries the reset to the other device, because a cleared episode row has no date
     * to compare and is not pushed.
     */
    suspend fun startRewatchCycle(
        dao: WatchHistoryDao,
        mediaId: String,
        kind: String,
        at: String,
        scopeEpisodeIds: List<String> = emptyList()
    ): WatchCycleEntity {
        dao.getOpenCycle(mediaId)?.let { open ->
            dao.upsertCycles(
                listOf(
                    open.copy(
                        state = "archived",
                        isComplete = open.isComplete || open.state == "completed",
                        completedAt = open.completedAt ?: at,
                        updatedAt = at
                    )
                )
            )
        }
        val cycle = WatchCycleEntity(
            id = UUID.randomUUID().toString(),
            mediaId = mediaId,
            kind = kind,
            startedAt = at,
            isRewatch = true,
            // The show as it is at the start of the pass: a rewatch does not silently
            // grow to cover episodes that air halfway through it.
            scopeEpisodeIds = scopeEpisodeIds.mapNotNull { MediaIds.canonicalEpisodeIdOrNull(it) },
            updatedAt = at
        )
        dao.upsertCycles(listOf(cycle))
        return cycle
    }

    /**
     * Closes the open cycle — the whole title is done (movie finished, show's last episode
     * watched). A later watch then opens a fresh, `isRewatch` cycle.
     */
    suspend fun completeCycle(dao: WatchHistoryDao, mediaId: String, at: String) {
        val cycle = dao.getOpenCycle(mediaId) ?: return
        dao.upsertCycles(
            listOf(cycle.copy(state = "completed", isComplete = true, completedAt = at, updatedAt = at))
        )

        // Settle every other open cycle, like the Mac's `settleSupersededCycles`: a rewatch
        // that covered its scope is a completed rewatch, the rest are partial attempts.
        // Leaving them open kept "resume rewatch" on offer for a finished title.
        val superseded = dao.getCyclesFor(mediaId)
            .filter { it.id != cycle.id && it.state in OPEN_STATES }
        if (superseded.isEmpty()) return
        val liveByCycle = dao.getLiveEvents(mediaId).groupBy { it.cycleId }
        dao.upsertCycles(
            superseded.map { candidate ->
                WatchLedgerRules.settled(
                    cycle = candidate,
                    liveEpisodeIds = liveByCycle[candidate.id].orEmpty().map { it.episodeId },
                    now = at
                )
            }
        )
    }

    /**
     * Re-opens the newest cycle after a completion was undone (an episode un-watched on a
     * finished show). Without this the next watch would look like a fresh rewatch.
     */
    suspend fun reopenCycle(dao: WatchHistoryDao, mediaId: String, at: String) {
        val latest = dao.getCyclesFor(mediaId).firstOrNull() ?: return
        if (latest.state == "completed") {
            dao.upsertCycles(
                listOf(latest.copy(state = "active", isComplete = false, completedAt = null, updatedAt = at))
            )
        }
    }

    private suspend fun ensureOpenCycle(
        dao: WatchHistoryDao,
        mediaId: String,
        kind: String,
        at: String
    ): WatchCycleEntity {
        dao.getOpenCycle(mediaId)?.let { return it }
        val cycle = WatchCycleEntity(
            id = UUID.randomUUID().toString(),
            mediaId = mediaId,
            kind = kind,
            startedAt = at,
            // A run on a title that has been through cycles before is a rewatch.
            isRewatch = dao.getCyclesFor(mediaId).isNotEmpty(),
            updatedAt = at
        )
        dao.upsertCycles(listOf(cycle))
        return cycle
    }
}
