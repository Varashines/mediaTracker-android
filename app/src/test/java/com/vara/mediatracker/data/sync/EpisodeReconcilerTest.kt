package com.vara.mediatracker.data.sync

import com.vara.mediatracker.data.api.TMDBEpisodeItem
import com.vara.mediatracker.data.api.TVMazeClient
import com.vara.mediatracker.data.api.TVMazeEpisodeRef
import com.vara.mediatracker.data.api.TVMazeSearchCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpisodeReconcilerTest {

    @Test
    fun tvmazeOnlyEpisodeSurvivesWhenTmdbSeasonIsEmpty() {
        val result = EpisodeReconciler.reconcileSeason(
            seasonNumber = 1,
            tmdbEpisodes = emptyList(),
            tvmazeEpisodes = listOf(
                mazeEp(
                    number = 1,
                    name = "The Boy Who Lived",
                    airDate = "2026-12-25",
                    airTime = "21:00",
                    airstamp = "2026-12-25T12:00:00+00:00"
                )
            )
        )

        assertEquals(1, result.size)
        val episode = result.single()
        assertEquals(1, episode.seasonNumber)
        assertEquals(1, episode.episodeNumber)
        assertEquals("The Boy Who Lived", episode.name)
        assertEquals("2026-12-25", episode.airDate)
        assertEquals("21:00", episode.airTime)
        assertEquals("2026-12-25T12:00:00+00:00", episode.airstamp)
    }

    @Test
    fun unionAddsTvmazeExtrasAndMergesMatchingEpisodes() {
        val result = EpisodeReconciler.reconcileSeason(
            seasonNumber = 1,
            tmdbEpisodes = listOf(
                tmdbEp(number = 1, name = "Episode 1", airDate = "2026-12-24", runtime = 50)
            ),
            tvmazeEpisodes = listOf(
                mazeEp(
                    number = 1,
                    name = "Pilot",
                    summary = "The beginning",
                    airDate = "2026-12-25",
                    airstamp = "2026-12-25T12:00:00+00:00",
                    runtime = 45
                ),
                mazeEp(number = 2, name = "Second", airDate = "2027-01-01", runtime = 42)
            )
        )

        assertEquals(2, result.size)
        val first = result[0]
        assertEquals("Pilot", first.name)
        assertEquals("The beginning", first.overview)
        assertEquals("2026-12-25", first.airDate)
        assertEquals(50, first.runtime) // TMDB runtime stays the authority
        val second = result[1]
        assertEquals(2, second.episodeNumber)
        assertEquals("Second", second.name)
        assertEquals(42, second.runtime)
    }

    @Test
    fun realTmdbTitleIsNotOverwrittenByTvmaze() {
        val result = EpisodeReconciler.reconcileSeason(
            seasonNumber = 1,
            tmdbEpisodes = listOf(tmdbEp(number = 1, name = "Real TMDB Title")),
            tvmazeEpisodes = listOf(mazeEp(number = 1, name = "TVMaze Title"))
        )

        assertEquals("Real TMDB Title", result.single().name)
    }

    @Test
    fun thaiPreferenceUsesTvmazeListAndTmdbRuntime() {
        val result = EpisodeReconciler.reconcileSeason(
            seasonNumber = 1,
            tmdbEpisodes = listOf(
                tmdbEp(number = 1, name = "TMDB 1", runtime = 48),
                tmdbEp(number = 2, name = "TMDB 2", runtime = 49)
            ),
            tvmazeEpisodes = listOf(mazeEp(number = 1, name = "Thai One")),
            preferTVMazeList = true
        )

        assertEquals(1, result.size)
        assertEquals("Thai One", result.single().name)
        assertEquals(48, result.single().runtime)
    }

    @Test
    fun harryPotterNameMatchVerifiesDateAndLanguage() {
        val candidates = listOf(
            TVMazeSearchCandidate(79839, "Harry Potter: Wizards of Baking", "2024-11-14", "English"),
            TVMazeSearchCandidate(68803, "Harry Potter", "2026-12-25", "English"),
            TVMazeSearchCandidate(1, "Harry Potter", "2020-01-01", "English"),
            TVMazeSearchCandidate(2, "Harry Potter", "2026-12-25", "Spanish")
        )

        val match = TVMazeClient.bestTVMazeMatch(
            title = "Harry Potter",
            releaseDate = "2026-12-25",
            language = "en",
            candidates = candidates
        )
        assertEquals(68803, match?.id)

        assertNull(
            TVMazeClient.bestTVMazeMatch(
                title = "Harry Potter",
                releaseDate = "2026-01-01",
                language = "en",
                candidates = candidates
            )
        )
        // Upcoming shows can have mismatched first-air dates between TMDB and TVMaze;
        // the exact-title + language fallback still resolves the right show.
        assertEquals(
            68803,
            TVMazeClient.fallbackTVMazeMatch(
                title = "Harry Potter",
                releaseDate = "2026-01-01",
                language = "en",
                candidates = candidates
            )?.id
        )
    }

    private fun tmdbEp(
        number: Int,
        name: String? = null,
        overview: String? = null,
        airDate: String? = null,
        runtime: Int? = null
    ) = TMDBEpisodeItem(
        season_number = 1,
        episode_number = number,
        name = name,
        overview = overview,
        air_date = airDate,
        runtime = runtime
    )

    private fun mazeEp(
        number: Int,
        name: String? = null,
        summary: String? = null,
        airDate: String? = null,
        airTime: String? = null,
        airstamp: String? = null,
        runtime: Int? = null
    ) = TVMazeEpisodeRef(
        season = 1,
        number = number,
        airdate = airDate,
        airtime = airTime,
        airstamp = airstamp,
        name = name,
        summary = summary,
        runtime = runtime
    )
}
