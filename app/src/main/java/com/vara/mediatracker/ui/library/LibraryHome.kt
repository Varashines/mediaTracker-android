package com.vara.mediatracker.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.vara.mediatracker.R
import com.vara.mediatracker.data.TrackingLogic
import com.vara.mediatracker.data.api.TMDBClient
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.ui.common.HomeData
import com.vara.mediatracker.ui.common.LibraryCore
import com.vara.mediatracker.ui.common.rememberHaptics
import com.vara.mediatracker.ui.m3e.*
import com.vara.mediatracker.ui.theme.AppTextStyles
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

internal const val RAIL_SIZE = 5

/** Continue Watching stays a short vertical list; the whole list is one tap away. */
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
    M3ETooltip(text = stringResource(R.string.sync_with_cloud)) {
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
                        contentDescription = stringResource(R.string.sync_with_cloud),
                        tint = M3EColor.text(),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

// MARK: - Sections

@Composable
internal fun HomeSection(
    container: AppContainer,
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
    val haptics = rememberHaptics()

    fun markWatched(item: MediaItemEntity) {
        haptics.toggle()
        container.appScope.launch {
            TrackingLogic.markWatched(container, item.id)
        }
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
                M3EScreenHeader(
                    eyebrow = stringResource(R.string.home_explore),
                    title = stringResource(R.string.nav_home),
                    trailing = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (inProgress.isNotEmpty()) {
                                M3EStatusPill(
                                    text = pluralStringResource(
                                        R.plurals.home_watching_count,
                                        inProgress.size,
                                        inProgress.size
                                    ),
                                    icon = Icons.Default.PlayArrow
                                )
                            }
                            SyncButton(syncing = syncing, onSync = onSync)
                        }
                    }
                )
            }
        }
        if (core.items.isEmpty()) {
            // "Your library is up to date" is the wrong story for a blank library, and the
            // banner was not even clickable — it told a new user to add something and
            // offered no way to do it. This is the same way in Library already uses.
            item {
                EmptyState(
                    title = stringResource(R.string.library_empty_title),
                    body = stringResource(R.string.library_empty_body_short),
                    action = {
                        Button(onClick = onSearch) { Text(stringResource(R.string.library_search)) }
                    }
                )
            }
        }

        if (inProgress.isNotEmpty()) {
            item {
                Spacer(Modifier.height(M3ESpacing.tightGap))
                M3ESectionHeader(
                    stringResource(R.string.rail_continue_watching),
                    icon = Icons.Default.PlayArrow,
                    tint = M3EColor.accent(),
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            M3ECountBadge(inProgress.size)
                            Spacer(Modifier.width(M3ESpacing.micro))
                            val continueLabel = stringResource(R.string.rail_continue_watching)
                            SectionAll(continueLabel) {
                                onSeeAll(continueLabel, inProgress, ListSubtitle.Episode)
                            }
                        }
                    }
                )
            }
            items(inProgress.take(CONTINUE_RAIL_SIZE), key = { "continue_${it.id}" }) { item ->
                ResumeCard(
                    item = item,
                    progress = home.showProgressMap[item.id],
                    episode = nextEpisodeFor(item, core, futureOnly = false),
                    onOpen = { onOpen(item) },
                    onMarkWatched = { markWatched(item) }
                )
            }
        }
        if (comingSoon.isNotEmpty()) {
            item {
                Spacer(Modifier.height(M3ESpacing.tightGap))
                M3ESectionHeader(
                    stringResource(R.string.rail_coming_soon),
                    icon = Icons.Default.Schedule,
                    tint = M3EColor.warning(),
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            M3ECountBadge(comingSoon.size)
                            Spacer(Modifier.width(M3ESpacing.micro))
                            val comingSoonLabel = stringResource(R.string.rail_coming_soon)
                            SectionAll(comingSoonLabel) {
                                onSeeAll(comingSoonLabel, comingSoon, ListSubtitle.Arrival)
                            }
                        }
                    }
                )
            }
            items(comingSoon.take(RAIL_SIZE), key = { "soon_${it.id}" }) { item ->
                ComingSoonCard(
                    item = item,
                    core = core,
                    onOpen = { onOpen(item) }
                )
            }
        }
        if (recentlyAdded.isNotEmpty()) {
            item {
                Spacer(Modifier.height(M3ESpacing.tightGap))
                M3ESectionHeader(
                    stringResource(R.string.rail_recently_added),
                    icon = Icons.Default.Update,
                    tint = M3EColor.positive(),
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            M3ECountBadge(recentlyAdded.size)
                            Spacer(Modifier.width(M3ESpacing.micro))
                            val recentLabel = stringResource(R.string.rail_recently_added)
                            SectionAll(recentLabel) {
                                onSeeAll(recentLabel, recentlyAdded, ListSubtitle.None)
                            }
                        }
                    }
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(M3ESpacing.cardGap)) {
                    items(recentlyAdded, key = { "recent_${it.id}" }) { item ->
                        RecentlyAddedCard(item, onClick = { onOpen(item) })
                    }
                }
            }
        }
        item { Spacer(Modifier.height(LocalNavClearance.current)) }
    }
}

/** One section's full-list action. */
@Composable
private fun SectionAll(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(stringResource(R.string.home_see_all), style = M3EType.action())
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = stringResource(R.string.see_all, label),
            tint = M3EColor.accent(),
            modifier = Modifier.size(16.dp)
        )
    }
}

/**
 * One continue-watching item: backdrop, next episode, progress and a direct mark-watched action.
 * Uses the title's backdrop (not an episode still), and tapping the row opens the title.
 */
@Composable
private fun ResumeCard(
    item: MediaItemEntity,
    progress: com.vara.mediatracker.ui.common.TVShowProgress?,
    episode: com.vara.mediatracker.data.model.EpisodeEntity?,
    onOpen: () -> Unit,
    onMarkWatched: () -> Unit
) {
    val artwork = item.backdropUrl ?: item.posterUrl
    val total = progress?.totalEpisodes ?: 0
    val watched = progress?.watchedEpisodes ?: 0
    val fraction = if (total > 0) (watched.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    val episodeCodeText = episode?.let { episodeCode(it) }
    val detailLine = if (episodeCodeText != null && total > 0) {
        "$episodeCodeText · " + stringResource(R.string.home_resume_watched, watched, total)
    } else {
        "${item.type} · ${item.state}"
    }

    M3ETonalCard(modifier = Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(M3ESpacing.tightGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(104.dp)
                    .height(64.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            ) {
                if (artwork != null) {
                    AsyncImage(
                        model = artwork,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.35f to Color.Transparent,
                                1f to M3EColor.artworkScrim.copy(alpha = 0.55f)
                            )
                        )
                )
                if (episodeCodeText != null) {
                    Surface(
                        shape = M3EShape.chip(),
                        color = M3EColor.artworkScrim.copy(alpha = 0.62f),
                        contentColor = M3EColor.onArtwork,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = episodeCodeText,
                            style = AppTextStyles.MonoLabel,
                            modifier = Modifier.padding(horizontal = M3ESpacing.micro, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = M3EColor.text(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = detailLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = M3EColor.textMuted(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (total > 0) {
                    Spacer(Modifier.height(7.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(M3EColor.accent())
                            )
                        }
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "${(fraction * 100).toInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = M3EColor.textMuted()
                        )
                    }
                }
            }
            Spacer(Modifier.width(M3ESpacing.tightGap))
            Surface(
                onClick = onMarkWatched,
                shape = CircleShape,
                color = M3EColor.accent().copy(alpha = 0.14f),
                contentColor = M3EColor.accent(),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(40.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = if (episode != null) {
                            stringResource(
                                R.string.detail_mark_watched_full,
                                episode.seasonNumber,
                                episode.episodeNumber
                            )
                        } else {
                            stringResource(R.string.detail_mark_watched)
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/** One coming-soon item: expressive date tile, arrival wording and the real network logo. */
@Composable
private fun ComingSoonCard(
    item: MediaItemEntity,
    core: LibraryCore,
    onOpen: () -> Unit
) {
    val episode = nextEpisodeFor(item, core, futureOnly = true)
    val date = remember(item, core) {
        val raw = episode?.airDate?.take(10) ?: releaseDay(item)?.take(10)
        raw?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    }
    val today = LocalDate.now()
    val isToday = date == today
    val tint = if (isToday) M3EColor.warning() else M3EColor.accent()
    val dayText = date?.dayOfMonth?.toString() ?: "—"
    val monthText = date?.format(DateTimeFormatter.ofPattern("MMM", Locale.getDefault())).orEmpty().uppercase()
    val logoUrl = item.network?.let {
        core.networkLogos[it.lowercase(Locale.US)]?.let(TMDBClient::buildLogoUrl)
    }

    M3ETonalCard(modifier = Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(M3ESpacing.tightGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .size(width = 52.dp, height = 58.dp)
                    .background(tint.copy(alpha = 0.18f), RoundedCornerShape(18.dp, 6.dp, 18.dp, 6.dp)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = dayText,
                    style = MaterialTheme.typography.titleLarge,
                    color = tint,
                    maxLines = 1
                )
                Text(
                    text = monthText,
                    style = AppTextStyles.MonoLabel,
                    color = tint,
                    maxLines = 1
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = M3EColor.text(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = comingSoonSubtitle(item, core) ?: "${item.type} · ${item.state}",
                    style = MaterialTheme.typography.bodySmall,
                    color = M3EColor.textMuted(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!item.network.isNullOrBlank()) {
                Spacer(Modifier.width(M3ESpacing.tightGap))
                Surface(
                    shape = M3EShape.chip(),
                    color = M3EColor.onArtwork.copy(alpha = 0.93f),
                    modifier = Modifier.padding(horizontal = 2.dp)
                ) {
                    if (logoUrl != null) {
                        AsyncImage(
                            model = logoUrl,
                            contentDescription = item.network,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .padding(horizontal = 7.dp, vertical = 5.dp)
                                .size(width = 48.dp, height = 14.dp)
                        )
                    } else {
                        Text(
                            text = item.network,
                            style = MaterialTheme.typography.labelSmall,
                            color = M3EColor.logoInk,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

/** Recently added: poster plus title and type/year so it never relies on long-press. */
@Composable
private fun RecentlyAddedCard(item: MediaItemEntity, onClick: () -> Unit) {
    val year = item.releaseDate?.take(4)?.takeIf { y -> y.all(Char::isDigit) }
    val meta = if (year != null) "${item.type} · $year" else item.type
    Column(modifier = Modifier.width(102.dp)) {
        PosterCard(item, width = 102.dp, onClick = onClick)
        Spacer(Modifier.height(5.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall,
            color = M3EColor.text(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = meta,
            style = MaterialTheme.typography.bodySmall,
            color = M3EColor.textMuted(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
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
