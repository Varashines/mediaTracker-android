package com.vara.mediatracker.ui.reel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.DpOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.vara.mediatracker.data.TrackingLogic
import com.vara.mediatracker.data.WatchHistoryRecorder
import com.vara.mediatracker.data.api.TMDBCastMember
import com.vara.mediatracker.data.api.TMDBClient
import com.vara.mediatracker.data.api.TMDBSearchItem
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.ReminderOverrideEntity
import com.vara.mediatracker.data.model.Taste
import com.vara.mediatracker.data.model.TVSeasonEntity
import com.vara.mediatracker.data.badge.SmartBadge
import com.vara.mediatracker.data.sync.PlannedRelease
import com.vara.mediatracker.data.sync.ReleaseReminderPlanner
import com.vara.mediatracker.data.sync.ReminderOverrides
import com.vara.mediatracker.ui.common.LocaleDates
import com.vara.mediatracker.ui.common.rememberCountdownText
import com.vara.mediatracker.data.sync.EpisodeEnrichment
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.ui.common.AppToast
import com.vara.mediatracker.ui.common.rememberHaptics
import com.vara.mediatracker.ui.home.HomeEligibility
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith

internal fun episodesDateLabel(item: MediaItemEntity, ep: EpisodeEntity): String? {
    val date = episodeLocalDate(item, ep) ?: return null
    return LocaleDates.mediumDate(date).uppercase(Locale.getDefault())
}

@Composable
fun ReelDetail(
    item: MediaItemEntity,
    container: AppContainer,
    badge: SmartBadge? = null,
    onBack: () -> Unit,
    onOpenMedia: (MediaItemEntity) -> Unit,
    onRemoved: (MediaItemEntity) -> Unit = {},
    reveal: State<Float>? = null,
) {
    val base = Reel.colors
    val posterPalette = container.preferences.detailPosterPalette
    var poster by remember(item.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(item.id, item.themeColorHex, item.posterUrl, item.customPosterUrl, posterPalette) {
        poster = null
        if (posterPalette && item.themeColorHex.isNullOrBlank()) {
            val url = item.customPosterUrl?.takeIf { it.isNotBlank() } ?: item.posterUrl
            if (!url.isNullOrBlank()) {
                poster = withContext(Dispatchers.IO) { ShareCardFiles.downloadBitmap(url) }
            }
        }
    }
    val colors = remember(base, posterPalette, item.themeColorHex, item.themeSecondaryColorHex, item.themeMutedColorHex, poster) {
        if (!posterPalette) base
        else posterReelColors(base, item.themeColorHex, item.themeSecondaryColorHex, item.themeMutedColorHex, poster)
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalReelColors provides colors) {
        ReelDetailBody(
            item = item,
            container = container,
            badge = badge,
            onBack = onBack,
            onOpenMedia = onOpenMedia,
            onRemoved = onRemoved,
            reveal = reveal,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReelDetailBody(
    item: MediaItemEntity,
    container: AppContainer,
    badge: SmartBadge?,
    onBack: () -> Unit,
    onOpenMedia: (MediaItemEntity) -> Unit,
    onRemoved: (MediaItemEntity) -> Unit,
    reveal: State<Float>?,
) {
    val c = Reel.colors
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val context = LocalContext.current
    val db = container.database
    val uiScope = rememberCoroutineScope()
    val haptics = rememberHaptics()

    val isTv = remember(item.id) { item.isTv() }
    val showKey = remember(item.id) { MediaIds.tvShowKey(item.id) }

    var live by remember(item.id) { mutableStateOf(item) }
    var cast by remember(item.id) { mutableStateOf(emptyList<TMDBCastMember>()) }
    var creators by remember(item.id) { mutableStateOf(emptyList<String>()) }
    var directors by remember(item.id) { mutableStateOf(emptyList<String>()) }
    var related by remember(item.id) { mutableStateOf(emptyList<TMDBSearchItem>()) }
    var runtimeMin by remember(item.id) { mutableStateOf<Int?>(null) }
    var voteAverage by remember(item.id) { mutableStateOf<Float?>(null) }
    var declaredSeasons by remember(item.id) { mutableStateOf(emptyList<TVSeasonEntity>()) }
    var season by rememberSaveable(item.id) { mutableStateOf<Int?>(null) }
    var pickerOpen by remember(item.id) { mutableStateOf(false) }
    var seasonPickerOpen by remember(item.id) { mutableStateOf(false) }
    var seasonBarWidthPx by remember { mutableIntStateOf(0) }
    var remindersOpen by remember(item.id) { mutableStateOf(false) }
    var collectionsOpen by remember(item.id) { mutableStateOf(false) }
    var overflowOpen by remember(item.id) { mutableStateOf(false) }
    var reminderPaused by remember(item.id) { mutableStateOf(false) }
    var nextRelease by remember(item.id) { mutableStateOf<PlannedRelease?>(null) }
    var reminderRefresh by remember(item.id) { mutableIntStateOf(0) }
    var confirmRemove by remember(item.id) { mutableStateOf(false) }
    var shareCardOpen by remember(item.id) { mutableStateOf(false) }
    val tabsList = if (isTv) listOf("Episodes", "About", "More") else listOf("About", "More")
    val pagerState = rememberPagerState(pageCount = { tabsList.size })
    val pageStates = if (tabsList.size == 3) {
        listOf(rememberLazyListState(), rememberLazyListState(), rememberLazyListState())
    } else {
        listOf(rememberLazyListState(), rememberLazyListState())
    }
    fun goToTab(index: Int) {
        if (index == pagerState.currentPage || index !in pageStates.indices) return
        haptics.tap()
        uiScope.launch { pagerState.animateScrollToPage(index) }
    }
    LaunchedEffect(item.id, reminderRefresh) {
        val override = runCatching { ReminderOverrides.get(container, item.id) }.getOrNull()
        reminderPaused = override?.paused == true
        nextRelease = runCatching { ReleaseReminderPlanner.next(container, item.id) }.getOrNull()
    }
    LaunchedEffect(remindersOpen) {
        if (!remindersOpen) reminderRefresh++
    }

    fun removeFromLibrary() {
        val target = live
        val removedAt = TrackingLogic.isoNow()
        container.appScope.launch {
            db.mediaDao().softDelete(target.id, removedAt)
            runCatching { container.syncManager().pushMediaDeletes(listOf(target)) }
            withContext(Dispatchers.Main) {
                AppToast.show("Removed \"${target.title}\"")
                onRemoved(target)
            }
        }
    }

    // Re-read the stored row, then fill what TMDB knows.
    LaunchedEffect(item.id) {
        val stored = runCatching { db.mediaDao().getMediaById(item.id) }.getOrNull() ?: item
        live = stored
        voteAverage = runCatching { container.preferences.getCachedVoteAverage(item.id) }.getOrNull()
        runtimeMin = runCatching { container.preferences.getCachedRuntime(item.id) }.getOrNull()?.takeIf { it > 0 }

        val tmdbId = MediaIds.tmdbIdOf(item.id)
        if (tmdbId > 0) {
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
                    releaseDate = details.release_date ?: details.first_air_date ?: stored.releaseDate,
                )
                if (enriched != stored) {
                    runCatching {
                        db.mediaDao().updateEnrichedMetadata(
                            id = stored.id,
                            title = enriched.title,
                            overview = enriched.overview,
                            posterUrl = enriched.posterUrl,
                            backdropUrl = enriched.backdropUrl,
                            releaseDate = enriched.releaseDate,
                        )
                    }
                }
                val fresh = runCatching { db.mediaDao().getMediaById(stored.id) }.getOrNull() ?: enriched
                withContext(Dispatchers.Main) { live = fresh }
                creators = details.created_by?.mapNotNull { it.name }?.take(2).orEmpty()

                if (isTv) {
                    val local = runCatching { db.mediaDao().getEpisodesForShow(showKey).first() }
                        .getOrDefault(emptyList())
                    val today = LocalDate.now().toString()
                    val declared = details.seasons.orEmpty().filter { it.season_number >= 1 }
                    val localBySeason = local.groupBy { it.seasonNumber }
                    val missingDeclared = declared.any { season ->
                        val count = season.episode_count ?: 0
                        count > 0 && (localBySeason[season.season_number]?.size ?: 0) < count
                    }
                    val missingDates = local.any { it.airDate.isNullOrBlank() }
                    val upcoming = (details.first_air_date ?: live.releaseDate)?.take(10)?.let { it >= today } == true
                    val missingFuture = upcoming && local.none { ep ->
                        (ep.airDate ?: ep.airstamp)?.take(10)?.let { it >= today } == true
                    }
                    if (local.isEmpty() || missingDeclared || missingDates || missingFuture) {
                        runCatching { EpisodeEnrichment.enrichShow(db, client, container.tvmaze, fresh) }
                    }
                }
            }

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
            }.getOrNull()?.getOrNull()?.results.orEmpty()
                .filter { it.media_type == "movie" || it.media_type == "tv" }
                .take(10)
        }

        declaredSeasons = if (isTv) {
            runCatching { db.seasonDao().getSeasonsForShow(showKey) }.getOrDefault(emptyList())
        } else emptyList()
    }

    val episodesFlow = remember(item.id) {
        if (isTv) db.mediaDao().getEpisodesForShow(showKey) else flowOf(emptyList())
    }
    val episodes by episodesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val ordered = remember(episodes) {
        episodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
    }
    val declaredBySeason = remember(declaredSeasons) {
        declaredSeasons.associate { it.seasonNumber to it.episodeCount }
    }
    val seasons = remember(ordered, declaredSeasons) {
        (ordered.map { it.seasonNumber } + declaredSeasons.map { it.seasonNumber })
            .filter { it > 0 }.distinct().sorted()
    }
    val openingSeason = remember(ordered) { openingSeasonFor(ordered) }
    val currentSeason = season?.takeIf { seasons.contains(it) } ?: openingSeason
    val seasonEpisodes = remember(ordered, currentSeason) { ordered.filter { it.seasonNumber == currentSeason } }
    val episodesListState = pageStates.getOrNull(0)
    LaunchedEffect(currentSeason) { episodesListState?.scrollToItem(0) }
    val nextEpisode = remember(ordered) { ordered.firstOrNull { !it.isWatched && it.seasonNumber > 0 } }
    val nextTrackable = remember(ordered, declaredSeasons) {
        TrackingLogic.nextUnwatchedEpisode(ordered, declaredSeasons)
            ?: if (declaredSeasons.isEmpty()) ordered.firstOrNull { !it.isWatched && it.seasonNumber > 0 } else null
    }
    // Counts use the Mac rule: max(declared season length, loaded rows) per season, so a
    // weekly show that has only aired two of eight episodes is never called finished.
    val showProgress = TrackingLogic.showProgress(ordered, declaredSeasons, live.language)
    val watchedTotal = showProgress.watched
    val totalEpisodes = showProgress.total
    val progressFraction = if (totalEpisodes == 0) null else showProgress.fraction.toFloat()
    fun seasonTotal(s: Int): Int = TrackingLogic.seasonProgress(ordered, declaredSeasons, s, live.language).total
    fun seasonWatched(s: Int): Int = TrackingLogic.seasonProgress(ordered, declaredSeasons, s, live.language).watched
    fun seasonFinished(s: Int): Boolean {
        val p = TrackingLogic.seasonProgress(ordered, declaredSeasons, s, live.language)
        return p.total > 0 && p.watched >= p.total
    }

    val historyDao = remember(item.id) { db.watchHistoryDao() }
    val firstWatch by remember(item.id) { historyDao.observeFirstWatch(item.id) }
        .collectAsStateWithLifecycle(initialValue = null)
    val rewatchCount by remember(item.id) { historyDao.observeRewatchCount(item.id) }
        .collectAsStateWithLifecycle(initialValue = 0)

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
            runCatching {
                container.syncManager().pushMediaUpdate(
                    mediaId = item.id, type = item.type, state = next, taste = taste,
                    isStateChange = true, dateAdded = item.dateAdded,
                )
            }
            val hDao = db.watchHistoryDao()
            if (isRewatching && !wasRewatching) {
                runCatching {
                    db.mediaDao().clearEpisodeProjectionBefore(item.id, now)
                    WatchHistoryRecorder.startRewatchCycle(
                        dao = hDao,
                        mediaId = item.id,
                        kind = if (isTv) WatchHistoryRecorder.KIND_TV else WatchHistoryRecorder.KIND_MOVIE,
                        at = now,
                        scopeEpisodeIds = if (isTv) ordered.map { it.uniqueId } else emptyList(),
                    )
                }
            } else if (isCompleted && !wasCompleted) {
                runCatching {
                    if (!isTv) {
                        WatchHistoryRecorder.recordWatch(
                            dao = hDao, mediaId = item.id, kind = WatchHistoryRecorder.KIND_MOVIE,
                            episodeId = null, watchedAt = now, runtimeMinutes = null,
                        )
                    }
                    WatchHistoryRecorder.completeCycle(hDao, item.id, now)
                }
            } else if (!isCompleted && wasCompleted) {
                runCatching {
                    if (!isTv) WatchHistoryRecorder.voidWatch(hDao, item.id, null, now)
                    WatchHistoryRecorder.reopenCycle(hDao, item.id, now)
                }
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
            runCatching {
                container.syncManager().pushMediaUpdate(
                    mediaId = item.id, type = item.type, state = state, taste = next,
                    isStateChange = false, dateAdded = item.dateAdded,
                )
            }
        }
    }

    fun setEpisodeWatched(episode: EpisodeEntity, watched: Boolean) {
        haptics.tap()
        container.appScope.launch {
            TrackingLogic.markEpisodeWatched(container, episode, watched) { updated ->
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
                seasonNumber = currentSeason,
                seasonEpisodes = seasonEpisodes,
                watched = watched,
            ) { updated -> uiScope.launch { live = updated } }
        }
    }

    fun markNextOrMovie() {
        if (isTv) {
            val ep = nextTrackable ?: return
            setEpisodeWatched(ep, true)
        } else {
            haptics.toggle()
            container.appScope.launch {
                TrackingLogic.toggleMovieWatched(container, live) { updated ->
                    uiScope.launch { live = updated }
                }
            }
        }
    }

    fun openRelated(result: TMDBSearchItem) {
        val isMovie = result.media_type == "movie"
        val mediaId = (if (isMovie) "movie_" else "tv_") + result.id
        container.appScope.launch {
            val existing = runCatching { db.mediaDao().getMediaById(mediaId) }.getOrNull()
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
                dateAdded = TrackingLogic.isoNow(),
            )
            runCatching {
                db.mediaDao().upsertMedia(added)
                container.syncManager().pushMediaUpdate(
                    mediaId = added.id, type = added.type, state = added.state, taste = added.taste,
                    isStateChange = false, dateAdded = added.dateAdded,
                )
            }
            withContext(Dispatchers.Main) { onOpenMedia(added) }
        }
    }

    val genres = remember(live.genres) {
        live.genres?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
    }
    val year = yearOf(live)
    val metaLine = if (isTv) {
        listOfNotNull(
            "TV",
            year,
            live.network,
            if (seasons.isNotEmpty()) "${seasons.size} ${if (seasons.size == 1) "SEASON" else "SEASONS"}" else null,
            runtimeText(runtimeMin),
        ).joinToString(" · ").uppercase()
    } else {
        listOfNotNull("FILM", year, runtimeText(runtimeMin)).joinToString(" · ")
    }

    val allKnownWatched = ordered.isNotEmpty() && ordered.all { it.isWatched }
    val nextAirsAt = nextTrackable?.let { HomeEligibility.episodeInstant(live, it) }
    val nextHasAired = nextAirsAt == null || !nextAirsAt.after(java.util.Date())
    val primaryLabel: String
    val primaryEnabled: Boolean
    val onPrimary: () -> Unit
    when {
        isTv && nextTrackable != null && nextHasAired -> {
            primaryLabel = "Mark ${episodeCode(nextTrackable)} watched"
            primaryEnabled = true
            onPrimary = { markNextOrMovie() }
        }
        isTv && nextTrackable != null -> {
            val day = nextAirsAt?.let {
                LocaleDates.shortMonthDay(
                    java.time.Instant.ofEpochMilli(it.time)
                        .atZone(java.time.ZoneId.systemDefault()).toLocalDate(),
                )
            }.orEmpty()
            primaryLabel = "${episodeCode(nextTrackable)} airs $day"
            primaryEnabled = false
            onPrimary = {}
        }
        isTv && allKnownWatched && totalEpisodes > 0 && watchedTotal >= totalEpisodes -> {
            primaryLabel = "Everything watched"
            primaryEnabled = false
            onPrimary = {}
        }
        isTv && allKnownWatched -> {
            primaryLabel = "Caught up for now"
            primaryEnabled = false
            onPrimary = {}
        }
        isTv -> {
            primaryLabel = "Nothing to mark yet"
            primaryEnabled = false
            onPrimary = {}
        }
        live.state.equals("Completed", ignoreCase = true) -> {
            primaryLabel = "Log rewatch"
            primaryEnabled = true
            onPrimary = { setStatus("Re-watching") }
        }
        else -> {
            primaryLabel = "Mark watched"
            primaryEnabled = true
            onPrimary = { markNextOrMovie() }
        }
    }

    val compactLabel = when {
        isTv && nextTrackable != null && nextHasAired -> "Mark ${episodeCode(nextTrackable)}"
        isTv -> null
        live.state.equals("Completed", ignoreCase = true) -> "Rewatch"
        else -> "Mark watched"
    }
    var collapse by rememberSaveable(item.id) { mutableFloatStateOf(0f) }
    var expandedHeaderPx by remember(item.id) { mutableIntStateOf(0) }
    val collapsePx = expandedHeaderPx.toFloat()
    val collapseConnection = remember(collapsePx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                if (delta == 0f || collapsePx <= 0f) return Offset.Zero
                // Folding down (drag up) always works until the header is gone. Unfolding (drag
                // down) waits until the list is back at its top, so reading down a long tab never
                // drags the header over the content.
                if (delta > 0f && collapse >= 1f) {
                    val state = pageStates.getOrNull(pagerState.currentPage.coerceIn(0, pageStates.lastIndex))
                    val atTop = state == null || (state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0)
                    if (!atTop) return Offset.Zero
                }
                val next = (collapse - delta / collapsePx).coerceIn(0f, 1f)
                // Consumed delta carries the same sign as `available` (negative when the finger
                // drags up). Returning the opposite sign made the page list scroll by twice the
                // drag while the header was still folding.
                val consumed = -(next - collapse) * collapsePx
                collapse = next
                return Offset(0f, consumed)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (collapse <= 0f || collapse >= 1f) return Velocity.Zero
                animate(
                    initialValue = collapse,
                    targetValue = if (collapse >= 0.5f) 1f else 0f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                ) { value, _ -> collapse = value }
                return available
            }
        }
    }
    val relatedRows = related.chunked(3)

    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize().background(c.bg)) {
            // The header folds away on vertical scroll and stays idle during horizontal swipes:
            // the swipe gesture belongs to the pager below the tabs.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints.copy(minHeight = 0))
                        val height = (placeable.height * (1f - collapse)).roundToInt().coerceAtLeast(0)
                        layout(placeable.width, height) {
                            placeable.place(0, -(placeable.height - height))
                        }
                    }
            ) {
                // Start the hero below the opaque status bar so the cover is not hidden under it.
                Column(Modifier.fillMaxWidth().onSizeChanged { expandedHeaderPx = it.height }.statusBarsPadding()) {
            // Backdrop with the back button; the poster overlaps its lower edge without leaving a gap.
                Box(Modifier.fillMaxWidth().stageAlpha(reveal, 0f, 0.35f)) {
                    Box(Modifier.fillMaxWidth().height(176.dp).background(c.s3)) {
                        BackdropArtwork(live, Modifier.fillMaxSize())
                        Box(
                            Modifier.fillMaxSize().background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.34f),
                                    0.45f to Color.Black.copy(alpha = 0.02f),
                                    1f to Color.Black.copy(alpha = 0.82f),
                                )
                            )
                        )
                        // Poster-colour wash so the hero reads as part of the title's palette.
                        Box(
                            Modifier.fillMaxSize().background(
                                Brush.verticalGradient(
                                    0f to c.pri.copy(alpha = if (c.isDark) 0.40f else 0.30f),
                                    0.50f to c.sec.copy(alpha = if (c.isDark) 0.16f else 0.10f),
                                    1f to c.bg.copy(alpha = if (c.isDark) 0.72f else 0.86f),
                                )
                            )
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 12.dp, top = 8.dp)
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                                .reelClickable(pressScale = 0.86f, onClick = onBack),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(21.dp))
                        }
                        Row(
                            modifier = Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.45f))
                                    .reelClickable(pressScale = 0.86f) { shareCardOpen = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Outlined.Share, "Share", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            Box {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.45f))
                                        .reelClickable(pressScale = 0.86f) { overflowOpen = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Outlined.MoreVert, "More", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                                DropdownMenu(
                                    expanded = overflowOpen,
                                    onDismissRequest = { overflowOpen = false },
                                    containerColor = c.surface,
                                    shape = ReelShapes.field,
                                ) {
                                    OverflowItem(
                                        icon = Icons.Outlined.Check,
                                        text = primaryLabel,
                                        enabled = primaryEnabled,
                                        highlighted = true,
                                        onClick = {
                                            overflowOpen = false
                                            onPrimary()
                                        },
                                    )
                                    OverflowItem(
                                        icon = Icons.Outlined.Notifications,
                                        text = if (nextRelease != null) "Reminders & snooze" else "Reminders",
                                        onClick = {
                                            overflowOpen = false
                                            remindersOpen = true
                                        },
                                    )
                                    OverflowItem(
                                        icon = Icons.Outlined.Share,
                                        text = "Share card",
                                        onClick = {
                                            overflowOpen = false
                                            shareCardOpen = true
                                        },
                                    )
                                    OverflowItem(
                                        icon = Icons.Outlined.Folder,
                                        text = "Add to collection",
                                        onClick = {
                                            overflowOpen = false
                                            collectionsOpen = true
                                        },
                                    )
                                    OverflowItem(
                                        icon = Icons.Outlined.MoreVert,
                                        text = "Remove from library",
                                        danger = true,
                                        onClick = {
                                            overflowOpen = false
                                            confirmRemove = true
                                        },
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 130.dp)
                            .padding(horizontal = ReelSpacing.page),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(13.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(92.dp)
                                .aspectRatio(2f / 3f)
                                .clip(ReelShapes.poster)
                                .background(c.s3)
                        ) {
                            PosterArtwork(live, Modifier.fillMaxSize())
                        }
                        Column(Modifier.weight(1f).padding(bottom = 8.dp)) {
                            ReelAutoTitle(
                                text = live.title,
                                maxSize = 32f,
                                minSize = 13f,
                                maxLines = 2,
                                color = c.ink,
                                modifier = Modifier.semantics { heading() },
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 5.dp),
                            ) {
                                Text(metaLine, style = ReelType.mono(10.5f), color = c.ink2, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                ReelStar(voteAverage)
                            }
                        }
                    }
                }

            // Status / taste / genre pills.
                Row(
                    modifier = Modifier
                        .stageAlpha(reveal, 0.2f, 0.6f)
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(top = 11.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (badge != null) SmartBadgeTag(badge)
                    PillButton(text = stateLabel(live.state), bg = c.pc, fg = c.onPc, onClick = { pickerOpen = true })
                    val taste = live.taste
                    if (Taste.isLove(taste)) {
                        PillButton(text = "\uD83D\uDE0D Loved", bg = c.tc, fg = c.onTc, onClick = { pickerOpen = true })
                    } else if (taste.equals("Like", ignoreCase = true)) {
                        PillButton(text = "\uD83D\uDC4D Liked", bg = c.sc, fg = c.onSc, onClick = { pickerOpen = true })
                    } else if (taste.equals("Dislike", ignoreCase = true)) {
                        PillButton(text = "\uD83D\uDC4E Disliked", bg = c.ec, fg = c.onEc, onClick = { pickerOpen = true })
                    }
                    genres.take(4).forEach { genre ->
                        PillButton(text = genre, bg = c.s2, fg = c.ink, onClick = { pickerOpen = true })
                    }
                    if (isTv && nextTrackable != null && !nextHasAired) {
                        val target = HomeEligibility.episodeInstant(live, nextTrackable)
                        val countdown = rememberCountdownText(target)
                        if (countdown != null) {
                            PillButton(
                                text = "${episodeCode(nextTrackable)} · $countdown",
                                bg = c.s2,
                                fg = c.ink,
                                icon = Icons.Outlined.Timer,
                                onClick = { remindersOpen = true },
                            )
                        }
                    }
                    if (nextRelease != null || reminderPaused) {
                        PillButton(
                            text = if (reminderPaused) "Reminders paused" else "Reminders on",
                            bg = if (reminderPaused) c.tc else c.sc,
                            fg = if (reminderPaused) c.onTc else c.onSc,
                            icon = Icons.Outlined.NotificationsActive,
                            onClick = { remindersOpen = true },
                        )
                    }
                }

            // Primary actions.
                Row(
                    modifier = Modifier.stageAlpha(reveal, 0.2f, 0.6f).fillMaxWidth().padding(horizontal = 16.dp).padding(top = 11.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReelButton(
                        text = primaryLabel,
                        onClick = onPrimary,
                        enabled = primaryEnabled,
                        icon = Icons.Outlined.Check,
                        modifier = Modifier.weight(1f),
                    )
                    ReelIconBtn(
                        Icons.Outlined.Notifications, { remindersOpen = true },
                        style = IconBtnStyle.Tonal, size = 48.dp, contentDescription = "Reminders"
                    )
                    ReelIconBtn(
                        Icons.Outlined.Folder, { collectionsOpen = true },
                        style = IconBtnStyle.Soft, size = 48.dp, contentDescription = "Add to collection"
                    )
                }

                }
            }

            // Compact bar: grows out of the fold, carrying Back, title and the one action.
            val barVisible = ((collapse - 0.55f) / 0.45f).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val height = (placeable.height * barVisible).roundToInt()
                        layout(placeable.width, height) {
                            placeable.place(0, -(placeable.height - height))
                        }
                    }
            ) {
                Column(Modifier.fillMaxWidth().background(c.bg).statusBarsPadding()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ReelIconBtn(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            onBack,
                            style = IconBtnStyle.Plain,
                            contentDescription = "Back",
                        )
                        ReelAutoTitle(
                            text = live.title,
                            maxSize = 22f,
                            minSize = 11f,
                            maxLines = 1,
                            color = c.ink,
                            modifier = Modifier.weight(1f),
                        )
                        if (compactLabel != null && primaryEnabled) {
                            ReelButton(
                                text = compactLabel,
                                onClick = onPrimary,
                                small = true,
                                icon = Icons.Outlined.Check,
                            )
                        }
                    }
                    ReelDivider()
                }
            }

            // Tabs stay fixed under the fold; only the pager beneath them swipes.
            Column(Modifier.fillMaxWidth().background(c.bg)) {
                ReelTabsRow(
                    labels = tabsList,
                    selected = pagerState.currentPage,
                    onSelect = { index -> goToTab(index) },
                    modifier = Modifier.padding(horizontal = ReelSpacing.page).padding(top = 12.dp),
                )
                ReelDivider()
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) { page ->
                val pageState = pageStates[page]
                LazyColumn(
                    state = pageState,
                    modifier = Modifier.fillMaxSize().nestedScroll(collapseConnection),
                    contentPadding = PaddingValues(bottom = navBottom + 40.dp),
                ) {
        if (isTv && page == 0) {
            item {
                val total = seasonTotal(currentSeason)
                val watched = seasonWatched(currentSeason)
                val allWatched = seasonEpisodes.isNotEmpty() && seasonEpisodes.all { it.isWatched }
                Row(
                    modifier = Modifier.tabEnter(page).fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .onSizeChanged { seasonBarWidthPx = it.width },
                    ) {
                        val barShape = ReelShapes.field
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(barShape)
                                .background(if (seasonPickerOpen) c.surface else c.s2)
                                .then(
                                    if (seasonPickerOpen) Modifier.border(1.dp, c.pri, barShape)
                                    else Modifier,
                                )
                                .reelClickable(pressScale = 0.98f, role = Role.Button) {
                                    haptics.tap()
                                    seasonPickerOpen = !seasonPickerOpen
                                }
                                .padding(start = 8.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(c.pri),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(currentSeason.toString(), style = ReelType.display(21f), color = c.onPri)
                            }
                            Column(Modifier.weight(1f)) {
                                Text("SEASON $currentSeason", style = ReelType.mono(9f), color = c.ink2)
                                Text(
                                    "$watched of $total watched",
                                    style = ReelType.body(12.5f, FontWeight.W600),
                                    color = c.ink,
                                    maxLines = 1,
                                    modifier = Modifier.padding(top = 1.dp),
                                )
                            }
                            Icon(
                                Icons.Outlined.KeyboardArrowDown,
                                contentDescription = "Choose season",
                                tint = if (seasonPickerOpen) c.pri else c.ink2,
                                modifier = Modifier
                                    .size(20.dp)
                                    .graphicsLayer { rotationZ = if (seasonPickerOpen) 180f else 0f },
                            )
                        }
                        val menuWidth = with(LocalDensity.current) { seasonBarWidthPx.toDp() }
                        DropdownMenu(
                            expanded = seasonPickerOpen,
                            onDismissRequest = { seasonPickerOpen = false },
                            offset = DpOffset(0.dp, 6.dp),
                            containerColor = c.surface,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.width(menuWidth),
                        ) {
                            seasons.forEach { s ->
                                val sWatched = seasonWatched(s)
                                val sTotal = seasonTotal(s)
                                val selected = s == currentSeason
                                val rowShape = RoundedCornerShape(14.dp)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                        .clip(rowShape)
                                        .background(if (selected) c.pc else Color.Transparent)
                                        .then(
                                            if (selected) Modifier.border(1.dp, c.pri.copy(alpha = 0.35f), rowShape)
                                            else Modifier,
                                        )
                                        .reelClickable(pressScale = 0.97f, role = Role.Button) {
                                            haptics.tap()
                                            season = s
                                            seasonPickerOpen = false
                                        }
                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(if (selected) c.pri else c.s2),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            s.toString(),
                                            style = ReelType.display(17f),
                                            color = if (selected) c.onPri else c.ink,
                                        )
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            "Season $s",
                                            style = ReelType.body(13f, FontWeight.W600),
                                            color = if (selected) c.onPc else c.ink,
                                        )
                                        Text(
                                            "$sTotal episodes · $sWatched watched".uppercase(),
                                            style = ReelType.mono(9f),
                                            color = if (selected) c.onPc.copy(alpha = 0.75f) else c.ink2,
                                            modifier = Modifier.padding(top = 2.dp),
                                        )
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(top = 5.dp)
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(if (selected) c.onPc.copy(alpha = 0.18f) else c.s2),
                                        ) {
                                            if (sTotal > 0 && sWatched > 0) {
                                                Box(
                                                    Modifier
                                                        .fillMaxWidth(sWatched.toFloat() / sTotal.toFloat())
                                                        .height(4.dp)
                                                        .background(if (selected) c.onPc else c.pri),
                                                )
                                            }
                                        }
                                    }
                                    if (selected) {
                                        Icon(
                                            Icons.Outlined.Check,
                                            contentDescription = "Current season",
                                            tint = c.onPc,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    ReelChip(
                        text = if (allWatched) "Clear season" else "Watch season",
                        small = true,
                        icon = Icons.Outlined.Check,
                        onClick = { if (seasonEpisodes.isNotEmpty()) setSeasonWatched(!allWatched) },
                        modifier = Modifier.alpha(if (seasonEpisodes.isEmpty()) 0.4f else 1f),
                    )
                }
            }
            if (seasons.isNotEmpty()) {
                item {
                    val total = seasonTotal(currentSeason)
                    val watched = seasonWatched(currentSeason)
                    Row(
                        modifier = Modifier.tabEnter(page).fillMaxWidth().padding(horizontal = ReelSpacing.page).padding(top = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (total in 1..30) {
                            repeat(total) { index ->
                                val filled = index < watched
                                val nextPip = index == watched
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(7.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(
                                            when {
                                                filled -> c.pri
                                                nextPip -> c.pc
                                                else -> c.s3
                                            }
                                        )
                                        .then(
                                            if (nextPip) Modifier.border(1.5.dp, c.pri, RoundedCornerShape(4.dp)) else Modifier
                                        )
                                )
                            }
                        } else {
                            ReelMeter(
                                if (total > 0) watched.toFloat() / total else 0f,
                                Modifier.weight(1f),
                                track = c.s3,
                                fill = c.pri,
                                height = 7.dp,
                            )
                        }
                        Text(
                            "$watched / $total",
                            style = ReelType.mono(9.5f),
                            color = c.ink2,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }
                item {
                    AnimatedContent(
                        targetState = currentSeason,
                        transitionSpec = {
                            (fadeIn(tween(ReelMotion.EXIT)) + slideInVertically(tween(ReelMotion.STANDARD)) { it / 12 })
                                .togetherWith(fadeOut(tween(ReelMotion.FAST)) + slideOutVertically(tween(ReelMotion.SHORT)) { -it / 12 })
                        },
                        label = "seasonEpisodes",
                        modifier = Modifier.fillMaxWidth(),
                    ) { shownSeason ->
                        val eps = remember(ordered, shownSeason) {
                            ordered.filter { it.seasonNumber == shownSeason }
                        }
                        Column(
                            modifier = Modifier.tabEnter(page).fillMaxWidth().padding(horizontal = 16.dp).padding(top = 14.dp, bottom = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (eps.isEmpty()) {
                                Text(
                                    "No episodes listed for this season yet.",
                                    style = ReelType.body(13f),
                                    color = c.ink2,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                                )
                            }
                            eps.forEach { ep ->
                                EpisodeCardItem(
                                    item = live,
                                    ep = ep,
                                    isNext = ep.uniqueId == nextEpisode?.uniqueId,
                                    onToggle = { setEpisodeWatched(ep, !ep.isWatched) },
                                )
                            }
                            val missingRows = seasonTotal(shownSeason) - eps.size
                            if (missingRows > 0) {
                                Text(
                                    "${if (missingRows == 1) "1 episode is" else "$missingRows episodes are"} not loaded yet for this season.",
                                    style = ReelType.body(12f),
                                    color = c.ink2,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        if ((isTv && page == 1) || (!isTv && page == 0)) {
        // Overview.
        if (live.overview.isNotBlank()) {
            item {
                Column(Modifier.stageAlpha(reveal, 0.35f, 1f).tabEnter(page).padding(horizontal = ReelSpacing.page).padding(top = 18.dp)) {
                    Text(
                        live.overview,
                        style = ReelType.body(12.5f),
                        color = c.ink2,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }

        // Facts card.
        item {
            val facts = mutableListOf<Pair<String, String>>()
            if (isTv) {
                live.network?.let { facts += "Network" to it }
                live.releaseDate?.take(10)?.let { iso ->
                    runCatching { LocalDate.parse(iso) }.getOrNull()?.let { date ->
                        facts += "Released" to LocaleDates.mediumDate(date)
                    }
                }
                if (seasons.isNotEmpty()) {
                    facts += "Seasons" to "${seasons.size} · ${ordered.size} episodes"
                }
                val byline = creators.ifEmpty { directors }
                if (byline.isNotEmpty()) facts += "Created by" to byline.joinToString(", ")
            } else {
                if (directors.isNotEmpty()) facts += "Director" to directors.joinToString(", ")
                live.releaseDate?.take(10)?.let { iso ->
                    runCatching { LocalDate.parse(iso) }.getOrNull()?.let { date ->
                        facts += "Released" to LocaleDates.mediumDate(date)
                    }
                }
                runtimeText(runtimeMin)?.let { facts += "Runtime" to it }
                if (genres.isNotEmpty()) facts += "Genres" to genres.take(3).joinToString(", ")
            }
            if (isTv && ordered.isNotEmpty()) facts += "Progress" to "$watchedTotal of $totalEpisodes watched"
            mediumDate(firstWatch)?.let { facts += "First watched" to it }
            if (rewatchCount > 0) facts += "Rewatches" to rewatchCount.toString()
            mediumDate(live.dateAdded)?.let { facts += "Added" to it }
            if (facts.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .stageAlpha(reveal, 0.35f, 1f)
                        .tabEnter(page)
                        .padding(horizontal = 16.dp)
                        .padding(top = 16.dp)
                        .fillMaxWidth()
                        .clip(ReelShapes.card)
                        .background(c.surface)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    facts.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            pair.forEach { (label, value) ->
                                Column(Modifier.weight(1f)) {
                                    Text(label.uppercase(), style = ReelType.mono(9.5f), color = c.ink2)
                                    Text(
                                        value,
                                        style = ReelType.body(12.5f, FontWeight.W600),
                                        color = c.ink,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    val releaseIso = (live.releaseDate ?: live.nextAiringInstant)?.take(10)
                    if (releaseIso != null) {
                        Row(
                            modifier = Modifier
                                .clip(ReelShapes.small)
                                .reelClickable(pressScale = 0.94f) {
                                    val millis = runCatching {
                                        java.time.LocalDate.parse(releaseIso)
                                            .atStartOfDay(java.time.ZoneId.systemDefault())
                                            .toInstant().toEpochMilli()
                                    }.getOrNull()
                                    if (millis != null) {
                                        val intent = android.content.Intent(android.content.Intent.ACTION_INSERT).apply {
                                            data = android.provider.CalendarContract.Events.CONTENT_URI
                                            putExtra(android.provider.CalendarContract.Events.TITLE, "${live.title} release")
                                            putExtra(android.provider.CalendarContract.Events.ALL_DAY, true)
                                            putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, millis)
                                        }
                                        runCatching { context.startActivity(intent) }
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Outlined.CalendarMonth, null, tint = c.pri, modifier = Modifier.size(16.dp))
                            Text("Add release day to calendar", style = ReelType.body(12f, FontWeight.Bold), color = c.pri)
                        }
                    }
                }
            }
        }

        // Film watch history.
        if (!isTv && (firstWatch != null || rewatchCount > 0)) {
            item {
                Column(Modifier.padding(horizontal = ReelSpacing.page).padding(top = 18.dp)) {
                    Text("Your history", style = ReelType.display(22f), color = c.ink)
                    val firstLabel = firstWatch?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.let { LocaleDates.mediumDate(it) }
                    if (firstLabel != null) {
                        Text(
                            "First watched ${firstLabel}",
                            style = ReelType.body(12.5f), color = c.ink2,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    Text(
                        when (rewatchCount) {
                            0 -> "No rewatches yet"
                            1 -> "Rewatched once"
                            else -> "Rewatched $rewatchCount times"
                        },
                        style = ReelType.mono(10.5f), color = c.ink2,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }

        // Cast.
        if (cast.isNotEmpty()) {
            item {
                Column(Modifier.stageAlpha(reveal, 0.35f, 1f).tabEnter(page).padding(top = 22.dp)) {
                    ReelKicker("Cast", modifier = Modifier.padding(horizontal = ReelSpacing.page))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(top = 10.dp),
                    ) {
                        items(cast.take(15), key = { "cast_${it.id}" }) { member ->
                            CastCard(member)
                        }
                    }
                }
            }
        }
        }

        if ((isTv && page == 2) || (!isTv && page == 1)) {
            item {
                Row(
                    modifier = Modifier.tabEnter(page).fillMaxWidth().padding(horizontal = ReelSpacing.page).padding(top = 20.dp, bottom = 12.dp),
                ) {
                    Text("TMDB RECOMMENDS", style = ReelType.mono(10.5f), color = c.ink2)
                }
            }
            relatedRows.forEachIndexed { rowIndex, rowItems ->
                item(key = "rel_row_$rowIndex") {
                    Row(
                        modifier = Modifier.tabEnter(page).fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowItems.forEach { result ->
                            RelatedGridCard(
                                result = result,
                                modifier = Modifier.weight(1f),
                                onClick = { openRelated(result) },
                            )
                        }
                        repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

                }
            }
        }
    }

    if (confirmRemove) {
        ReelSheet(onDismiss = { confirmRemove = false }, title = "Remove ${live.title}?") {
            Text(
                "It leaves your library, progress and watch history on this device and on the Mac. You can undo straight after.",
                style = ReelType.body(13f),
                color = c.ink2,
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReelButton(
                    "Keep",
                    onClick = { confirmRemove = false },
                    style = ReelButtonStyle.Soft,
                    modifier = Modifier.weight(1f),
                )
                ReelButton(
                    "Remove",
                    onClick = {
                        confirmRemove = false
                        removeFromLibrary()
                    },
                    modifier = Modifier.weight(1.2f),
                )
            }
        }
    }
    if (shareCardOpen) {
        val accent = remember(live.themeColorHex) {
            parseShareCardColor(live.themeColorHex) ?: c.ter.toArgb()
        }
        val secondary = remember(live.themeSecondaryColorHex, live.themeMutedColorHex) {
            parseShareCardColor(live.themeSecondaryColorHex) ?: parseShareCardColor(live.themeMutedColorHex) ?: c.pri.toArgb()
        }
        val shareData = remember(live, cast, creators, directors, genres, seasons, totalEpisodes, watchedTotal, nextTrackable, runtimeMin, accent, secondary) {
            ShareCardData(
                itemId = live.id,
                title = live.title,
                isTv = isTv,
                network = live.network?.split(",")?.firstOrNull()?.trim()?.takeIf { it.isNotBlank() },
                year = yearOf(live),
                seasons = if (isTv) seasons.size else 0,
                episodes = if (isTv) totalEpisodes else 0,
                creditLabel = if (isTv) "Created by" else "Directed by",
                credits = if (isTv) creators.ifEmpty { directors } else directors,
                castNames = cast.take(3).map { it.name },
                genres = genres,
                taste = live.taste,
                state = live.state,
                episodeTag = if (isTv) nextTrackable?.let { "S${it.seasonNumber} · E${it.episodeNumber}" } else null,
                countLabel = if (isTv) "$watchedTotal / $totalEpisodes WATCHED"
                    else listOfNotNull("FILM", runtimeText(runtimeMin)).joinToString(" · "),
                ticketMeta = if (isTv) "TV · ${seasons.size} ${if (seasons.size == 1) "SEASON" else "SEASONS"} · $totalEpisodes EPISODES"
                    else listOfNotNull("FILM", runtimeText(runtimeMin)).joinToString(" · "),
                admitSmall = if (isTv) nextTrackable?.let { "${episodeCode(it)} · ${runtimeText(it.runtime) ?: "TV"}" } ?: "TV"
                    else listOfNotNull("FILM", runtimeText(runtimeMin)).joinToString(" · "),
                accentColor = accent,
                secondaryColor = secondary,
                posterUrl = live.customPosterUrl?.takeIf { it.isNotBlank() } ?: live.posterUrl,
            )
        }
        ShareCardSheet(
            data = shareData,
            palette = c.toSharePalette(),
            themePrimaryHex = live.themeColorHex,
            themeSecondaryHex = live.themeSecondaryColorHex,
            themeMutedHex = live.themeMutedColorHex,
            onDismiss = { shareCardOpen = false },
        )
    }
    if (pickerOpen) {
        StatusTasteSheet(
            status = live.state,
            taste = live.taste,
            progress = progressFraction?.toDouble(),
            isTv = isTv,
            onStatus = { setStatus(it) },
            onTaste = { setTaste(it) },
            onDismiss = { pickerOpen = false },
        )
    }
    if (remindersOpen) {
        RemindersSheet(item = live, container = container, onDismiss = { remindersOpen = false })
    }
    if (collectionsOpen) {
        CollectionsPickerSheet(container = container, mediaId = live.id, onDismiss = { collectionsOpen = false })
    }
}
