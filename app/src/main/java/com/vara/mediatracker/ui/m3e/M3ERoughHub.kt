package com.vara.mediatracker.ui.m3e

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Recommend
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.vara.mediatracker.data.TrackingLogic
import com.vara.mediatracker.data.api.TMDBClient
import com.vara.mediatracker.data.api.TMDBSearchItem
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.util.NetworkResolver
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.ui.common.LibraryCore
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * The Hub: Smart, Discover and Collections in one place, in the [M3E] vocabulary.
 *
 * The three tabs are the app's own structure — collections belong here rather than beside it.
 * Smart counts come from the library the shell already loaded (state and taste, which the entity
 * carries) and Discover counts come from the facet columns it carries too, so nothing here needs
 * a query beyond the collections it embeds.
 *
 * The real Hub's smart categories come from `SmartCategoryMatcher`; these are the ones the data
 * obviously implies, which is enough to judge the layout. Grids are laid out by chunking into
 * rows: for six tiles, a lazy grid buys nothing and costs a second set of scope types.
 */
@Composable
internal fun M3ERoughHub(
    container: AppContainer,
    core: LibraryCore,
    snackbar: SnackbarHostState,
    /** Held by the shell, because the control that changes it is in the nav bar. */
    tab: Int = 0,
    onOpen: (MediaItemEntity) -> Unit = {},
    onOpenList: (String, List<MediaItemEntity>, ListSubtitle, ListLayout) -> Unit = { _, _, _, _ -> }
) {
    // A cold start renders the empty state before Room answers — "0 titles", "Your library is up
    // to date" — which reads as an empty library rather than a loading one.
    if (!core.loaded) {
        M3ESkeleton()
        return
    }

    val library = core.items
    val selectedTab = tab.coerceIn(0, HubTabs.lastIndex)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(M3EColor.page())
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = M3ESpacing.page)
        ) {
            Spacer(Modifier.height(M3ESpacing.pageVertical))
            M3EScreenHeader(eyebrow = "Curated", title = "Hub")
            Spacer(Modifier.height(M3ESpacing.cardGap))
        }

        // Two vertical screens, not a deck. A horizontal pager here had no user swipe
        // (it only existed to animate a tab change), while its page hosted the real
        // vertical scroller — one container too many, and one that could take a drag
        // meant for the grid. The weight is what gives the grid the room under the
        // header; fillMaxSize alone would ask for the whole parent and clip its foot.
        Box(modifier = Modifier.weight(1f)) {
            when (selectedTab) {
                0 -> SmartTab(library, core.networkLogos, container, onOpen, onOpenList)
                else -> M3ERoughCollections(
                    container = container,
                    core = core,
                    snackbar = snackbar,
                    onOpenList = onOpenList,
                    showHeader = false
                )
            }
        }
    }
}

/** A name and the titles behind it — a network, a genre, a language, a shelf. */
private data class Facet(
    val name: String,
    val items: List<MediaItemEntity>
) {
    val count: Int get() = items.size
}

private data class HubTab(val label: String, val icon: ImageVector)

private val HubTabs = listOf(
    HubTab("Smart", Icons.Default.AutoAwesome),
    HubTab("Collections", Icons.Default.Bookmarks)
)

// MARK: - Smart

/**
 * The Smart tab: one responsive poster grid, not a stack of sideways carousels.
 *
 * A facet's poster is what identifies it, so the content is a grid of posters in the same
 * three-column rhythm as the Library. Horizontal carousels made every section a hidden
 * second axis and left a tablet showing a fixed 140dp card in the corner of a wide row.
 * Here the window decides the columns, and the page has one scroll direction.
 */
@Composable
private fun SmartTab(
    library: List<MediaItemEntity>,
    networkLogos: Map<String, String>,
    container: AppContainer,
    onOpen: (MediaItemEntity) -> Unit,
    onOpenList: (String, List<MediaItemEntity>, ListSubtitle, ListLayout) -> Unit
) {
    val groups = remember(library) {
        listOf(
            Facet(
                "Continue watching",
                library.filter { it.state.equals("Active", true) || it.state.equals("Re-watching", true) }
            ),
            Facet("Loved", library.filter { it.taste.equals("Love", true) }),
            Facet("Wishlist", library.filter { it.state.equals("Wishlist", true) }),
            Facet("Finished", library.filter { it.state.equals("Completed", true) }),
            Facet("On hold", library.filter { it.state.equals("On Hold", true) }),
            Facet("Liked", library.filter { it.taste.equals("Like", true) })
        ).filter { it.items.isNotEmpty() }
    }
    val brands = remember(library) {
        facets(library.filter { it.type.contains("TV", ignoreCase = true) }) { it.network }.take(12)
    }
    val genres = remember(library) { facets(library) { it.genres }.take(12) }
    val languages = remember(library) {
        facets(library) { it.language }.take(12).map { facet -> Facet(languageName(facet.name), facet.items) }
    }
    val forYou by rememberForYouResults(library, container)
    val scope = rememberCoroutineScope()
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val columns = adaptivePosterColumns(screenWidth, requested = 3)
    val nothingToShow = groups.isEmpty() && brands.isEmpty() && genres.isEmpty() && languages.isEmpty()
    // Read before the lazy content lambda: it is not a composable scope.
    val accent = M3EColor.accent()
    val positive = M3EColor.positive()
    val warning = M3EColor.warning()

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = M3ESpacing.page),
        horizontalArrangement = Arrangement.spacedBy(M3ESpacing.inlineGap),
        verticalArrangement = Arrangement.spacedBy(M3ESpacing.cardGap)
    ) {
        if (nothingToShow && forYou.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    title = "Nothing here to explore yet.",
                    body = "Add a few titles and this fills itself in."
                )
            }
        }

        if (forYou.isNotEmpty()) {
            hubSection("For you", Icons.Default.Recommend, accent, topGap = false)
            items(forYou, key = { "foryou_${it.media_type}_${it.id}" }) { result ->
                ForYouGridCard(result) {
                    val isMovie = result.media_type == "movie"
                    val title = result.title ?: result.name ?: return@ForYouGridCard
                    val item = MediaItemEntity(
                        id = (if (isMovie) "movie_" else "tv_") + result.id,
                        title = title,
                        overview = result.overview.orEmpty(),
                        posterUrl = TMDBClient.buildPosterUrl(result.poster_path),
                        backdropUrl = TMDBClient.buildBackdropUrl(result.backdrop_path),
                        releaseDate = result.release_date ?: result.first_air_date,
                        type = if (isMovie) "Movie" else "TV",
                        state = "Wishlist",
                        dateAdded = TrackingLogic.isoNow()
                    )
                    scope.launch {
                        container.mediaDao.upsertMedia(item)
                        container.syncManager().pushMediaUpdate(
                            mediaId = item.id,
                            type = item.type,
                            state = item.state,
                            taste = item.taste,
                            isStateChange = false,
                            dateAdded = item.dateAdded
                        )
                        onOpen(item)
                    }
                }
            }
        }

        if (groups.isNotEmpty()) {
            hubSection("Your shelf", Icons.Default.AutoAwesome, accent)
            items(groups, key = { "shelf_${it.name}" }) { facet ->
                PosterFacetCard(
                    facet = facet,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f / 3f)
                        .clip(M3EShape.card()),
                    onClick = {
                        onOpenList(facet.name, facet.items, ListSubtitle.Episode, ListLayout.Grid)
                    }
                )
            }
        }
        if (brands.isNotEmpty()) {
            hubSection("Networks", Icons.Default.LiveTv, positive)
            items(brands, key = { "network_${it.name}" }) { facet ->
                PosterFacetCard(
                    facet = facet,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f / 3f)
                        .clip(M3EShape.card()),
                    logoUrl = networkLogos[facet.name.lowercase(Locale.US)]?.let(TMDBClient::buildLogoUrl),
                    onClick = {
                        onOpenList(facet.name, facet.items, ListSubtitle.Episode, ListLayout.Grid)
                    }
                )
            }
        }
        if (genres.isNotEmpty()) {
            hubSection("Genres", Icons.Default.Category, warning)
            items(genres, key = { "genre_${it.name}" }) { facet ->
                PosterFacetCard(
                    facet = facet,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f / 3f)
                        .clip(M3EShape.card()),
                    onClick = {
                        onOpenList(facet.name, facet.items, ListSubtitle.Episode, ListLayout.Grid)
                    }
                )
            }
        }
        if (languages.isNotEmpty()) {
            hubSection("Languages", Icons.Default.Language, accent)
            items(languages, key = { "language_${it.name}" }) { facet ->
                PosterFacetCard(
                    facet = facet,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f / 3f)
                        .clip(M3EShape.card()),
                    onClick = {
                        onOpenList(facet.name, facet.items, ListSubtitle.Episode, ListLayout.Grid)
                    }
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Spacer(Modifier.height(LocalNavClearance.current))
        }
    }
}

/** A full-width heading between poster rows. */
private fun LazyGridScope.hubSection(
    title: String,
    icon: ImageVector,
    tint: Color,
    topGap: Boolean = true
) {
    item(span = { GridItemSpan(maxLineSpan) }) {
        Column {
            if (topGap) Spacer(Modifier.height(M3ESpacing.cardGap))
            M3ESectionHeader(title, icon = icon, tint = tint)
            Spacer(Modifier.height(M3ESpacing.tightGap))
        }
    }
}

/**
 * A facet as the poster of its first title.
 *
 * The name and the count used to be the whole tile, which made every facet look like a statistic.
 * The poster says what the facet *is* at a glance and the label says what it is called; the count
 * stays because it is the reason to open one over another.
 */
@Composable
private fun PosterFacetCard(
    facet: Facet,
    modifier: Modifier = Modifier,
    logoUrl: String? = null,
    onClick: () -> Unit
) {
    val poster = facet.items.firstOrNull()?.posterUrl
    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(onClick = onClick)
    ) {
        if (poster != null) {
            AsyncImage(
                model = poster,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(Modifier.fillMaxSize().background(M3EColor.card()))
        }
        // The scrim is what makes white text readable on an arbitrary poster. It covers the bottom
        // third rather than the whole card, so the artwork stays artwork.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.55f to Color.Transparent,
                        1f to M3EColor.artworkScrim.copy(alpha = 0.86f)
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(M3ESpacing.inlineGap),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (logoUrl != null) {
                // The mark instead of the word: on a poster, a network's logo is what you
                // recognise, and a name under it was the same information at a lower signal.
                //
                // On a white plate, because most marks are transparent PNGs of white or black type
                // and a poster is neither. Without it an Apple TV+ logo on a dark poster is a
                // smudge, and a Netflix one on a bright poster is nothing at all.
                Box(
                    modifier = Modifier
                        .background(M3EColor.onArtwork.copy(alpha = 0.92f), M3EShape.chip())
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    AsyncImage(
                        model = logoUrl,
                        contentDescription = facet.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .height(20.dp)
                            .widthIn(max = 88.dp)
                    )
                }
            } else {
                Text(
                    text = facet.name,
                    style = M3EType.rowTitleStrong(),
                    color = M3EColor.onArtwork,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 100.dp)
                )
            }
            Text(
                text = "${facet.count}",
                style = M3EType.rowSupporting(),
                color = M3EColor.onArtwork.copy(alpha = 0.8f),
                textAlign = TextAlign.Center
            )
        }
    }
}


/**
 * TMDB's own recommendations for what this library loves most.
 *
 * Three seeds rather than one: a single seed drifts to one franchise, and the first row on a browse
 * screen that shows the same show five times is worse than no row. Anything already owned is
 * dropped — a recommendation you have is a chore, not a discovery.
 */
@Composable
private fun rememberForYouResults(
    library: List<MediaItemEntity>,
    container: AppContainer
): androidx.compose.runtime.State<List<TMDBSearchItem>> {
    val owned = remember(library) { library.map { it.id }.toSet() }
    val seeds = remember(library) {
        library
            .filter { it.taste.equals("Love", true) || it.state.equals("Completed", true) }
            .sortedByDescending { it.lastInteractionDate ?: "" }
            .take(3)
    }
    return produceState(emptyList(), seeds) {
        if (seeds.isEmpty()) return@produceState
        val client = container.tmdbClient()
        val seen = linkedSetOf<String>()
        val out = mutableListOf<TMDBSearchItem>()
        for (seed in seeds) {
            val tmdbId = MediaIds.tmdbIdOf(seed.id)
            if (tmdbId <= 0) continue
            val recs = if (seed.type.contains("TV", true)) {
                client.getTVRecommendations(tmdbId).getOrNull()
            } else {
                client.getMovieRecommendations(tmdbId).getOrNull()
            }?.results.orEmpty()
            for (rec in recs) {
                val id = (if (rec.media_type == "movie") "movie_" else "tv_") + rec.id
                if (id in owned || !seen.add(id)) continue
                out.add(rec)
            }
            if (out.size >= 12) break
        }
        value = out.take(12)
    }
}

/** A recommendation, as a poster in the same grid as the facets. */
@Composable
private fun ForYouGridCard(result: TMDBSearchItem, onClick: () -> Unit) {
    val title = result.title ?: result.name ?: "Untitled"
    M3EArtworkCard(title = title, onClick = onClick) {
        Column {
            PosterTile(
                posterUrl = TMDBClient.buildPosterUrl(result.poster_path),
                title = title,
                decorative = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = title,
                style = M3EType.rowSupporting(),
                color = M3EColor.textMuted(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** Comma-separated facet counts, most common first. */
private fun facets(
    library: List<MediaItemEntity>,
    selector: (MediaItemEntity) -> String?
): List<Facet> {
    val buckets = LinkedHashMap<String, MutableList<MediaItemEntity>>()
    for (item in library) {
        val raw = selector(item) ?: continue
        for (part in raw.split(",")) {
            val name = part.trim()
            if (name.isNotEmpty()) buckets.getOrPut(name) { mutableListOf() }.add(item)
        }
    }
    return buckets.entries
        .sortedWith(
            compareByDescending<Map.Entry<String, MutableList<MediaItemEntity>>> { it.value.size }
                .thenBy { it.key }
        )
        .map { Facet(it.key, it.value) }
}

private fun languageName(code: String): String {
    val tag = code.trim()
    if (tag.isEmpty()) return tag
    val locale = java.util.Locale.forLanguageTag(tag)
    val native = locale.getDisplayLanguage(locale)
    val unusable = native.isBlank() ||
        native.equals(tag, ignoreCase = true) ||
        native.contains("Unknown", ignoreCase = true)
    // No re-casing: "Deutsch" and "Español" already arrive capitalised, and scripts without case
    // are unaffected by it either way.
    return if (unusable) tag else native
}
