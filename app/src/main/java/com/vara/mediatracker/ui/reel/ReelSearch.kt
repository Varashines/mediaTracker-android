package com.vara.mediatracker.ui.reel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.vara.mediatracker.data.TrackingLogic
import com.vara.mediatracker.data.api.TMDBClient
import com.vara.mediatracker.data.api.TMDBSearchItem
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape

private enum class SearchState { Idle, TooShort, Searching, Results, NoMatches, Failed, NeedsKey }

/** Maps the All / Films / TV segmented filter to TMDB's trending kind path. */
internal fun trendingKind(filter: Int): String = when (filter) {
    1 -> "movie"
    2 -> "tv"
    else -> "all"
}

private fun remoteId(result: TMDBSearchItem): String =
    (if (result.media_type == "movie") "movie_" else "tv_") + result.id

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReelSearch(
    container: AppContainer,
    library: List<MediaItemEntity>,
    onOpen: (MediaItemEntity) -> Unit,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val c = Reel.colors
    val haptics = com.vara.mediatracker.ui.common.rememberHaptics()
    val keyboard = LocalSoftwareKeyboardController.current
    var query by rememberSaveable { mutableStateOf("") }
    var remote by remember { mutableStateOf(emptyList<TMDBSearchItem>()) }
    var state by remember { mutableStateOf(SearchState.Idle) }
    var trendingCache by remember { mutableStateOf<Map<Int, List<TMDBSearchItem>>>(emptyMap()) }
    var adding by remember { mutableStateOf<String?>(null) }
    var retryToken by remember { mutableStateOf(0) }
    var offline by remember { mutableStateOf(false) }
    var recent by remember { mutableStateOf(container.preferences.recentSearches) }
    var typeFilter by rememberSaveable { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (query.isBlank()) runCatching { focus.requestFocus() }
    }

    // Each filter has its own TMDB trending endpoint, cached per filter. Switching
    // between All / Films / TV never filters a single mixed "all" response.
    LaunchedEffect(typeFilter) {
        if (trendingCache.containsKey(typeFilter)) return@LaunchedEffect
        val fetched = try {
            container.tmdbClient().getTrending(trendingKind(typeFilter))
                .getOrNull()?.results.orEmpty()
                .filter { it.media_type == "movie" || it.media_type == "tv" }
                .take(10)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        }
        trendingCache = trendingCache + (typeFilter to fetched)
    }

    val owned = remember(library) { library.associateBy { it.id } }
    val visibleLocal = remember(library, query, typeFilter) {
        filterLocalTitles(library, query, typeFilter)
    }
    fun typeAccepts(isTv: Boolean): Boolean = when (typeFilter) {
        1 -> !isTv
        2 -> isTv
        else -> true
    }
    val visibleRemote = remember(remote, typeFilter) { remote.filter { typeAccepts(it.media_type == "tv") } }
    val activeTrending = trendingCache[typeFilter]
    val visibleTrending = activeTrending.orEmpty()
    val typeLabel = when (typeFilter) {
        1 -> "films"
        2 -> "TV"
        else -> "titles"
    }

    LaunchedEffect(query, retryToken, typeFilter) {
        val term = query.trim()
        if (term.length < 2) {
            remote = emptyList()
            state = if (term.isEmpty()) SearchState.Idle else SearchState.TooShort
            return@LaunchedEffect
        }
        if (container.preferences.tmdbApiKey.isBlank()) {
            remote = emptyList()
            state = SearchState.NeedsKey
            return@LaunchedEffect
        }
        state = SearchState.Searching
        offline = false
        delay(350)
        val result = when (typeFilter) {
            1 -> container.tmdbClient().searchMovies(term)
            2 -> container.tmdbClient().searchTv(term)
            else -> container.tmdbClient().searchMulti(term)
        }
        val items = result.getOrNull()?.results.orEmpty()
            .filter { it.media_type == "movie" || it.media_type == "tv" }
            .take(20)
        remote = items
        offline = result.exceptionOrNull() is java.io.IOException
        state = when {
            result.isFailure -> SearchState.Failed
            items.isEmpty() -> SearchState.NoMatches
            else -> SearchState.Results
        }
    }

    fun addOrOpen(result: TMDBSearchItem) {
        keyboard?.hide()
        val id = remoteId(result)
        owned[id]?.let { existing -> onOpen(existing); return }
        val title = result.title ?: result.name ?: return
        val item = MediaItemEntity(
            id = id,
            title = title,
            overview = result.overview.orEmpty(),
            posterUrl = TMDBClient.buildPosterUrl(result.poster_path),
            backdropUrl = TMDBClient.buildBackdropUrl(result.backdrop_path),
            releaseDate = result.release_date ?: result.first_air_date,
            type = if (result.media_type == "movie") "Movie" else "TV",
            state = "Wishlist",
            dateAdded = TrackingLogic.isoNow(),
        )
        haptics.tap()
        adding = id
        container.appScope.launch {
            container.mediaDao.upsertMedia(item)
            runCatching {
                container.syncManager().pushMediaUpdate(
                    mediaId = item.id,
                    type = item.type,
                    state = item.state,
                    taste = item.taste,
                    isStateChange = false,
                    dateAdded = item.dateAdded,
                )
            }
            withContext(Dispatchers.Main) {
                adding = null
                onOpen(item)
            }
        }
    }

    fun submitQuery(term: String) {
        val trimmed = term.trim()
        if (trimmed.length >= 2) {
            recent = (listOf(trimmed) + recent.filterNot { it.equals(trimmed, true) }).take(6)
            container.preferences.recentSearches = recent
        }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(Modifier.reelScreen()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = ReelSpacing.page, end = ReelSpacing.page, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ReelIconBtn(Icons.Outlined.Close, onBack, style = IconBtnStyle.Soft, contentDescription = "Close search")
            ReelSearchField(
                query = query,
                onQueryChange = { query = it.take(80) },
                placeholder = "Search films & shows",
                modifier = Modifier.weight(1f),
                focusRequester = focus,
                onSearch = {
                    submitQuery(query)
                    keyboard?.hide()
                },
                trailing = {
                    if (query.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .reelClickable(pressScale = 0.85f) { query = "" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = "Clear",
                                tint = c.ink2,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
            )
        }

        Box(Modifier.padding(horizontal = 16.dp).padding(top = 10.dp, bottom = 2.dp)) {
            ReelSegmented(
                options = listOf("All", "Films", "TV"),
                selected = typeFilter,
                onSelect = { typeFilter = it },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        when (state) {
            SearchState.Idle -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = navBottom + 30.dp),
                ) {
                    if (recent.isNotEmpty()) {
                        item {
                            ReelSectionHead(
                                title = "Recent searches",
                                actionLabel = "Clear",
                                onAction = {
                                    recent = emptyList()
                                    container.preferences.recentSearches = emptyList()
                                },
                                modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
                            )
                        }
                        item {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                recent.forEach { term ->
                                    ReelChip(
                                        text = term,
                                        small = true,
                                        onClick = { query = term },
                                        trailing = {
                                            Icon(
                                                Icons.Outlined.Close,
                                                contentDescription = "Remove recent search",
                                                tint = c.ink2,
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .reelClickable(pressScale = 0.82f) {
                                                        val next = recent.filterNot { it == term }
                                                        recent = next
                                                        container.preferences.recentSearches = next
                                                    },
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (visibleTrending.isNotEmpty()) {
                        item {
                            ReelSectionHead(
                                title = "Trending this week",
                                modifier = Modifier.padding(top = 8.dp, bottom = 0.dp),
                            )
                        }
                        items(visibleTrending, key = { "t_${it.media_type}_${it.id}" }) { result ->
                            Box(Modifier.animateItem()) {
                            SearchRow(
                                title = result.title ?: result.name.orEmpty(),
                                meta = remoteMeta(result),
                                posterPath = result.poster_path,
                                owned = owned[remoteId(result)] != null,
                                adding = adding == remoteId(result),
                                onOpen = { addOrOpen(result) },
                                onAdd = { addOrOpen(result) },
                            )
                            }
                        }
                    } else if (activeTrending == null) {
                        item {
                            ReelSectionHead(
                                title = "Trending this week",
                                modifier = Modifier.padding(top = 8.dp, bottom = 0.dp),
                            )
                        }
                        items(3) { index ->
                            if (index > 0) Spacer(Modifier.height(2.dp))
                            SearchSkeletonRow()
                        }
                    }
                    item {
                        Text(
                            "Titles already in your library open straight from search — nothing is downloaded twice.",
                            style = ReelType.body(11.5f),
                            color = c.ink2,
                            modifier = Modifier.padding(top = 18.dp),
                        )
                    }
                }
            }
            SearchState.TooShort -> {
                Text(
                    "Keep typing — two characters or more.",
                    style = ReelType.body(13f),
                    color = c.ink2,
                    modifier = Modifier.padding(20.dp),
                )
            }
            else -> {
                // Local matches are always shown for a real query, even while TMDB is searching,
                // offline, or unconfigured. Remote state only controls the section below them.
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = navBottom + 30.dp),
                ) {
                    if (visibleLocal.isNotEmpty()) {
                        item { ReelKicker("In your library", modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)) }
                        items(visibleLocal, key = { "l_${it.id}" }) { item ->
                            Box(Modifier.animateItem()) {
                                SearchOwnedRow(item, onClick = { keyboard?.hide(); onOpen(item) })
                            }
                        }
                    }

                    when (state) {
                        SearchState.Searching -> {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 22.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ReelSpinner(Modifier.size(20.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        if (visibleLocal.isEmpty()) "Searching TMDB…" else "Searching TMDB for more…",
                                        style = ReelType.body(12.5f),
                                        color = c.ink2,
                                    )
                                }
                            }
                        }
                        SearchState.Failed -> {
                            item {
                                val title = if (offline) "You're offline" else "Search failed"
                                val body = if (visibleLocal.isEmpty()) {
                                    "No titles in your library match “${query.trim()}” among $typeLabel. " +
                                        (if (offline) "Reconnect to search TMDB." else "TMDB did not answer — try again.")
                                } else {
                                    if (offline) "Showing matches from your library. Reconnect to search TMDB."
                                    else "Showing matches from your library. TMDB did not answer — try again."
                                }
                                ReelEmptyState(title = title, body = body) {
                                    ReelButton("Try again", onClick = { retryToken++ }, style = ReelButtonStyle.Soft, small = true)
                                }
                            }
                        }
                        SearchState.NeedsKey -> {
                            item {
                                val body = if (visibleLocal.isEmpty()) {
                                    "No titles in your library match “${query.trim()}” among $typeLabel. " +
                                        "Add a TMDB key in Settings → Keys to search beyond your library."
                                } else {
                                    "Add a TMDB key in Settings → Keys to search beyond your library."
                                }
                                ReelEmptyState(title = "Add a TMDB key", body = body) {
                                    ReelButton("Open Settings", onClick = onOpenSettings)
                                }
                            }
                        }
                        SearchState.Results -> {
                            if (visibleRemote.isNotEmpty()) {
                                item { ReelKicker("From TMDB", modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)) }
                                items(visibleRemote, key = { "r_${it.media_type}_${it.id}" }) { result ->
                                    val id = remoteId(result)
                                    Box(Modifier.animateItem()) {
                                        SearchRow(
                                            title = result.title ?: result.name.orEmpty(),
                                            meta = remoteMeta(result),
                                            posterPath = result.poster_path,
                                            owned = owned[id] != null,
                                            adding = adding == id,
                                            onOpen = { addOrOpen(result) },
                                            onAdd = { addOrOpen(result) },
                                        )
                                    }
                                }
                            } else {
                                item {
                                    Text(
                                        "No $typeLabel on TMDB for this search — try All or the other type.",
                                        style = ReelType.body(13f),
                                        color = c.ink2,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 18.dp),
                                    )
                                }
                            }
                        }
                        SearchState.NoMatches -> {
                            if (visibleLocal.isEmpty()) {
                                item {
                                    ReelEmptyState(
                                        title = "No matches",
                                        body = "Nothing in your library or on TMDB matches “${query.trim()}” among $typeLabel.",
                                    )
                                }
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }
    }
}

internal fun filterLocalTitles(
    library: List<MediaItemEntity>,
    query: String,
    typeFilter: Int,
): List<MediaItemEntity> {
    val term = query.trim()
    if (term.length < 2) return emptyList()
    return library.asSequence()
        .filter { it.title.contains(term, ignoreCase = true) }
        .filter {
            when (typeFilter) {
                1 -> !it.isTv()
                2 -> it.isTv()
                else -> true
            }
        }
        .take(12)
        .toList()
}

@Composable
private fun SearchSkeletonRow() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ReelSkeleton(
            modifier = Modifier.width(46.dp).height(69.dp),
            shape = ReelShapes.small,
        )
        Column(Modifier.weight(1f)) {
            ReelSkeleton(
                modifier = Modifier.fillMaxWidth(0.65f).height(14.dp),
                shape = RoundedCornerShape(4.dp),
            )
            ReelSkeleton(
                modifier = Modifier.padding(top = 6.dp).width(76.dp).height(10.dp),
                shape = RoundedCornerShape(4.dp),
            )
        }
    }
}

private fun remoteMeta(result: TMDBSearchItem): String {
    val year = (result.release_date ?: result.first_air_date)?.take(4)?.takeIf { y -> y.length == 4 && y.all(Char::isDigit) }
    val type = if (result.media_type == "movie") "Film" else "TV"
    return if (year != null) "$type · $year" else type
}

@Composable
private fun SearchOwnedRow(item: MediaItemEntity, onClick: () -> Unit) {
    val c = Reel.colors
    Row(
        modifier = Modifier.fillMaxWidth().reelClickable(pressScale = 0.985f, onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(46.dp).aspectRatio(2f / 3f).clip(ReelShapes.small).background(c.s3)) {
            PosterArtwork(item, Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f)) {
            Text(item.title, style = ReelType.body(14f, FontWeight.W600), color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                (listOfNotNull(if (item.isTv()) "TV" else "Film", yearOf(item), stateLabel(item.state)).joinToString(" · ")).uppercase(),
                style = ReelType.meta(FontWeight.Medium),
                color = c.ink2,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        ReelBadge("IN LIBRARY", c.sc, c.onSc)
    }
}

@Composable
private fun SearchRow(
    title: String,
    meta: String,
    posterPath: String?,
    owned: Boolean,
    adding: Boolean,
    onOpen: () -> Unit,
    onAdd: () -> Unit,
) {
    val c = Reel.colors
    Row(
        modifier = Modifier.fillMaxWidth().reelClickable(pressScale = 0.985f, onClick = if (owned) onOpen else onAdd).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(46.dp).aspectRatio(2f / 3f).clip(ReelShapes.small).background(c.s3)) {
            val url = TMDBClient.buildPosterUrl(posterPath)
            if (url != null) {
                AsyncImage(model = url, contentDescription = title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize().background(c.s3), contentAlignment = Alignment.Center) {
                    Text(title.take(1).uppercase(), style = ReelType.display(18f), color = c.ink2)
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = ReelType.body(14f, FontWeight.W600), color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(meta.uppercase(), style = ReelType.meta(FontWeight.Medium), color = c.ink2, modifier = Modifier.padding(top = 2.dp))
        }
        when {
            owned -> ReelBadge("IN LIBRARY", c.sc, c.onSc)
            adding -> ReelSpinner(Modifier.size(22.dp))
            else -> ReelButton("Add", onClick = onAdd, small = true, style = ReelButtonStyle.Tonal)
        }
    }
}

