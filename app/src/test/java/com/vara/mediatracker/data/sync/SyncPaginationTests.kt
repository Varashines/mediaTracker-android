package com.vara.mediatracker.data.sync

import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncPaginationTests {
    private data class Row(
        val id: String,
        val value: String,
        val updatedAt: String,
        val collectionId: String = "collection",
        val mediaId: String = id
    )

    private fun stamp(second: Long) = Instant.parse("2030-01-01T00:00:00Z").plusSeconds(second).toString()

    private fun cursorOf(row: Row) = SyncCursor(row.updatedAt, listOf(row.collectionId, row.mediaId))

    /** A tiny PostgREST stand-in: filters and sorts the current rows for each requested cursor. */
    private inner class Table(var rows: List<Row>) {
        val requests = mutableListOf<SyncCursor?>()
        var afterPage: ((Int) -> Unit)? = null

        suspend fun page(cursor: SyncCursor?, since: String?): List<Row> {
            requests += cursor
            val boundary = since?.let(Instant::parse)
            val selected = rows.filter { row ->
                val time = Instant.parse(row.updatedAt)
                (boundary == null || !time.isBefore(boundary)) &&
                    (cursor == null || cursorOf(row) > cursor)
            }.sortedWith(compareBy<Row> { Instant.parse(it.updatedAt) }.thenBy { it.collectionId }.thenBy { it.mediaId })
            val page = selected.take(2)
            afterPage?.invoke(requests.size)
            return page
        }
    }

    private fun paginator(table: Table) = KeysetPaginator(
        pageSize = 2,
        keyOf = { "${it.collectionId}|${it.mediaId}" },
        cursorOf = ::cursorOf,
        fetchPage = { table.page(it, null) }
    )

    @Test
    fun `timestamp ties cross page boundaries and inclusive checkpoint overlap is deduplicated`() = runTest {
        val time = stamp(0)
        val table = Table((1..5).map { Row("id-$it", "v$it", time) })

        val first = paginator(table).collect(time)

        assertEquals(listOf("id-1", "id-2", "id-3", "id-4", "id-5"), first.rows.map { it.id })
        assertEquals(time, first.watermark)
        assertEquals(
            listOf(SyncCursor(time, listOf("collection", "id-2")), SyncCursor(time, listOf("collection", "id-4"))),
            table.requests.drop(1)
        )
        table.requests.clear()
        val second = paginator(table).collect(first.watermark)
        assertEquals(listOf("id-1", "id-2", "id-3", "id-4", "id-5"), second.rows.map { it.id })
        assertEquals(3, table.requests.size)
    }

    @Test
    fun `row moving forward during pagination neither skips later rows nor applies an old version`() = runTest {
        val table = Table(
            listOf(
                Row("a", "old", stamp(0)),
                Row("b", "b", stamp(0)),
                Row("c", "c", stamp(1)),
                Row("d", "d", stamp(1))
            )
        )
        table.afterPage = { pageNumber ->
            if (pageNumber == 1) {
                table.rows = table.rows.map { if (it.id == "a") it.copy(value = "new", updatedAt = stamp(2)) else it }
            }
        }

        val result = paginator(table).collect(null)

        assertEquals(listOf("a", "b", "c", "d"), result.rows.map { it.id })
        assertEquals("new", result.rows.single { it.id == "a" }.value)
        assertEquals("2029-12-31T23:59:57Z", result.watermark)
    }

    @Test
    fun `composite collection item cursor orders by collection then media`() = runTest {
        val time = stamp(0)
        val table = Table(
            listOf(
                Row("ignored", "1", time, collectionId = "c1", mediaId = "m1"),
                Row("ignored", "2", time, collectionId = "c1", mediaId = "m2"),
                Row("ignored", "3", time, collectionId = "c2", mediaId = "m1")
            )
        )

        val result = paginator(table).collect(null)

        assertEquals(listOf("c1|m1", "c1|m2", "c2|m1"), result.rows.map { "${it.collectionId}|${it.mediaId}" })
        assertEquals(SyncCursor(time, listOf("c1", "m2")), table.requests[1])
        assertEquals(
            "or(updated_at.gt.\"$time\",and(updated_at.eq.\"$time\",or(collection_id.gt.\"c1\",and(collection_id.eq.\"c1\",media_id.gt.\"m2\"))))",
            keysetFilter(table.requests[1]!!, listOf("collection_id", "media_id"))
        )
    }

    @Test
    fun `unordered page and missing timestamp fail closed`() {
        val unordered = KeysetPaginator(
            pageSize = 3,
            keyOf = Row::id,
            cursorOf = { SyncCursor(it.updatedAt, listOf(it.id)) },
            fetchPage = {
                listOf(
                    Row("b", "b", stamp(1)),
                    Row("a", "a", stamp(0))
                )
            }
        )
        assertThrows(IllegalStateException::class.java) { runTest { unordered.collect(null) } }

        val missingTimestamp = KeysetPaginator(
            pageSize = 1,
            keyOf = Row::id,
            cursorOf = { SyncCursor(requireNotNull(it.updatedAt), listOf(it.id)) },
            fetchPage = { listOf(Row("a", "a", stamp(0)).copy(updatedAt = "")) }
        )
        assertThrows(IllegalArgumentException::class.java) { runTest { missingTimestamp.collect(null) } }
    }

    @Test
    fun `each table persists only after its own successful apply`() = runTest {
        val initial = SyncCheckpoints(media = stamp(0), episodes = stamp(1))
        val persisted = mutableListOf<SyncCheckpoints>()
        val actions = mutableListOf<String>()
        val journal = SyncCheckpointJournal(initial) { persisted += it }

        journal.advance(SyncTable.MEDIA, stamp(2)) { actions += "apply-media" }
        val failure: IllegalStateException = try {
            journal.advance(SyncTable.EPISODES, stamp(3)) {
                actions += "apply-episodes"
                error("apply failed")
            }
            throw AssertionError("a failed apply must not advance episodes")
        } catch (error: IllegalStateException) {
            error
        }
        assertEquals("apply failed", failure.message)
        journal.advance(SyncTable.EVENTS, stamp(4)) { actions += "apply-events" }

        assertEquals(listOf("apply-media", "apply-episodes", "apply-events"), actions)
        assertEquals(2, persisted.size)
        assertEquals("2029-12-31T23:59:57Z", persisted[0].media)
        assertEquals(stamp(1), persisted[0].episodes)
        assertTrue(persisted[0].collections == null && persisted[0].events == null)
        assertEquals("2029-12-31T23:59:57Z", persisted[1].media)
        assertEquals(stamp(1), persisted[1].episodes)
        assertEquals("2029-12-31T23:59:59Z", persisted[1].events)
    }

    @Test
    fun `failed checkpoint commit aborts without publishing the new in-memory position`() = runTest {
        val journal = SyncCheckpointJournal(SyncCheckpoints.EMPTY) { error("disk failed") }

        val failure = try {
            journal.advance(SyncTable.MEDIA, stamp(1)) {}
            throw AssertionError("a failed checkpoint commit must abort")
        } catch (error: IllegalStateException) {
            error
        }
        assertEquals("disk failed", failure.message)
        assertTrue(journal.checkpoints.isEmpty)
    }

    @Test
    fun `legacy scalar seeds every table and encoded checkpoints retain independence`() {
        val legacy = stamp(0)
        val seeded = SyncCheckpoints.legacy(legacy)
        assertEquals(legacy, seeded.media)
        assertEquals(legacy, seeded.episodes)
        assertEquals(legacy, seeded.collections)
        assertEquals(legacy, seeded.collectionItems)
        assertEquals(legacy, seeded.cycles)
        assertEquals(legacy, seeded.events)

        val advanced = seeded.with(SyncTable.EPISODES, stamp(1))
        val restored = SyncCheckpoints.decode(advanced.encode())
        assertEquals(advanced, restored)
        assertEquals(legacy, restored.media)
        assertEquals(stamp(1), restored.episodes)
        assertThrows(IllegalArgumentException::class.java) { SyncCheckpoints.decode("not-a-checkpoint") }
    }

    @Test
    fun `watermark compares instants rather than timestamp spelling`() {
        val sameInstant = "2029-12-31T19:00:00-05:00"
        assertEquals(stamp(0), nextWatermark(stamp(0), sameInstant))
        assertEquals("2029-12-31T23:59:55.001Z", nextWatermark(stamp(0), "2030-01-01T00:00:00.001Z"))
    }
}
