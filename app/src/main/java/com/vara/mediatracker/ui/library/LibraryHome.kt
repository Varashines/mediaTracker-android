package com.vara.mediatracker.ui.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.ui.common.HomeData
import com.vara.mediatracker.ui.common.LibraryCore
import com.vara.mediatracker.ui.m3e.*
import com.vara.mediatracker.ui.m3e.ListSubtitle

internal const val RAIL_SIZE = 5

/**
 * The one manual sync, as a symbol in the Home header.
 *
 * A cloud rather than the word "Sync": the action is the same every time, and the only thing that
 * changes is whether it is running. It sits at the top right because that is where a refresh lives
 * on every platform, and it replaces a Settings row that made an everyday action a two-screen trip.
 */
@Composable
internal fun SyncButton(syncing: Boolean, onSync: () -> Unit) {
    Surface(
        onClick = onSync,
        shape = CircleShape,
        color = M3EColor.card(),
        modifier = Modifier.minimumInteractiveComponentSize().size(44.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            if (syncing) {
                LoadingIndicator(
                    modifier = Modifier.size(20.dp),
                    color = M3EColor.accent()
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.CloudSync,
                    contentDescription = "Sync with cloud",
                    tint = M3EColor.text(),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

// MARK: - Sections

@Composable
internal fun HomeSection(
    core: LibraryCore,
    home: HomeData,
    syncing: Boolean,
    onSync: () -> Unit,
    onOpen: (MediaItemEntity) -> Unit,
    onSeeAll: (String, List<MediaItemEntity>, ListSubtitle) -> Unit,
    onSearch: () -> Unit
) {
    // A cold start renders the empty state before Room answers — "0 titles", "Your library is up
    // to date" — which reads as an empty library rather than a loading one.
    if (!core.loaded) {
        M3ESkeleton()
        return
    }

    // Rails come from the same derivations the shipping Home uses — HomeEligibility's eligibility
    // rules decide Continue watching, next-airing instants decide Coming soon — rather than this
    // sketch's own date comparisons. Which rail a title belongs in is decided there, not here.
    val inProgress = home.resumeItems
    val comingSoon = home.comingSoonItems
    val recentlyAdded = home.recentlyAddedItems
    val completed = remember(core.items) {
        core.items.count { it.state.equals("Completed", true) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = M3ESpacing.page),
        verticalArrangement = Arrangement.spacedBy(M3ESpacing.cardGap)
    ) {
        item {
            Column {
            Spacer(Modifier.height(M3ESpacing.pageVertical))
            // Search stays on the bar. Sync is here because it belongs to the library you are
            // looking at: the action and its result are on the same screen, which is why the
            // count of what moved is worth a toast rather than a trip to Settings.
            M3EScreenHeader(
                eyebrow = "Explore",
                title = "MediaTracker",
                trailing = { SyncButton(syncing = syncing, onSync = onSync) }
            )
            }
        }
        if (core.items.isEmpty()) {
            // "Your library is up to date" is the wrong story for a blank library, and the
            // banner was not even clickable — it told a new user to add something and
            // offered no way to do it. This is the same way in Library already uses.
            item {
                EmptyState(
                    title = "Your library's a blank slate.",
                    body = "Find something you love in Search and it'll settle in here.",
                    action = {
                        Button(onClick = onSearch) { Text("Search for something") }
                    }
                )
            }
        } else {
            item {
                // It says "pick up where you left off", which is an instruction — so it goes there.
                // A card that reads as a call to action and does nothing is worse than no card.
                EmphasisBanner(
                    count = inProgress.size,
                    onClick = if (inProgress.isNotEmpty()) {
                        { onSeeAll("Continue watching", inProgress, ListSubtitle.Episode) }
                    } else {
                        null
                    }
                )
            }
        }


        if (inProgress.isNotEmpty()) {
            item {
                Spacer(Modifier.height(M3ESpacing.tightGap))
                M3ESectionHeader(
                    "Continue watching",
                    icon = Icons.Default.PlayArrow,
                    tint = M3EColor.accent(),
                    trailing = {
                        TextButton(onClick = { onSeeAll("Continue watching", inProgress, ListSubtitle.Episode) }) {
                            Text("See all")
                        }
                    }
                )
            }
            // Each rail is namespaced. Three `items` blocks in one LazyColumn share a single key
            // space, and a show can legitimately be in two of them at once — in progress *and*
                    // airing soon — which put the same id in the list twice.
            items(inProgress.take(RAIL_SIZE), key = { "continue_${it.id}" }) { item ->
                TitleRow(
                    item = item,
                    trailing = Icons.Default.PlayArrow,
                    onClick = { onOpen(item) },
                    subtitle = nextEpisodeSubtitle(item, core)
                )
            }
        }
        if (comingSoon.isNotEmpty()) {
            item {
                Spacer(Modifier.height(M3ESpacing.tightGap))
                M3ESectionHeader(
                    "Coming soon",
                    icon = Icons.Default.Schedule,
                    tint = M3EColor.warning(),
                    trailing = {
                        TextButton(onClick = { onSeeAll("Coming soon", comingSoon, ListSubtitle.Arrival) }) {
                            Text("See all")
                        }
                    }
                )
            }
            items(comingSoon.take(RAIL_SIZE), key = { "soon_${it.id}" }) { item ->
                TitleRow(
                    item = item,
                    trailing = Icons.Default.Schedule,
                    onClick = { onOpen(item) },
                    subtitle = comingSoonSubtitle(item, core)
                )
            }
        }
        if (recentlyAdded.isNotEmpty()) {
            item {
                Spacer(Modifier.height(M3ESpacing.tightGap))
                M3ESectionHeader(
                    "Recently added",
                    icon = Icons.Default.Update,
                    tint = M3EColor.positive(),
                    trailing = {
                        TextButton(onClick = { onSeeAll("Recently added", recentlyAdded, ListSubtitle.None) }) {
                            Text("See all")
                        }
                    }
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(M3ESpacing.cardGap)) {
                    items(recentlyAdded, key = { "recent_${it.id}" }) { item ->
                        PosterCard(item, width = 120.dp, onClick = { onOpen(item) })
                    }
                }
            }
        }
        item { Spacer(Modifier.height(LocalNavClearance.current)) }
    }
}

@Composable
internal fun PosterCard(item: MediaItemEntity, width: Dp, onClick: (() -> Unit)? = null) {
    val hero = rememberTileOrigin(item.id)
    M3EArtworkCard(
        title = item.title,
        modifier = Modifier.width(width),
        onClick = if (onClick == null) null else { { hero.record(); onClick() } }
    ) {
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
