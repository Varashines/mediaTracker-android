package com.vara.mediatracker.ui.home

import com.vara.mediatracker.data.badge.BadgeResult
import com.vara.mediatracker.data.badge.SmartBadge
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.MediaItemEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Ported macOS Home rules. These decide what the user sees *and* what they never see,
 * so the edge cases are pinned individually.
 */
class HomeEligibilityTest {

    // Fixed instant so the elapsed-time windows are deterministic.
    private val now: Date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }
        .parse("2026-10-12 12:00")!!
    private val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now)

    private fun day(offset: Long) =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now.time + offset * 86_400_000L))

    private fun item(
        id: String = "tv_1",
        state: String = "Active",
        type: String = "TV Show",
        release: String? = null,
        softDeleted: Boolean = false,
        taste: String = "Like",
        lastInteraction: String? = null,
        nextAiring: String? = null
    ) = MediaItemEntity(
        id = id, title = id, type = type, state = state, taste = taste,
        releaseDate = release, isSoftDeleted = softDeleted,
        lastInteractionDate = lastInteraction, nextAiringInstant = nextAiring
    )

    private fun ep(
        season: Int = 1,
        number: Int = 1,
        watched: Boolean = false,
        airDate: String? = null,
        airstamp: String? = null,
        watchedDate: String? = null,
        showId: String = "tv_1"
    ) = EpisodeEntity(
        uniqueId = MediaIds.buildEpisodeUniqueId(showId, season, number),
        showId = showId, seasonNumber = season, episodeNumber = number,
        isWatched = watched, airDate = airDate, airstamp = airstamp,
        watchedDate = watchedDate
    )

    private fun instant(offsetMillis: Long): String =
        Date(now.time + offsetMillis).toInstant().toString()

    private fun eligible(
        item: MediaItemEntity,
        badge: SmartBadge? = null,
        eps: List<EpisodeEntity> = emptyList()
    ) = HomeEligibility.isContinueWatchingCandidate(item, badge, eps, now)

    // ---------- New badge set ----------

    @Test
    fun `new set is new premiere and binge drop only`() {
        assertEquals(
            setOf(SmartBadge.NEW, SmartBadge.PREMIERE, SmartBadge.BINGE_DROP),
            HomeEligibility.NEW_BADGES
        )
        // FINALE and HOOKED are not "new" — finale says a season is ending,
        // hooked describes binge behaviour.
        assertFalse(SmartBadge.FINALE in HomeEligibility.NEW_BADGES)
        assertFalse(SmartBadge.HOOKED in HomeEligibility.NEW_BADGES)
    }

    // ---------- CW priority ----------

    @Test
    fun `priority matches the macOS weights`() {
        assertEquals(110, HomeEligibility.cwPriority(item(), SmartBadge.PREMIERE, false))
        assertEquals(100, HomeEligibility.cwPriority(item(), SmartBadge.NEW, false))
        assertEquals(95, HomeEligibility.cwPriority(item(), SmartBadge.FINALE, false))
        assertEquals(90, HomeEligibility.cwPriority(item(), SmartBadge.BINGE_DROP, false))
        assertEquals(85, HomeEligibility.cwPriority(item(), SmartBadge.HOOKED, false))
        assertEquals(80, HomeEligibility.cwPriority(item(), null, true))
        assertEquals(80, HomeEligibility.cwPriority(item(state = "Active"), null, false))
        assertEquals(0, HomeEligibility.cwPriority(item(state = "Wishlist"), null, false))
    }

    // ---------- CW eligibility ----------

    @Test
    fun `finished states are excluded`() {
        listOf("Completed", "Dropped", "On Hold").forEach { st ->
            assertFalse("$st must be excluded", eligible(item(state = st), SmartBadge.NEW))
        }
    }

    @Test
    fun `reopened show with new badge is admitted`() {
        val eps = listOf(
            ep(1, 1, watched = true, airDate = day(-10), watchedDate = instant(-2 * 86_400_000L)),
            ep(1, 2, watched = false, airDate = day(-1), airstamp = instant(-3_600_000L))
        )
        assertTrue(eligible(item(state = "Active"), SmartBadge.NEW, eps))
    }

    @Test
    fun `active show with something to resume qualifies`() {
        val eps = listOf(
            ep(1, 1, watched = true, airDate = day(-10), watchedDate = instant(-2 * 86_400_000L)),
            ep(1, 2, watched = false, airDate = day(-3))
        )
        assertTrue(eligible(item(), null, eps))
    }

    @Test
    fun `active show with no watched episode does not qualify from an interaction edit`() {
        // macOS only falls back to lastInteractionDate for movies. A state edit or a
        // like is not a watch, so an Active show with zero progress stays off Home.
        assertFalse(
            eligible(
                item(lastInteraction = "2026-10-11T00:00:00Z"),
                null,
                listOf(ep(watched = false, airDate = day(-3)))
            )
        )
    }

    @Test
    fun `active movie uses the exact interaction instant at the thirty day boundary`() {
        val movie = item(
            id = "movie_1",
            type = "Movie",
            state = "Active",
            lastInteraction = instant(-(30 * 86_400_000L) + 3_600_000L)
        )
        assertTrue(eligible(movie, null))

        val stale = movie.copy(lastInteractionDate = instant(-(31 * 86_400_000L)))
        assertFalse(eligible(stale, null))
    }

    @Test
    fun `caught up show waiting on a future episode is excluded`() {
        // Every aired episode watched, and something still to air: that is a Coming
        // Soon concern, not something to resume.
        val eps = listOf(
            ep(1, 1, watched = true, airDate = day(-30)),
            ep(1, 2, watched = true, airDate = day(-20)),
            ep(1, 3, watched = false, airDate = day(5))
        )
        assertFalse(eligible(item(), null, eps))
    }

    @Test
    fun `caught up show with nothing unaired still qualifies`() {
        val eps = listOf(ep(1, 1, watched = true, airDate = day(-30)))
        assertTrue(eligible(item(), null, eps))
    }

    @Test
    fun `never started wishlist title only qualifies just after dropping`() {
        val justDropped = item(state = "Wishlist", release = day(-2))
        assertTrue(eligible(justDropped, SmartBadge.NEW))

        val stale = item(state = "Wishlist", release = day(-20))
        assertFalse(eligible(stale, SmartBadge.NEW))

        val future = item(state = "Wishlist", release = day(10))
        assertFalse(eligible(future, SmartBadge.NEW))
    }

    @Test
    fun `active wishlist title with no badge and nothing watched does not qualify`() {
        assertFalse(eligible(item(state = "Wishlist"), null))
    }

    @Test
    fun `soft deleted titles never qualify`() {
        assertFalse(eligible(item(softDeleted = true), SmartBadge.PREMIERE))
    }

    @Test
    fun `unreleased movie is not resumable`() {
        assertFalse(eligible(item(id = "movie_1", state = "Wishlist", type = "Movie", release = day(30)), null))
    }

    // ---------- Coming Soon ----------

    @Test
    fun `coming soon needs a future air date`() {
        assertTrue(HomeEligibility.isComingSoon(item(), day(3), today))
        assertFalse(HomeEligibility.isComingSoon(item(), day(-3), today))
        assertFalse(HomeEligibility.isComingSoon(item(), null, today))
    }

    @Test
    fun `completed titles are never coming soon`() {
        assertFalse(HomeEligibility.isComingSoon(item(state = "Completed"), day(3), today))
    }

    @Test
    fun `soft deleted titles are never coming soon`() {
        assertFalse(HomeEligibility.isComingSoon(item(softDeleted = true), day(3), today))
    }

    @Test
    fun `next airing date is the first unwatched episode not the next unaired`() {
        // Regression: "Between Steps" had an unwatched episode that already aired
        // plus later unaired ones. Taking the next *unaired* date put it in
        // Coming Soon; macOS takes the first unwatched episode, whose date has
        // passed, so the title stays in In Progress.
        val eps = listOf(
            ep(1, 1, watched = true, airDate = day(-20)),
            ep(1, 2, watched = false, airDate = day(-5)),
            ep(1, 3, watched = false, airDate = day(4))
        )
        assertEquals(day(-5), HomeEligibility.nextAiringDate(eps, today))
        assertFalse(HomeEligibility.isComingSoon(item(), HomeEligibility.nextAiringDate(eps, today), today))
    }

    @Test
    fun `caught up show falls through to the next unaired episode`() {
        // Nothing unwatched, so the unaired fallback applies and it belongs in
        // Coming Soon.
        val eps = listOf(
            ep(1, 1, watched = true, airDate = day(-20)),
            ep(1, 2, watched = false, airDate = day(6))
        )
        assertEquals(day(6), HomeEligibility.nextAiringDate(eps, today))
        assertTrue(HomeEligibility.isComingSoon(item(), HomeEligibility.nextAiringDate(eps, today), today))
    }

    @Test
    fun `unwatched episode with no air date falls back to the unaired one`() {
        val eps = listOf(
            ep(1, 1, watched = true, airDate = day(-20)),
            ep(1, 2, watched = false, airDate = null),
            ep(1, 3, watched = false, airDate = day(9))
        )
        assertEquals(day(9), HomeEligibility.nextAiringDate(eps, today))
    }

    @Test
    fun `next airing date is null when everything has aired and is watched`() {
        val eps = listOf(ep(1, 1, watched = true, airDate = day(-10)))
        assertNull(HomeEligibility.nextAiringDate(eps, today))
    }

    @Test
    fun `next airing instant fallback skips watched past and null episodes`() {
        val undated = ep(1, 2, watched = false, airDate = null)
        val watchedPast = ep(1, 1, watched = true, airDate = day(-20))
        val unwatchedPast = ep(1, 3, watched = false, airDate = day(-5))
        val watchedFuture = ep(1, 4, watched = true, airDate = day(4))
        val future = ep(1, 5, watched = false, airDate = day(6))
        val laterFuture = ep(1, 6, watched = false, airDate = day(9))

        val actual = HomeEligibility.nextAiringInstant(
            item(),
            listOf(laterFuture, watchedFuture, undated, unwatchedPast, watchedPast, future),
            now
        )

        assertEquals(HomeEligibility.episodeInstant(item(), future)!!.time, actual!!.time)
    }

    @Test
    fun `next airing instant fallback is null without a future unwatched episode`() {
        val eps = listOf(
            ep(1, 1, watched = true, airDate = day(-20)),
            ep(1, 2, watched = false, airDate = null),
            ep(1, 3, watched = true, airDate = day(4)),
            ep(1, 4, watched = false, airDate = day(-5))
        )

        assertNull(HomeEligibility.nextAiringInstant(item(), eps, now))
    }

    @Test
    fun `next airing instant fallback excludes an episode airing exactly now`() {
        val eps = listOf(
            ep(1, 1, watched = false, airDate = null),
            ep(1, 2, watched = false, airDate = null, airstamp = now.toInstant().toString())
        )

        assertNull(HomeEligibility.nextAiringInstant(item(), eps, now))
    }

    @Test
    fun `next airing instant keeps a past first unwatched episode`() {
        val past = ep(1, 1, watched = false, airDate = day(-2))
        val future = ep(1, 2, watched = false, airDate = day(5))

        val actual = HomeEligibility.nextAiringInstant(item(), listOf(future, past), now)

        assertEquals(HomeEligibility.episodeInstant(item(), past)!!.time, actual!!.time)
    }

    @Test
    fun `caught up show falls back to the stored next airing instant`() {
        // A fully watched show has no unwatched episode row to carry a date. TVMaze
        // still stored the real next airing, and macOS uses it for Coming Soon.
        val stored = instant(3 * 86_400_000L)
        val caughtUp = item(nextAiring = stored)
        val eps = listOf(ep(1, 1, watched = true, airDate = day(-20), watchedDate = day(-19)))

        val next = HomeEligibility.nextAiringInstant(caughtUp, eps, now)

        assertEquals(stored, next?.toInstant()?.toString())
        assertTrue(HomeEligibility.isComingSoonAt(caughtUp, next, now))
    }

    @Test
    fun `backlog show does not fall back to a future season date for coming soon`() {
        // Matlock: S2 E1 (unwatched) aired long ago, S3 E1 airs next month. The show is
        // resumable, not upcoming, so it must stay out of Coming Soon.
        val season3 = Date(now.time + 30 * 86_400_000L)
        val eps = listOf(
            ep(2, 1, watched = false, airDate = day(-300)),
            ep(3, 1, watched = false, airDate = day(30))
        )
        assertNull(HomeEligibility.comingSoonInstant(item(), eps, listOf(season3), now))
    }

    @Test
    fun `coming soon uses a season date only when no episode row carries an airing`() {
        val futureSeason = Date(now.time + 20 * 86_400_000L)
        // Caught-up show, no stored next-airing and no future row: season date is the fallback.
        val watched = listOf(ep(1, 1, watched = true, airDate = day(-20)))
        assertEquals(futureSeason.time, HomeEligibility.comingSoonInstant(item(), watched, listOf(futureSeason), now)!!.time)
        // Past season dates are never coming soon.
        val pastSeason = Date(now.time - 86_400_000L)
        assertNull(HomeEligibility.comingSoonInstant(item(), watched, listOf(pastSeason), now))
    }

    @Test
    fun `unwatched aired detection ignores future episodes`() {
        val eps = listOf(
            ep(1, 1, watched = false, airDate = day(-5)),
            ep(1, 2, watched = false, airDate = day(9))
        )
        assertTrue(HomeEligibility.hasUnwatchedAired(eps, today))

        val allFuture = listOf(ep(1, 1, watched = false, airDate = day(9)))
        assertFalse(HomeEligibility.hasUnwatchedAired(allFuture, today))
    }

    // ---------- assembly ----------

    @Test
    fun `coming soon excludes completed dropped and disliked, matching the Mac pool`() {
        // macOS builds Coming Soon from the Home pool: absorb() drops Completed and
        // Dropped rows, and the candidate queries exclude Disliked. On hold is not
        // excluded there, so it is allowed here too.
        val soon = day(10)
        fun cs(state: String = "Active", taste: String = "Like") =
            HomeEligibility.isComingSoon(item(state = state, taste = taste), soon, day(0))
        assertFalse(cs(state = "Dropped"))
        assertFalse(cs(state = "Completed"))
        assertFalse(cs(taste = "Dislike"))
        assertTrue(cs(state = "On Hold"))
        assertTrue(cs(state = "Wishlist"))
        assertTrue(cs(state = "Active"))
    }

    @Test
    fun `continue watching splits cleanly into new and in progress`() {
        val items = listOf(
            item(id = "tv_premiere"),
            item(id = "tv_hooked"),
            item(id = "tv_plain"),
            item(id = "tv_binge")
        )
        val badges = mapOf(
            "tv_premiere" to BadgeResult(SmartBadge.PREMIERE),
            "tv_hooked" to BadgeResult(SmartBadge.HOOKED)
        )

        val (newItems, inProgress) = HomeEligibility.splitNewAndInProgress(items, badges)

        assertEquals(listOf("tv_premiere"), newItems.map { it.id })
        // HOOKED is not "new", so it lands in In Progress.
        assertEquals(setOf("tv_hooked", "tv_plain", "tv_binge"), inProgress.map { it.id }.toSet())
    }

    @Test
    fun `resume candidates preserve badge priority within the active group`() {
        val items = listOf(
            item(id = "tv_plain", lastInteraction = "2026-10-10T00:00:00Z"),
            item(id = "tv_new", lastInteraction = "2026-01-01T00:00:00Z")
        )
        val byShow = items.associate { candidate ->
            candidate.id to listOf(
                ep(watched = true, airDate = day(-10), watchedDate = day(-1), showId = candidate.id),
                ep(number = 2, watched = false, airDate = day(-2), showId = candidate.id)
            )
        }
        val badges = mapOf("tv_new" to BadgeResult(SmartBadge.NEW))

        val ranked = HomeEligibility.resumeCandidates(items, byShow, badges, now)

        // NEW outranks a plain active title despite far older interaction.
        assertEquals(listOf("tv_new", "tv_plain"), ranked.map { it.id })
    }

    @Test
    fun `resume candidates follow the Mac homeSortPriority order`() {
        // macOS ranks by cwPriority first: PREMIERE (110) outranks a plain active title (80),
        // regardless of watch time; the latest watch only breaks ties inside a band.
        val eps = listOf(
            ep(watched = true, airDate = day(-10), watchedDate = day(-2)),
            ep(number = 2, watched = false, airDate = day(-2))
        )
        val items = listOf(
            item(
                id = "tv_wishlist_premiere",
                state = "Wishlist",
                release = day(-2),
                lastInteraction = "2026-10-11T00:00:00Z"
            ),
            item(id = "tv_1", lastInteraction = "2026-10-01T00:00:00Z")
        )
        val badges = mapOf("tv_wishlist_premiere" to BadgeResult(SmartBadge.PREMIERE))
        val byShow = mapOf("tv_1" to eps)

        val ranked = HomeEligibility.resumeCandidates(items, byShow, badges, now)

        assertEquals(listOf("tv_wishlist_premiere", "tv_1"), ranked.map { it.id })
    }

    @Test
    fun `resume candidates exclude ineligible titles`() {
        val items = listOf(item(state = "Completed"), item(state = "Wishlist"))
        assertTrue(HomeEligibility.resumeCandidates(items, emptyMap(), emptyMap(), now).isEmpty())
    }

    @Test
    fun `resume candidates are capped`() {
        val items = (1..40).map { item(id = "tv_$it") }
        val byShow = (1..40).associate { index ->
            "tv_$index" to listOf(
                ep(watched = true, airDate = day(-10), watchedDate = day(-2), showId = "tv_$index"),
                ep(number = 2, watched = false, airDate = day(-2), showId = "tv_$index")
            )
        }
        assertEquals(20, HomeEligibility.resumeCandidates(items, byShow, emptyMap(), now).size)
    }
}