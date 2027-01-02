package com.vara.mediatracker.ui.reel

import com.vara.mediatracker.data.model.MediaItemEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CalendarReleaseFilterTest {
    private val day = LocalDate.of(2027, 1, 10)
    private val film = MediaItemEntity(id = "movie_1", title = "Film", type = "Movie")
    private val show = MediaItemEntity(id = "tv_1", title = "Show", type = "TV")
    private val releases = mapOf(
        day to listOf(
            ReelRelease(film, null, day),
            ReelRelease(show, null, day),
        ),
        day.plusDays(1) to listOf(ReelRelease(film, null, day.plusDays(1))),
    )

    @Test
    fun `all keeps every day`() {
        assertEquals(releases, filterReelReleases(releases, 0))
    }

    @Test
    fun `films drops tv and empty days`() {
        val filtered = filterReelReleases(releases, 1)
        assertEquals(2, filtered.size)
        assertEquals(listOf(film), filtered[day]?.map { it.item })
        assertEquals(listOf(film), filtered[day.plusDays(1)]?.map { it.item })
    }

    @Test
    fun `tv keeps only tv and drops days without tv`() {
        val filtered = filterReelReleases(releases, 2)
        assertEquals(setOf(day), filtered.keys)
        assertEquals(listOf(show), filtered[day]?.map { it.item })
    }
}
