package com.vara.mediatracker.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.ui.common.LibraryCore
import com.vara.mediatracker.ui.m3e.*
import com.vara.mediatracker.ui.m3e.ListLayout
import com.vara.mediatracker.ui.m3e.ListSubtitle

/** A list pushed by a rail's "See all". The subtitle is derived on render, so it stays current. */
internal data class SectionList(
    val title: String,
    val items: List<MediaItemEntity>,
    val subtitle: ListSubtitle,
    val layout: ListLayout = ListLayout.Rows
)

/**
 * A "See all" list: the titles behind a rail, as a screen.
 *
 * A rail is a top-N view of a list that is usually longer, so "See all" pushes the whole thing
 * rather than growing the rail on Home. The supporting line is whatever that rail was showing —
 * progress for one, an arrival day for another — so the list reads as a continuation of it.
 */
@Composable
internal fun M3ERoughList(
    list: SectionList,
    core: LibraryCore,
    onOpen: (MediaItemEntity) -> Unit,
    onBack: () -> Unit
) {
    when (list.layout) {
        ListLayout.Grid -> GridList(list, onOpen, onBack)
        ListLayout.Rows -> RowList(list, core, onOpen, onBack)
        ListLayout.ComingSoon -> ComingSoonList(list, core, onOpen, onBack)
    }
}

/** The Library's own presentation: three columns of posters, captions left to the long press. */
@Composable
internal fun GridList(list: SectionList, onOpen: (MediaItemEntity) -> Unit, onBack: () -> Unit) {
    val columns = adaptivePosterColumns(
        LocalConfiguration.current.screenWidthDp.dp,
        requested = 3
    )
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = Modifier
            .fillMaxSize()
            .background(M3EColor.page())
            .statusBarsPadding()
            .padding(horizontal = M3ESpacing.page),
        horizontalArrangement = Arrangement.spacedBy(M3ESpacing.inlineGap),
        verticalArrangement = Arrangement.spacedBy(M3ESpacing.cardGap)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Spacer(Modifier.height(M3ESpacing.pageVertical))
                M3EScreenHeader(
                    eyebrow = "${list.items.size} titles",
                    title = list.title,
                    // A pushed title can be a word in another script, and at display size a single
                    // word is laid out as two lines — Devanagari offers break opportunities inside
                    // a word, so "हिन्दी" split. Smaller and single-line keeps it one word.
                    compact = true
                )
            }
        }
        items(list.items, key = { it.id }) { item ->
            val hero = rememberTileOrigin(item.id)
            val year = item.releaseDate?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }
            val type = if (item.type.contains("TV", ignoreCase = true)) "TV" else "Movie"
            val meta = if (year != null) "$type · $year" else type
            M3EArtworkCard(title = item.title, onClick = { hero.record(); onOpen(item) }) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                            .shadow(5.dp, M3EShape.chip())
                            .then(hero.modifier)
                    ) {
                        PosterTile(
                            posterUrl = item.posterUrl,
                            title = item.title,
                            decorative = true,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = item.title,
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
        item(span = { GridItemSpan(maxLineSpan) }) {
            Spacer(Modifier.height(LocalNavClearance.current))
        }
    }
}

@Composable
internal fun RowList(
    list: SectionList,
    core: LibraryCore,
    onOpen: (MediaItemEntity) -> Unit,
    onBack: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(M3EColor.page())
            .statusBarsPadding()
            .padding(horizontal = M3ESpacing.page),
        verticalArrangement = Arrangement.spacedBy(M3ESpacing.cardGap)
    ) {
        item {
            Column {
                Spacer(Modifier.height(M3ESpacing.pageVertical))
                M3EScreenHeader(
                    eyebrow = "${list.items.size} titles",
                    title = list.title,
                    // A pushed title can be a word in another script, and at display size a single
                    // word is laid out as two lines — Devanagari offers break opportunities inside
                    // a word, so "हिन्दी" split. Smaller and single-line keeps it one word.
                    compact = true
                )
            }
        }
        items(list.items, key = { it.id }) { item ->
            val subtitle = when (list.subtitle) {
                ListSubtitle.Episode -> nextEpisodeSubtitle(item, core)
                ListSubtitle.Arrival -> arrivalLabel(item, core)
                ListSubtitle.None -> null
            }
            TitleRow(
                item = item,
                trailing = Icons.Default.PlayArrow,
                onClick = { onOpen(item) },
                subtitle = subtitle
            )
        }
        item { Spacer(Modifier.height(LocalNavClearance.current)) }
    }
}


/** A Coming soon list that reuses the Home date + poster cards instead of generic rows. */
@Composable
internal fun ComingSoonList(
    list: SectionList,
    core: LibraryCore,
    onOpen: (MediaItemEntity) -> Unit,
    onBack: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(M3EColor.page())
            .statusBarsPadding()
            .padding(horizontal = M3ESpacing.page),
        verticalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap)
    ) {
        item {
            Column {
                Spacer(Modifier.height(M3ESpacing.pageVertical))
                M3EScreenHeader(
                    eyebrow = "${list.items.size} titles",
                    title = list.title,
                    compact = true
                )
                Spacer(Modifier.height(M3ESpacing.tightGap))
            }
        }
        items(list.items, key = { it.id }) { item ->
            ComingSoonCard(item = item, core = core, onOpen = { onOpen(item) })
        }
        item { Spacer(Modifier.height(LocalNavClearance.current)) }
    }
}
