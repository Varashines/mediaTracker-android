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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.vara.mediatracker.data.sync.EpisodeEnrichment
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.ui.common.AppToast
import com.vara.mediatracker.ui.common.rememberHaptics
import com.vara.mediatracker.ui.home.HomeEligibility
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val longDateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)

private fun episodesDateLabel(ep: EpisodeEntity): String? {
    val iso = ep.airstamp?.take(10) ?: ep.airDate ?: return null
    val date = runCatching { LocalDate.parse(iso.take(10)) }.getOrNull() ?: return null
    return date.format(longDateFmt).uppercase(Locale.US)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReelDetail(
    item: MediaItemEntity,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenMedia: (MediaItemEntity) -> Unit,
    onRemoved: (MediaItemEntity) -> Unit = {},
) {
    val c = Reel.colors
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
    var season by remember(item.id) { mutableStateOf<Int?>(null) }
    var pickerOpen by remember(item.id) { mutableStateOf(false) }
    var seasonSheet by remember(item.id) { mutableStateOf(false) }
    var remindersOpen by remember(item.id) { mutableStateOf(false) }
    var collectionsOpen by remember(item.id) { mutableStateOf(false) }
    var moreOpen by remember(item.id) { mutableStateOf(false) }
    var confirmRemove by remember(item.id) { mutableStateOf(false) }
    var upNextExpanded by remember(item.id) { mutableStateOf(true) }

    fun shareTitle() {
        val text = buildString {
            append(live.title)
            yearOf(live)?.let { append(" ($it)") }
            if (live.overview.isNotBlank()) append("\n\n").append(live.overview)
            append("\n\nTracked with MediaTracker")
        }
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_SUBJECT, live.title)
            putExtra(android.content.Intent.EXTRA_TEXT, text)
        }
        runCatching { context.startActivity(android.content.Intent.createChooser(intent, "Share ${live.title}")) }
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
            val day = java.text.SimpleDateFormat("d MMM", Locale.US).format(nextAirsAt)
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

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.bg),
        contentPadding = PaddingValues(bottom = 40.dp),
    ) {
        // Backdrop with the back button; the poster overlaps its lower edge without leaving a gap.
        item {
            Box(Modifier.fillMaxWidth()) {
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
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 12.dp, top = 8.dp)
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .clickable(onClick = onBack),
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
                                .clickable { shareTitle() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.Share, "Share", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                                .clickable { moreOpen = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.MoreVert, "More", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 130.dp)
                        .padding(horizontal = 18.dp),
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
                        Text(live.title, style = ReelType.display(34f), color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
        }

        // Status / taste / genre pills.
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = 11.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PillButton(text = stateLabel(live.state), bg = c.pc, fg = c.onPc, onClick = { pickerOpen = true })
                val taste = live.taste
                if (Taste.isLove(taste)) {
                    PillButton(text = "Loved", bg = c.tc, fg = c.onTc, icon = Icons.Outlined.Favorite, onClick = { pickerOpen = true })
                } else if (taste.equals("Like", ignoreCase = true)) {
                    PillButton(text = "Liked", bg = c.sc, fg = c.onSc, onClick = { pickerOpen = true })
                } else if (taste.equals("Dislike", ignoreCase = true)) {
                    PillButton(text = "Disliked", bg = c.ec, fg = c.onEc, onClick = { pickerOpen = true })
                }
                genres.take(4).forEach { genre ->
                    PillButton(text = genre, bg = c.s2, fg = c.ink, onClick = { pickerOpen = true })
                }
            }
        }

        // Primary actions.
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 11.dp),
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

        if (isTv && nextTrackable != null) {
            item {
                UpNextCard(
                    ep = nextTrackable,
                    aired = nextHasAired,
                    expanded = upNextExpanded,
                    onToggle = { upNextExpanded = !upNextExpanded },
                    onMark = { setEpisodeWatched(nextTrackable, true) },
                )
            }
        }

        if (isTv) {
            // Episodes header + season chips.
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(top = 16.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Episodes", style = ReelType.display(22f), color = c.ink)
                    if (ordered.isNotEmpty() || totalEpisodes > 0) {
                        Text(
                            "$watchedTotal OF $totalEpisodes WATCHED",
                            style = ReelType.mono(10.5f),
                            color = c.ink2,
                        )
                    }
                }
            }
            if (seasons.isNotEmpty()) {
                item {
                    val total = seasonTotal(currentSeason)
                    val watched = seasonWatched(currentSeason)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(ReelShapes.field)
                            .background(c.s2)
                            .clickable { seasonSheet = true }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "Season $currentSeason",
                            style = ReelType.body(15f, FontWeight.W600),
                            color = c.ink,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "$watched of $total watched",
                            style = ReelType.mono(10.5f),
                            color = c.ink2,
                        )
                        Icon(
                            Icons.Outlined.KeyboardArrowDown,
                            "Choose season",
                            tint = c.ink2,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                item {
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .padding(top = 10.dp)
                            .fillMaxWidth()
                            .clip(ReelShapes.card)
                            .background(c.surface)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        if (seasonEpisodes.isEmpty()) {
                            Text(
                                "No episodes listed for this season yet.",
                                style = ReelType.body(13f),
                                color = c.ink2,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 14.dp),
                            )
                        }
                        seasonEpisodes.forEachIndexed { index, ep ->
                            val isNext = ep.uniqueId == nextEpisode?.uniqueId
                            EpisodeRowItem(
                                ep = ep,
                                isNext = isNext,
                                showDivider = index > 0 && !isNext && seasonEpisodes[index - 1].uniqueId != nextEpisode?.uniqueId,
                                onToggle = { setEpisodeWatched(ep, !ep.isWatched) },
                            )
                        }
                        val missingRows = seasonTotal(currentSeason) - seasonEpisodes.size
                        if (missingRows > 0) {
                            Text(
                                "${if (missingRows == 1) "1 episode is" else "$missingRows episodes are"} not loaded yet for this season.",
                                style = ReelType.body(12f),
                                color = c.ink2,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            }
        }

        // Overview.
        if (live.overview.isNotBlank()) {
            item {
                Column(Modifier.padding(horizontal = 18.dp).padding(top = 16.dp)) {
                    Text("About", style = ReelType.display(22f), color = c.ink)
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
                        facts += "Released" to date.format(longDateFmt)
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
                        facts += "Released" to date.format(longDateFmt)
                    }
                }
                runtimeText(runtimeMin)?.let { facts += "Runtime" to it }
                if (genres.isNotEmpty()) facts += "Genres" to genres.take(3).joinToString(", ")
            }
            if (facts.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(top = 12.dp)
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
                }
            }
        }

        // Film watch history.
        if (!isTv && (firstWatch != null || rewatchCount > 0)) {
            item {
                Column(Modifier.padding(horizontal = 18.dp).padding(top = 14.dp)) {
                    Text("Your history", style = ReelType.display(22f), color = c.ink)
                    val firstLabel = firstWatch?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull()?.format(longDateFmt) }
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
                Column(Modifier.padding(horizontal = 18.dp).padding(top = 14.dp)) {
                    ReelKicker("Cast")
                    FlowRow(
                        modifier = Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        cast.take(8).forEach { member ->
                            ReelChip(member.name, small = true)
                        }
                    }
                }
            }
        }

        // More like this.
        if (related.isNotEmpty()) {
            item {
                ReelSectionHead(
                    title = "More like this",
                    actionLabel = "TMDB recommends",
                    modifier = Modifier.padding(horizontal = 18.dp).padding(top = 6.dp),
                )
            }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(related, key = { "rel_${it.media_type}_${it.id}" }) { result ->
                        RelatedCard(result = result, onClick = { openRelated(result) })
                    }
                }
            }
        }
    }

    if (seasonSheet) {
        ReelSheet(onDismiss = { seasonSheet = false }, title = "Seasons") {
            seasons.forEach { s ->
                val watched = seasonWatched(s)
                val total = seasonTotal(s)
                val finishLabel = when {
                    seasonFinished(s) -> "Finished"
                    watched == 0 -> "Not started"
                    else -> "In progress"
                }
                ReelRow(
                    title = "Season $s",
                    subtitle = "$watched of $total watched · $finishLabel",
                    trailing = if (s == currentSeason) {
                        { Icon(Icons.Outlined.Check, "Current season", tint = c.pri, modifier = Modifier.size(20.dp)) }
                    } else null,
                    onClick = {
                        season = s
                        seasonSheet = false
                    },
                )
                if (s != seasons.last()) ReelDivider()
            }
        }
    }
    if (moreOpen) {
        ReelSheet(onDismiss = { moreOpen = false }, title = live.title) {
            ReelRow(
                title = "Share",
                subtitle = "Send the title and overview as text",
                leading = Icons.Outlined.Share,
                onClick = {
                    moreOpen = false
                    shareTitle()
                },
                chevron = true,
            )
            ReelDivider()
            ReelRow(
                title = "Remove from library",
                subtitle = "Removes it from this device and every synced device",
                leading = Icons.Outlined.Folder,
                onClick = {
                    moreOpen = false
                    confirmRemove = true
                },
                chevron = true,
            )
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

@Composable
private fun PillButton(
    text: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .height(26.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(13.dp))
        Text(text, style = ReelType.body(11.5f, FontWeight.W600), color = fg, maxLines = 1)
    }
}

@Composable
private fun EpisodeRowItem(
    ep: EpisodeEntity,
    isNext: Boolean,
    showDivider: Boolean,
    onToggle: () -> Unit,
) {
    val c = Reel.colors
    val fg = if (isNext) c.onPc else c.ink
    val subFg = if (isNext) c.onPc.copy(alpha = 0.82f) else c.ink2
    val meta = listOfNotNull(
        "S${ep.seasonNumber} E${ep.episodeNumber}",
        runtimeText(ep.runtime),
        episodesDateLabel(ep),
    ).joinToString(" · ")
    if (showDivider) {
        Box(Modifier.padding(horizontal = 6.dp).fillMaxWidth().height(1.dp).background(c.line))
    }
    val rowModifier = if (isNext) {
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.pc)
            .padding(horizontal = 12.dp, vertical = 14.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .padding(vertical = 14.dp)
    }
    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .padding(top = 1.dp)
                .size(32.dp)
                .clip(CircleShape)
                .background(
                    when {
                        isNext -> c.pri
                        ep.isWatched -> c.pri
                        else -> Color.Transparent
                    }
                )
                .then(
                    if (!ep.isWatched && !isNext) Modifier.border(2.dp, c.outline, CircleShape) else Modifier
                )
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            when {
                isNext -> Icon(Icons.Outlined.PlayArrow, "Up next", tint = c.onPri, modifier = Modifier.size(19.dp))
                ep.isWatched -> Icon(Icons.Outlined.Check, "Watched", tint = c.onPri, modifier = Modifier.size(18.dp))
                else -> Unit
            }
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    ep.name.takeIf { it.isNotBlank() } ?: "Episode ${ep.episodeNumber}",
                    style = ReelType.body(15f, FontWeight.W600),
                    color = fg,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isNext) {
                    ReelBadge("UP NEXT", c.pri, c.onPri)
                }
            }
            Text(
                meta,
                style = ReelType.mono(10.5f),
                color = subFg,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun UpNextCard(
    ep: EpisodeEntity,
    aired: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onMark: () -> Unit,
) {
    val c = Reel.colors
    val stillUrl = ep.stillPath?.takeIf { it.isNotBlank() }?.let { path ->
        if (path.startsWith("http")) path else "https://image.tmdb.org/t/p/w780$path"
    }
    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .padding(top = 14.dp)
            .fillMaxWidth()
            .clip(ReelShapes.card)
            .background(c.pc),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        if (stillUrl != null) {
            Box(Modifier.fillMaxWidth().height(140.dp)) {
                AsyncImage(
                    model = stillUrl,
                    contentDescription = ep.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.28f),
                            1f to Color.Black.copy(alpha = 0.05f),
                        )
                    )
                )
                ReelBadge(
                    if (aired) "UP NEXT" else "NEXT UP",
                    c.pri,
                    c.onPri,
                    modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
                )
                Text(
                    listOfNotNull(
                        episodeCode(ep),
                        runtimeText(ep.runtime),
                        episodesDateLabel(ep),
                    ).joinToString(" · "),
                    style = ReelType.mono(9.5f, FontWeight.W600),
                    color = Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
                )
            }
        }
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (stillUrl == null) {
                    ReelBadge(if (aired) "UP NEXT" else "NEXT UP", c.pri, c.onPri)
                }
                Text(
                    ep.name.takeIf { it.isNotBlank() } ?: "Episode ${ep.episodeNumber}",
                    style = ReelType.display(24f),
                    color = c.onPc,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                    if (expanded) "Collapse" else "Expand",
                    tint = c.onPc,
                    modifier = Modifier.size(22.dp).clickable(onClick = onToggle),
                )
            }
            if (expanded) {
                if (ep.overview.isNotBlank()) {
                    Text(
                        ep.overview,
                        style = ReelType.body(12.5f),
                        color = c.onPc.copy(alpha = 0.86f),
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (stillUrl == null) {
                    Text(
                        listOfNotNull(episodeCode(ep), runtimeText(ep.runtime), episodesDateLabel(ep)).joinToString(" · "),
                        style = ReelType.mono(10f),
                        color = c.onPc.copy(alpha = 0.75f),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReelButton(
                        text = if (aired) "Mark ${episodeCode(ep)} watched" else "Airs ${episodesDateLabel(ep) ?: "soon"}",
                        onClick = onMark,
                        enabled = aired,
                        small = true,
                        icon = Icons.Outlined.Check,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun RelatedCard(result: TMDBSearchItem, onClick: () -> Unit) {
    val c = Reel.colors
    val title = result.title ?: result.name.orEmpty()
    Column(modifier = Modifier.width(106.dp).clickable(onClick = onClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(ReelShapes.poster)
                .background(c.s3)
        ) {
            val url = TMDBClient.buildPosterUrl(result.poster_path)
            if (url != null) {
                AsyncImage(model = url, contentDescription = title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(title.take(1).uppercase(), style = ReelType.display(26f), color = c.ink2)
                }
            }
        }
        Text(
            title,
            style = ReelType.body(11.5f, FontWeight.W600),
            color = c.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatusTasteSheet(
    status: String,
    taste: String,
    progress: Double?,
    isTv: Boolean,
    onStatus: (String) -> Unit,
    onTaste: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = Reel.colors
    val statuses = remember(progress, isTv) {
        if (isTv) availableStatuses(progress) else listOf("Wishlist", "Active", "On Hold", "Dropped", "Re-watching", "Completed")
    }
    val tastes = listOf("Love" to "Loved", "Like" to "Liked", "None" to "No taste", "Dislike" to "Disliked")
    ReelSheet(onDismiss = onDismiss, title = "Status & taste") {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column {
                ReelKicker("Status")
                FlowRow(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    statuses.forEach { s ->
                        ReelChip(
                            text = stateLabel(s),
                            small = true,
                            selected = s.equals(status, ignoreCase = true),
                            onClick = { onStatus(s); onDismiss() },
                        )
                    }
                }
            }
            Column {
                ReelKicker("Taste")
                FlowRow(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    tastes.forEach { (value, label) ->
                        ReelChip(
                            text = label,
                            small = true,
                            selected = value.equals(taste, ignoreCase = true) || (value == "None" && taste.isEmpty()),
                            onClick = { onTaste(if (value == "None") "None" else value); onDismiss() },
                        )
                    }
                }
            }
        }
    }
}
