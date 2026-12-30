package com.vara.mediatracker.ui.reel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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

private val reelSorts = listOf("Recent", "Title", "Year")

private val reelStatuses = listOf(
    "" to "All",
    "Watching" to "Watching",
    "Wishlist" to "Wishlist",
    "On Hold" to "On hold",
    "Completed" to "Finished",
)

internal fun stateLabel(state: String): String = when (state) {
    "Active", "Re-watching" -> "Watching"
    "On Hold" -> "On hold"
    "Completed" -> "Finished"
    "Wishlist" -> "Wishlist"
    "Dropped" -> "Dropped"
    else -> state
}

private fun matchesStatus(item: MediaItemEntity, status: String): Boolean = when (status) {
    "" -> true
    "Watching" -> item.state == "Active" || item.state == "Re-watching"
    else -> item.state.equals(status, ignoreCase = true)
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

internal fun sortAndFilterLibrary(
    items: List<MediaItemEntity>,
    typeSel: Int,
    statusSel: String,
    sortSel: Int,
): List<MediaItemEntity> {
    val filtered = items.filter { item ->
        when (typeSel) {
            1 -> !item.isTv()
            2 -> item.isTv()
            else -> true
        }
    }.filter { matchesStatus(it, statusSel) }
    return when (sortSel) {
        1 -> filtered.sortedBy { it.title.lowercase() }
        2 -> filtered.sortedByDescending { it.releaseDate ?: "" }
        else -> filtered.sortedByDescending { it.lastInteractionDate ?: it.dateAdded ?: "" }
    }
}

@Composable
fun ReelLibrary(
    core: LibraryCore,
    onOpen: (MediaItemEntity) -> Unit,
    onSearch: () -> Unit,
) {
    val c = Reel.colors
    var typeSel by rememberSaveable { mutableIntStateOf(0) }
    var statusSel by rememberSaveable { mutableStateOf("") }
    var sortSel by rememberSaveable { mutableIntStateOf(0) }
    var grid by rememberSaveable { mutableStateOf(true) }
    var filtersOpen by remember { mutableStateOf(false) }

    val visible = remember(core.items, typeSel, statusSel, sortSel) {
        sortAndFilterLibrary(core.items, typeSel, statusSel, sortSel)
    }
    val finished = remember(core.items) { core.items.count { it.state.equals("Completed", ignoreCase = true) } }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        ReelPageHeader(
            kicker = "${core.items.size} titles · $finished finished",
            title = "Library",
        ) {
            ReelIconBtn(Icons.Outlined.Search, onSearch, contentDescription = "Search")
            ReelIconBtn(Icons.Outlined.FilterList, { filtersOpen = true }, contentDescription = "Filters")
            ReelIconBtn(
                if (grid) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,
                { grid = !grid },
                style = IconBtnStyle.Tonal,
                contentDescription = if (grid) "List view" else "Grid view",
            )
        }

        Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            ReelSegmented(
                options = listOf("All", "Films", "TV"),
                selected = typeSel,
                onSelect = { typeSel = it },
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
                text = reelSorts[sortSel],
                small = true,
                icon = Icons.Outlined.Sort,
                onClick = { sortSel = (sortSel + 1) % reelSorts.size },
            )
            reelStatuses.drop(1).forEach { (value, label) ->
                ReelChip(
                    text = label,
                    small = true,
                    selected = statusSel == value,
                    onClick = { statusSel = if (statusSel == value) "" else value },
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
                body = "No titles match these filters. Try clearing the status or type.",
            ) {
                ReelButton(
                    "Clear filters",
                    onClick = { statusSel = ""; typeSel = 0 },
                    style = ReelButtonStyle.Soft,
                    small = true,
                )
            }
        } else if (grid) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(visible, key = { it.id }) { item ->
                    ReelPosterCard(
                        item = item,
                        width = null,
                        subtitle = posterSubtitle(item, core),
                        badge = core.badges[item.id]?.badge,
                        progress = watchProgress(item, core),
                        onClick = { onOpen(item) },
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(visible, key = { it.id }) { item ->
                    LibraryListRow(item = item, core = core, onClick = { onOpen(item) })
                }
            }
        }
    }

    if (filtersOpen) {
        ReelSheet(
            onDismiss = { filtersOpen = false },
            title = "Filters",
            subtitle = "${visible.size} of ${core.items.size} titles",
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column {
                    ReelKicker("Type")
                    Spacer(Modifier.height(6.dp))
                    ReelSegmented(
                        options = listOf("All", "Films", "TV"),
                        selected = typeSel,
                        onSelect = { typeSel = it },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Column {
                    ReelKicker("Status")
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        reelStatuses.forEach { (value, label) ->
                            ReelChip(
                                text = label,
                                small = true,
                                selected = statusSel == value,
                                onClick = { statusSel = value },
                            )
                        }
                    }
                }
                Column {
                    ReelKicker("Sort")
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        reelSorts.forEachIndexed { index, label ->
                            ReelChip(
                                text = label,
                                small = true,
                                selected = sortSel == index,
                                onClick = { sortSel = index },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReelButton(
                        "Reset",
                        onClick = { typeSel = 0; statusSel = ""; sortSel = 0 },
                        style = ReelButtonStyle.Soft,
                        modifier = Modifier.weight(1f),
                    )
                    ReelButton("Done", onClick = { filtersOpen = false }, modifier = Modifier.weight(1.4f))
                }
            }
        }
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
            .clickable(onClick = onClick)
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
                sub.uppercase().replace(" · ", " · "),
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
