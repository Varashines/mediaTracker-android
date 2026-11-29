package com.vara.mediatracker.data

import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.TVSeasonEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrackingLogicTest {

    @Test
    fun nextShowStateAfterWatching_oneEpisodeWishlistCompletesShow() {
        val episodes = listOf(episode(number = 1, watched = true))

        val nextState = TrackingLogic.nextShowStateAfterWatching(
            currentState = "Wishlist",
            episodes = episodes,
            declared = listOf(season(episodeCount = 1)),
            today = TODAY
        )

        assertEquals("Completed", nextState)
    }

    @Test
    fun nextShowStateAfterWatching_multiEpisodeFinaleCompletesFromActiveOrWishlist() {
        val beforeFinale = listOf(
            episode(number = 1, watched = true),
            episode(number = 2, watched = false)
        )
        val afterFinale = listOf(
            episode(number = 1, watched = true),
            episode(number = 2, watched = true)
        )
        val declared = listOf(season(episodeCount = 2))

        val stateAfterFirstEpisode = TrackingLogic.nextShowStateAfterWatching(
            currentState = "Wishlist",
            episodes = beforeFinale,
            declared = declared,
            today = TODAY
        )
        val stateAfterFinaleFromActive = TrackingLogic.nextShowStateAfterWatching(
            currentState = "Active",
            episodes = afterFinale,
            declared = declared,
            today = TODAY
        )
        val stateAfterFinaleFromWishlist = TrackingLogic.nextShowStateAfterWatching(
            currentState = "Wishlist",
            episodes = afterFinale,
            declared = declared,
            today = TODAY
        )

        assertEquals("Active", stateAfterFirstEpisode)
        assertEquals("Completed", stateAfterFinaleFromActive)
        assertEquals("Completed", stateAfterFinaleFromWishlist)
    }

    @Test
    fun nextShowStateAfterWatching_incompleteMetadataDoesNotCompleteEarly() {
        val nextState = TrackingLogic.nextShowStateAfterWatching(
            currentState = "Wishlist",
            episodes = listOf(
                episode(number = 1, watched = true),
                episode(number = 2, watched = true)
            ),
            declared = listOf(season(episodeCount = 3)),
            today = TODAY
        )

        assertEquals("Active", nextState)
    }

    @Test
    fun nextShowStateAfterWatching_incompleteNonWishlistKeepsState() {
        val nextState = TrackingLogic.nextShowStateAfterWatching(
            currentState = "Active",
            episodes = listOf(
                episode(number = 1, watched = true),
                episode(number = 2, watched = false)
            ),
            declared = listOf(season(episodeCount = 2)),
            today = TODAY
        )

        assertNull(nextState)
    }

    @Test
    fun formatRuntime_formatsTVMinutesCorrectly() {
        assertEquals("45m", TrackingLogic.formatRuntime(45, isTV = true))
        assertEquals("60m", TrackingLogic.formatRuntime(60, isTV = true))
        assertEquals("NA", TrackingLogic.formatRuntime(null, isTV = true))
        assertEquals("NA", TrackingLogic.formatRuntime(0, isTV = true))
    }

    @Test
    fun formatRuntime_formatsMovieHoursAndMinutesCorrectly() {
        assertEquals("2h 15m", TrackingLogic.formatRuntime(135, isTV = false))
        assertEquals("2h", TrackingLogic.formatRuntime(120, isTV = false))
        assertEquals("45m", TrackingLogic.formatRuntime(45, isTV = false))
        assertEquals("NA", TrackingLogic.formatRuntime(null, isTV = false))
    }

    private fun episode(number: Int, watched: Boolean) = EpisodeEntity(
        uniqueId = "tv_1_s1_e$number",
        showId = "tv_1",
        seasonNumber = 1,
        episodeNumber = number,
        isWatched = watched,
        airDate = "2026-01-01"
    )

    private fun season(episodeCount: Int) = TVSeasonEntity(
        showId = "tv_1",
        seasonNumber = 1,
        episodeCount = episodeCount
    )

    private companion object {
        const val TODAY = "2026-01-15"
    }
}
