package com.vara.mediatracker.ui.m3e

import com.vara.mediatracker.ui.detail.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.filled.Info
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.State
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.vara.mediatracker.R
import com.vara.mediatracker.data.TrackingLogic
import com.vara.mediatracker.data.WatchHistoryRecorder
import com.vara.mediatracker.data.api.TMDBCastMember
import com.vara.mediatracker.data.api.TMDBClient
import com.vara.mediatracker.data.api.TMDBSearchItem
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.ReminderOverrideEntity
import com.vara.mediatracker.data.sync.EpisodeEnrichment
import com.vara.mediatracker.data.sync.NotificationScheduler
import com.vara.mediatracker.data.sync.PlannedRelease
import com.vara.mediatracker.data.sync.ReleaseReminderPlanner
import com.vara.mediatracker.data.sync.ReminderOverrides
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.ui.common.rememberHaptics
import com.vara.mediatracker.ui.home.HomeEligibility
import java.time.LocalDate
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The detail screen, in the [M3E] vocabulary: a header, one primary action, and tabs.
 *
 * The screen used to be one column — status, taste, every season, every episode, overview,
 * details — which meant a long scroll to reach anything and no way to say what you came for.
 * Status and taste now live in a popup (they are both "how I feel about this title", and they are
 * set together), and the body is split into sections you switch between: a show has Seasons, Info
 * and Related, a film has Overview and Related.
 *
 * Every control writes through the same path the shipping screen uses: episodes and films through
 * [TrackingLogic], which owns the watched ledger and the state progression that follows from it;
 * status and taste as a DAO update plus the matching cloud push, with status moving the ledger too
 * because it bypasses the toggle.
 */
@Composable
fun M3ERoughDetail(
    item: MediaItemEntity,
    container: AppContainer,
    /** Where the poster that opened this was, when it came from one. See [HeroOrigin]. */
    heroFrom: Rect? = null,
    /** The sheet's rise, 0..1, and the height it is travelling from. See [Title]. */
    sheetRise: State<Float>? = null,
    sheetHeight: Dp = 0.dp,
    onOpenMedia: (MediaItemEntity) -> Unit = {}
) {
    val db = container.database
    // Only UI-bound motion uses the screen scope. User-requested writes launch in appScope so
    // navigating away cannot cancel a Room commit, watch-history write, or cloud push halfway through.
    val uiScope = rememberCoroutineScope()
    val haptics = rememberHaptics()

    val isTv = remember(item.id) { item.type.contains("TV", ignoreCase = true) }
    val showKey = remember(item.id) { MediaIds.tvShowKey(item.id) }

    var live by remember(item.id) { mutableStateOf(item) }
    var season by remember(item.id) { mutableStateOf<Int?>(null) }
    var statusPickerOpen by rememberSaveable(item.id) { mutableStateOf(false) }
    var pickingSeason by rememberSaveable(item.id) { mutableStateOf(false) }
    var tastePickerOpen by rememberSaveable(item.id) { mutableStateOf(false) }
    // The sheet fills in rather than arriving complete: the poster lands, then the title, then the
    // controls, then the content. Only when arriving from a tile — a detail pushed on top of another
    // has nothing to fill in after.
    val reveal = remember(item.id) { Animatable(if (heroFrom == null) 1f else 0f) }
    LaunchedEffect(item.id, heroFrom) {
        if (heroFrom == null) {
            reveal.snapTo(1f)
        } else {
            reveal.snapTo(0f)
            reveal.animateTo(1f, tween(durationMillis = REVEAL_MILLIS, delayMillis = 100))
        }
    }
    var related by remember(item.id) { mutableStateOf(emptyList<TMDBSearchItem>()) }
    var cast by remember(item.id) { mutableStateOf(emptyList<TMDBCastMember>()) }
    var directors by remember(item.id) { mutableStateOf(emptyList<String>()) }
    var creators by remember(item.id) { mutableStateOf(emptyList<String>()) }

    // Reminder state is local to one title, and deliberately not part of `live`: it is not
    // library state, it does not sync, and changing it must not look like editing the title.
    var reminderSheetOpen by rememberSaveable(item.id) { mutableStateOf(false) }
    var collectionsSheetOpen by rememberSaveable(item.id) { mutableStateOf(false) }
    var reminderOverride by remember(item.id) { mutableStateOf<ReminderOverrideEntity?>(null) }
    var nextRelease by remember(item.id) { mutableStateOf<PlannedRelease?>(null) }
    val context = LocalContext.current

    LaunchedEffect(item.id) {
        reminderOverride = runCatching { ReminderOverrides.get(container, item.id) }.getOrNull()
        nextRelease = runCatching { ReleaseReminderPlanner.next(container, item.id) }.getOrNull()
    }

    // Re-read the library's copy, then fill in what TMDB knows. A title added from search is a
    // stub, and one that arrived through sync can be missing its metadata entirely — which is how a
    // title ends up on screen under its own id. Only fields TMDB actually returns are written, so a
    // good local value is never replaced by an empty one.
    LaunchedEffect(item.id) {
        val stored = db.mediaDao().getMediaById(item.id) ?: item
        live = stored

        val tmdbId = MediaIds.tmdbIdOf(item.id)
        if (tmdbId <= 0) return@LaunchedEffect

        val client = container.tmdbClient()
        val details = runCatching {
            if (isTv) client.getTVDetails(tmdbId) else client.getMovieDetails(tmdbId)
        }.getOrNull()?.getOrNull()

        if (details != null) {
            val enriched = stored.copy(
                title = details.title ?: details.name ?: stored.title,
                overview = details.overview?.takeIf { it.isNotBlank() } ?: stored.overview,
                posterUrl = TMDBClient.buildPosterUrl(details.poster_path) ?: stored.posterUrl,
                backdropUrl = TMDBClient.buildBackdropUrl(details.backdrop_path) ?: stored.backdropUrl,
                releaseDate = details.release_date ?: details.first_air_date ?: stored.releaseDate
            )
            if (enriched != stored) {
                db.mediaDao().upsertMedia(enriched)
                live = enriched
            }
        }

        // Episodes are not fetched on open by anything else: they arrive from sync, or from the
        // enrichment worker running later. A show added from search therefore had a Seasons tab
        // with nothing in it.
        //
        // The same TVMaze path the worker uses, so both give the same answer — including the exact
        // air instant, which TMDB's season endpoint does not carry. Only asked for when the show has
        // no episodes here at all: watched state is the user's, and this must never be a refresh.
        if (isTv) {
            val local = runCatching { db.mediaDao().getEpisodesForShow(showKey).first() }
                .getOrDefault(emptyList())
            if (local.isEmpty()) {
                EpisodeEnrichment.enrichShow(db, client, container.tvmaze, live)
            }
        }

        // A show is credited to its creators, a film to its director; TMDB keeps them in
        // different places, which is why the byline under the title reads from both.
        creators = details?.created_by?.mapNotNull { it.name }?.take(2).orEmpty()

        val credits = runCatching {
            if (isTv) client.getTVCredits(tmdbId) else client.getMovieCredits(tmdbId)
        }.getOrNull()?.getOrNull()
        if (credits != null) {
            cast = credits.cast.sortedBy { it.order }.take(15)
            directors = credits.crew
                .filter { it.job == "Director" }
                .mapNotNull { it.name }
                .distinct()
                .take(2)
        }

        related = runCatching {
            if (isTv) client.getTVRecommendations(tmdbId) else client.getMovieRecommendations(tmdbId)
        }.getOrNull()?.getOrNull()?.results
            .orEmpty()
            .filter { it.media_type == "movie" || it.media_type == "tv" }
            .take(12)
    }

    val episodeFlow = remember(item.id) {
        if (isTv) db.mediaDao().getEpisodesForShow(showKey) else flowOf(emptyList())
    }
    val episodes by episodeFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    // The Mac keeps these as durable columns; here the shared watch ledger already has
    // the facts, so they are derived rather than stored twice.
    val historyDao = remember(item.id) { db.watchHistoryDao() }
    val firstWatch by remember(item.id) { historyDao.observeFirstWatch(item.id) }
        .collectAsStateWithLifecycle(initialValue = null)
    val rewatchCount by remember(item.id) { historyDao.observeRewatchCount(item.id) }
        .collectAsStateWithLifecycle(initialValue = 0)
    val ordered = remember(episodes) {
        episodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
    }
    val seasons = remember(ordered) { ordered.map { it.seasonNumber }.distinct().sorted() }
    // The Mac's rule for which season to open on, so both land on the same one.
    val openingSeason = remember(ordered) { openingSeasonFor(ordered) }
    // Falls back if the chosen season has no episodes at all, which can happen when a show is
    // re-fetched underneath it.
    val currentSeason = season?.takeIf { chosen -> seasons.contains(chosen) } ?: openingSeason
    val seasonEpisodes = remember(ordered, currentSeason) {
        ordered.filter { it.seasonNumber == currentSeason }
    }
    val nextEpisode = remember(ordered) { ordered.firstOrNull { !it.isWatched && it.seasonNumber > 0 } }

    // Declared season lengths, so "next episode" stops at a season that is only partly
    // synced instead of jumping ahead to a later one (macOS's nextUnwatchedEpisode).
    var declaredSeasons by remember(item.id) {
        mutableStateOf(emptyList<com.vara.mediatracker.data.model.TVSeasonEntity>())
    }
    LaunchedEffect(item.id, isTv, showKey) {
        declaredSeasons = if (isTv) db.seasonDao().getSeasonsForShow(showKey) else emptyList()
    }
    val nextTrackableEpisode = remember(ordered, declaredSeasons) {
        TrackingLogic.nextUnwatchedEpisode(ordered, declaredSeasons)
    }

    fun setStatus(next: String) {
        val now = TrackingLogic.isoNow()
        val wasCompleted = live.state.equals("Completed", ignoreCase = true)
        val isCompleted = next.equals("Completed", ignoreCase = true)
        val wasRewatching = live.state.equals("Re-watching", ignoreCase = true)
        val isRewatching = next.equals("Re-watching", ignoreCase = true)
        val taste = live.taste
        haptics.toggle()
        live = live.copy(state = next, lastStateChangeDate = now, lastInteractionDate = now)
        container.appScope.launch {
            db.mediaDao().updateState(item.id, next, now)
            container.syncManager().pushMediaUpdate(
                mediaId = item.id,
                type = item.type,
                state = next,
                taste = taste,
                isStateChange = true,
                dateAdded = item.dateAdded
            )

            // The ledger is not the state column, so a status change has to move it too.
            val historyDao = db.watchHistoryDao()
            if (isRewatching && !wasRewatching) {
                // The Mac clears the projection when a rewatch starts, so the second run
                // can be tracked. The cycle carries the reset to the other device; the
                // cleared rows themselves are not pushed.
                db.mediaDao().clearEpisodeProjectionBefore(item.id, now)
                WatchHistoryRecorder.startRewatchCycle(
                    dao = historyDao,
                    mediaId = item.id,
                    kind = if (isTv) WatchHistoryRecorder.KIND_TV else WatchHistoryRecorder.KIND_MOVIE,
                    at = now,
                    // The pass covers the show as it is now; later episodes get their own cycle.
                    scopeEpisodeIds = if (isTv) ordered.map { it.uniqueId } else emptyList()
                )
            } else if (isCompleted && !wasCompleted) {
                if (!isTv) {
                    WatchHistoryRecorder.recordWatch(
                        dao = historyDao,
                        mediaId = item.id,
                        kind = WatchHistoryRecorder.KIND_MOVIE,
                        episodeId = null,
                        watchedAt = now,
                        runtimeMinutes = null
                    )
                }
                WatchHistoryRecorder.completeCycle(historyDao, item.id, now)
            } else if (!isCompleted && wasCompleted) {
                if (!isTv) WatchHistoryRecorder.voidWatch(historyDao, item.id, null, now)
                WatchHistoryRecorder.reopenCycle(historyDao, item.id, now)
            }
        }
    }

    fun setTaste(next: String) {
        val now = TrackingLogic.isoNow()
        val state = live.state
        haptics.toggle()
        live = live.copy(taste = next, lastInteractionDate = now)
        container.appScope.launch {
            db.mediaDao().updateTaste(item.id, next, now)
            container.syncManager().pushMediaUpdate(
                mediaId = item.id,
                type = item.type,
                state = state,
                taste = next,
                // A taste change is not a state change; claiming otherwise would advance
                // last_state_change_date in the cloud.
                isStateChange = false,
                dateAdded = item.dateAdded
            )
        }
    }

    fun setEpisodeWatched(episode: EpisodeEntity, watched: Boolean) {
        haptics.tap()
        container.appScope.launch {
            TrackingLogic.markEpisodeWatched(container, episode, watched) { updated ->
                // TrackingLogic invokes this from IO. Only the screen refresh is cancellable; the
                // episode, history, state progression, and cloud writes belong to appScope.
                uiScope.launch { live = updated }
            }
        }
    }

    fun setSeasonWatched(watched: Boolean) {
        if (seasonEpisodes.isEmpty()) return
        haptics.toggle()
        container.appScope.launch {
            TrackingLogic.markSeasonWatched(
                container = container,
                showId = showKey,
                currentSeason,
                seasonEpisodes,
                watched
            ) { updated -> uiScope.launch { live = updated } }
        }
    }

    fun toggleMovie() {
        val movie = live
        haptics.toggle()
        container.appScope.launch {
            TrackingLogic.toggleMovieWatched(container, movie) { updated ->
                uiScope.launch { live = updated }
            }
        }
    }

    /**
     * Writes one reminder override, then replans the whole reminder set. Replanning globally is
     * cheap (it is a read plus WorkManager enqueues) and is the only way a paused/snoozed title
     * actually loses its already-scheduled job.
     */
    fun applyReminder(block: (ReminderOverrideEntity) -> ReminderOverrideEntity) {
        val current = reminderOverride ?: ReminderOverrideEntity(item.id)
        val updated = block(current)
        haptics.tap()
        container.appScope.launch {
            ReminderOverrides.save(container, updated)
            withContext(Dispatchers.Main) { reminderOverride = updated }
            val next = runCatching {
                ReleaseReminderPlanner.next(container, item.id)
            }.getOrNull()
            withContext(Dispatchers.Main) { nextRelease = next }
            runCatching {
                NotificationScheduler.syncAll(
                    context.applicationContext,
                    ReleaseReminderPlanner.plan(container)
                )
            }
        }
    }

    /**
     * Snooze is not just an override: the planner ignores past releases, so the original trigger
     * has to be re-posted by a one-shot job after the release date has passed.
     */
    fun snoozeReminder(days: Int) {
        val release = nextRelease ?: return
        val current = reminderOverride ?: ReminderOverrideEntity(item.id)
        val updated = current.copy(
            snoozedUntilMillis = System.currentTimeMillis() +
                java.util.concurrent.TimeUnit.DAYS.toMillis(days.toLong())
        )
        haptics.tap()
        container.appScope.launch {
            ReminderOverrides.save(container, updated)
            withContext(Dispatchers.Main) { reminderOverride = updated }
            NotificationScheduler.snooze(
                context = context.applicationContext,
                title = release.title,
                subtitle = release.subtitle,
                mediaId = item.id,
                releaseKey = release.key,
                days = days
            )
            val next = runCatching {
                ReleaseReminderPlanner.next(container, item.id)
            }.getOrNull()
            withContext(Dispatchers.Main) { nextRelease = next }
            runCatching {
                NotificationScheduler.syncAll(
                    context.applicationContext,
                    ReleaseReminderPlanner.plan(container)
                )
            }
        }
    }

    /** A related title opens if it is already in the library, and is added first if it is not. */
    fun openRelated(result: TMDBSearchItem) {
        val isMovie = result.media_type == "movie"
        val mediaId = (if (isMovie) "movie_" else "tv_") + result.id
        container.appScope.launch {
            val existing = db.mediaDao().getMediaById(mediaId)
            if (existing != null) {
                withContext(Dispatchers.Main) { onOpenMedia(existing) }
                return@launch
            }
            val title = result.title ?: result.name ?: return@launch
            val added = MediaItemEntity(
                id = mediaId,
                title = title,
                overview = result.overview.orEmpty(),
                posterUrl = TMDBClient.buildPosterUrl(result.poster_path),
                backdropUrl = TMDBClient.buildBackdropUrl(result.backdrop_path),
                releaseDate = result.release_date ?: result.first_air_date,
                type = if (isMovie) "Movie" else "TV",
                state = "Wishlist",
                dateAdded = TrackingLogic.isoNow()
            )
            db.mediaDao().upsertMedia(added)
            container.syncManager().pushMediaUpdate(
                mediaId = added.id,
                type = added.type,
                state = added.state,
                taste = added.taste,
                isStateChange = false,
                dateAdded = added.dateAdded
            )
            withContext(Dispatchers.Main) { onOpenMedia(added) }
        }
    }

    val sections = remember(isTv) {
        if (isTv) {
            listOf(DetailSection.Seasons, DetailSection.Info, DetailSection.Related)
        } else {
            listOf(DetailSection.Overview, DetailSection.Related)
        }
    }

    // Swipe between the sections, the same way the Hub's tabs move. They are peers, so moving
    // sideways is what the hand expects, and the chips stay as the labels for where you are. The
    // pager state is saveable, so leaving for another title and coming back keeps the section.
    val pagerState = rememberPagerState(pageCount = { sections.size })

    // The Mac's palette, which is what makes this screen feel like *this* title rather than the
    // app. Per field: the muted tone is the better wash but is absent on the rows an older Mac path
    // wrote, so it falls back to the primary rather than to nothing.
    val rawAccent = themeColor(live.themeColorHex)
    // Adjusted for the scheme, the way the Mac adjusts it: the same poster reads differently on a
    // white page and a black one, and a colour lifted from artwork is usually neither vivid enough
    // for dark nor deep enough for light to carry text on its own.
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accentColor = rawAccent?.let { highContrastAccent(it, isDark) }

    // The poster's colour becomes the screen's accent, rather than a decoration on top of the
    // palette's. Everything that reads `M3EColor.accent()` — the eyebrow, the selected chips, the
    // progress figures, the primary action — is this colour, so the detail is themed *by* the title
    // instead of merely tinted near it. Falls back to the app palette when the Mac has no colour.
    val baseScheme = MaterialTheme.colorScheme
    val detailScheme = if (accentColor == null) {
        baseScheme
    } else {
        baseScheme.copy(
            primary = accentColor,
            onPrimary = if (accentColor.luminance() > 0.5f) Color.Black else Color.White,
            primaryContainer = accentColor.copy(alpha = 0.22f),
            // The page itself leans towards the title: a tenth of the poster's colour mixed into
            // the palette's background. Enough to read as "this title", not enough to fight the
            // user's chosen palette.
            // The page tint uses the *raw* colour — a background is not text — and takes more of it
            // on a dark page, where a little colour disappears into the black.
            background = mix(rawAccent, baseScheme.background, if (isDark) 0.14f else 0.10f)
        )
    }

    // The header stays put and only what is under the tabs slides. A pager carrying the whole page
    // moved the title, the poster and the controls sideways with it, which is not what a tab means:
    // the section changes, not the title.
    // Nothing to mark yet is not the same as nothing left to watch. A show whose next episode has
    // not aired, and a film that has not come out, both used to read "Everything watched" and grey
    // out — wrong twice over, because nothing is watched and there is nothing you could mark. A date
    // is the honest thing to put in its place.
    //
    // The test is the resolved instant, not the bare air date: a date parses to midnight, so today's
    // episode would read as already aired and offer to be marked.
    //
    // Declared here rather than inside the action because the compact bar shows the same answer in
    // miniature, and two copies of this rule would eventually disagree.
    // The poster's grow, hoisted out of the tab it is drawn in.
    //
    // It lived inside `Title`, which now sits in each tab's scroller — so scrolling it out of view or
    // switching tabs disposed it, and `remember` came back empty and replayed the whole animation.
    // The poster grew again every time you looked at it. Hoisted, it plays once, when the screen
    // opens, and never again.
    val heroGrow = remember { Animatable(if (heroFrom == null) 1f else 0f) }
    val heroPlayed = remember { mutableStateOf(false) }

    val now = Date()
    val nextEpisodeBlocked = nextTrackableEpisode == null &&
        ordered.any { !it.isWatched && it.seasonNumber > 0 }
    val upcoming = nextEpisode
        ?.takeIf { !nextEpisodeBlocked }
        ?.takeIf { HomeEligibility.episodeInstant(live, it)?.after(now) == true }
    val upcomingAt = upcoming?.let { HomeEligibility.episodeInstant(live, it) }
    val unreleased = isoDay(live.releaseDate)?.takeIf {
        it.isAfter(LocalDate.now()) && !live.state.equals("Completed", ignoreCase = true)
    }

    // The top section folds to a title row as you read, and the fold is safe here for one reason:
    // the header is *outside* the scroller. Its height cannot change the scroll offset that drives
    // it, so there is no loop to oscillate against — which is what every version inside a list did.
    //
    // The fold consumes the scroll while it runs, so the section closes first and the content only
    // starts moving once it has. Two motions at once is what reads as broken.
    var collapse by remember { mutableFloatStateOf(0f) }
    var expandedHeight by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val collapsePx = remember(density) { with(density) { COLLAPSE_DISTANCE.toPx() } }
    val collapseConnection = remember(collapsePx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                if (delta == 0f) return Offset.Zero
                val next = (collapse - delta / collapsePx).coerceIn(0f, 1f)
                val used = (next - collapse) * collapsePx
                collapse = next
                return Offset(0f, used)
            }

            // Releasing halfway is not a state the header has.
            //
            // It is a section or a title row, never a bit of both — so on release the fold finishes
            // the way it was already going. Nearest end wins, which is what makes it feel magnetic
            // rather than sticky: past halfway it commits, short of it it lets go. The fling is
            // consumed while it snaps, so the list does not also move under the animation.
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (collapse <= 0f || collapse >= 1f) return Velocity.Zero
                animate(
                    initialValue = collapse,
                    targetValue = if (collapse >= 0.5f) 1f else 0f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                ) { value, _ -> collapse = value }
                return available
            }
        }
    }

    MaterialTheme(colorScheme = detailScheme) {
    Box(modifier = Modifier.fillMaxSize().background(M3EColor.page())) {
    DetailHeroBackdrop(
        item = live,
        accent = accentColor ?: MaterialTheme.colorScheme.primary,
        collapse = collapse
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // Fixed and shared. A header that scrolls would have to live in each tab's scroller, and
        // each tab scrolls on its own — so swiping between them would move the top, because there
        // would be no single top to move. It folds instead, which it can do from here.
        val byline = when {
            isTv && creators.isNotEmpty() -> stringResource(
                R.string.detail_created_by,
                creators.joinToString(", ")
            )
            !isTv && directors.isNotEmpty() -> stringResource(
                R.string.detail_directed_by,
                directors.joinToString(", ")
            )
            else -> null
        }
        DetailHeader(
            item = live,
            byline = byline,
            isTv = isTv,
            heroFrom = heroFrom,
            reveal = reveal,
            heroGrow = heroGrow,
            heroPlayed = heroPlayed,
            sheetRise = sheetRise,
            sheetHeight = sheetHeight,
            reminderOverride = reminderOverride,
            upcoming = upcoming,
            upcomingAt = upcomingAt,
            showUnreleased = unreleased != null,
            nextEpisode = nextTrackableEpisode,
            nextEpisodeBlocked = nextEpisodeBlocked,
            sections = sections,
            pagerState = pagerState,
            collapse = collapse,
            expandedHeight = expandedHeight,
            onExpandedHeight = { expandedHeight = it },
            density = density,
            collapseConnection = collapseConnection,
            scope = uiScope,
            onOpenStatus = { statusPickerOpen = true },
            onOpenTaste = { tastePickerOpen = true },
            onOpenReminder = { reminderSheetOpen = true },
            onOpenCollections = { collectionsSheetOpen = true },
            onToggleMovie = { toggleMovie() },
            onEpisodeWatched = { setEpisodeWatched(it, true) }
        )

        // Only this slides. The top section above it is fixed and shared, which is what keeps the
        // top from moving when the tabs change — each tab scrolls on its own, so a header inside one
        // would be a different header in each.
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .graphicsLayer { alpha = revealStage(reveal.value, 0.5f, 1f) }
        ) { page ->
            val section = sections.getOrElse(page) { sections.first() }
            // A LazyColumn, not a grid.
            //
            // The grid's `stickyHeader` exists and compiles and does not pin — chips, headings and
            // the bar all scrolled away with the content. A column's sticky headers are the
            // well-trodden path, and everything here was already full-width except the Related
            // posters, which are now rows of three built where they are used.
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = M3ESpacing.page)
                    .nestedScroll(collapseConnection),
                verticalArrangement = Arrangement.spacedBy(M3ESpacing.cardGap)
            ) {
                // The bar carries the name from the start, and that is deliberate.
                //
                // Gating its height on "the section has scrolled away" shook the screen — the bar
                // growing from nothing moved the content, which brought the section back, which
                // shrank the bar again. Gating only its alpha left the space reserved and empty,
                // which is a blank strip above the poster. Showing the name in it is the one version
                // that is neither: no layout change, and nothing empty.
        when (section) {
            DetailSection.Seasons -> detailSeasons(
                seasons = seasons,
                currentSeason = currentSeason,
                seasonEpisodes = seasonEpisodes,
                onPickSeason = {
                    haptics.tap()
                    pickingSeason = true
                },
                onSeasonWatched = { setSeasonWatched(it) },
                onEpisodeWatched = { episode, watched -> setEpisodeWatched(episode, watched) }
            )
            DetailSection.Info, DetailSection.Overview -> detailInfo(
                item = live,
                ordered = ordered,
                cast = cast,
                firstWatch = firstWatch,
                rewatchCount = rewatchCount
            )
            DetailSection.Related -> detailRelated(
                related = related,
                onOpenRelated = { openRelated(it) }
            )
        }

        // Clears the floating navigation bar: at 48 the last row sat underneath it.
        item { Spacer(Modifier.height(LocalNavClearance.current)) }
            }
        }
    }
    }
    }

    if (pickingSeason) {
        // The shared picker, so all three dialogs are the same shape by construction. It had its own
        // layout before, and that is exactly how two dialogs that look alike drift apart.
        ChoicePicker(
            title = stringResource(R.string.detail_season),
            // The numbers alone. The title says "Season", so repeating it in every cell is what made
            // them wide enough to truncate at "Season 10".
            options = seasons.map { it.toString() },
            selected = currentSeason.toString(),
            tintFor = { M3EColor.accent() },
            onSelect = { label ->
                label.toIntOrNull()?.let {
                    // The dialog closes on the tap, so the confirmation has to be felt rather than
                    // seen — there is no moment afterwards in which to show anything.
                    haptics.toggle()
                    season = it
                }
            },
            onDismiss = { pickingSeason = false },
            columns = 5
        )
    }

    if (statusPickerOpen) {
        val progress = remember(ordered, isTv, live.state) {
            if (isTv) {
                if (ordered.isEmpty()) 0.0
                else ordered.count { it.isWatched }.toDouble() / ordered.size.toDouble()
            } else if (live.state.equals("Completed", true)) {
                1.0
            } else {
                0.0
            }
        }
        ChoicePicker(
            title = stringResource(R.string.detail_status),
            options = availableStatuses(progress),
            selected = live.state,
            tintFor = { statusTint(it) },
            onSelect = { if (!it.equals(live.state, true)) setStatus(it) },
            onDismiss = { statusPickerOpen = false }
        )
    }

    if (tastePickerOpen) {
        ChoicePicker(
            title = stringResource(R.string.detail_taste),
            options = listOf("None", "Dislike", "Like", "Love"),
            selected = live.taste,
            tintFor = { tasteTint(it) },
            onSelect = { if (!it.equals(live.taste, true)) setTaste(it) },
            onDismiss = { tastePickerOpen = false }
        )
    }

    if (collectionsSheetOpen) {
        CollectionPickerSheet(
            container = container,
            mediaId = item.id,
            onDismiss = { collectionsSheetOpen = false }
        )
    }

    if (reminderSheetOpen) {
        ReminderSheet(
            isTv = isTv,
            override = reminderOverride,
            nextRelease = nextRelease,
            nowMillis = System.currentTimeMillis(),
            onDismiss = { reminderSheetOpen = false },
            onPausedChange = { paused ->
                applyReminder { it.copy(paused = paused) }
            },
            onSnooze = { days -> snoozeReminder(days) },
            onSkip = {
                nextRelease?.let { release ->
                    applyReminder {
                        it.copy(
                            skippedReleaseKeys = (it.skippedReleaseKeys + release.key).distinct()
                        )
                    }
                }
            },
            onReset = {
                applyReminder {
                    it.copy(
                        paused = false,
                        snoozedUntilMillis = null,
                        skippedReleaseKeys = emptyList()
                    )
                }
            }
        )
    }
}

@Composable
private fun DetailHeroBackdrop(
    item: MediaItemEntity,
    accent: Color,
    collapse: Float
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(250.dp)
            .graphicsLayer { alpha = 1f - collapse }
    ) {
        if (!item.backdropUrl.isNullOrBlank()) {
            AsyncImage(
                model = item.backdropUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(accent.copy(alpha = 0.55f), M3EColor.page())
                        )
                    )
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.10f),
                            Color.Transparent,
                            M3EColor.page()
                        )
                    )
                )
        )
    }
}

internal fun episodeCheckboxContentDescription(
    seasonNumber: Int,
    episodeNumber: Int,
    name: String
): String = "Season $seasonNumber, Episode $episodeNumber, ${name.ifBlank { "Episode $episodeNumber" }}"
