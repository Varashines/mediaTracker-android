package com.vara.mediatracker.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.ui.common.HomeData
import com.vara.mediatracker.ui.common.LibraryCore
import com.vara.mediatracker.ui.m3e.*
import com.vara.mediatracker.ui.m3e.ListSubtitle

internal const val RAIL_SIZE = 5

/** A portrait carousel can show more than the five rows the other rails use. */
internal const val CONTINUE_RAIL_SIZE = 8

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
        }

        if (inProgress.isNotEmpty()) {
            item {
                Spacer(Modifier.height(M3ESpacing.tightGap))
                M3ESectionHeader(
                    "Continue watching",
                    icon = Icons.Default.PlayArrow,
                    tint = M3EColor.accent(),
                    trailing = {
                        SectionAll("Continue watching") {
                            onSeeAll("Continue watching", inProgress, ListSubtitle.Episode)
                        }
                    }
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(M3ESpacing.cardGap)) {
                    items(inProgress.take(CONTINUE_RAIL_SIZE), key = { "continue_${it.id}" }) { item ->
                        ContinueWatchingCard(
                            item = item,
                            subtitle = nextEpisodeSubtitle(item, core) ?: item.type,
                            onClick = { onOpen(item) }
                        )
                    }
                }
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
                        SectionAll("Coming soon") {
                            onSeeAll("Coming soon", comingSoon, ListSubtitle.Arrival)
                        }
                    }
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(M3ESpacing.cardGap)) {
                    items(comingSoon.take(RAIL_SIZE), key = { "soon_${it.id}" }) { item ->
                        ContinueWatchingCard(
                            item = item,
                            subtitle = comingSoonSubtitle(item, core),
                            subtitleLines = 2,
                            onClick = { onOpen(item) }
                        )
                    }
                }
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
                        SectionAll("Recently added") {
                            onSeeAll("Recently added", recentlyAdded, ListSubtitle.None)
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

/** One section's full-list action: a chevron, not a third "See all" label on the page. */
@Composable
private fun SectionAll(label: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = "See all $label",
            tint = M3EColor.textMuted()
        )
    }
}

/**
 * A Home rail card: portrait artwork, the actionable line pinned over it, then the title.
 *
 * The row form made a rail read like a settings list and spent a full-width card on one
 * title. A poster rail is what a media screen is for; the subtitle stays on the artwork
 * because "S2 E5" or the arrival day is the reason this title is in the rail at all.
 */
@Composable
internal fun ContinueWatchingCard(
    item: MediaItemEntity,
    subtitle: String?,
    subtitleLines: Int = 1,
    onClick: () -> Unit
) {
    val hero = rememberTileOrigin(item.id)
    M3EArtworkCard(
        title = item.title,
        modifier = Modifier.width(144.dp),
        onClick = { hero.record(); onClick() }
    ) {
        Column {
            Box {
                PosterTile(
                    posterUrl = item.posterUrl,
                    title = item.title,
                    decorative = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f / 3f)
                        .then(hero.modifier)
                )
                if (subtitle != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .clip(M3EShape.chip())
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Transparent,
                                        M3EColor.artworkScrim.copy(alpha = 0.82f)
                                    )
                                )
                            )
                            .padding(horizontal = M3ESpacing.tightGap, vertical = M3ESpacing.tightGap)
                    ) {
                        Text(
                            text = subtitle,
                            style = M3EType.action(),
                            color = M3EColor.onArtwork,
                            maxLines = subtitleLines,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = item.title,
                style = M3EType.rowTitleStrong(),
                color = M3EColor.text(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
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
