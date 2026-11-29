package com.vara.mediatracker.data.sync

import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.WatchEventEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Deterministic JVM coverage for the durable outbox and fail-closed page decoding. */
class SyncDurabilityTests {
    private val watermark = "2030-01-10T00:00:00Z"

    @Test
    fun `slow clock dirty media edit is outgoing even below the watermark`() {
        val local = MediaItemEntity(
            id = "movie_550",
            title = "Film",
            state = "Completed",
            lastInteractionDate = "2020-01-01T00:00:00Z",
            lastStateChangeDate = "2020-01-01T00:00:00Z",
            syncDirty = true,
            syncRevision = 7
        )

        val result = SyncReconciler.reconcileMedia(listOf(local), emptyList(), watermark)

        assertEquals(listOf(local), result.outgoing)
        assertTrue(result.incoming.isEmpty())
    }

    @Test
    fun `offline episode un-watch is outgoing without a watch date`() {
        val local = EpisodeEntity(
            uniqueId = "tv_1399_s1_e1",
            showId = "tv_1399",
            seasonNumber = 1,
            episodeNumber = 1,
            isWatched = false,
            watchedDate = null,
            syncDirty = true,
            syncRevision = 3
        )

        val result = SyncReconciler.reconcileEpisodes(listOf(local), emptyList(), watermark)

        assertEquals(listOf(local), result.outgoing)
        assertFalse(result.outgoing.single().isWatched)
        assertTrue(result.incoming.isEmpty())
    }

    @Test
    fun `dirty local edit wins over newer incoming media`() {
        val local = MediaItemEntity(
            id = "movie_550",
            title = "Film",
            state = "Completed",
            lastInteractionDate = "2020-01-01T00:00:00Z",
            syncDirty = true,
            syncRevision = 11
        )
        val remote = RemoteMedia(
            user_id = "user",
            media_id = local.id,
            type = "Movie",
            state = "Active",
            last_interaction_date = "2029-01-01T00:00:00Z",
            last_state_change_date = "2029-01-01T00:00:00Z",
            updated_at = "2029-01-01T00:00:00Z"
        )

        val result = SyncReconciler.reconcileMedia(listOf(local), listOf(remote), watermark)

        assertEquals(listOf(local), result.outgoing)
        assertTrue(result.incoming.isEmpty())
    }

    @Test
    fun `clean incoming media preserves the local outbox revision`() {
        val local = MediaItemEntity(
            id = "movie_550",
            title = "Film",
            state = "Active",
            lastInteractionDate = "2020-01-01T00:00:00Z",
            syncDirty = false,
            syncRevision = 9
        )
        val remote = RemoteMedia(
            user_id = "user",
            media_id = local.id,
            type = "Movie",
            state = "Completed",
            last_interaction_date = "2029-01-01T00:00:00Z",
            last_state_change_date = "2029-01-01T00:00:00Z",
            updated_at = "2029-01-01T00:00:00Z"
        )

        val incoming = SyncReconciler.reconcileMedia(listOf(local), listOf(remote), watermark).incoming.single()

        assertFalse(incoming.syncDirty)
        assertEquals(9L, incoming.syncRevision)
    }

    @Test
    fun `dirty local event void wins over an incoming event`() {
        val local = WatchEventEntity(
            id = "event-1",
            cycleId = "cycle-1",
            mediaId = "movie_550",
            watchedAt = "2020-01-01T00:00:00Z",
            voidedAt = "2020-01-02T00:00:00Z",
            deduplicationKey = "key",
            updatedAt = "2020-01-02T00:00:00Z",
            syncDirty = true,
            syncRevision = 5
        )
        val remote = RemoteWatchEvent(
            user_id = "user",
            event_id = local.id,
            cycle_id = local.cycleId,
            media_id = local.mediaId,
            episode_id = null,
            watched_at = local.watchedAt,
            source = "manual",
            timezone_identifier = null,
            runtime_minutes = null,
            voided_at = null,
            deduplication_key = local.deduplicationKey,
            is_backfilled = false,
            updated_at = "2029-01-01T00:00:00Z"
        )

        val result = SyncReconciler.reconcileEvents(listOf(local), listOf(remote), watermark)

        assertEquals(listOf(local), result.outgoing)
        assertTrue(result.incoming.isEmpty())
    }

    @Test
    fun `valid remote page decodes completely`() {
        val rows = decodeRemotePage(
            text = """[{"user_id":"user","media_id":"movie_550","type":"Movie","state":"Active"}]""",
            syncKey = "user",
            userIdOf = RemoteMedia::user_id,
            decode = { Json.decodeFromJsonElement<RemoteMedia>(it) },
            endpoint = "user_media"
        )

        assertEquals("movie_550", rows.single().media_id)
    }

    @Test
    fun `malformed page fails closed`() {
        assertPageFails("<html>not json</html>")
        assertPageFails("""{"user_id":"user"}""")
        assertPageFails("")
    }

    @Test
    fun `one undecodable row rejects the whole page`() {
        assertPageFails(
            """[
                {"user_id":"user","media_id":"movie_550","type":"Movie","state":"Active"},
                {"user_id":"user","media_id":"movie_551"}
            ]"""
        )
    }

    @Test
    fun `foreign tenant row rejects the whole page`() {
        assertPageFails(
            """[{"user_id":"someone-else","media_id":"movie_550","type":"Movie","state":"Active"}]"""
        )
    }

    private fun assertPageFails(text: String) {
        try {
            decodeRemotePage(
                text = text,
                syncKey = "user",
                userIdOf = RemoteMedia::user_id,
                decode = { Json.decodeFromJsonElement<RemoteMedia>(it) },
                endpoint = "user_media"
            )
            fail("malformed or unsafe page must fail closed")
        } catch (_: IllegalStateException) {
            // Expected: the caller cannot advance its checkpoint from this page.
        }
    }
}
