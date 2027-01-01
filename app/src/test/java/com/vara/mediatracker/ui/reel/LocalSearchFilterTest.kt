package com.vara.mediatracker.ui.reel

import com.vara.mediatracker.data.model.MediaItemEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalSearchFilterTest {
    private fun item(id: String, title: String, tv: Boolean = false) = MediaItemEntity(
        id = id,
        title = title,
        type = if (tv) "TV" else "Movie",
    )

    @Test
    fun requiresAtLeastTwoCharacters() {
        val library = listOf(item("movie_1", "Dune"))
        assertEquals(emptyList<MediaItemEntity>(), filterLocalTitles(library, "d", 0))
        assertEquals(emptyList<MediaItemEntity>(), filterLocalTitles(library, "  ", 0))
        assertEquals(listOf("movie_1"), filterLocalTitles(library, "du", 0).map { it.id })
    }

    @Test
    fun matchesTitleCaseInsensitivelyAndTrims() {
        val library = listOf(
            item("movie_1", "Dune: Part Two"),
            item("movie_2", "Arrival"),
        )
        assertEquals(listOf("movie_1"), filterLocalTitles(library, "  DUNE ", 0).map { it.id })
    }

    @Test
    fun typeFilterAppliesBeforeLimit() {
        val movies = (1..15).map { item("movie_$it", "Star Wars $it") }
        val shows = (1..3).map { item("tv_$it", "Star Wars Show $it", tv = true) }
        val library = movies + shows

        assertEquals(
            listOf("tv_1", "tv_2", "tv_3"),
            filterLocalTitles(library, "star wars", 2).map { it.id },
        )
        assertEquals(12, filterLocalTitles(library, "star wars", 0).size)
        assertEquals(12, filterLocalTitles(library, "star wars", 1).size)
    }
}
