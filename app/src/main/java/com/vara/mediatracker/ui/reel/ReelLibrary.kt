package com.vara.mediatracker.ui.reel

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.ui.common.LibraryCore
import com.vara.mediatracker.ui.library.LibraryFacet
import com.vara.mediatracker.ui.library.LibraryFilters
import com.vara.mediatracker.ui.library.LibraryFiltersSaver
import com.vara.mediatracker.ui.library.LibraryQuery
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues

internal fun stateLabel(state: String): String = when (state) {
    "Active" -> "Watching"
    "Re-watching" -> "Re-watching"
    "On Hold" -> "On hold"
    "Completed" -> "Finished"
    "Wishlist" -> "Wishlist"
    "Dropped" -> "Dropped"
    else -> state
}

@Composable
internal fun statusColors(state: String): Pair<Color, Color> {
    val c = Reel.colors
    return when {
        state.equals("Active", true) || state.equals("Re-watching", true) -> c.sc to c.onSc
        state.equals("Completed", true) -> c.gc to c.onGc
        state.equals("On Hold", true) -> c.tc to c.onTc
        state.equals("Wishlist", true) -> c.s2 to c.ink2
        state.equals("Dropped", true) -> c.ec to c.onEc
        else -> c.s2 to c.ink2
    }
}

private val typeValues = listOf(LibraryFilters.TYPE_ALL, "Movies", "TV Shows")

private val sortOptions = listOf(
    "Recent" to LibraryFilters.SORT_RECENT,
    "Title" to LibraryFilters.SORT_TITLE,
    "Release" to LibraryFilters.SORT_RELEASE,
    "Watched" to LibraryFilters.SORT_WATCHED,
)

private val tasteOptions = listOf(
    "Loved" to "Love",
    "Liked" to "Like",
    "Disliked" to "Dislike",
)

private fun sortShortLabel(sort: String): String =
    sortOptions.firstOrNull { it.second == sort }?.first ?: "Recent"

private fun stateChipLabel(state: String): String = when (state) {
    "On Hold" -> "On hold"
    else -> state
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReelLibrary(
    core: LibraryCore,
    onOpen: (MediaItemEntity) -> Unit,
    onSearch: () -> Unit,
) {
    val c = Reel.colors
    var filters by rememberSaveable(stateSaver = LibraryFiltersSaver) { mutableStateOf(LibraryFilters()) }
    var grid by rememberSaveable { mutableStateOf(true) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var sheetOpen by remember { mutableStateOf(false) }
    var openFacet by remember { mutableStateOf<LibraryFacet?>(null) }
    var draft by remember { mutableStateOf(LibraryFilters()) }

    ReelBackHandler(enabled = searchOpen) {
        if (query.isNotEmpty()) query = "" else searchOpen = false
    }

    val badgeLabels = remember(core.badges) { core.badges.mapValues { it.value.badge.label } }
    val visible = remember(core.items, filters, badgeLabels, query) {
        LibraryQuery.apply(core.items, query, filters, badgeLabels)
    }
    val groups = remember(visible, filters.groupBy) { LibraryQuery.group(visible, filters.groupBy) }
    val grouped = filters.groupBy != LibraryFilters.GROUP_NONE
    val finished = remember(core.items) { core.items.count { it.state.equals("Completed", ignoreCase = true) } }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding()) {
        ReelPageHeader(
            kicker = "${core.items.size} titles · $finished finished",
            title = "Library",
        ) {
            ReelIconBtn(
                if (searchOpen) Icons.Outlined.Close else Icons.Outlined.Search,
                {
                    if (searchOpen) {
                        searchOpen = false
                        query = ""
                    } else {
                        searchOpen = true
                    }
                },
                contentDescription = if (searchOpen) "Close library search" else "Search library",
            )
            Box {
                ReelIconBtn(
                    Icons.Outlined.FilterList,
                    {
                        draft = filters
                        openFacet = null
                        sheetOpen = true
                    },
                    style = if (filters.activeCount > 0) IconBtnStyle.Tonal else IconBtnStyle.Soft,
                    contentDescription = "Filters",
                )
                if (filters.activeCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(17.dp)
                            .clip(CircleShape)
                            .background(c.ter),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            filters.activeCount.toString(),
                            style = ReelType.mono(8.5f, FontWeight.W600),
                            color = c.onTer,
                        )
                    }
                }
            }
            ReelIconBtn(
                if (grid) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,
                { grid = !grid },
                style = IconBtnStyle.Tonal,
                contentDescription = if (grid) "List view" else "Grid view",
            )
        }

        if (searchOpen) {
            ReelSearchField(
                query = query,
                onQueryChange = { query = it.take(60) },
                placeholder = "Search your library",
                modifier = Modifier.padding(horizontal = 16.dp).padding(top = 4.dp),
            )
        }

        Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            ReelSegmented(
                options = listOf("All", "Films", "TV"),
                selected = typeValues.indexOf(filters.type).coerceAtLeast(0),
                onSelect = { filters = filters.copy(type = typeValues[it]) },
                primary = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReelChip(
                text = sortShortLabel(filters.sort),
                small = true,
                icon = Icons.Outlined.Sort,
                onClick = {
                    val index = LibraryFilters.SORTS.indexOf(filters.sort)
                    filters = filters.copy(sort = LibraryFilters.SORTS[(index + 1) % LibraryFilters.SORTS.size])
                },
            )
            listOf("Watching", "Wishlist", "On Hold", "Completed").forEach { value ->
                ReelChip(
                    text = if (value == "Completed") "Finished" else value,
                    small = true,
                    selected = filters.state == value,
                    onClick = {
                        filters = filters.copy(state = if (filters.state == value) LibraryFilters.STATE_ALL else value)
                    },
                )
            }
            if (filters.groupBy != LibraryFilters.GROUP_NONE) {
                ReelChip(
                    text = "By ${filters.groupBy} · clear",
                    small = true,
                    selected = true,
                    onClick = { filters = filters.copy(groupBy = LibraryFilters.GROUP_NONE) },
                )
            }
        }

        if (core.loaded && core.items.isEmpty()) {
            ReelEmptyState(
                title = "Your library is empty",
                body = "Search TMDB to add your first film or show — or pair with the Mac app from Settings to bring your library across.",
            ) {
                ReelButton("Find something to watch", onSearch, icon = Icons.Outlined.Search)
            }
        } else if (visible.isEmpty()) {
            ReelEmptyState(
                title = "Nothing matches",
                body = "No titles match these filters. Try clearing them or widening the type.",
            ) {
                ReelButton(
                    "Clear filters",
                    onClick = { filters = LibraryFilters() },
                    style = ReelButtonStyle.Soft,
                    small = true,
                )
            }
        } else if (grid) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = navBottom + 88.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                groups.forEach { (groupName, groupItems) ->
                    if (grouped) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "grp_$groupName") {
                            Box(Modifier.animateItem()) { GroupHeader(groupName, groupItems.size) }
                        }
                    }
                    items(groupItems, key = { "${groupName}_${it.id}" }) { item ->
                        ReelPosterCard(
                            item = item,
                            width = null,
                            modifier = Modifier.animateItem(),
                            subtitle = posterSubtitle(item, core),
                            badge = core.badges[item.id]?.badge,
                            progress = watchProgress(item, core),
                            onClick = { onOpen(item) },
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = navBottom + 88.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                groups.forEach { (groupName, groupItems) ->
                    if (grouped) {
                        item(key = "grp_$groupName") { Box(Modifier.animateItem()) { GroupHeader(groupName, groupItems.size) } }
                    }
                    items(groupItems, key = { "${groupName}_${it.id}" }) { item ->
                        Box(Modifier.animateItem()) {
                            LibraryListRow(item = item, core = core, onClick = { onOpen(item) })
                        }
                    }
                }
            }
        }
    }

    val facetsWithValues = remember(core.items) {
        listOf(LibraryFacet.GENRE, LibraryFacet.NETWORK, LibraryFacet.YEAR, LibraryFacet.LANGUAGE, LibraryFacet.PROVIDER)
            .map { it to LibraryQuery.facetCounts(core.items, it) }
            .filter { it.second.isNotEmpty() }
    }

    if (sheetOpen) {
        val draftCount = remember(draft, core.items, badgeLabels) {
            LibraryQuery.apply(core.items, "", draft, badgeLabels).size
        }
        val activeFacet = openFacet
        if (activeFacet == null) {
            ReelSheet(
                onDismiss = { sheetOpen = false },
                title = "Filters",
                subtitle = "$draftCount of ${core.items.size} titles",
                headerAction = {
                    ReelChip("Reset", small = true, onClick = { draft = LibraryFilters() })
                },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column {
                        ReelKicker("Status")
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            LibraryFilters.STATES.forEach { value ->
                                ReelChip(
                                    text = stateChipLabel(value),
                                    small = true,
                                    selected = draft.state == value,
                                    onClick = { draft = draft.copy(state = value) },
                                )
                            }
                        }
                    }

                    Column {
                        ReelKicker("Type")
                        Spacer(Modifier.height(6.dp))
                        ReelSegmented(
                            options = listOf("All", "Films", "TV"),
                            selected = typeValues.indexOf(draft.type).coerceAtLeast(0),
                            onSelect = { draft = draft.copy(type = typeValues[it]) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Column {
                        ReelKicker("Sort by")
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            sortOptions.forEach { (label, value) ->
                                ReelChip(
                                    text = label,
                                    small = true,
                                    selected = draft.sort == value,
                                    onClick = { draft = draft.copy(sort = value) },
                                )
                            }
                        }
                    }

                    Column {
                        ReelKicker("Group by")
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            LibraryFilters.GROUPS.forEach { value ->
                                ReelChip(
                                    text = value,
                                    small = true,
                                    selected = draft.groupBy == value,
                                    onClick = { draft = draft.copy(groupBy = value) },
                                )
                            }
                        }
                    }

                    Column {
                        ReelKicker("Taste")
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            tasteOptions.forEach { (label, value) ->
                                val on = value in draft.tastes
                                ReelChip(
                                    text = label,
                                    small = true,
                                    selected = on,
                                    onClick = {
                                        draft = draft.copy(
                                            tastes = if (on) draft.tastes - value else draft.tastes + value
                                        )
                                    },
                                )
                            }
                        }
                    }

                    if (facetsWithValues.isNotEmpty()) {
                        Column {
                            ReelKicker("More filters")
                            Spacer(Modifier.height(6.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(ReelShapes.field)
                                    .background(c.s2)
                                    .padding(horizontal = 12.dp),
                            ) {
                                facetsWithValues.forEachIndexed { index, (facet, counts) ->
                                    if (index > 0) ReelDivider()
                                    val selected = draft.selection(facet)
                                    val summary = when {
                                        selected.isEmpty() -> "Any"
                                        else -> selected.take(2).joinToString(", ") { value ->
                                            if (facet == LibraryFacet.LANGUAGE) LibraryQuery.languageLabel(value) else value
                                        } + if (selected.size > 2) " +${selected.size - 2}" else ""
                                    }
                                    ReelRow(
                                        title = facet.title,
                                        subtitle = summary,
                                        trailingText = "${counts.size}",
                                        chevron = true,
                                        onClick = { openFacet = facet },
                                    )
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReelButton(
                            "Clear all",
                            onClick = { draft = LibraryFilters() },
                            style = ReelButtonStyle.Soft,
                            modifier = Modifier.weight(1f),
                        )
                        ReelButton(
                            "Show $draftCount ${if (draftCount == 1) "title" else "titles"}",
                            onClick = {
                                filters = draft
                                sheetOpen = false
                            },
                            modifier = Modifier.weight(1.5f),
                        )
                    }
                }
            }
        } else {
            val counts = facetsWithValues.firstOrNull { it.first == activeFacet }?.second.orEmpty()
            val selected = draft.selection(activeFacet)
            ReelSheet(
                onDismiss = {
                    openFacet = null
                    sheetOpen = false
                },
                title = activeFacet.title,
                subtitle = when (selected.size) {
                    0 -> "Any"
                    1 -> "1 selected"
                    else -> "${selected.size} selected"
                },
                headerAction = {
                    ReelChip("Back", small = true, onClick = { openFacet = null })
                },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        counts.forEach { (value, count) ->
                            val label = if (activeFacet == LibraryFacet.LANGUAGE) LibraryQuery.languageLabel(value) else value
                            ReelChip(
                                text = "$label · $count",
                                small = true,
                                selected = value in selected,
                                onClick = { draft = draft.toggle(activeFacet, value) },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReelButton(
                            "Clear",
                            onClick = {
                                var next = draft
                                selected.forEach { next = next.toggle(activeFacet, it) }
                                draft = next
                            },
                            style = ReelButtonStyle.Soft,
                            enabled = selected.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                        )
                        ReelButton(
                            "Done",
                            onClick = { openFacet = null },
                            modifier = Modifier.weight(1.5f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupHeader(name: String, count: Int) {
    val c = Reel.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            name,
            style = ReelType.display(20f),
            color = c.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Text("$count", style = ReelType.mono(10f), color = c.ink2, modifier = Modifier.padding(bottom = 2.dp))
    }
}

@Composable
private fun LibraryListRow(item: MediaItemEntity, core: LibraryCore, onClick: () -> Unit) {
    val c = Reel.colors
    val next = nextEpisode(item, core)
    val progress = watchProgress(item, core)
    val sub = if (item.isTv()) {
        val code = next?.let { episodeCode(it) }
        val runtime = runtimeText(next?.runtime)
        listOfNotNull(code, runtime).joinToString(" · ").ifEmpty { posterSubtitle(item, core).orEmpty() }
    } else {
        listOfNotNull("Film", yearOf(item)).joinToString(" · ")
    }
    val (pillBg, pillFg) = statusColors(item.state)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .reelClickable(pressScale = 0.985f, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .width(50.dp)
                .aspectRatio(2f / 3f)
                .clip(ReelShapes.small)
                .background(c.s3)
        ) {
            PosterArtwork(item, Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                style = ReelType.body(14f, FontWeight.W600),
                color = c.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                sub.uppercase(),
                style = ReelType.mono(10.5f),
                color = c.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
            if (progress != null) {
                ReelMeter(
                    progress,
                    Modifier.fillMaxWidth().padding(top = 7.dp),
                    track = c.s2,
                    fill = c.pri,
                    height = 4.dp,
                )
            }
        }
        Box(
            Modifier
                .clip(ReelShapes.badge)
                .background(pillBg)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(stateLabel(item.state).uppercase(), style = ReelType.mono(9f, FontWeight.W600), color = pillFg, maxLines = 1)
        }
    }
}
