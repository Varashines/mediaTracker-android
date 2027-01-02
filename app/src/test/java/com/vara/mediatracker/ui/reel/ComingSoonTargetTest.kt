package com.vara.mediatracker.ui.reel

import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.ui.common.LibraryCore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class ComingSoonTargetTest {
    private lateinit var previousLocale: Locale
    private lateinit var previousZone: TimeZone

    private val now = Date.from(java.time.Instant.parse("2027-01-01T00:00:00Z"))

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

    private fun ep(
        number: Int,
        watched: Boolean = false,
        airstamp: String? = null,
        airDate: String? = null,
    ) = EpisodeEntity(
        uniqueId = "tv_1_s1_e$number",
        showId = "tv_1",
        seasonNumber = 1,
        episodeNumber = number,
        isWatched = watched,
        airDate = airDate,
        airstamp = airstamp,
    )

    private fun core(vararg eps: EpisodeEntity) = LibraryCore(
        items = listOf(MediaItemEntity(id = "tv_1", title = "Show", type = "TV", timezone = "UTC")),
        episodesByShow = mapOf("tv_1" to eps.toList()),
    )

    private val show = MediaItemEntity(id = "tv_1", title = "Show", type = "TV", timezone = "UTC")

    @Test
    fun `next unwatched wins over an earlier future-dated watched episode`() {
        val watched = ep(1, watched = true, airstamp = "2027-01-10T12:00:00Z")
        val next = ep(2, airstamp = "2027-01-17T12:00:00Z")
        val target = comingSoonTarget(show, core(watched, next), now)
        assertEquals(2, target.episode?.episodeNumber)
        assertEquals(LocalDate.of(2027, 1, 17), target.date)
    }

    @Test
    fun `undated next unwatched keeps its code and borrows the soonest future date`() {
        val undated = ep(1)
        val later = ep(2, airstamp = "2027-01-17T12:00:00Z")
        val target = comingSoonTarget(show, core(undated, later), now)
        assertEquals(1, target.episode?.episodeNumber)
        assertEquals(LocalDate.of(2027, 1, 17), target.date)
    }

    @Test
    fun `target date is converted to the local timezone`() {
        val utcSunday = ep(1, airstamp = "2027-01-03T19:30:00Z")
        val target = comingSoonTarget(show, core(utcSunday), now)
        assertEquals(1, target.episode?.episodeNumber)
        assertEquals(LocalDate.of(2027, 1, 4), target.date) // Monday 06:30 Sydney
    }

    @Test
    fun `coming soon card label names the next episode and its local date`() {
        val watched = ep(1, watched = true, airstamp = "2027-01-10T12:00:00Z")
        val next = ep(2, airstamp = "2027-01-17T12:00:00Z")
        val library = core(watched, next)
        val label = comingSoonLabel(show, library, comingSoonTarget(show, library, now))
        assertEquals("S1 E2 · JAN 17", label)
    }

    @Test
    fun `no unwatched episodes falls back to the title-level date without an episode`() {
        val watched = ep(1, watched = true, airstamp = "2027-01-03T19:30:00Z")
        val item = show.copy(nextAiringInstant = "2027-01-10T19:30:00Z")
        val library = LibraryCore(items = listOf(item), episodesByShow = mapOf("tv_1" to listOf(watched)))
        val target = comingSoonTarget(item, library, now)
        assertNull(target.episode)
        assertEquals(LocalDate.of(2027, 1, 11), target.date)
    }
}
