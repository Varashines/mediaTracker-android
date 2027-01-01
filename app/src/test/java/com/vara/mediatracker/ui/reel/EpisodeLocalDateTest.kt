package com.vara.mediatracker.ui.reel

import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaItemEntity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.util.Locale
import java.util.TimeZone

class EpisodeLocalDateTest {
    private lateinit var previousLocale: Locale
    private lateinit var previousZone: TimeZone

    @Before
    fun setUp() {
        previousLocale = Locale.getDefault()
        previousZone = TimeZone.getDefault()
        Locale.setDefault(Locale.US)
        TimeZone.setDefault(TimeZone.getTimeZone("Australia/Sydney"))
    }

    @After
    fun tearDown() {
        Locale.setDefault(previousLocale)
        TimeZone.setDefault(previousZone)
    }

    @Test
    fun `a Sunday UTC airing lands on Monday in Sydney`() {
        // 2027-01-03 19:30 UTC = Monday 2027-01-04 06:30 in Sydney (AEDT).
        val item = MediaItemEntity(id = "tv_1", title = "Harry Potter", type = "TV", timezone = "UTC")
        val ep = EpisodeEntity(
            uniqueId = "tv_1_s1_e1",
            showId = "tv_1",
            seasonNumber = 1,
            episodeNumber = 1,
            airDate = "2027-01-03",
            airstamp = "2027-01-03T19:30:00Z",
        )
        assertEquals(LocalDate.of(2027, 1, 4), episodeLocalDate(item, ep))
        assertEquals("6:30 AM", episodeLocalTime(item, ep, is24Hour = false))
        assertEquals("6:30", episodeLocalTime(item, ep, is24Hour = true))
    }

    @Test
    fun `release instant is also converted to the local calendar date`() {
        val item = MediaItemEntity(
            id = "movie_1",
            title = "Film",
            type = "Movie",
            nextAiringInstant = "2027-01-03T19:30:00Z",
            releaseDate = "2027-01-03",
        )
        assertEquals(LocalDate.of(2027, 1, 4), releaseLocalDate(item))
    }

    @Test
    fun `date-only episodes fall back to their air date`() {
        val item = MediaItemEntity(id = "tv_2", title = "Show", type = "TV", timezone = "UTC")
        val ep = EpisodeEntity(
            uniqueId = "tv_2_s1_e1",
            showId = "tv_2",
            seasonNumber = 1,
            episodeNumber = 1,
            airDate = "2027-01-03",
        )
        // No airstamp/time/zone details: the resolver's documented 8 PM ET default applies,
        // which is still Monday the 4th in Sydney.
        assertEquals(LocalDate.of(2027, 1, 4), episodeLocalDate(item, ep))
    }
}
