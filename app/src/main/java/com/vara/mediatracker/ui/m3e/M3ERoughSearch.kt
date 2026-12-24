package com.vara.mediatracker.ui.m3e

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.vara.mediatracker.R
import com.vara.mediatracker.data.TrackingLogic
import com.vara.mediatracker.data.api.TMDBClient
import com.vara.mediatracker.data.api.TMDBSearchItem
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.ui.common.rememberHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Search, in the [M3E] vocabulary, over the library and TMDB.
 *
 * Local matching stays in memory over the library the shell already holds — the real screen does
 * the same, and there is no SQL search to call. TMDB is searched on a short debounce so a typed
 * query costs one request rather than one per keystroke, and a result already in the library opens
 * straight away while one that is not is added the way the real screen adds it: a wishlist row,
 * then the push that tells the other devices about it.
 *
 * Idle is a ranked Trending list; results are tonal rows grouped by source and type, each with an
 * explicit action (open, Add, Adding…, In library).
 */
private sealed interface SearchOutcome {
    data object Idle : SearchOutcome
    data object TooShort : SearchOutcome
    data object Searching : SearchOutcome
    data object Results : SearchOutcome
    data object NeedsKey : SearchOutcome
    data object Failed : SearchOutcome
    data class NoMatches(val query: String) : SearchOutcome
}

internal enum class SearchMediaFilter(val label: Int) {
    All(R.string.search_filter_all),
    Movies(R.string.search_filter_movies),
    Shows(R.string.search_filter_tv);

    fun accepts(isTv: Boolean): Boolean = when (this) {
        All -> true
        Movies -> !isTv
        Shows -> isTv
    }
}

@Composable
internal fun M3ERoughSearch(
    library: List<MediaItemEntity>,
    container: AppContainer,
    onOpen: (MediaItemEntity) -> Unit,
    onBack: () -> Unit,
    /** Where "Search needs a key" sends you. */
    onOpenSettings: () -> Unit = {}
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filterName by rememberSaveable { mutableStateOf(SearchMediaFilter.All.name) }
    val mediaFilter = remember(filterName) {
        runCatching { SearchMediaFilter.valueOf(filterName) }.getOrDefault(SearchMediaFilter.All)
    }
    var remote by remember { mutableStateOf(emptyList<TMDBSearchItem>()) }
    var searching by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<SearchOutcome>(SearchOutcome.Idle) }
    // Bumped by "Try again"; it is a key of the search effect, so the request re-runs.
    var retryToken by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf<String?>(null) }
    var trending by remember { mutableStateOf(emptyList<TMDBSearchItem>()) }
    var fieldFocused by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()

    // Focus on open, so the keyboard is up and the first thing you do is type.
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LaunchedEffect(Unit) {
        trending = runCatching { container.tmdbClient().getTrending().getOrNull()?.results }
            .getOrNull()
            .orEmpty()
            .filter { it.media_type == "movie" || it.media_type == "tv" }
            .take(18)
    }

    val owned = remember(library) { library.associateBy { it.id } }
    val local = remember(library, query) {
        if (query.isBlank()) {
            emptyList()
        } else {
            library.filter { it.title.contains(query, ignoreCase = true) }.take(24)
        }
    }
    val visibleLocal = remember(local, mediaFilter) {
        local.filter { mediaFilter.accepts(it.type.contains("TV", ignoreCase = true)) }
    }
    val visibleRemote = remember(remote, mediaFilter) {
        remote.filter { mediaFilter.accepts(it.media_type == "tv") }
    }
    val visibleTrending = remember(trending, mediaFilter) {
        trending.filter { mediaFilter.accepts(it.media_type == "tv") }
    }

    // Debounced: a search request per keystroke is a request per keystroke, and TMDB is rate
    // limited. Two characters is the floor — one letter matches almost everything.
    LaunchedEffect(query, retryToken) {
        val term = query.trim()
        if (term.length < 2) {
            remote = emptyList()
            searching = false
            outcome = if (term.isEmpty()) SearchOutcome.Idle else SearchOutcome.TooShort
            return@LaunchedEffect
        }
        if (container.preferences.tmdbApiKey.isBlank()) {
            remote = emptyList()
            searching = false
            outcome = SearchOutcome.NeedsKey
            return@LaunchedEffect
        }
        searching = true
        outcome = SearchOutcome.Searching
        delay(350)
        val result = container.tmdbClient().searchMulti(term)
        val items = result.getOrNull()?.results
            .orEmpty()
            .filter { it.media_type == "movie" || it.media_type == "tv" }
            .take(24)
        remote = items
        outcome = when {
            result.isFailure -> SearchOutcome.Failed
            items.isEmpty() -> SearchOutcome.NoMatches(term)
            else -> SearchOutcome.Results
        }
        searching = false
    }

    fun openOrAdd(result: TMDBSearchItem) {
        val isMovie = result.media_type == "movie"
        val mediaId = (if (isMovie) "movie_" else "tv_") + result.id
        owned[mediaId]?.let { existing ->
            onOpen(existing)
            return
        }

        val title = result.title ?: result.name ?: return
        val item = MediaItemEntity(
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

        adding = mediaId
        // Adding is a user-requested durable sequence: once the Room row lands, leaving Search
        // must not cancel the cloud push or the navigation that follows it.
        container.appScope.launch {
            container.mediaDao.upsertMedia(item)
            container.syncManager().pushMediaUpdate(
                mediaId = item.id,
                type = item.type,
                state = item.state,
                taste = item.taste,
                isStateChange = false,
                dateAdded = item.dateAdded
            )
            withContext(Dispatchers.Main) {
                adding = null
                onOpen(item)
            }
        }
    }

    fun remoteMediaId(result: TMDBSearchItem): String =
        (if (result.media_type == "movie") "movie_" else "tv_") + result.id

    val movieTypeLabel = stringResource(R.string.search_type_movie)
    val tvTypeLabel = stringResource(R.string.search_type_tv)

    fun remoteMeta(result: TMDBSearchItem): String {
        val year = (result.release_date ?: result.first_air_date)?.take(4)
            ?.takeIf { y -> y.length == 4 && y.all(Char::isDigit) }
        val typeLabel = if (result.media_type == "movie") movieTypeLabel else tvTypeLabel
        return if (year != null) "$typeLabel · $year" else typeLabel
    }

    PageWidthBox(maxWidth = M3ESpacing.readableWidth) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(M3EColor.page())
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = M3ESpacing.page, vertical = M3ESpacing.tightGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onBack,
                shape = CircleShape,
                color = M3EColor.card(),
                contentColor = M3EColor.text(),
                modifier = Modifier.minimumInteractiveComponentSize().size(42.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.search_close),
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Spacer(Modifier.width(M3ESpacing.tightGap))
            val fieldShape = M3EShape.chip()
            TextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .onFocusChanged { fieldFocused = it.isFocused }
                    .border(
                        width = if (fieldFocused) 1.5.dp else 1.dp,
                        color = if (fieldFocused) {
                            M3EColor.accent().copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        shape = fieldShape
                    ),
                placeholder = {
                    Text(stringResource(R.string.search_placeholder), style = M3EType.rowSupporting())
                },
                leadingIcon = {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .background(M3EColor.accent().copy(alpha = 0.14f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = M3EColor.accent(),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        M3ETooltip(text = stringResource(R.string.search_clear)) {
                            IconButton(onClick = { query = "" }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.search_clear),
                                    tint = M3EColor.textMuted()
                                )
                            }
                        }
                    }
                },
                singleLine = true,
                shape = fieldShape,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = M3EColor.card(),
                    unfocusedContainerColor = M3EColor.card(),
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent
                )
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = M3ESpacing.page),
            horizontalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap)
        ) {
            SearchMediaFilter.entries.forEach { option ->
                val selected = mediaFilter == option
                FilterChip(
                    selected = selected,
                    onClick = {
                        if (!selected) {
                            haptics.tap()
                            filterName = option.name
                        }
                    },
                    label = {
                        Text(stringResource(option.label), style = M3EType.action(), maxLines = 1)
                    },
                    shape = M3EShape.chip(),
                    border = if (selected) {
                        FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = true,
                            borderColor = Color.Transparent,
                            selectedBorderColor = M3EColor.accent(),
                            selectedBorderWidth = 1.5.dp
                        )
                    } else {
                        null
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = M3EColor.accent().copy(alpha = 0.16f),
                        selectedLabelColor = M3EColor.accentText()
                    )
                )
            }
        }

        val anyVisible = visibleLocal.isNotEmpty() || visibleRemote.isNotEmpty()

        when {
            query.isBlank() -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = M3ESpacing.page),
                verticalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    top = M3ESpacing.tightGap,
                    bottom = M3ESpacing.pageVertical
                )
            ) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bookmark,
                            contentDescription = null,
                            tint = M3EColor.textMuted(),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.search_idle_hint_count, library.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = M3EColor.textMuted()
                        )
                    }
                }
                if (visibleTrending.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(M3ESpacing.micro))
                        M3ESectionHeader(
                            title = stringResource(R.string.search_trending),
                            icon = Icons.Default.TrendingUp,
                            tint = M3EColor.warning()
                        )
                    }
                    itemsIndexed(
                        visibleTrending,
                        key = { _, result -> "${result.media_type}_${result.id}" }
                    ) { index, result ->
                        val mediaId = remoteMediaId(result)
                        val ownedItem = owned[mediaId]
                        SearchRow(
                            title = result.title ?: result.name ?: stringResource(R.string.search_untitled),
                            posterUrl = TMDBClient.buildPosterUrl(result.poster_path),
                            meta = remoteMeta(result),
                            rank = index + 1,
                            action = when {
                                adding == mediaId -> SearchRowAction.Adding
                                ownedItem != null -> SearchRowAction.InLibrary
                                else -> SearchRowAction.Add
                            },
                            enabled = adding != mediaId,
                            onClick = { openOrAdd(result) },
                            onAction = { openOrAdd(result) }
                        )
                    }
                }
            }

            !anyVisible -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = M3ESpacing.page)
            ) {
                when (val state = outcome) {
                    is SearchOutcome.TooShort -> EmptyState(
                        title = stringResource(R.string.search_keep_typing),
                        body = stringResource(R.string.search_keep_typing_body)
                    )

                    is SearchOutcome.NeedsKey -> EmptyState(
                        title = stringResource(R.string.search_needs_key),
                        body = stringResource(R.string.search_needs_key_body),
                        action = {
                            Button(onClick = onOpenSettings) {
                                Text(stringResource(R.string.search_open_settings))
                            }
                        }
                    )

                    is SearchOutcome.Failed -> EmptyState(
                        title = stringResource(R.string.search_unreachable),
                        body = stringResource(R.string.search_unreachable_body),
                        action = {
                            Button(onClick = { retryToken++ }) {
                                Text(stringResource(R.string.search_try_again))
                            }
                        }
                    )

                    is SearchOutcome.NoMatches -> EmptyState(
                        title = stringResource(R.string.search_no_matches, state.query),
                        body = stringResource(R.string.search_no_matches_body)
                    )

                    is SearchOutcome.Searching -> M3ETonalCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = M3ESpacing.tightGap)
                    ) {
                        Column(modifier = Modifier.padding(M3ESpacing.cardGap)) {
                            LoadingIndicator(
                                modifier = Modifier.size(32.dp),
                                color = M3EColor.accent()
                            )
                            Spacer(Modifier.height(M3ESpacing.tightGap))
                            Text(
                                text = stringResource(R.string.search_searching),
                                style = M3EType.rowTitle(),
                                color = M3EColor.text()
                            )
                            Text(
                                text = stringResource(R.string.search_looking_for, query),
                                style = M3EType.rowSupporting(),
                                color = M3EColor.textMuted()
                            )
                        }
                    }

                    is SearchOutcome.Results -> EmptyState(
                        title = stringResource(
                            R.string.search_filter_empty_title,
                            stringResource(mediaFilter.label),
                            query.trim()
                        ),
                        body = stringResource(R.string.search_filter_empty_body)
                    )

                    is SearchOutcome.Idle -> EmptyState(
                        title = stringResource(R.string.search_no_matches, query),
                        body = stringResource(R.string.search_no_matches_body)
                    )
                }
            }

            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = M3ESpacing.page),
                verticalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    top = M3ESpacing.tightGap,
                    bottom = M3ESpacing.pageVertical
                )
            ) {
                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        M3EStatusPill(
                            text = stringResource(
                                R.string.search_summary_in_library,
                                visibleLocal.size
                            )
                        )
                        M3EStatusPill(
                            text = stringResource(
                                R.string.search_summary_on_tmdb,
                                visibleRemote.size
                            )
                        )
                    }
                }
                if (visibleLocal.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(M3ESpacing.micro))
                        M3ESectionHeader(
                            title = stringResource(R.string.search_in_library),
                            icon = Icons.Default.Bookmark,
                            tint = M3EColor.accent(),
                            trailing = { M3ECountBadge(visibleLocal.size) }
                        )
                    }
                    items(visibleLocal, key = { "local_${it.id}" }) { item ->
                        val isTv = item.type.contains("TV", ignoreCase = true)
                        val year = item.releaseDate?.take(4)?.takeIf { y -> y.length == 4 && y.all(Char::isDigit) }
                        val typeLabel = if (isTv) {
                            stringResource(R.string.search_type_tv)
                        } else {
                            stringResource(R.string.search_type_movie)
                        }
                        SearchRow(
                            title = item.title,
                            posterUrl = item.posterUrl,
                            meta = if (year != null) "$typeLabel · $year" else typeLabel,
                            action = SearchRowAction.Open,
                            enabled = true,
                            onClick = { onOpen(item) },
                            onAction = { onOpen(item) }
                        )
                    }
                }
                if (visibleRemote.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(M3ESpacing.micro))
                        M3ESectionHeader(
                            title = stringResource(R.string.search_on_tmdb),
                            icon = Icons.Default.Public,
                            tint = M3EColor.positive(),
                            trailing = { M3ECountBadge(visibleRemote.size) }
                        )
                    }
                    items(
                        visibleRemote,
                        key = { "remote_${it.media_type}_${it.id}" }
                    ) { result ->
                        val mediaId = remoteMediaId(result)
                        val ownedItem = owned[mediaId]
                        SearchRow(
                            title = result.title ?: result.name ?: stringResource(R.string.search_untitled),
                            posterUrl = TMDBClient.buildPosterUrl(result.poster_path),
                            meta = remoteMeta(result),
                            action = when {
                                adding == mediaId -> SearchRowAction.Adding
                                ownedItem != null -> SearchRowAction.InLibrary
                                else -> SearchRowAction.Add
                            },
                            enabled = adding != mediaId,
                            onClick = { openOrAdd(result) },
                            onAction = { openOrAdd(result) }
                        )
                    }
                }
            }
        }
    }
    }
}

private enum class SearchRowAction { Open, Add, Adding, InLibrary }

/**
 * One tonal result row: optional rank, poster, title + type/year, and a single trailing action.
 */
@Composable
private fun SearchRow(
    title: String,
    posterUrl: String?,
    meta: String,
    action: SearchRowAction,
    enabled: Boolean,
    onClick: () -> Unit,
    onAction: () -> Unit,
    rank: Int? = null
) {
    M3ETonalCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = if (enabled) onClick else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(M3ESpacing.tightGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (rank != null) {
                Text(
                    text = rank.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    color = if (rank == 1) M3EColor.accent() else M3EColor.textMuted(),
                    maxLines = 1,
                    modifier = Modifier.width(24.dp)
                )
            }
            AsyncImage(
                model = posterUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(44.dp)
                    .height(66.dp)
                    .clip(M3EShape.chip())
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            )
            Spacer(Modifier.width(M3ESpacing.tightGap))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = M3EColor.text(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = M3EColor.textMuted(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(M3ESpacing.tightGap))
            when (action) {
                SearchRowAction.Open -> Surface(
                    onClick = onAction,
                    shape = CircleShape,
                    color = M3EColor.accent().copy(alpha = 0.14f),
                    contentColor = M3EColor.accent(),
                    modifier = Modifier.minimumInteractiveComponentSize().size(38.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = stringResource(R.string.search_open_title, title),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                SearchRowAction.Add -> Surface(
                    onClick = onAction,
                    shape = M3EShape.chip(),
                    color = M3EColor.accent().copy(alpha = 0.16f),
                    contentColor = M3EColor.accent(),
                    border = BorderStroke(1.dp, M3EColor.accent().copy(alpha = 0.36f)),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = M3ESpacing.tightGap, vertical = M3ESpacing.tightGap),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(M3ESpacing.micro)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.search_badge_add),
                            style = M3EType.action(),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                SearchRowAction.Adding -> Surface(
                    shape = M3EShape.chip(),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = M3EColor.textMuted()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = M3ESpacing.tightGap, vertical = M3ESpacing.tightGap),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(M3ESpacing.micro)
                    ) {
                        LoadingIndicator(
                            modifier = Modifier.size(14.dp),
                            color = M3EColor.textMuted()
                        )
                        Text(
                            text = stringResource(R.string.search_badge_adding),
                            style = M3EType.action()
                        )
                    }
                }

                SearchRowAction.InLibrary -> Surface(
                    shape = M3EShape.chip(),
                    color = M3EColor.positive().copy(alpha = 0.12f),
                    contentColor = M3EColor.positive(),
                    border = BorderStroke(1.dp, M3EColor.positive().copy(alpha = 0.28f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = M3ESpacing.tightGap, vertical = M3ESpacing.tightGap),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(M3ESpacing.micro)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stringResource(R.string.search_badge_in_library),
                            style = M3EType.action()
                        )
                    }
                }
            }
        }
    }
}
