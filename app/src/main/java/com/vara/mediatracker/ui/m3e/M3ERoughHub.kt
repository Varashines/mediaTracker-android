package com.vara.mediatracker.ui.m3e

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.vara.mediatracker.R
import com.vara.mediatracker.data.api.TMDBClient
import com.vara.mediatracker.data.model.CollectionEntity
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.ui.common.LibraryCore
import com.vara.mediatracker.ui.common.rememberHaptics
import com.vara.mediatracker.ui.theme.AppTextStyles
import java.util.Locale

/**
 * The Hub: Explore and Collections in one place, in the [M3E] vocabulary.
 *
 * The hub used to be a set of horizontal carousels inside a vertical scroll, with its
 * Explore/Lists switch hidden as two icon toggles in the floating navigation bar. Android
 * users expect destinations to be visible and scrolls to run one way, so Explore is now a
 * single vertical page: shelves as a tile grid, networks as logo cards, genres as a card
 * grid and languages as one grouped list. Collections is the second tab in the screen's own
 * segmented control, with back living in the header instead of the floating nav.
 */
@Composable
internal fun M3ERoughHub(
    container: AppContainer,
    core: LibraryCore,
    snackbar: SnackbarHostState,
    tab: Int = 0,
    onTabChange: (Int) -> Unit = {},
    onBack: () -> Unit = {},
    onOpenList: (String, List<MediaItemEntity>, ListSubtitle, ListLayout) -> Unit = { _, _, _, _ -> }
) {
    // A cold start renders the empty state before Room answers — "0 titles", "Your library is up
    // to date" — which reads as an empty library rather than a loading one.
    if (!core.loaded) {
        M3ESkeleton()
        return
    }

    val library = core.items
    val selectedTab = tab.coerceIn(HubTab.EXPLORE, HubTab.COLLECTIONS)
    val collections by remember(container) {
        container.database.collectionDao().observeCollections()
    }.collectAsStateWithLifecycle(initialValue = emptyList<CollectionEntity>())
    val liveCollections = remember(collections) { collections.filter { !it.isDeleted } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(M3EColor.page())
            .statusBarsPadding()
    ) {
        Spacer(Modifier.height(M3ESpacing.pageVertical))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = M3ESpacing.page),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onBack,
                shape = CircleShape,
                color = M3EColor.card(),
                contentColor = M3EColor.text(),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(42.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.nav_back),
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Spacer(Modifier.width(M3ESpacing.tightGap))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.hub_eyebrow).uppercase(),
                    style = AppTextStyles.MonoLabel,
                    color = M3EColor.accentText()
                )
                Text(
                    text = stringResource(R.string.hub_title),
                    style = M3EType.screenTitle(),
                    color = M3EColor.text(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() }
                )
            }
            Spacer(Modifier.width(M3ESpacing.tightGap))
            val onCollections = selectedTab == HubTab.COLLECTIONS
            M3EStatusPill(
                text = if (onCollections) {
                    pluralStringResource(
                        R.plurals.collections_count,
                        liveCollections.size,
                        liveCollections.size
                    )
                } else {
                    pluralStringResource(R.plurals.library_titles, library.size, library.size)
                },
                icon = if (onCollections) Icons.Default.Bookmarks else Icons.Default.LiveTv
            )
        }

        Spacer(Modifier.height(M3ESpacing.cardGap))
        HubTabs(selected = selectedTab, onSelect = onTabChange)
        Spacer(Modifier.height(M3ESpacing.tightGap))

        Box(modifier = Modifier.weight(1f)) {
            when (selectedTab) {
                HubTab.EXPLORE -> ExploreTab(
                    library = library,
                    networkLogos = core.networkLogos,
                    onOpenList = onOpenList
                )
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

private object HubTab {
    const val EXPLORE = 0
    const val COLLECTIONS = 1
}

@Composable
private fun HubTabs(selected: Int, onSelect: (Int) -> Unit) {
    val haptics = rememberHaptics()
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = M3ESpacing.page),
        shape = RoundedCornerShape(50),
        color = M3EColor.card(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)),
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            HubTabButton(
                label = R.string.hub_tab_explore,
                icon = Icons.Default.AutoAwesome,
                selected = selected == HubTab.EXPLORE,
                onClick = {
                    if (selected != HubTab.EXPLORE) {
                        haptics.tap()
                        onSelect(HubTab.EXPLORE)
                    }
                },
                modifier = Modifier.weight(1f)
            )
            HubTabButton(
                label = R.string.hub_tab_collections,
                icon = Icons.Default.Bookmarks,
                selected = selected == HubTab.COLLECTIONS,
                onClick = {
                    if (selected != HubTab.COLLECTIONS) {
                        haptics.tap()
                        onSelect(HubTab.COLLECTIONS)
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun HubTabButton(
    label: Int,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(50)
    val contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else M3EColor.textMuted()
    Box(
        modifier = modifier
            .heightIn(min = 42.dp)
            .clip(shape)
            .then(
                if (selected) {
                    Modifier.background(
                        Brush.linearGradient(
                            listOf(
                                M3EColor.accent().copy(alpha = 0.95f),
                                M3EColor.positive().copy(alpha = 0.84f)
                            )
                        ),
                        shape
                    )
                } else {
                    Modifier
                }
            )
            .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(label),
                style = M3EType.action(),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** A name and the titles behind it — a network, a genre, a language, a shelf. */
private data class Facet(
    val name: String,
    val items: List<MediaItemEntity>,
    val code: String? = null
) {
    val count: Int get() = items.size
}

// MARK: - Explore

@Composable
private fun ExploreTab(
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
        facets(library.filter { it.type.contains("TV", ignoreCase = true) }) { it.network }
    }
    val genres = remember(library) { facets(library) { it.genres } }
    val languages = remember(library) {
        facets(library) { it.language }.map { facet ->
            val code = facet.name.substringBefore('-').take(2).uppercase(Locale.US)
            Facet(languageName(facet.name), facet.items, code = code)
        }
    }

    var networksExpanded by rememberSaveable { mutableStateOf(false) }
    var genresExpanded by rememberSaveable { mutableStateOf(false) }
    var languagesExpanded by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = M3ESpacing.page),
        contentPadding = PaddingValues(top = M3ESpacing.tightGap, bottom = M3ESpacing.pageVertical),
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

        groups.firstOrNull()?.let { heroFacet ->
            item {
                HubHeroCard(
                    facet = heroFacet,
                    onClick = {
                        onOpenList(heroFacet.name, heroFacet.items, ListSubtitle.Episode, ListLayout.Grid)
                    }
                )
            }
        }

        if (groups.isNotEmpty()) {
            item {
                Column {
                    M3ESectionHeader(
                        title = stringResource(R.string.hub_shelf),
                        icon = Icons.Default.AutoAwesome,
                        tint = M3EColor.accent(),
                        trailing = { M3ECountBadge(groups.size) }
                    )
                    Spacer(Modifier.height(M3ESpacing.tightGap))
                    FacetGrid(facets = groups, columns = 3) { facet, modifier ->
                        ShelfTile(
                            facet = facet,
                            modifier = modifier,
                            onClick = {
                                onOpenList(facet.name, facet.items, ListSubtitle.Episode, ListLayout.Grid)
                            }
                        )
                    }
                }
            }
        }

        if (brands.isNotEmpty()) {
            val visible = if (networksExpanded) brands else brands.take(6)
            item {
                Column {
                    ExpandableSectionHeader(
                        title = stringResource(R.string.hub_networks),
                        icon = Icons.Default.LiveTv,
                        tint = M3EColor.positive(),
                        expanded = networksExpanded,
                        total = brands.size,
                        collapsedCount = 6,
                        onToggle = { networksExpanded = !networksExpanded }
                    )
                    Spacer(Modifier.height(M3ESpacing.tightGap))
                    FacetGrid(facets = visible, columns = 3) { facet, modifier ->
                        NetworkCard(
                            facet = facet,
                            logoUrl = networkLogos[facet.name.lowercase(Locale.US)]?.let(TMDBClient::buildLogoUrl),
                            modifier = modifier,
                            onClick = {
                                onOpenList(facet.name, facet.items, ListSubtitle.Episode, ListLayout.Grid)
                            }
                        )
                    }
                }
            }
        }

        if (genres.isNotEmpty()) {
            val visible = if (genresExpanded) genres else genres.take(4)
            item {
                Column {
                    ExpandableSectionHeader(
                        title = stringResource(R.string.hub_genres),
                        icon = Icons.Default.Category,
                        tint = M3EColor.warning(),
                        expanded = genresExpanded,
                        total = genres.size,
                        collapsedCount = 4,
                        onToggle = { genresExpanded = !genresExpanded }
                    )
                    Spacer(Modifier.height(M3ESpacing.tightGap))
                    FacetGrid(facets = visible, columns = 2) { facet, modifier ->
                        GenreCard(
                            facet = facet,
                            modifier = modifier,
                            onClick = {
                                onOpenList(facet.name, facet.items, ListSubtitle.Episode, ListLayout.Grid)
                            }
                        )
                    }
                }
            }
        }

        if (languages.isNotEmpty()) {
            val visible = if (languagesExpanded) languages else languages.take(4)
            item {
                Column {
                    ExpandableSectionHeader(
                        title = stringResource(R.string.hub_languages),
                        icon = Icons.Default.Language,
                        tint = M3EColor.accent(),
                        expanded = languagesExpanded,
                        total = languages.size,
                        collapsedCount = 4,
                        onToggle = { languagesExpanded = !languagesExpanded }
                    )
                    Spacer(Modifier.height(M3ESpacing.tightGap))
                    LanguagePanel(
                        facets = visible,
                        onClick = { facet ->
                            onOpenList(facet.name, facet.items, ListSubtitle.Episode, ListLayout.Grid)
                        }
                    )
                }
            }
        }
    }
}

/** A two- or three-column grid inside one lazy item, with matched card heights per row. */
@Composable
private fun FacetGrid(
    facets: List<Facet>,
    columns: Int,
    modifier: Modifier = Modifier,
    card: @Composable (Facet, Modifier) -> Unit
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        facets.chunked(columns).forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { facet ->
                    card(facet, Modifier.weight(1f).fillMaxHeight())
                }
                repeat(columns - row.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ExpandableSectionHeader(
    title: String,
    icon: ImageVector,
    tint: Color,
    expanded: Boolean,
    total: Int,
    collapsedCount: Int,
    onToggle: () -> Unit
) {
    M3ESectionHeader(
        title = title,
        icon = icon,
        tint = tint,
        trailing = {
            if (total > collapsedCount) {
                TextButton(onClick = onToggle) {
                    Text(
                        text = if (expanded) {
                            stringResource(R.string.hub_show_less)
                        } else {
                            stringResource(R.string.hub_see_all, total)
                        },
                        style = M3EType.action()
                    )
                }
            } else {
                M3ECountBadge(total)
            }
        }
    )
}

@Composable
private fun HubHeroCard(facet: Facet, onClick: () -> Unit) {
    val featured = facet.items.firstOrNull()
    val title = featured?.title ?: facet.name
    val shape = RoundedCornerShape(30.dp, 12.dp, 30.dp, 12.dp)
    Surface(
        onClick = onClick,
        shape = shape,
        color = M3EColor.card(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(156.dp)) {
            val backdrop = featured?.backdropUrl ?: featured?.posterUrl
            if (backdrop != null) {
                AsyncImage(
                    model = backdrop,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    M3EColor.accent().copy(alpha = 0.36f),
                                    M3EColor.positive().copy(alpha = 0.16f),
                                    M3EColor.card()
                                )
                            )
                        )
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.22f),
                                Color.Black.copy(alpha = 0.54f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(14.dp)
                    .widthIn(max = 205.dp)
            ) {
                Text(
                    text = stringResource(R.string.hub_hero_kicker).uppercase(),
                    style = AppTextStyles.MonoLabel,
                    color = M3EColor.warning()
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = pluralStringResource(R.plurals.library_titles, facet.count, facet.count),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                onClick = onClick,
                shape = RoundedCornerShape(50),
                color = Color.White.copy(alpha = 0.94f),
                contentColor = Color(0xFF111418),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = stringResource(R.string.hub_hero_action),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF111418),
                        maxLines = 1
                    )
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = Color(0xFF111418),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            val posters = facet.items.mapNotNull { it.posterUrl }.take(2)
            if (posters.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    posters.forEach { url ->
                        AsyncImage(
                            model = url,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(38.dp)
                                .height(56.dp)
                                .shadow(4.dp, RoundedCornerShape(9.dp))
                                .clip(RoundedCornerShape(9.dp))
                                .background(M3EColor.card())
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShelfTile(facet: Facet, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp, 10.dp, 24.dp, 10.dp)
    Surface(
        onClick = onClick,
        shape = shape,
        color = M3EColor.card(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)),
        shadowElevation = 2.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        listOf(
                            M3EColor.accent().copy(alpha = 0.09f),
                            Color.Transparent
                        )
                    )
                )
                .padding(9.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(66.dp)
                    .clip(RoundedCornerShape(17.dp, 8.dp, 17.dp, 8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                facet.items.take(3).forEach { item ->
                    AsyncImage(
                        model = item.posterUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = facet.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = M3EColor.text(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = pluralStringResource(R.plurals.library_titles, facet.count, facet.count),
                style = MaterialTheme.typography.bodySmall,
                color = M3EColor.textMuted(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun NetworkCard(
    facet: Facet,
    logoUrl: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp, 9.dp, 18.dp, 9.dp)
    Surface(
        onClick = onClick,
        shape = shape,
        color = M3EColor.card(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)),
        shadowElevation = 2.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(9.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .background(M3EColor.onArtwork.copy(alpha = 0.96f), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (logoUrl != null) {
                    AsyncImage(
                        model = logoUrl,
                        contentDescription = facet.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(width = 72.dp, height = 18.dp)
                    )
                } else {
                    Text(
                        text = facet.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = M3EColor.logoInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = M3ESpacing.micro)
                    )
                }
            }
            Spacer(Modifier.height(7.dp))
            Text(
                text = facet.name,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = M3EColor.text(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = pluralStringResource(R.plurals.hub_show_count, facet.count, facet.count),
                style = MaterialTheme.typography.bodySmall,
                color = M3EColor.textMuted(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GenreCard(facet: Facet, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val fallback = M3EColor.accent()
    val base = remember(facet.items) {
        facet.items.firstNotNullOfOrNull { it.themeColorHex }?.let { hex ->
            runCatching {
                Color(
                    android.graphics.Color.parseColor(if (hex.startsWith("#")) hex else "#$hex")
                )
            }.getOrNull()
        }
    } ?: fallback
    val tileShape = M3EShape.chip()
    M3ETonalCard(modifier = modifier, onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(M3ESpacing.tightGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                lerp(base, Color.White, 0.12f),
                                lerp(base, Color.Black, 0.38f)
                            )
                        ),
                        tileShape
                    )
            )
            Spacer(Modifier.width(M3ESpacing.tightGap))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = facet.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = M3EColor.text(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = pluralStringResource(R.plurals.library_titles, facet.count, facet.count),
                    style = MaterialTheme.typography.bodySmall,
                    color = M3EColor.textMuted(),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun LanguagePanel(facets: List<Facet>, onClick: (Facet) -> Unit) {
    M3ETonalCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(M3ESpacing.micro),
            verticalArrangement = Arrangement.spacedBy(M3ESpacing.micro)
        ) {
            facets.chunked(2).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(M3ESpacing.micro)
                ) {
                    row.forEach { facet ->
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(M3EShape.chip())
                                .clickable { onClick(facet) }
                                .padding(horizontal = M3ESpacing.tightGap),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .background(
                                        M3EColor.accent().copy(alpha = 0.14f),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = facet.code ?: facet.name.take(2).uppercase(Locale.US),
                                    style = AppTextStyles.MonoLabel,
                                    color = M3EColor.accentText(),
                                    maxLines = 1
                                )
                            }
                            Spacer(Modifier.width(M3ESpacing.tightGap))
                            Text(
                                text = facet.name,
                                style = M3EType.action(),
                                color = M3EColor.text(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(M3ESpacing.micro))
                            Text(
                                text = facet.count.toString(),
                                style = MaterialTheme.typography.bodySmall,
                                color = M3EColor.textMuted(),
                                maxLines = 1
                            )
                        }
                    }
                    repeat(2 - row.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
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
