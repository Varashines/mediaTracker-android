package com.vara.mediatracker.ui.m3e

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import com.vara.mediatracker.data.TrackingLogic
import com.vara.mediatracker.data.sync.SyncScheduler
import com.vara.mediatracker.ui.common.AppToast
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.R
import coil3.compose.AsyncImage
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.ui.common.HomeData
import com.vara.mediatracker.ui.common.LibraryCore
import com.vara.mediatracker.ui.common.LibraryViewModel
import com.vara.mediatracker.ui.common.ManualSync
import com.vara.mediatracker.ui.common.UpNextShortcut
import com.vara.mediatracker.ui.home.HomeEligibility
import com.vara.mediatracker.ui.library.LibraryFacet
import com.vara.mediatracker.ui.library.LibraryFilters
import com.vara.mediatracker.ui.library.LibraryFiltersSaver
import com.vara.mediatracker.ui.library.LibraryQuery
import com.vara.mediatracker.ui.common.rememberHaptics
import java.time.Year
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.ui.theme.AppTextStyles
import com.vara.mediatracker.ui.theme.ExpressiveShapes

@Composable
internal fun LibrarySection(
    core: LibraryCore,
    onOpen: (MediaItemEntity) -> Unit,
    onHub: () -> Unit,
    onSearch: () -> Unit
) {
    // A cold start renders the empty state before Room answers — "0 titles", "Your library is up
    // to date" — which reads as an empty library rather than a loading one.
    if (!core.loaded) {
        M3ESkeleton()
        return
    }

    // Real filtering and sorting: LibraryQuery is the same pure routine the shipping Library uses,
    // including its sort orders, rather than a second set invented for this screen.
    // The whole filter set is held (and saved through LibraryFiltersSaver) rather than two plain
    // values: the facets the sheet offers have to survive opening a title, and the Mac's facets
    // need somewhere to live. Same reason as the Hub's tab.
    var filters by rememberSaveable(stateSaver = LibraryFiltersSaver) {
        mutableStateOf(LibraryFilters())
    }
    var filterSheet by rememberSaveable { mutableStateOf(false) }
    // Posters alone fail for titles whose artwork tells you nothing. The list is one column of the
    // same grid rather than a second screen, so the filters, the sort and the scroll position cannot
    // diverge between the two.
    var listView by rememberSaveable { mutableStateOf(false) }
    val badgeLabels = remember(core) { core.badges.mapValues { it.value.badge.label } }
    val library = remember(core, filters) {
        LibraryQuery.apply(core.items, "", filters, badgeLabels)
    }

    // The frame is the scaffold's; the block at the top is not a header but a control panel — the
    // view toggle, the way into the other three views, and both filters — so it keeps its own slot
    // rather than being squeezed into a title's trailing area.
    GridScaffold(
        title = stringResource(R.string.library_title),
        columns = if (listView) 1 else 3,
        header = false,
        horizontalArrangement = Arrangement.spacedBy(M3ESpacing.inlineGap)
    ) {
        // A lazy item's content is not a container: several children are drawn at the same
        // offset. Anything with more than one visible child has to bring its own Column.
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Spacer(Modifier.height(M3ESpacing.pageVertical))
                M3EScreenHeader(
                    eyebrow = pluralStringResource(R.plurals.library_titles, library.size, library.size),
                    title = stringResource(R.string.library_title),
                    dense = true,
                    trailing = {
                        val switchLabel = stringResource(
                            if (listView) R.string.library_switch_to_grid else R.string.library_switch_to_list
                        )
                        val haptics = rememberHaptics()
                        M3ETooltip(text = switchLabel) {
                            FilledTonalIconButton(
                                onClick = {
                                    haptics.tap()
                                    listView = !listView
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (listView) {
                                        Icons.Default.GridView
                                    } else {
                                        Icons.AutoMirrored.Filled.List
                                    },
                                    contentDescription = switchLabel,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                )
                Spacer(Modifier.height(M3ESpacing.tightGap))
                LibraryHubCard(onClick = onHub)
                Spacer(Modifier.height(M3ESpacing.tightGap))
                val typeLabel = when (filters.type) {
                    "Movies" -> stringResource(R.string.library_type_movies)
                    "TV Shows" -> stringResource(R.string.library_type_tv)
                    else -> stringResource(R.string.library_type_all)
                }
                val sortLabel = when (filters.sort) {
                    LibraryFilters.SORT_TITLE -> stringResource(R.string.library_sort_title)
                    LibraryFilters.SORT_RELEASE -> stringResource(R.string.library_sort_release)
                    LibraryFilters.SORT_WATCHED -> stringResource(R.string.library_sort_watched)
                    else -> stringResource(R.string.library_sort_recent)
                }
                val hasStateFilter = filters.state != LibraryFilters.STATE_ALL
                val filterCount = filters.activeCount + if (hasStateFilter) 1 else 0
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap)
                ) {
                    LibraryMenuButton(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.Category,
                        label = typeLabel,
                        options = listOf(
                            LibraryFilters.TYPE_ALL to stringResource(R.string.library_type_all),
                            "Movies" to stringResource(R.string.library_type_movies),
                            "TV Shows" to stringResource(R.string.library_type_tv)
                        ),
                        selected = filters.type,
                        onSelect = { filters = filters.copy(type = it) }
                    )
                    LibraryMenuButton(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.SwapVert,
                        label = sortLabel,
                        options = listOf(
                            LibraryFilters.SORT_RECENT to stringResource(R.string.library_sort_recent),
                            LibraryFilters.SORT_TITLE to stringResource(R.string.library_sort_title),
                            LibraryFilters.SORT_RELEASE to stringResource(R.string.library_sort_release),
                            LibraryFilters.SORT_WATCHED to stringResource(R.string.library_sort_watched)
                        ),
                        selected = filters.sort,
                        onSelect = { filters = filters.copy(sort = it) }
                    )
                    LibraryFilterButton(
                        modifier = Modifier.weight(1f),
                        count = filterCount,
                        onClick = { filterSheet = true }
                    )
                }
                if (filterCount > 0) {
                    Spacer(Modifier.height(M3ESpacing.tightGap))
                    ActiveFilterChips(
                        filters = filters,
                        onFiltersChange = { filters = it }
                    )
                }
                Spacer(Modifier.height(M3ESpacing.cardGap))
            }
        }

        // Two different kinds of nothing. An empty library needs a way in; an empty *filter* needs
        // to say the filters are the reason, or it looks like the library vanished.
        if (core.items.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    title = stringResource(R.string.library_empty_title),
                    body = stringResource(R.string.library_empty_body),
                    action = {
                        Button(onClick = onSearch) { Text(stringResource(R.string.library_search)) }
                    }
                )
            }
        } else if (library.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    title = stringResource(R.string.library_filter_empty_title),
                    body = stringResource(R.string.library_filter_empty_body)
                )
            }
        }

        items(library, key = { it.id }) { item ->
            if (listView) {
                TitleRow(
                    item = item,
                    trailing = Icons.Default.ChevronRight,
                    onClick = { onOpen(item) },
                    subtitle = "${item.type} · ${item.state}"
                )
            } else {
                val hero = rememberTileOrigin(item.id)
                M3EArtworkCard(title = item.title, onClick = { hero.record(); onOpen(item) }) {
                    PosterTile(
                        posterUrl = item.posterUrl,
                        title = item.title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                            .then(hero.modifier)
                    )
                }
            }
        }
    }

    if (filterSheet) {
        LibraryFilterSheet(
            filters = filters,
            library = core.items,
            onChange = { filters = it },
            onDismiss = { filterSheet = false }
        )
    }
}

/**
 * The Hub entry: one expressive destination card rather than a shortcut pill beside two others.
 */
@Composable
private fun LibraryHubCard(onClick: () -> Unit) {
    val shape = ExpressiveShapes.AsymCard
    Surface(
        onClick = onClick,
        shape = shape,
        color = M3EColor.card(),
        border = BorderStroke(1.dp, M3EColor.accent().copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            M3EColor.accent().copy(alpha = 0.18f),
                            M3EColor.accent().copy(alpha = 0.04f),
                            M3EColor.card()
                        )
                    )
                )
                .padding(horizontal = M3ESpacing.cardGap, vertical = M3ESpacing.inlineGap)
                .heightIn(min = 72.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(M3EColor.accent().copy(alpha = 0.20f), ExpressiveShapes.AsymCard),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = M3EColor.accent(),
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(M3ESpacing.cardGap))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.library_hub_kicker).uppercase(),
                    style = AppTextStyles.MonoLabel,
                    color = M3EColor.accentText()
                )
                Text(
                    text = stringResource(R.string.library_hub_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = M3EColor.text(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.library_hub_meta),
                    style = MaterialTheme.typography.bodySmall,
                    color = M3EColor.textMuted(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(M3ESpacing.tightGap))
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(M3EColor.accent().copy(alpha = 0.18f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = M3EColor.accent(),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/** A tonal pill control that opens a Material dropdown menu. */
@Composable
private fun LibraryMenuButton(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    label: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = true },
            shape = M3EShape.chip(),
            color = M3EColor.card(),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .heightIn(min = 42.dp)
                    .padding(horizontal = M3ESpacing.tightGap),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = M3EColor.textMuted(),
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = label,
                    style = M3EType.action(),
                    color = M3EColor.text(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(3.dp))
                Icon(
                    imageVector = Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = M3EColor.textMuted(),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { (value, display) ->
                DropdownMenuItem(
                    text = { Text(display, style = M3EType.action()) },
                    trailingIcon = if (value == selected) {
                        {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = M3EColor.accent(),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        expanded = false
                        onSelect(value)
                    }
                )
            }
        }
    }
}

/** The Filters control: tonal until facets are active, then accent tinted with a count badge. */
@Composable
private fun LibraryFilterButton(
    modifier: Modifier = Modifier,
    count: Int,
    onClick: () -> Unit
) {
    val active = count > 0
    Surface(
        onClick = onClick,
        shape = M3EShape.chip(),
        color = if (active) M3EColor.accent().copy(alpha = 0.14f) else M3EColor.card(),
        border = BorderStroke(
            1.dp,
            if (active) M3EColor.accent().copy(alpha = 0.32f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 42.dp)
                .padding(horizontal = M3ESpacing.tightGap),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.FilterList,
                contentDescription = null,
                tint = if (active) M3EColor.accent() else M3EColor.textMuted(),
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = stringResource(R.string.library_filters),
                style = M3EType.action(),
                color = if (active) M3EColor.accentText() else M3EColor.text(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (count > 0) {
                Spacer(Modifier.width(5.dp))
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .background(M3EColor.accent(), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** Active filters as removable chips; only rendered when at least one facet is set. */
@Composable
private fun ActiveFilterChips(
    filters: LibraryFilters,
    onFiltersChange: (LibraryFilters) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap),
        verticalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap)
    ) {
        if (filters.state != LibraryFilters.STATE_ALL) {
            ActiveFilterChip(
                label = "${stringResource(R.string.library_status)}: ${filters.state}",
                onRemove = {
                    onFiltersChange(filters.copy(state = LibraryFilters.STATE_ALL))
                }
            )
        }
        LibraryFacet.entries.forEach { facet ->
            filters.selection(facet).forEach { value ->
                ActiveFilterChip(
                    label = "${facet.title.removeSuffix("s")}: $value",
                    onRemove = { onFiltersChange(filters.toggle(facet, value)) }
                )
            }
        }
        TextButton(
            onClick = {
                onFiltersChange(
                    filters.copy(state = LibraryFilters.STATE_ALL).clearedFacets()
                )
            }
        ) {
            Text(stringResource(R.string.library_filters_clear), style = M3EType.action())
        }
    }
}

@Composable
private fun ActiveFilterChip(label: String, onRemove: () -> Unit) {
    Surface(
        onClick = onRemove,
        shape = M3EShape.chip(),
        color = M3EColor.accent().copy(alpha = 0.14f),
        border = BorderStroke(1.dp, M3EColor.accent().copy(alpha = 0.28f)),
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = M3ESpacing.tightGap, vertical = M3ESpacing.micro),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(M3ESpacing.micro)
        ) {
            Text(
                text = label,
                style = M3EType.action(),
                color = M3EColor.accentText(),
                maxLines = 1
            )
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.library_remove_filter, label),
                tint = M3EColor.accent(),
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

/**
 * The Library's facets, grouped like the Mac's filter bar: status, grouping, then one
 * multi-select group per facet. Counts are taken from the library before filtering, so a
 * chip always says how many titles choosing it would reach.
 */
@Composable
private fun LibraryFilterSheet(
    filters: LibraryFilters,
    library: List<MediaItemEntity>,
    onChange: (LibraryFilters) -> Unit,
    onDismiss: () -> Unit
) {
    M3ESheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = M3ESpacing.page),
            verticalArrangement = Arrangement.spacedBy(M3ESpacing.cardGap)
        ) {
            Text(
                text = stringResource(R.string.library_filters),
                style = M3EType.sectionTitle(),
                color = M3EColor.text()
            )

            FilterGroup(stringResource(R.string.library_status)) {
                ChipRow(
                    options = LibraryFilters.STATES,
                    selected = filters.state,
                    onSelect = { onChange(filters.copy(state = it)) }
                )
            }

            FilterGroup(stringResource(R.string.library_group_by)) {
                ChipRow(
                    options = LibraryFilters.GROUPS,
                    selected = filters.groupBy,
                    onSelect = { onChange(filters.copy(groupBy = it)) }
                )
            }

            LibraryFacet.entries.forEach { facet ->
                val counts = LibraryQuery.facetCounts(library, facet)
                if (counts.isNotEmpty()) {
                    FilterGroup(facet.title) {
                        FacetChips(
                            counts = counts,
                            selected = filters.selection(facet),
                            onToggle = { onChange(filters.toggle(facet, it)) }
                        )
                    }
                }
            }
            Spacer(Modifier.height(M3ESpacing.tightGap))
        }
    }
}

@Composable
private fun FilterGroup(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap)) {
        Text(text = title, style = M3EType.groupLabel(), color = M3EColor.textMuted())
        content()
    }
}

@Composable
private fun FacetChips(
    counts: List<Pair<String, Int>>,
    selected: Set<String>,
    onToggle: (String) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap),
        verticalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap)
    ) {
        // The most common values come first, so a long genre or provider list is
        // readable before it is exhaustive.
        counts.take(30).forEach { (value, count) ->
            FilterChip(
                selected = value in selected,
                onClick = { onToggle(value) },
                label = {
                    Text(
                        text = "$value ($count)",
                        style = M3EType.action(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                shape = M3EShape.chip()
            )
        }
    }
}

@Composable
internal fun FinishedSection(library: List<MediaItemEntity>, onOpen: (MediaItemEntity) -> Unit) {
    val finished = remember(library) {
        library.filter { it.state.equals("Completed", true) }
            .sortedByDescending { it.lastStateChangeDate ?: it.lastInteractionDate ?: "" }
    }
    ScreenScaffold(
        title = stringResource(R.string.nav_parent_finished),
        eyebrow = pluralStringResource(R.plurals.library_watched, finished.size, finished.size),
        compact = true
    ) {
        if (finished.isEmpty()) {
            item {
                EmptyState(
                    title = stringResource(R.string.library_finished_empty_title),
                    body = stringResource(R.string.library_finished_empty_body)
                )
            }
        }
        items(finished, key = { it.id }) { item ->
            TitleRow(item, trailing = Icons.Default.Check, onClick = { onOpen(item) })
        }
    }
}

/** One of the Library's two ways into a view that is not a section. */
@Composable
internal fun LibraryShortcut(icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = M3EShape.chip(),
        color = M3EColor.card(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = M3ESpacing.cardGap, vertical = M3ESpacing.tightGap),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = M3EColor.textMuted(),
                modifier = Modifier.size(18.dp)
            )
            Text(text = label, style = M3EType.action(), color = M3EColor.text())
        }
    }
}

/** A wrapping row of single-select chips, for the Library's type and sort controls. */
@Composable
internal fun ChipRow(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap),
        verticalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap)
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(option, style = M3EType.action()) },
                shape = M3EShape.chip()
            )
        }
    }
}

/**
 * Fades its content in on first composition.
 *
 * Deliberately *not* an `AnimatedContent`. That composes the outgoing and incoming trees together
 * during a transition, and the section tree contains a `SaveableStateProvider` — two of them alive
 * at once, handed the same key, which Compose rejects outright ("Key 0 was used multiple times").
 * The crash was structural, not incidental.
 *
 * This wraps nothing: the outgoing section is disposed as usual and the incoming one animates its
 * own alpha up. Same effect, one tree alive at a time.
 */
@Composable
internal fun FadeIn(key: Any?, rise: Dp = 0.dp, content: @Composable () -> Unit) {
    // Keyed, and that is the whole point of the parameter: unkeyed, this ran once on first
    // composition and never again, so changing what is inside it animated nothing. The fade
    // appeared to work only because it was never watched twice.
    var shown by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) { shown = true }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(durationMillis = if (rise > 0.dp) 240 else 180),
        label = "sectionFade"
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            // Both the fade and the rise are set in the draw phase, not in composition. Reading
            // `progress` for `.alpha`/`.offset` put it in composition, so every frame of the
            // animation recomposed the whole section it was covering — the animation raced the
            // work it was meant to hide. In `graphicsLayer` the read happens at draw time and the
            // subtree is never re-invoked.
            .graphicsLayer {
                alpha = progress
                // A rise, when one is asked for: search comes up from the pill that opened it
                // rather than appearing over the sections. Not a morph — that needs a
                // shared-element transition — but it reads as the same movement.
                translationY = rise.toPx() * (1f - progress)
            }
    ) { content() }
}

// MARK: - Building blocks

/** One tonal card per row: poster, title, supporting line, trailing action. */
@Composable
internal fun TitleRow(
    item: MediaItemEntity,
    trailing: ImageVector,
    onClick: (() -> Unit)? = null,
    subtitle: String? = null
) {
    val hero = rememberTileOrigin(item.id)
    M3ETonalCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = if (onClick == null) null else { { hero.record(); onClick() } }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(M3ESpacing.inlineGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PosterTile(
                posterUrl = item.posterUrl,
                title = item.title,
                decorative = true,
                modifier = Modifier
                    .width(44.dp)
                    .height(66.dp)
                    .then(hero.modifier)
            )
            Spacer(Modifier.width(M3ESpacing.inlineGap))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = M3EType.rowTitleStrong(),
                    color = M3EColor.text(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle ?: "${item.type} · ${item.state}",
                    style = M3EType.rowSupporting(),
                    color = M3EColor.textMuted(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(M3ESpacing.tightGap))
            Icon(trailing, contentDescription = null, tint = M3EColor.accent())
        }
    }
}

