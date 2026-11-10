package com.vara.mediatracker.data.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchHistoryCsvTest {

    @Test
    fun `empty history writes a BOM and header only`() {
        val csv = WatchHistoryCsv.encode(emptyList())
        assertTrue(csv.startsWith("\uFEFFmedia_id,title,type,season,episode,episode_title,watched_at,runtime_minutes,source,rewatch\r\n"))
        assertEquals(1, csv.removePrefix("\uFEFF").trimEnd().lines().size)
    }

    @Test
    fun `a TV row carries season episode title and runtime`() {
        val csv = WatchHistoryCsv.encode(
            listOf(
                WatchHistoryCsvRow(
                    mediaId = "tv_1399",
                    title = "Game of Thrones",
                    type = "TV",
                    season = 1,
                    episode = 2,
                    episodeTitle = "The Kingsroad",
                    watchedAt = "2026-11-08T21:06:04",
                    runtimeMinutes = 56,
                    source = "manual",
                    rewatch = false
                )
            )
        )
        val row = csv.removePrefix("\uFEFF").split("\r\n")[1]
        assertEquals(
            "tv_1399,Game of Thrones,TV,1,2,The Kingsroad,2026-11-08T21:06:04,56,manual,false",
            row
        )
    }

    @Test
    fun `movie rows leave season and episode empty`() {
        val csv = WatchHistoryCsv.encode(
            listOf(
                WatchHistoryCsvRow(
                    mediaId = "movie_550",
                    title = "Fight Club",
                    type = "Movie",
                    season = null,
                    episode = null,
                    episodeTitle = null,
                    watchedAt = "2026-11-08T22:00:00",
                    runtimeMinutes = 139,
                    source = "automatic",
                    rewatch = true
                )
            )
        )
        val row = csv.removePrefix("\uFEFF").split("\r\n")[1]
        assertEquals(
            "movie_550,Fight Club,Movie,,,,2026-11-08T22:00:00,139,automatic,true",
            row
        )
    }

    @Test
    fun `commas quotes and newlines are quoted and quotes doubled`() {
        assertEquals("\"a,b\"", WatchHistoryCsv.escape("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", WatchHistoryCsv.escape("say \"hi\""))
        assertEquals("\"two\nlines\"", WatchHistoryCsv.escape("two\nlines"))
        assertEquals("plain", WatchHistoryCsv.escape("plain"))
    }
}
