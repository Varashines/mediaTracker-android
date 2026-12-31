package com.vara.mediatracker.data

import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.TVSeasonEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.Date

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
    fun nextShowStateAfterWatching_airingSeasonDoesNotCompleteAfterAiredEpisodes() {
        // Harry Potter case: an airing season whose future episodes are already rows.
        // Only two episodes have aired and are watched; macOS completes at watched == total,
        // so the show must stay Active rather than flipping to Completed.
        val episodes = listOf(
            episode(number = 1, watched = true).copy(airDate = "2026-12-01"),
            episode(number = 2, watched = true).copy(airDate = "2026-12-08"),
            episode(number = 3, watched = false).copy(airDate = "2027-01-05"),
            episode(number = 4, watched = false).copy(airDate = "2027-01-12")
        )

        val nextState = TrackingLogic.nextShowStateAfterWatching(
            currentState = "Active",
            episodes = episodes,
            declared = listOf(season(episodeCount = 8)),
            today = TODAY
        )

        assertNull(nextState)
        val progress = TrackingLogic.showProgress(episodes, listOf(season(episodeCount = 8)))
        assertEquals(2, progress.watched)
        assertEquals(8, progress.total)
    }

    @Test
    fun nextShowStateAfterWatching_unwatchLastEpisodeMovesCompletedBackToActive() {
        val episodes = listOf(
            episode(number = 1, watched = true),
            episode(number = 2, watched = false)
        )
        val nextState = TrackingLogic.nextShowStateAfterWatching(
            currentState = "Completed",
            episodes = episodes,
            declared = listOf(season(episodeCount = 2)),
            today = TODAY
        )
        assertEquals("Active", nextState)
    }

    @Test
    fun nextShowStateAfterWatching_unwatchEverythingReturnsActiveToWishlist() {
        val episodes = listOf(episode(number = 1, watched = false))
        val nextState = TrackingLogic.nextShowStateAfterWatching(
            currentState = "Active",
            episodes = episodes,
            declared = listOf(season(episodeCount = 1)),
            today = TODAY
        )
        assertEquals("Wishlist", nextState)
    }

    @Test
    fun nextShowStateAfterWatching_rewatchingCompletesAtFullProgress() {
        val episodes = listOf(episode(number = 1, watched = true))
        val nextState = TrackingLogic.nextShowStateAfterWatching(
            currentState = "Re-watching",
            episodes = episodes,
            declared = listOf(season(episodeCount = 1)),
            today = TODAY
        )
        assertEquals("Completed", nextState)
    }

    @Test
    fun showProgress_usesDeclaredSeasonLengthOverLoadedRows() {
        val episodes = listOf(
            episode(number = 1, watched = true),
            episode(number = 2, watched = true)
        )
        val progress = TrackingLogic.showProgress(episodes, listOf(season(episodeCount = 8)))
        assertEquals(2, progress.watched)
        assertEquals(8, progress.total)
        assertEquals(0.25, progress.fraction, 0.0001)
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

    // ---------- Reopen Completed after a new episode airs ----------

    @Test
    fun shouldReopenCompletedShow_unwatchedEpisodeAiredAfterCompletion() {
        val show = completedShow(lastStateChangeDate = "2026-12-19T17:20:01Z")
        val eps = listOf(
            episodeAired(1, watched = true, "2026-12-18T20:00:00+07:00"),
            episodeAired(2, watched = false, "2026-12-26T20:00:00+07:00")
        )

        assertTrue(
            TrackingLogic.shouldReopenCompletedShow(show, eps, parse("2026-12-26T18:00:00Z"))
        )
    }

    @Test
    fun shouldReopenCompletedShow_unwatchedEpisodeAiredBeforeCompletionStaysCompleted() {
        val show = completedShow(lastStateChangeDate = "2026-12-19T17:20:01Z")
        val eps = listOf(
            episodeAired(1, watched = true, "2026-12-17T20:00:00+07:00"),
            episodeAired(2, watched = false, "2026-12-18T20:00:00+07:00")
        )

        assertFalse(
            TrackingLogic.shouldReopenCompletedShow(show, eps, parse("2026-12-26T18:00:00Z"))
        )
    }

    @Test
    fun shouldReopenCompletedShow_futureNewSeasonEpisodeReopens() {
        val show = completedShow(lastStateChangeDate = "2026-08-01T11:20:56Z")
        val eps = listOf(
            episodeAired(1, watched = true, "2026-07-01T20:00:00+07:00"),
            episodeAired(2, watched = false, "2027-01-02T20:00:00+07:00")
        )

        assertTrue(
            TrackingLogic.shouldReopenCompletedShow(show, eps, parse("2026-12-26T18:00:00Z"))
        )
    }

    @Test
    fun shouldReopenCompletedShow_unwatchedEpisodeWithNoAirDateStaysCompleted() {
        val show = completedShow(lastStateChangeDate = "2026-12-19T17:20:01Z")
        val eps = listOf(
            episodeAired(1, watched = true, "2026-12-18T20:00:00+07:00"),
            episodeAired(2, watched = false, null)
        )

        assertFalse(
            TrackingLogic.shouldReopenCompletedShow(show, eps, parse("2026-12-26T18:00:00Z"))
        )
    }

    @Test
    fun shouldReopenCompletedShow_nonCompletedOrMissingCompletionDateIgnored() {
        val newEpisode = listOf(episodeAired(2, watched = false, "2026-12-26T20:00:00+07:00"))
        val now = parse("2026-12-26T18:00:00Z")

        assertFalse(
            TrackingLogic.shouldReopenCompletedShow(
                completedShow(state = "Active"), newEpisode, now
            )
        )
        assertFalse(
            TrackingLogic.shouldReopenCompletedShow(
                completedShow(lastStateChangeDate = null), newEpisode, now
            )
        )
    }

    private fun completedShow(
        state: String = "Completed",
        lastStateChangeDate: String? = "2026-12-19T17:20:01Z"
    ) = MediaItemEntity(
        id = "tv_1",
        title = "Show",
        type = "TV Show",
        state = state,
        lastStateChangeDate = lastStateChangeDate
    )

    private fun episodeAired(number: Int, watched: Boolean, airstamp: String?) = EpisodeEntity(
        uniqueId = "tv_1_s1_e$number",
        showId = "tv_1",
        seasonNumber = 1,
        episodeNumber = number,
        isWatched = watched,
        airDate = airstamp?.take(10),
        airstamp = airstamp
    )

    private fun parse(iso: String): Date = Date.from(Instant.parse(iso))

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
