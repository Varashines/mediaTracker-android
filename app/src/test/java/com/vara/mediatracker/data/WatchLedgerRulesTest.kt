package com.vara.mediatracker.data

import com.vara.mediatracker.data.model.WatchCycleEntity
import com.vara.mediatracker.data.model.WatchEventEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Android half of the cycle rules the Mac's `WatchHistoryCoordinator` applies.
 *
 * Ids deliberately mix the two spellings: the Mac writes `1399_1_1`, this device
 * `tv_1399_s1_e1`, and a cycle pulled from the cloud carries the Mac's.
 */
class WatchLedgerRulesTest {

    private val now = "2026-12-24T12:00:00Z"

    private fun cycle(
        isRewatch: Boolean = false,
        scope: List<String> = emptyList(),
        state: String = "active"
    ) = WatchCycleEntity(
        id = "cycle-1",
        mediaId = "tv_1399",
        kind = "tvShow",
        startedAt = "2026-12-01T00:00:00Z",
        state = state,
        isRewatch = isRewatch,
        scopeEpisodeIds = scope
    )

    private fun event(id: String, cycleId: String, episodeId: String?, watchedAt: String) =
        WatchEventEntity(
            id = id,
            cycleId = cycleId,
            mediaId = "tv_1399",
            episodeId = episodeId,
            watchedAt = watchedAt,
            deduplicationKey = "key-$id"
        )

    // MARK: - Scope

    @Test
    fun `a first watch cycle adopts the episodes it is handed`() {
        val scope = WatchLedgerRules.scopeAfterWatch(cycle(), "tv_1399_s1_e1", isWatched = true)
        assertEquals(listOf("tv_1399_s1_e1"), scope)

        // Same episode, Mac spelling: one entry, not two.
        val macSpelling = WatchLedgerRules.scopeAfterWatch(
            cycle(scope = scope), "1399_1_1", isWatched = true
        )
        assertEquals(listOf("tv_1399_s1_e1"), macSpelling)
    }

    @Test
    fun `a rewatch keeps the scope it was opened with`() {
        val rewatch = cycle(isRewatch = true, scope = listOf("tv_1399_s1_e1"))
        assertEquals(
            listOf("tv_1399_s1_e1"),
            WatchLedgerRules.scopeAfterWatch(rewatch, "tv_1399_s1_e2", isWatched = true)
        )
    }

    @Test
    fun `a scoped rewatch ignores episodes outside its scope`() {
        val rewatch = cycle(isRewatch = true, scope = listOf("tv_1399_s1_e1"))
        assertTrue(WatchLedgerRules.isOutsideScope(rewatch, "tv_1399_s1_e2"))
        assertFalse(WatchLedgerRules.isOutsideScope(rewatch, "tv_1399_s1_e1"))
        // The Mac's spelling of an in-scope episode.
        assertFalse(WatchLedgerRules.isOutsideScope(rewatch, "1399_1_1"))
    }

    @Test
    fun `an unscoped rewatch accepts everything`() {
        assertFalse(
            WatchLedgerRules.isOutsideScope(cycle(isRewatch = true), "tv_1399_s1_e2")
        )
    }

    // MARK: - Same-watch dedupe

    @Test
    fun `the same viewing is found across cycles`() {
        val events = listOf(
            event("old", "cycle-old", "1399_1_1", "2026-12-01T21:00:00Z"),
            event("other", "cycle-new", "tv_1399_s1_e2", "2026-12-02T21:00:00Z")
        )
        // Same episode, other cycle, half an hour later: one viewing.
        assertEquals("old", WatchLedgerRules.matchingLiveEvent(events, "tv_1399_s1_e1", "2026-12-01T21:30:00Z")?.id)
        // A different day is a different viewing (a rewatch).
        assertNull(WatchLedgerRules.matchingLiveEvent(events, "tv_1399_s1_e1", "2026-12-05T21:00:00Z"))
        // A different episode never matches.
        assertNull(WatchLedgerRules.matchingLiveEvent(events, "tv_1399_s1_e3", "2026-12-01T21:00:00Z"))
    }

    // MARK: - Settling

    @Test
    fun `coverage means every scoped episode has a live event`() {
        assertFalse(WatchLedgerRules.coveredEveryEpisode(listOf("a", "b"), listOf("a")))
        assertTrue(WatchLedgerRules.coveredEveryEpisode(listOf("a", "b"), listOf("a", "b", "c")))
        // An unscoped cycle cannot be judged by coverage, so it needs at least one event.
        assertTrue(WatchLedgerRules.coveredEveryEpisode(emptyList(), listOf("a")))
        assertFalse(WatchLedgerRules.coveredEveryEpisode(emptyList(), emptyList()))
    }

    @Test
    fun `a superseded rewatch completes only when it covered its scope`() {
        val rewatch = cycle(isRewatch = true, scope = listOf("tv_1399_s1_e1"))

        val completed = WatchLedgerRules.settled(rewatch, listOf("tv_1399_s1_e1"), now)
        assertEquals("completed", completed.state)
        assertTrue(completed.isComplete)
        assertEquals(now, completed.completedAt)

        val partial = WatchLedgerRules.settled(rewatch, listOf("tv_1399_s1_e2"), now)
        assertEquals("archived", partial.state)
        assertFalse(partial.isComplete)
    }

    @Test
    fun `a superseded first-watch cycle is archived`() {
        val settled = WatchLedgerRules.settled(cycle(), listOf("tv_1399_s1_e1"), now)
        assertEquals("archived", settled.state)
        assertFalse(settled.isComplete)
    }

    @Test
    fun `an existing completion time is kept`() {
        val rewatch = cycle(isRewatch = true).copy(completedAt = "2026-12-20T00:00:00Z")
        val settled = WatchLedgerRules.settled(rewatch, emptyList(), now)
        assertEquals("2026-12-20T00:00:00Z", settled.completedAt)
    }
}
