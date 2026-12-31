package com.vara.mediatracker.ui.home

import com.vara.mediatracker.data.badge.BadgeResult
import com.vara.mediatracker.data.badge.SmartBadge
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.TVSeasonEntity
import com.vara.mediatracker.data.TrackingLogic
import com.vara.mediatracker.data.model.Taste
import com.vara.mediatracker.util.AirTimeResolver
import com.vara.mediatracker.util.WireTime
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Home section membership, ported from the macOS app.
 *
 * The rules live here as pure functions rather than inside a composable because they
 * are the part of Home that has to be right: they decide what the user sees and, more
 * importantly, what they *don't* see. Mirrors `HomeCategoryProcessor.isHomeEligible`,
 * `homeSortPriority`, and the Coming Soon filter.
 *
 * Continue Watching is evaluated against a `now: Date` and elapsed-time windows, not
 * whole calendar days. The earlier date-string version put a title premiering exactly
 * five days ago in Continue Watching where macOS had already dropped it.
 */
object HomeEligibility {

    /** States that never belong on Home regardless of badges. */
    private val EXCLUDED_STATES = setOf("completed", "dropped", "on hold")

    /** States that mean the user is part-way through. */
    private val ACTIVE_STATES = setOf("active", "re-watching", "in progress")

    private const val DAY_MS = 86_400_000L
    private const val NEW_DROP_WINDOW_DAYS = 5.0
    private const val ACTIVE_WATCH_WINDOW_DAYS = 30.0

    /**
     * Badges that mean "this just happened".
     *
     * Deliberately narrower than macOS's `radarBadges`, which also contains FINALE and
     * HOOKED. Neither of those is new — FINALE says a season is ending and HOOKED says
     * binge behaviour — so they belong in In Progress, not New.
     */
    val NEW_BADGES: Set<SmartBadge> = setOf(
        SmartBadge.NEW,
        SmartBadge.PREMIERE,
        SmartBadge.BINGE_DROP
    )

    /**
     * The Mac's `SmartBadge.radarBadges`, which is what its `isHomeEligible` treats as a
     * "new drop" (FINALE and HOOKED included). Kept separate from [NEW_BADGES], the
     * narrower "new" grouping the UI splits rails with.
     */
    val RADAR_BADGES: Set<SmartBadge> = setOf(
        SmartBadge.NEW,
        SmartBadge.BINGE_DROP,
        SmartBadge.PREMIERE,
        SmartBadge.FINALE,
        SmartBadge.HOOKED
    )

    /**
     * Sort weights inside Continue Watching, matching `homeSortPriority`:
     * time-sensitive first, then anything actively in progress.
     */
    fun cwPriority(item: MediaItemEntity, badge: SmartBadge?, hasWatched: Boolean): Int = when (badge) {
        SmartBadge.PREMIERE -> 110
        SmartBadge.NEW -> 100
        SmartBadge.FINALE -> 95
        SmartBadge.BINGE_DROP -> 90
        SmartBadge.HOOKED -> 85
        else -> if (item.state.lowercase() in ACTIVE_STATES || hasWatched) 80 else 0
    }

    /** The per-title state macOS keeps denormalized on `MediaItem`/`TVShowDetails`. */
    data class ShowState(
        val isTv: Boolean,
        val cachedNextAiringDate: Date?,
        val storedIsUpcoming: Boolean,
        val remainingEpisodesCount: Int,
        val storedProgress: Double,
        val latestWatchDate: Date?
    )

    /**
     * Rebuilds macOS's denormalized badge/eligibility inputs from the episode rows:
     * `cachedNextAiringDate`, `storedIsUpcoming`, `remainingEpisodesCount`,
     * `storedProgress`, and the latest watch date.
     */
    fun showState(
        item: MediaItemEntity,
        episodes: List<EpisodeEntity>,
        now: Date,
        declared: List<TVSeasonEntity> = emptyList()
    ): ShowState {
        val isTv = item.type.contains("TV", ignoreCase = true)
        val release = parseDay(item.releaseDate)

        if (!isTv) {
            // Movies: macOS sets cachedNextAiringDate = releaseDate.
            return ShowState(
                isTv = false,
                cachedNextAiringDate = release,
                storedIsUpcoming = release?.after(now) == true,
                remainingEpisodesCount = 0,
                storedProgress = 0.0,
                // macOS uses the movie's own interaction date as its watch date. It is
                // an instant, not a calendar day: truncating it moved the 30-day
                // boundary by up to 24 hours.
                latestWatchDate = latestWatchDate(item, emptyList())
            )
        }

        val sorted = episodes.filter { it.seasonNumber > 0 }.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
        val watchedCount = sorted.count { it.isWatched }
        val aired = sorted.count { ep -> epInstant(ep, item)?.let { !it.after(now) } == true }
        val remaining = maxOf(0, aired - watchedCount)
        // Same denominator as macOS calculateProgress: max(declared, rows) per season.
        val progress = TrackingLogic.showProgress(sorted, declared, item.language).fraction

        // macOS: firstUnwatched.airDateAsDate ?? tv.nextEpisodeDate.
        val firstUnwatchedAir = sorted.firstOrNull { !it.isWatched }?.let { epInstant(it, item) }
        val cached = firstUnwatchedAir ?: storedInstant(item)

        return ShowState(
            isTv = true,
            cachedNextAiringDate = cached,
            storedIsUpcoming = (cached ?: release)?.after(now) == true,
            remainingEpisodesCount = remaining,
            storedProgress = progress,
            latestWatchDate = latestWatchDate(item, sorted)
        )
    }

    /**
     * The latest actual watch instant, mirroring macOS `WatchActivityResolver`.
     *
     * A TV show must have watched episodes; a recent state edit is not evidence that
     * anything was watched. Movies have no episode rows, so macOS deliberately uses
     * their interaction date here.
     */
    fun latestWatchDate(item: MediaItemEntity, episodes: List<EpisodeEntity>): Date? =
        if (item.type.contains("TV", ignoreCase = true)) {
            episodes
                .filter { it.isWatched }
                .mapNotNull { parseTimestamp(it.watchedDate) }
                .maxByOrNull { it.time }
        } else {
            parseTimestamp(item.lastInteractionDate)
        }

    /** The same value for every title on Home, built once for ranking. */
    fun latestWatchDates(
        items: List<MediaItemEntity>,
        episodesByShow: Map<String, List<EpisodeEntity>>
    ): Map<String, Date> = items.mapNotNull { item ->
        val episodes = if (item.type.contains("TV", ignoreCase = true)) {
            episodesByShow[MediaIds.tvShowKey(item.id)].orEmpty()
        } else {
            emptyList()
        }
        latestWatchDate(item, episodes)?.let { item.id to it }
    }.toMap()

    /**
     * Continue Watching membership, port of macOS `isHomeEligible`. Uses elapsed-time
     * windows (`now: Date`), not calendar-day counts.
     */
    fun isContinueWatchingCandidate(
        item: MediaItemEntity,
        badge: SmartBadge?,
        episodes: List<EpisodeEntity> = emptyList(),
        now: Date = Date(),
        declared: List<TVSeasonEntity> = emptyList()
    ): Boolean = isHomeEligible(item, badge, showState(item, episodes, now, declared), now)

    private fun isHomeEligible(
        item: MediaItemEntity,
        badge: SmartBadge?,
        st: ShowState,
        now: Date
    ): Boolean {
        if (item.isSoftDeleted) return false
        val state = item.state.lowercase()
        if (state in EXCLUDED_STATES) return false

        // Upcoming titles only stay on Home for 5 days after the airing they point at.
        if (st.storedIsUpcoming) {
            val airDate = st.cachedNextAiringDate ?: parseDay(item.releaseDate) ?: return false
            if (airDate.after(now)) return false
            val daysSinceAir = (now.time - airDate.time).toDouble() / DAY_MS
            if (daysSinceAir > NEW_DROP_WINDOW_DAYS) return false
        }

        // Caught up with something still to air: a Coming Soon concern, not resumable.
        val isCaughtUp = st.remainingEpisodesCount == 0 && st.storedProgress > 0.0
        val nextAir = st.cachedNextAiringDate
        if (isCaughtUp && nextAir != null && nextAir.after(now) && st.isTv) return false

        if (badge in RADAR_BADGES) {
            // A never-started watchlist title only earns a slot if it just dropped.
            if (state == "wishlist" && st.storedProgress == 0.0) {
                val release = parseDay(item.releaseDate)
                val anchor = if (st.isTv && release != null && !release.after(now)) {
                    release
                } else {
                    st.cachedNextAiringDate ?: release
                } ?: return false
                val daysSinceRelease = (now.time - anchor.time).toDouble() / DAY_MS
                if (daysSinceRelease < 0.0 || daysSinceRelease > NEW_DROP_WINDOW_DAYS) return false
            }
            return true
        }

        val isActive = state in ACTIVE_STATES || st.storedProgress > 0.0
        if (isActive) {
            // An explicitly-active title with no watched episodes must have recent
            // activity, otherwise a stale "Active" flag keeps it on Home forever.
            if (state in ACTIVE_STATES && st.storedProgress == 0.0) {
                val latest = st.latestWatchDate ?: return false
                if (latest.time < now.time - (ACTIVE_WATCH_WINDOW_DAYS * DAY_MS).toLong()) return false
            }
            return true
        }
        return false
    }

    /**
     * Coming Soon, matching macOS exactly:
     * `airDate > now && state != completed`, soonest first.
     *
     * For a film the air date is its release date. For a show it is the next episode
     * that has not aired yet — macOS gets this from TVMaze's `nextepisode`, which
     * ignores watched state, so a show with a backlog and an unaired episode still
     * counts as upcoming.
     */
    fun isComingSoon(
        item: MediaItemEntity,
        nextUnairedAirDate: String?,
        today: String
    ): Boolean {
        if (item.isSoftDeleted) return false
        if (item.state.equals("Completed", ignoreCase = true)) return false
        if (item.state.equals("Dropped", ignoreCase = true)) return false
        if (Taste.isDislike(item.taste)) return false
        val air = nextUnairedAirDate ?: return false
        return air > today
    }

    /**
     * When a title should appear in Coming Soon, or null if it has nothing upcoming.
     *
     * Uses the same first-unwatched anchor as macOS `cachedNextAiringDate`. If that anchor
     * exists but already aired (a backlog show like Matlock with S2 unwatched and S3 next
     * month), the show is resumable, not upcoming — it must NOT fall through to a future
     * season date. Season dates are only a fallback when no episode row carries an airing.
     */
    fun comingSoonInstant(
        item: MediaItemEntity,
        episodes: List<EpisodeEntity>,
        seasonAirDates: List<Date> = emptyList(),
        now: Date = Date()
    ): Date? {
        val direct = nextAiringInstant(item, episodes, now)
        if (direct != null) return direct.takeIf { it.after(now) }
        return seasonAirDates.filter { it.after(now) }.minByOrNull { it.time }
    }

    /**
     * Port of macOS `cachedNextAiringDate` (MediaItem+Sync.swift:233):
     * the air date of the FIRST UNWATCHED episode, falling back to the next
     * unaired one only when that episode has no air date.
     */
    fun nextAiringDate(episodes: List<EpisodeEntity>, today: String): String? {
        val ordered = episodes.filter { it.seasonNumber > 0 }.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
        val firstUnwatchedAir = ordered.firstOrNull { !it.isWatched }?.airDate?.take(10)
        if (firstUnwatchedAir != null) return firstUnwatchedAir
        return ordered.asSequence()
            .mapNotNull { it.airDate?.take(10) }
            .filter { it > today }
            .minOrNull()
    }

    /** Whether the show has any aired-but-unwatched episode to resume. */
    fun hasUnwatchedAired(episodes: List<EpisodeEntity>, today: String): Boolean =
        episodes.any { it.seasonNumber > 0 && !it.isWatched && (it.airDate?.take(10)?.let { d -> d <= today } ?: false) }

    /**
     * The episode [nextAiringDate] points at, so callers can use its TVMaze `airstamp`
     * and airtime for an exact countdown.
     */
    fun nextAiringEpisode(episodes: List<EpisodeEntity>, today: String): EpisodeEntity? {
        val ordered = episodes.filter { it.seasonNumber > 0 }.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
        ordered.firstOrNull { !it.isWatched }?.let { return it }
        return ordered.asSequence()
            .filter { (it.airDate?.take(10) ?: "") > today }
            .minByOrNull { it.airDate ?: "" }
    }

    /**
     * Rule-based instant of the title's next drop: the first unwatched episode's resolved
     * instant, else the soonest future unwatched one; movies use their release date.
     *
     * The fallback deliberately ignores watched and already-aired rows. Without both filters,
     * an undated next episode could make Coming Soon point at a watched episode in the past.
     *
     * This is what Coming Soon compares against, so a Marvel premiere at 9 PM ET on the
     * 13th correctly counts as upcoming in IST (where it lands on the 14th) instead of
     * being judged by its raw US air date.
     */
    fun nextAiringInstant(item: MediaItemEntity, episodes: List<EpisodeEntity>): Date? =
        nextAiringInstant(item, episodes, Date())

    fun nextAiringInstant(
        item: MediaItemEntity,
        episodes: List<EpisodeEntity>,
        now: Date
    ): Date? {
        if (!item.type.contains("TV", ignoreCase = true)) return parseDay(item.releaseDate)
        val ordered = episodes.filter { it.seasonNumber > 0 }.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
        ordered.firstOrNull { !it.isWatched }?.let { epInstant(it, item) }?.let { return it }
        return ordered.asSequence()
            .filter { !it.isWatched }
            .mapNotNull { ep -> epInstant(ep, item)?.takeIf { it.after(now) } }
            .minOrNull()
            // Caught-up shows have no unwatched row to carry the date. TVMaze still
            // stores the real next airing on the title, and macOS falls back to it.
            ?: storedInstant(item)
    }

    /**
     * A single episode's resolved instant.
     *
     * Public because the release radar and the Home rails both need to ask "when does *this*
     * episode land" without re-implementing the streaming rules.
     */
    fun episodeInstant(item: MediaItemEntity, episode: EpisodeEntity): Date? = epInstant(episode, item)

    /** Coming Soon evaluated against a resolved [instant]. */
    fun isComingSoonAt(item: MediaItemEntity, instant: Date?, now: Date): Boolean {
        if (item.isSoftDeleted) return false
        if (item.state.equals("Completed", ignoreCase = true)) return false
        if (item.state.equals("Dropped", ignoreCase = true)) return false
        if (Taste.isDislike(item.taste)) return false
        return instant != null && instant.after(now)
    }

    /** Everything Continue Watching should offer as a resume action, soonest-to-prioritised. */
    fun resumeCandidates(
        items: List<MediaItemEntity>,
        episodesByShow: Map<String, List<EpisodeEntity>>,
        badges: Map<String, BadgeResult?>,
        now: Date = Date(),
        limit: Int = 20,
        seasonsByShow: Map<String, List<TVSeasonEntity>> = emptyMap()
    ): List<MediaItemEntity> {
        val candidates = items.filter { item ->
            val key = if (item.type.contains("TV", ignoreCase = true)) MediaIds.tvShowKey(item.id) else null
            val eps = key?.let { episodesByShow[it] }.orEmpty()
            val declared = key?.let { seasonsByShow[it] }.orEmpty()
            isContinueWatchingCandidate(item, badges[item.id]?.badge, eps, now, declared)
        }
        // Mac homeSortPriority order: recent-badge weight first (PREMIERE 110 ... HOOKED 85),
        // then any actively-watched title at 80, then latest real watch, then id.
        val watchDates = latestWatchDates(candidates, episodesByShow)
        return candidates.sortedWith(
            compareByDescending<MediaItemEntity> { item ->
                val key = if (item.type.contains("TV", ignoreCase = true)) MediaIds.tvShowKey(item.id) else null
                val hasWatched = key?.let { episodesByShow[it] }.orEmpty().any { it.isWatched }
                cwPriority(item, badges[item.id]?.badge, hasWatched)
            }
                .thenByDescending { watchDates[it.id]?.time ?: Long.MIN_VALUE }
                .thenBy { it.id }
        ).take(limit)
    }

    /** New and In Progress are the two halves of Continue Watching. */
    fun splitNewAndInProgress(
        resume: List<MediaItemEntity>,
        badges: Map<String, BadgeResult?>
    ): Pair<List<MediaItemEntity>, List<MediaItemEntity>> {
        val (newItems, rest) = resume.partition { badges[it.id]?.badge in NEW_BADGES }
        return newItems to rest
    }

    // ---- instant helpers ----

    private fun epInstant(ep: EpisodeEntity, item: MediaItemEntity): Date? =
        AirTimeResolver.resolveAirInstant(
            dateString = ep.airDate?.take(10),
            time = ep.airTime,
            airstamp = ep.airstamp,
            timezone = item.timezone,
            serviceName = AirTimeResolver.serviceHint(item.network, item.studios, item.genres)
        )

    private fun storedInstant(item: MediaItemEntity): Date? =
        item.nextAiringInstant?.takeIf { it.isNotBlank() }?.let { iso ->
            AirTimeResolver.resolveAirInstant(
                dateString = iso.take(10),
                airstamp = iso,
                timezone = item.timezone,
                serviceName = AirTimeResolver.serviceHint(item.network, item.studios, item.genres)
            )
        }

    private fun parseDay(dateStr: String?): Date? {
        if (dateStr.isNullOrBlank() || dateStr.length < 10) return null
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateStr.take(10))
        }.getOrNull()
    }

    /** Full ISO instant, with a date-only fallback for rows written before wire stamps. */
    private fun parseTimestamp(dateStr: String?): Date? =
        WireTime.parseExact(dateStr) ?: parseDay(dateStr)

    /**
     * Human label for how far off a title's next drop is: "READY" (past), "AIRING TODAY"
     * (<24h), "1 day left", or "N days left". Null when there is no resolvable instant.
     *
     * TV uses the next unwatched episode's resolved drop instant; movies use their
     * release date through the same streaming rules, so both behave identically.
     */
    fun daysLeftLabel(
        item: MediaItemEntity,
        nextEpisode: EpisodeEntity?,
        networkMap: Map<String, String>
    ): String? {
        val serviceName = AirTimeResolver.serviceHint(
            networkMap[item.id] ?: item.network, item.studios, item.genres
        )
        val isTv = item.type.contains("TV", ignoreCase = true)
        val instant = if (isTv) {
            nextEpisode?.let {
                AirTimeResolver.resolveAirInstant(
                    dateString = it.airDate?.take(10),
                    time = it.airTime,
                    airstamp = it.airstamp,
                    timezone = item.timezone,
                    serviceName = serviceName
                )
            }
        } else {
            AirTimeResolver.resolveAirInstant(dateString = item.releaseDate?.take(10), serviceName = serviceName)
        } ?: return null

        val hours = (instant.time - System.currentTimeMillis()) / 3_600_000.0
        return when {
            hours < 0 -> "READY"
            hours < 24 -> "AIRING TODAY"
            hours < 48 -> "1 day left"
            else -> "${(hours / 24).toInt()} days left"
        }
    }
}
