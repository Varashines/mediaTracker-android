package com.vara.mediatracker.ui.detail

import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.R
import coil3.compose.AsyncImage
import com.vara.mediatracker.data.api.TMDBCastMember
import com.vara.mediatracker.data.api.TMDBClient
import com.vara.mediatracker.data.api.TMDBSearchItem
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.ui.m3e.*
import com.vara.mediatracker.ui.theme.AppMotion


internal enum class DetailSection(@androidx.annotation.StringRes val label: Int) {
    Seasons(R.string.detail_tab_seasons),
    Info(R.string.detail_tab_info),
    Overview(R.string.detail_tab_overview),
    Related(R.string.detail_tab_related)
}

internal fun LazyListScope.detailSeasons(
    seasons: List<Int>,
    currentSeason: Int,
    seasonEpisodes: List<EpisodeEntity>,
    onPickSeason: () -> Unit,
    onSeasonWatched: (Boolean) -> Unit,
    onEpisodeWatched: (EpisodeEntity, Boolean) -> Unit
) {
    // The heading and its button pin, so the season you are reading is never a
    // question. The picker under it does not: it is set once a visit, and pinning it too
    // would leave three pinned rows on a phone.
    stickyHeader(key = "season") {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(M3EColor.page())
                .padding(vertical = M3ESpacing.tightGap)
        ) {
            val allWatched =
                seasonEpisodes.isNotEmpty() && seasonEpisodes.all { it.isWatched }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // The heading is the picker.
                //
                // It already says which season you are in, so tapping it to change it is
                // the most direct thing there is, and the caret is what says it is
                // tappable. The pills it opens are the same ones that used to sit on the
                // page — they were not the problem, the row they occupied was, and a
                // show with thirty-one seasons turned that row into a scrubber.
                // A show with one season has nothing to pick, so the heading stays a
                // heading: no caret, and nothing to tap. Offering a picker for a list of
                // one is a control that can only disappoint.
                val canPickSeason = seasons.size > 1
                Surface(
                    onClick = onPickSeason,
                    enabled = canPickSeason,
                    shape = M3EShape.chip(),
                    color = if (canPickSeason) M3EColor.card() else Color.Transparent,
                    border = if (canPickSeason) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    } else {
                        null
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = if (canPickSeason) 12.dp else 4.dp,
                            vertical = 6.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.detail_season_number, currentSeason),
                            style = M3EType.sectionTitle(),
                            color = M3EColor.text(),
                            modifier = Modifier.semantics { heading() }
                        )
                        if (canPickSeason) {
                            Spacer(Modifier.width(M3ESpacing.micro))
                            Icon(
                                imageVector = Icons.Default.ExpandMore,
                                contentDescription = stringResource(R.string.detail_change_season),
                                tint = M3EColor.accent(),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                // A split button: the action the heading is about, and the other
                // direction of it in the menu. The primary is what you mean nine times
                // in ten, so it gets the face; "the opposite of this" is a menu item,
                // not a second button competing with it.
                // One button, not two. The menu held the opposite of the button that
                // was already on screen, so it offered "mark all watched" beside a
                // "watch season" button and "clear all" beside a "clear season" one:
                // the same action, twice, with the second hidden behind a chevron.
                Button(
                    onClick = { onSeasonWatched(!allWatched) },
                    colors = tintedButtonColors()
                ) {
                    Text(
                        text = if (allWatched) {
                            stringResource(R.string.detail_clear_season)
                        } else {
                            stringResource(R.string.detail_watch_season)
                        },
                        style = M3EType.action()
                    )
                }
            }
        }
    }
    if (seasonEpisodes.isEmpty()) {
        item {
            M3ETonalCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.detail_no_episodes),
                    style = M3EType.rowSupporting(),
                    color = M3EColor.textMuted(),
                    modifier = Modifier.padding(M3ESpacing.cardGap)
                )
            }
        }
    } else {
        val nextEpisodeId = seasonEpisodes.firstOrNull { !it.isWatched }?.uniqueId
        items(
            items = seasonEpisodes,
            key = { it.uniqueId }
        ) { episode ->
            EpisodeRow(
                episode = episode,
                watched = episode.isWatched,
                isNext = !episode.isWatched && episode.uniqueId == nextEpisodeId,
                onToggle = { onEpisodeWatched(episode, it) }
            )
        }
    }
}

internal fun LazyListScope.detailInfo(
    item: MediaItemEntity,
    ordered: List<EpisodeEntity>,
    cast: List<TMDBCastMember>,
    firstWatch: String? = null,
    rewatchCount: Int = 0
) {
    item {
        Column(verticalArrangement = Arrangement.spacedBy(M3ESpacing.cardGap)) {
            if (item.overview.isNotBlank()) {
                M3ETonalCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(M3ESpacing.cardGap)) {
                        Text(
                            text = stringResource(R.string.detail_synopsis).uppercase(),
                            style = M3EType.groupLabel(),
                            color = M3EColor.textMuted()
                        )
                        Spacer(Modifier.height(M3ESpacing.tightGap))
                        Text(
                            text = item.overview,
                            style = M3EType.rowSupporting(),
                            color = M3EColor.textMuted()
                        )
                    }
                }
            }
            M3ESectionHeader(
                stringResource(R.string.detail_details),
                icon = Icons.Default.Info,
                tint = M3EColor.textMuted()
            )
            M3ETonalCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(vertical = M3ESpacing.tightGap)) {
                    // Read once: `item` is a delegated property, so its fields cannot
                    // be smart-cast after a null check.
                    val orderedCount = ordered.size
                    val watchedCount = ordered.count { it.isWatched }
                    val genres = item.genres
                    val network = item.network
                    val released = item.releaseDate
                    if (orderedCount > 0) {
                        DetailRow(
                            stringResource(R.string.detail_progress),
                            stringResource(
                                R.string.detail_progress_value,
                                watchedCount,
                                orderedCount
                            )
                        )
                    }
                    if (!genres.isNullOrBlank()) {
                        DetailRow(stringResource(R.string.detail_genres), genres, lines = 2)
                    }
                    if (!network.isNullOrBlank()) DetailRow(stringResource(R.string.detail_network), network)
                    if (!released.isNullOrBlank()) {
                        DetailRow(
                            stringResource(R.string.detail_released),
                            indianDate(released) ?: released
                        )
                        // One tap into the calendar the user already has, rather than
                        // another reminder system inside the app.
                        val calendarContext = LocalContext.current
                        val resources = LocalResources.current
                        val releaseDay = remember(released) { isoDay(released) }
                        if (releaseDay != null) {
                            TextButton(
                                onClick = {
                                    calendarContext.startActivity(
                                        Intent(Intent.ACTION_INSERT).apply {
                                            data = CalendarContract.Events.CONTENT_URI
                                            putExtra(
                                                CalendarContract.Events.TITLE,
                                                resources.getString(R.string.detail_release_calendar, item.title)
                                            )
                                            putExtra(CalendarContract.Events.ALL_DAY, true)
                                            putExtra(
                                                CalendarContract.EXTRA_EVENT_BEGIN_TIME,
                                                releaseDay.atStartOfDay()
                                                    .atZone(java.time.ZoneId.systemDefault())
                                                    .toInstant().toEpochMilli()
                                            )
                                        }
                                    )
                                },
                                modifier = Modifier.padding(start = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarMonth,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.detail_add_to_calendar), style = M3EType.action())
                            }
                        }
                    }
                    val firstWatchLabel = localDateLabel(firstWatch)
                    if (firstWatchLabel != null) {
                        DetailRow(stringResource(R.string.detail_first_watched), firstWatchLabel)
                    }
                    if (rewatchCount > 0) {
                        DetailRow(
                            stringResource(R.string.detail_rewatches),
                            rewatchCount.toString()
                        )
                    }
                    DetailRow(
                        stringResource(R.string.detail_added),
                        indianDate(item.dateAdded) ?: "—",
                        divider = false
                    )
                }
            }

            if (cast.isNotEmpty()) {
                M3ESectionHeader(
                    stringResource(R.string.detail_cast),
                    icon = Icons.Default.People,
                    tint = M3EColor.positive()
                )
                // A strip, because a cast is browsed sideways: you are looking for a
                // face, not reading a list, and a horizontal run shows far more of them
                // in the same height.
                LazyRow(horizontalArrangement = Arrangement.spacedBy(M3ESpacing.cardGap)) {
                    items(cast.take(15), key = { it.id }) { member ->
                        CastCard(member)
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.detailRelated(
    related: List<TMDBSearchItem>,
    onOpenRelated: (TMDBSearchItem) -> Unit
) {
    // No heading: the posters are already in a row under the cast, and the section
    // announces itself.
    if (related.isEmpty()) {
        item {
            M3ETonalCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.detail_nothing_related),
                    style = M3EType.rowSupporting(),
                    color = M3EColor.textMuted(),
                    modifier = Modifier.padding(M3ESpacing.cardGap)
                )
            }
        }
    } else {
        // Rows of three, built here rather than by the grid. A row of weighted cards
        // each carrying its own aspect ratio is the same shape the grid gave them, and
        // it is what a column can hold.
        related.chunked(3).forEach { row ->
            item(key = "related_${row.first().media_type}_${row.first().id}") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(M3ESpacing.inlineGap)
                ) {
                    row.forEach { result ->
                        RelatedCard(
                            result = result,
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenRelated(result) }
                        )
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
internal fun EpisodeRow(
    episode: EpisodeEntity,
    watched: Boolean,
    isNext: Boolean = false,
    onToggle: (Boolean) -> Unit
) {
    // The checkbox owns the tick; the row carries the state change as a slow tint, so a
    // binge of taps reads as things settling rather than cards snapping between two looks.
    val rowColor by animateColorAsState(
        targetValue = when {
            watched -> M3EColor.positive().copy(alpha = 0.10f)
            isNext -> M3EColor.accent().copy(alpha = 0.075f)
            else -> M3EColor.card()
        },
        animationSpec = tween(AppMotion.STANDARD),
        label = "episode-row"
    )
    val numberColor by animateColorAsState(
        targetValue = if (watched) M3EColor.textMuted() else M3EColor.accentText(),
        animationSpec = tween(AppMotion.STANDARD),
        label = "episode-number"
    )
    M3ETonalCard(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isNext) {
                    Modifier.border(
                        BorderStroke(1.dp, M3EColor.accent().copy(alpha = 0.34f)),
                        M3EShape.card()
                    )
                } else {
                    Modifier
                }
            ),
        containerColor = rowColor
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        if (watched) M3EColor.positive().copy(alpha = 0.14f)
                        else M3EColor.accent().copy(alpha = 0.13f),
                        RoundedCornerShape(14.dp, 7.dp, 14.dp, 7.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.detail_episode_short, episode.episodeNumber),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = numberColor,
                    maxLines = 1
                )
            }
            Spacer(Modifier.width(M3ESpacing.inlineGap))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = episode.name.ifBlank {
                        stringResource(R.string.detail_episode_number, episode.episodeNumber)
                    },
                    style = M3EType.rowTitleStrong(),
                    color = if (watched) M3EColor.textMuted() else M3EColor.text(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val aired = indianDate(episode.airDate)
                if (!aired.isNullOrBlank() || watched || isNext) {
                    Spacer(Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!aired.isNullOrBlank()) {
                            Text(
                                text = aired,
                                style = M3EType.rowSupporting(),
                                color = M3EColor.textMuted(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (watched) {
                            Text(
                                text = stringResource(R.string.detail_watched),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = M3EColor.positive(),
                                maxLines = 1
                            )
                        } else if (isNext) {
                            Text(
                                text = stringResource(R.string.detail_up_next_label),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = M3EColor.accentText(),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            val watchedState = if (watched) {
                stringResource(R.string.detail_watched)
            } else {
                stringResource(R.string.detail_unwatched)
            }
            Checkbox(
                checked = watched,
                onCheckedChange = onToggle,
                modifier = Modifier.semantics {
                    contentDescription = episodeCheckboxContentDescription(
                        seasonNumber = episode.seasonNumber,
                        episodeNumber = episode.episodeNumber,
                        name = episode.name
                    )
                    stateDescription = watchedState
                }
            )
        }
    }
}

/** One suggestion, as the refined Library grid shows a title: poster, name and type/year. */
@Composable
internal fun RelatedCard(result: TMDBSearchItem, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val title = result.title ?: result.name ?: stringResource(R.string.search_untitled)
    val isTv = result.media_type == "tv"
    val year = (result.release_date ?: result.first_air_date)?.take(4)
        ?.takeIf { it.length == 4 && it.all(Char::isDigit) }
    val type = if (isTv) stringResource(R.string.search_type_tv) else stringResource(R.string.search_type_movie)
    val meta = if (year != null) "$type · $year" else type
    M3EArtworkCard(title = title, modifier = modifier, onClick = onClick) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .shadow(4.dp, M3EShape.chip())
            ) {
                AsyncImage(
                    model = TMDBClient.buildPosterUrl(result.poster_path),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(M3EShape.chip())
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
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
}

/** One cast member in the strip: portrait, name, and the role they played. */
@Composable
internal fun CastCard(member: TMDBCastMember) {
    Column(
        modifier = Modifier.width(84.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AsyncImage(
            model = TMDBClient.buildProfileUrl(member.profile_path),
            // Name and character are printed immediately below the portrait.
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        )
        Spacer(Modifier.height(M3ESpacing.tightGap))
        Text(
            text = member.name,
            style = M3EType.rowSupporting(),
            fontWeight = FontWeight.SemiBold,
            color = M3EColor.text(),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        val character = member.character
        if (!character.isNullOrBlank()) {
            Text(
                text = character,
                style = M3EType.rowSupporting(),
                color = M3EColor.textMuted(),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** A label/value row inside a card, spaced by the rhythm rather than by padding literals. */
@Composable
internal fun DetailRow(label: String, value: String, divider: Boolean = true, lines: Int = 1) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = M3ESpacing.cardGap, vertical = M3ESpacing.rowGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = M3EType.rowSupporting(),
                color = M3EColor.textMuted(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = value,
                style = M3EType.rowTitleStrong(),
                color = M3EColor.text(),
                maxLines = lines,
                textAlign = TextAlign.End,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(2f)
            )
        }
        if (divider) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = M3ESpacing.cardGap),
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }
    }
}
