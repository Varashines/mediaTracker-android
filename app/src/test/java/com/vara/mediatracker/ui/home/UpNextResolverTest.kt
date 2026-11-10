package com.vara.mediatracker.ui.home

import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaItemEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class UpNextResolverTest {

    private fun now(): java.util.Date =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).parse("2026-11-12")!!

    @Test
    fun `an in-progress show resolves to its next episode`() {
        val show = MediaItemEntity(
            id = "tv_1",
            title = "Severance",
            type = "TV",
            state = "Active",
            lastInteractionDate = "2026-11-09T20:00:00"
        )
        val watched = EpisodeEntity(
            uniqueId = "tv_1_s1_e1",
            showId = "tv_1",
            seasonNumber = 1,
            episodeNumber = 1,
            isWatched = true,
            watchedDate = "2026-11-08T20:00:00",
            airDate = "2026-11-01"
        )
        val next = EpisodeEntity(
            uniqueId = "tv_1_s1_e2",
            showId = "tv_1",
            seasonNumber = 1,
            episodeNumber = 2,
            airDate = "2026-11-09"
        )

        val item = UpNextResolver.resolveFrom(
            items = listOf(show),
            episodesByShow = mapOf("tv_1" to listOf(watched, next)),
            badges = emptyMap(),
            now = now()
        )

        assertEquals("tv_1", item?.mediaId)
        assertEquals("S1 E2", item?.subtitle)
        assertEquals("Ready now", item?.dateLabel)
    }

    @Test
    fun `with nothing in progress it falls back to the soonest upcoming film`() {
        val movie = MediaItemEntity(
            id = "movie_550",
            title = "A Future Film",
            type = "Movie",
            state = "Wishlist",
            releaseDate = "2026-11-20",
            posterUrl = "https://example.test/poster.jpg",
            themeColorHex = "#0A84FF"
        )

        val item = UpNextResolver.resolveFrom(
            items = listOf(movie),
            episodesByShow = emptyMap(),
            badges = emptyMap(),
            now = now()
        )

        assertEquals("movie_550", item?.mediaId)
        assertEquals("Movie", item?.subtitle)
        assertEquals("20 Nov", item?.dateLabel)
        assertEquals("https://example.test/poster.jpg", item?.posterUrl)
        assertEquals("#0A84FF", item?.accentHex)
    }

    @Test
    fun `an empty library resolves to nothing`() {
        assertNull(
            UpNextResolver.resolveFrom(
                items = emptyList(),
                episodesByShow = emptyMap(),
                badges = emptyMap(),
                now = now()
            )
        )
    }
}
