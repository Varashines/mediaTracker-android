package com.vara.mediatracker.ui.m3e

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.R
import coil3.compose.AsyncImage
import com.vara.mediatracker.data.api.TMDBClient
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.ui.common.LibraryCore
import com.vara.mediatracker.ui.common.rememberHaptics
import java.util.Locale

/**
 * The Hub: Smart and Collections in one place, in the [M3E] vocabulary.
 *
 * Smart is a set of browse carousels: each facet carries the poster of its first title,
 * which is what makes a horizontal carousel legible rather than a row of cropped
 * statistics. Everything is computed from the library the shell already loaded, so
 * the tab needs no query beyond the collections it embeds.
 *
 * Collections is a responsive vertical grid because it is a list of containers, not a
 * browse rail. Smart is the Carousel tab; Collections is the grid tab.
 */
@Composable
internal fun M3ERoughHub(
    container: AppContainer,
    core: LibraryCore,
    snackbar: SnackbarHostState,
    /** Held by the shell, because the control that changes it is in the nav bar. */
    tab: Int = 0,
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
            val onCollections = selectedTab == 1
            M3EScreenHeader(
                eyebrow = stringResource(
                    if (onCollections) R.string.hub_lists_eyebrow else R.string.hub_eyebrow
                ),
                title = stringResource(
                    if (onCollections) R.string.collections_title else R.string.hub_title
                ),
                trailing = {
                    M3EStatusPill(
                        text = pluralStringResource(R.plurals.library_titles, library.size, library.size)
                    )
                }
            )
            Spacer(Modifier.height(M3ESpacing.cardGap))
        }

        // Two vertical screens, not a deck. A horizontal pager here had no user swipe
        // (it only existed to animate a tab change), while its page hosted the real
        // vertical scroller — one container too many, and one that could take a drag
        // meant for the grid. The weight is what gives the grid the room under the
        // header; fillMaxSize alone would ask for the whole parent and clip its foot.
        Box(modifier = Modifier.weight(1f)) {
            when (selectedTab) {
                0 -> SmartTab(library, core.networkLogos, onOpenList)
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
 * The Smart tab: facet carousels that size themselves from the window.
 *
 * The browse carousel is the right M3E shape here — it is made for artwork and keeps
 * the neighbouring facets visible, which is how a hub is explored. The old one was
 * not responsive: a 140dp item and 210dp height on every screen. Now the window
 * chooses both, so a phone gets a compact peeking card and a tablet gets a larger
 * one without turning the rail into a stretched strip.
 */
@Composable
private fun SmartTab(
    library: List<MediaItemEntity>,
    networkLogos: Map<String, String>,
    onOpenList: (String, List<MediaItemEntity>, ListSubtitle, ListLayout) -> Unit
) {
    val resources = LocalResources.current
    val groups = remember(library, resources) {
        listOf(
            Facet(
                resources.getString(R.string.facet_continue_watching),
                library.filter { it.state.equals("Active", true) || it.state.equals("Re-watching", true) }
            ),
            Facet(resources.getString(R.string.facet_loved), library.filter { it.taste.equals("Love", true) }),
            Facet(resources.getString(R.string.facet_wishlist), library.filter { it.state.equals("Wishlist", true) }),
            Facet(resources.getString(R.string.facet_finished), library.filter { it.state.equals("Completed", true) }),
            Facet(resources.getString(R.string.facet_on_hold), library.filter { it.state.equals("On Hold", true) }),
            Facet(resources.getString(R.string.facet_liked), library.filter { it.taste.equals("Like", true) })
        ).filter { it.items.isNotEmpty() }
    }
    val brands = remember(library) {
        facets(library.filter { it.type.contains("TV", ignoreCase = true) }) { it.network }.take(12)
    }
    val genres = remember(library) { facets(library) { it.genres }.take(12) }
    val languages = remember(library) {
        facets(library) { it.language }.take(12).map { facet -> Facet(languageName(facet.name), facet.items) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = M3ESpacing.page),
        verticalArrangement = Arrangement.spacedBy(M3ESpacing.sectionGap)
    ) {
        if (groups.isEmpty() && brands.isEmpty() && genres.isEmpty() && languages.isEmpty()) {
            item {
                EmptyState(
                    title = stringResource(R.string.hub_empty_title),
                    body = stringResource(R.string.hub_empty_body)
                )
            }
        }
        if (groups.isNotEmpty()) {
            item {
                FacetCarousel(
                    title = stringResource(R.string.hub_shelf),
                    facets = groups,
                    icon = Icons.Default.AutoAwesome,
                    tint = M3EColor.accent(),
                    onOpenList = onOpenList
                )
            }
        }
        if (brands.isNotEmpty()) {
            item {
                FacetCarousel(
                    title = stringResource(R.string.hub_networks),
                    facets = brands,
                    icon = Icons.Default.LiveTv,
                    tint = M3EColor.positive(),
                    onOpenList = onOpenList,
                    logoFor = { name ->
                        networkLogos[name.lowercase(Locale.US)]?.let(TMDBClient::buildLogoUrl)
                    }
                )
            }
        }
        if (genres.isNotEmpty()) {
            item {
                FacetCarousel(
                    title = stringResource(R.string.hub_genres),
                    facets = genres,
                    icon = Icons.Default.Category,
                    tint = M3EColor.warning(),
                    onOpenList = onOpenList
                )
            }
        }
        if (languages.isNotEmpty()) {
            item {
                FacetCarousel(
                    title = stringResource(R.string.hub_languages),
                    facets = languages,
                    icon = Icons.Default.Language,
                    tint = M3EColor.accent(),
                    onOpenList = onOpenList
                )
            }
        }
        item { Spacer(Modifier.height(LocalNavClearance.current)) }
    }
}

/**
 * A Material 3 browse carousel whose geometry comes from the window.
 *
 * `preferredItemWidth` is what the carousel needs; the height has to agree with it
 * or the poster is cropped by a number somebody guessed once. The bounds keep the
 * card readable on a phone and stop it becoming a billboard on a tablet.
 */
@Composable
private fun FacetCarousel(
    title: String,
    facets: List<Facet>,
    onOpenList: (String, List<MediaItemEntity>, ListSubtitle, ListLayout) -> Unit,
    icon: ImageVector? = null,
    tint: Color = M3EColor.accent(),
    logoFor: (String) -> String? = { null }
) {
    // The header and carousel are siblings inside one lazy item, so they need a
    // Column: a lazy item is not a layout container, and without one the heading is
    // drawn at the same offset as the carousel.
    Column {
        M3ESectionHeader(
            title,
            icon = icon,
            tint = tint,
            trailing = { M3ECountBadge(facets.size) }
        )
        Spacer(Modifier.height(M3ESpacing.tightGap))
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            // The width that is actually available, not the window's: an expanded
            // navigation rail has already taken its gutter from the content.
            //
            // Geometry follows the Cards app's card rows: default small-item sizing and a
            // snap that lands on a whole card. Portrait posters are much taller than a bank
            // card, so the lead card takes 42% of the width — a normal poster card size —
            // rather than the oversized 60% first pass.
            val itemWidth = (maxWidth * 0.42f).coerceIn(132.dp, 176.dp)
            val itemHeight = itemWidth * 1.5f
            val state = rememberCarouselState { facets.size }
            HorizontalMultiBrowseCarousel(
                state = state,
                preferredItemWidth = itemWidth,
                itemSpacing = 14.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(itemHeight)
            ) { index ->
                val facet = facets[index]
                PosterFacetCard(
                    facet = facet,
                    modifier = Modifier.maskClip(M3EShape.hero()),
                    logoUrl = logoFor(facet.name),
                    onClick = {
                        onOpenList(facet.name, facet.items, ListSubtitle.Episode, ListLayout.Grid)
                    }
                )
            }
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
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "facetPress"
    )
    val haptics = rememberHaptics()

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            )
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
                // smudge, and a Netflix one on a bright poster is nothing at all. The mark is
                // tinted to a fixed dark ink and given a definite box: white/transparent marks
                // were invisible on the white plate, and an unconstrained width could measure to
                // nothing before the image settled.
                Box(
                    modifier = Modifier
                        .background(M3EColor.onArtwork.copy(alpha = 0.94f), M3EShape.chip())
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    AsyncImage(
                        model = logoUrl,
                        contentDescription = facet.name,
                        contentScale = ContentScale.Fit,
                        colorFilter = ColorFilter.tint(M3EColor.logoInk),
                        modifier = Modifier.size(width = 76.dp, height = 20.dp)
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
