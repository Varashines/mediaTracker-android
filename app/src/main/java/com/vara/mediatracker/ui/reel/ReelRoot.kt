package com.vara.mediatracker.ui.reel

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import com.vara.mediatracker.R
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vara.mediatracker.data.badge.SmartBadge
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.sync.SyncScheduler
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.ui.common.LibraryCore
import com.vara.mediatracker.ui.common.LibraryViewModel
import com.vara.mediatracker.ui.common.UpNextShortcut
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.vara.mediatracker.data.TrackingLogic
import com.vara.mediatracker.ui.common.AppToast
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.ui.platform.LocalConfiguration

/**
 * Overlay routes store titles by id rather than by entity, so the stack can be written to saved
 * instance state and resolved again after recreation (system theme switch, process death).
 */
private sealed interface ReelOverlay {
    data class Detail(val itemId: String) : ReelOverlay
    data class Titles(val title: String, val itemIds: List<String>) : ReelOverlay
    data class ComingSoon(val itemIds: List<String>) : ReelOverlay
    data object Search : ReelOverlay
    data object History : ReelOverlay
    data class Settings(val openKeys: Boolean = false) : ReelOverlay
}

private fun encodeOverlay(overlay: ReelOverlay): String = when (overlay) {
    is ReelOverlay.Detail -> "detail|${Uri.encode(overlay.itemId)}"
    is ReelOverlay.Titles ->
        "titles|${Uri.encode(overlay.title)}|${overlay.itemIds.joinToString(",") { Uri.encode(it) }}"
    is ReelOverlay.ComingSoon ->
        "coming_soon|${overlay.itemIds.joinToString(",") { Uri.encode(it) }}"
    ReelOverlay.Search -> "search"
    ReelOverlay.History -> "history"
    is ReelOverlay.Settings -> "settings|${if (overlay.openKeys) "1" else "0"}"
}

private fun decodeIds(raw: String): List<String> =
    if (raw.isEmpty()) emptyList() else raw.split(",").map { Uri.decode(it) }

private fun decodeOverlay(encoded: String): ReelOverlay? {
    val parts = encoded.split("|")
    return when (parts.firstOrNull()) {
        "detail" -> parts.getOrNull(1)?.let { ReelOverlay.Detail(Uri.decode(it)) }
        "titles" -> parts.getOrNull(1)?.let { title ->
            ReelOverlay.Titles(Uri.decode(title), decodeIds(parts.getOrNull(2).orEmpty()))
        }
        "coming_soon" -> ReelOverlay.ComingSoon(decodeIds(parts.getOrNull(1).orEmpty()))
        "search" -> ReelOverlay.Search
        "history" -> ReelOverlay.History
        "settings" -> ReelOverlay.Settings(parts.getOrNull(1) == "1")
        else -> null
    }
}

private val OverlayStackSaver = listSaver<List<ReelOverlay>, String>(
    save = { stack -> stack.map(::encodeOverlay) },
    restore = { saved -> saved.mapNotNull(::decodeOverlay) },
)

/**
 * The redesigned app shell: four bottom destinations (Home, Library, Calendar, Explore) and a
 * stack of full-screen overlays (detail, search, lists, history, settings).
 */
@Composable
fun ReelRoot(
    container: AppContainer,
    themeMode: Int,
    onThemeModeChanged: (Int) -> Unit,
    directionIndex: Int = 0,
    onDirectionChanged: (Int) -> Unit = {},
    initialMediaId: String? = null,
    onInitialMediaOpened: () -> Unit = {},
    initialShortcut: String? = null,
    onInitialShortcutHandled: () -> Unit = {},
) {
    val libraryVm: LibraryViewModel = viewModel(factory = LibraryViewModel.factory(container))
    val core by libraryVm.core.collectAsStateWithLifecycle()
    val home by libraryVm.home.collectAsStateWithLifecycle()
    val library = core.items
    val itemsById = remember(library) { library.associateBy { it.id } }

    var tab by rememberSaveable { mutableIntStateOf(REEL_TAB_HOME) }
    var stack by rememberSaveable(stateSaver = OverlayStackSaver) { mutableStateOf(listOf<ReelOverlay>()) }
    val overlay = stack.lastOrNull()
    // Remember which way the stack moved on this recomposition: pushes slide forward,
    // pops slide back. Kept beside the stack so every transition uses one definition.
    var lastStackDepth by remember { mutableIntStateOf(stack.size) }
    val navBack = stack.size < lastStackDepth
    SideEffect { lastStackDepth = stack.size }
    val context = LocalContext.current
    val expandedLayout = LocalConfiguration.current.screenWidthDp >= 840

    LaunchedEffect(initialShortcut) {
        when (initialShortcut) {
            "calendar" -> tab = REEL_TAB_CALENDAR
            "search" -> stack = listOf(ReelOverlay.Search)
            "up_next" -> tab = REEL_TAB_HOME
        }
        if (initialShortcut != null) onInitialShortcutHandled()
    }
    LaunchedEffect(initialMediaId, library) {
        val id = initialMediaId ?: return@LaunchedEffect
        if (library.isEmpty()) return@LaunchedEffect
        library.firstOrNull { it.id == id }?.let { stack = listOf(ReelOverlay.Detail(it.id)) }
        onInitialMediaOpened()
    }

    // Keep the launcher shortcut in step with Home's next-up title.
    LaunchedEffect(home.resumeItems.firstOrNull()?.id, home.resumeItems.size) {
        val next = home.resumeItems.firstOrNull()
        UpNextShortcut.update(context, next, next?.let { nextEpisodeSubtitleCompat(it, core) })
    }

    val topDetailId = (overlay as? ReelOverlay.Detail)?.itemId
    LaunchedEffect(topDetailId, core.loaded) {
        if (topDetailId != null && core.loaded && topDetailId !in itemsById) {
            stack = stack.dropLast(1)
        }
    }

    BackHandler(enabled = stack.isNotEmpty()) { stack = stack.dropLast(1) }
    BackHandler(enabled = stack.isEmpty() && tab != REEL_TAB_HOME) { tab = REEL_TAB_HOME }

    val scope = rememberCoroutineScope()
    var undoRemoved by remember { mutableStateOf<MediaItemEntity?>(null) }
    var undoToken by remember { mutableIntStateOf(0) }
    LaunchedEffect(undoToken) {
        if (undoToken > 0) {
            delay(6000)
            undoRemoved = null
        }
    }

    val openDetail: (MediaItemEntity) -> Unit = { stack = stack + ReelOverlay.Detail(it.id) }
    val openSearch: () -> Unit = { stack = stack + ReelOverlay.Search }
    val openTitles: (String, List<MediaItemEntity>) -> Unit = { title, items ->
        stack = stack + ReelOverlay.Titles(title, items.map { it.id })
    }

    val sectionHolder = rememberSaveableStateHolder()
    val overlayHolder = rememberSaveableStateHolder()

    @Composable
    fun SectionHost(current: Int) {
        sectionHolder.SaveableStateProvider("section_$current") {
            when (current) {
                REEL_TAB_HOME -> ReelHome(
                    container = container,
                    core = core,
                    home = home,
                    onOpen = openDetail,
                    onSeeAll = openTitles,
                    onSearch = openSearch,
                    onSettings = { stack = listOf(ReelOverlay.Settings()) },
                    onCalendar = { tab = REEL_TAB_CALENDAR },
                    onSeeComingSoon = { stack = stack + ReelOverlay.ComingSoon(home.comingSoonItems.map { it.id }) },
                )
                REEL_TAB_LIBRARY -> ReelLibrary(core = core, onOpen = openDetail, onSearch = openSearch)
                REEL_TAB_CALENDAR -> ReelCalendar(container = container, core = core, onOpen = openDetail)
                else -> ReelExplore(container = container, core = core, onOpenList = openTitles)
            }
        }
    }

    // Smooth tab changes: a short fade with a small horizontal drift.
    @Composable
    fun SectionSwitcher(current: Int) {
        AnimatedContent(
            targetState = current,
            transitionSpec = {
                (fadeIn(tween(ReelMotion.STANDARD)) + slideInHorizontally(tween(ReelMotion.MEDIUM, easing = FastOutSlowInEasing)) { it / 16 })
                    .togetherWith(fadeOut(tween(ReelMotion.QUICK)) + slideOutHorizontally(tween(ReelMotion.EXIT)) { -it / 16 })
                    .using(SizeTransform(clip = false))
            },
            label = "sectionTabs",
            modifier = Modifier.fillMaxSize(),
        ) { targetTab ->
            SectionHost(targetTab)
        }
    }

    fun overlayStateKey(current: ReelOverlay): String = when (current) {
        is ReelOverlay.Detail -> "detail_${current.itemId}"
        is ReelOverlay.Titles -> "titles_${current.title}_${current.itemIds.size}"
        is ReelOverlay.ComingSoon -> "coming_soon"
        ReelOverlay.Search -> "search"
        ReelOverlay.History -> "history"
        is ReelOverlay.Settings -> "settings_${current.openKeys}"
    }

    @Composable
    fun OverlayHost(current: ReelOverlay) {
        overlayHolder.SaveableStateProvider(overlayStateKey(current)) {
        when (current) {
            is ReelOverlay.Detail -> itemsById[current.itemId]?.let { item ->
                ReelDetail(
                    item = item,
                    container = container,
                    badge = core.badges[item.id]?.badge,
                    onBack = { stack = stack.dropLast(1) },
                    onOpenMedia = { stack = stack + ReelOverlay.Detail(it.id) },
                    onRemoved = { removed ->
                        stack = stack.dropLast(1)
                        undoRemoved = removed
                        undoToken += 1
                    },
                )
            }
            is ReelOverlay.Titles -> ReelTitlesScreen(
                title = current.title,
                items = current.itemIds.mapNotNull { itemsById[it] },
                core = core,
                onBack = { stack = stack.dropLast(1) },
                onOpen = openDetail,
            )
            is ReelOverlay.ComingSoon -> ReelComingSoon(
                items = current.itemIds.mapNotNull { itemsById[it] },
                core = core,
                onBack = { stack = stack.dropLast(1) },
                onOpen = openDetail,
            )
            ReelOverlay.Search -> ReelSearch(
                container = container,
                library = library,
                onOpen = { stack = stack + ReelOverlay.Detail(it.id) },
                onBack = { stack = stack.dropLast(1) },
                onOpenSettings = { stack = listOf(ReelOverlay.Settings(openKeys = true)) },
            )
            ReelOverlay.History -> ReelHistory(
                container = container,
                core = core,
                onOpen = openDetail,
                onBack = { stack = stack.dropLast(1) },
            )
            is ReelOverlay.Settings -> ReelSettings(
                container = container,
                themeMode = themeMode,
                onThemeModeChanged = onThemeModeChanged,
                directionIndex = directionIndex,
                onDirectionChanged = onDirectionChanged,
                onBack = { stack = stack.dropLast(1) },
                onOpenHistory = { stack = stack + ReelOverlay.History },
                openKeys = current.openKeys,
            )
        }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Reel.colors.bg)
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
    ) {
        CompositionLocalProvider(LocalReelOverlayOpen provides (overlay != null)) {
        Box(Modifier.fillMaxSize()) {
            val expanded = expandedLayout
            if (expanded) {
                Row(Modifier.fillMaxSize()) {
                    ReelNavRail(
                        selected = if (overlay == null) tab else -1,
                        onSelect = {
                            stack = emptyList()
                            tab = it
                        },
                        onSearch = openSearch,
                        searching = overlay == ReelOverlay.Search,
                        modifier = Modifier.fillMaxHeight(),
                    )
                    if (overlay is ReelOverlay.Detail) {
                        // List-detail: the section stays as the primary pane beside the title.
                        Box(Modifier.weight(1f).fillMaxHeight()) { SectionSwitcher(tab) }
                        Box(Modifier.weight(1.25f).fillMaxHeight()) {
                            AnimatedContent(
                                targetState = overlay,
                                transitionSpec = {
                                    (fadeIn(tween(ReelMotion.STANDARD)) + slideInHorizontally(tween(ReelMotion.MEDIUM, easing = FastOutSlowInEasing)) { it / 8 })
                                        .togetherWith(fadeOut(tween(ReelMotion.SHORT)))
                                        .using(SizeTransform(clip = false))
                                },
                                label = "detailPane",
                                modifier = Modifier.fillMaxSize(),
                            ) { current ->
                                Box(Modifier.fillMaxSize()) {
                                    Box(Modifier.matchParentSize().reelBlockTouches())
                                    OverlayHost(current)
                                }
                            }
                        }
                    } else {
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            AnimatedContent(
                                targetState = overlay,
                                transitionSpec = {
                                    // Back: only the top screen leaves to the right; the screen
                                    // underneath is already there and stays still. Forward: the
                                    // new screen slides in over the still, existing one.
                                    val exit = slideOutHorizontally(
                                        tween(ReelMotion.MEDIUM, easing = FastOutSlowInEasing)
                                    ) { it }
                                    val enter = slideInHorizontally(
                                        tween(ReelMotion.ENTER, easing = FastOutSlowInEasing)
                                    ) { it }
                                    if (navBack) {
                                        EnterTransition.None togetherWith exit
                                    } else {
                                        enter togetherWith ExitTransition.None
                                    }
                                },
                                label = "paneOverlay",
                                modifier = Modifier.fillMaxSize(),
                            ) { current ->
                                val z = when {
                                    current == overlay -> if (navBack) 0f else 1f
                                    else -> if (navBack) 1f else 0f
                                }
                                Box(Modifier.fillMaxSize().zIndex(z)) {
                                    if (current == null) {
                                        SectionSwitcher(tab)
                                    } else {
                                        Box(Modifier.fillMaxSize()) {
                                            Box(Modifier.matchParentSize().reelBlockTouches())
                                            OverlayHost(current)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Compact: the section stays composed underneath; overlays animate above it,
                // and the bottom nav slides away while an overlay is open.
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .then(if (overlay != null) Modifier.clearAndSetSemantics {} else Modifier)
                    ) {
                        SectionSwitcher(tab)
                    }
                    AnimatedVisibility(
                        visible = overlay == null,
                        enter = fadeIn(tween(ReelMotion.SHORT)) + slideInVertically(tween(ReelMotion.PANEL, easing = FastOutSlowInEasing)) { it / 3 },
                        exit = fadeOut(tween(ReelMotion.FAST)) + slideOutVertically(tween(ReelMotion.EXIT, easing = FastOutSlowInEasing)) { it / 3 },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    ) {
                        ReelNavBar(
                            selected = tab,
                            onSelect = {
                                stack = emptyList()
                                tab = it
                            },
                            onSearch = openSearch,
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                    AnimatedContent(
                        targetState = overlay,
                        transitionSpec = {
                            val target = targetState
                            val from = initialState
                            // Forward: the new screen slides in from the right (or rises, for a
                            // detail sheet) over the screen underneath, which stays put.
                            // Back: only the top screen leaves — a detail sheet slides down, any
                            // other screen slides out to the right — revealing the still list.
                            val exit = if (from is ReelOverlay.Detail) {
                                slideOutVertically(tween(ReelMotion.ENTER, easing = FastOutSlowInEasing)) { it }
                            } else {
                                slideOutHorizontally(tween(ReelMotion.MEDIUM, easing = FastOutSlowInEasing)) { it }
                            }
                            when {
                                navBack -> EnterTransition.None togetherWith exit
                                target is ReelOverlay.Detail -> EnterTransition.None togetherWith ExitTransition.None
                                else -> slideInHorizontally(
                                    tween(ReelMotion.ENTER, easing = FastOutSlowInEasing)
                                ) { it } togetherWith ExitTransition.None
                            }.using(SizeTransform(clip = false))
                        },
                        label = "compactOverlay",
                        modifier = Modifier.fillMaxSize(),
                    ) { current ->
                        val z = when {
                            current == overlay -> if (navBack) 0f else 1f
                            else -> if (navBack) 1f else 0f
                        }
                        Box(Modifier.fillMaxSize().zIndex(z)) {
                            if (current == null) {
                                Box(Modifier.fillMaxSize())
                            } else {
                                Box(Modifier.fillMaxSize()) {
                                    Box(Modifier.matchParentSize().reelBlockTouches())
                                    when (current) {
                                        is ReelOverlay.Detail -> itemsById[current.itemId]?.let { item ->
                                            CompactDetailArrival(
                                                item = item,
                                                container = container,
                                                badge = core.badges[item.id]?.badge,
                                                onBack = { stack = stack.dropLast(1) },
                                                onOpenMedia = { stack = stack + ReelOverlay.Detail(it.id) },
                                                onRemoved = { removed ->
                                                    stack = stack.dropLast(1)
                                                    undoRemoved = removed
                                                    undoToken += 1
                                                },
                                            )
                                        }
                                        else -> OverlayHost(current)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        undoRemoved?.let { removed ->
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 96.dp)
                    .fillMaxWidth()
                    .clip(ReelShapes.buttonSmall)
                    .background(Reel.colors.ink)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "Removed \"${removed.title}\"",
                    style = ReelType.body(13f, androidx.compose.ui.text.font.FontWeight.W600),
                    color = Reel.colors.bg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "Undo",
                    style = ReelType.body(13f, androidx.compose.ui.text.font.FontWeight.W700),
                    color = Reel.colors.pri,
                    modifier = Modifier.reelClickable(pressScale = 0.9f) {
                        undoRemoved = null
                        val restoredAt = TrackingLogic.isoNow()
                        container.appScope.launch {
                            container.database.mediaDao().restore(removed.id, restoredAt)
                            runCatching {
                                container.syncManager().pushMediaBatch(
                                    listOf(
                                        removed.copy(
                                            isSoftDeleted = false,
                                            lastInteractionDate = restoredAt,
                                            lastStateChangeDate = restoredAt,
                                        )
                                    )
                                )
                            }
                            withContext(Dispatchers.Main) {
                                AppToast.show("Restored \"${removed.title}\"")
                            }
                        }
                    },
                )
            }
        }

        var showWelcome by remember { mutableStateOf(!container.preferences.hasSeenWelcome) }
        if (showWelcome) {
            ReelWelcome(
                onFindSomething = {
                    container.preferences.hasSeenWelcome = true
                    showWelcome = false
                    stack = stack + ReelOverlay.Search
                },
                onLookAround = {
                    container.preferences.hasSeenWelcome = true
                    showWelcome = false
                },
            )
        }

        // Opaque status-bar backdrop. Android 15+ always makes the system bar transparent, so
        // content (the scrolling Home list, the detail hero backdrop) would otherwise slide under
        // the status icons and hide them. Paint the page colour over the inset above everything;
        // the wide layout keeps the nav rail's dock colour starting at the rail's width.
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .then(if (expandedLayout) Modifier.padding(start = REEL_NAV_RAIL_WIDTH) else Modifier)
                .background(Reel.colors.bg)
        )
    }
}

private fun nextEpisodeSubtitleCompat(item: MediaItemEntity, core: LibraryCore): String? {
    val ep = nextEpisode(item, core) ?: return null
    return episodeCode(ep)
}

@Composable
private fun CompactDetailArrival(
    item: MediaItemEntity,
    container: AppContainer,
    badge: SmartBadge?,
    onBack: () -> Unit,
    onOpenMedia: (MediaItemEntity) -> Unit,
    onRemoved: (MediaItemEntity) -> Unit,
) {
    var landed by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.id) { landed = true }
    val rise by animateFloatAsState(
        targetValue = if (landed) 1f else 0f,
        animationSpec = tween(durationMillis = 320),
        label = "detailRise",
    )
    val reveal = remember(item.id) { Animatable(0f) }
    LaunchedEffect(item.id) {
        reveal.snapTo(0f)
        reveal.animateTo(1f, tween(durationMillis = 520, delayMillis = 140))
    }
    val sheetShape = ReelShapes.sheet
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Reel.colors.scrim)
                .graphicsLayer { alpha = 0.55f * rise }
        )
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = (1f - rise) * size.height
                    if (rise < 1f) {
                        shape = sheetShape
                        clip = true
                    }
                }
                .background(Reel.colors.bg)
        ) {
            ReelDetail(
                item = item,
                container = container,
                badge = badge,
                onBack = onBack,
                onOpenMedia = onOpenMedia,
                onRemoved = onRemoved,
                reveal = reveal.asState(),
            )
        }
    }
}

@Composable
private fun ReelTitlesScreen(
    title: String,
    items: List<MediaItemEntity>,
    core: LibraryCore,
    onBack: () -> Unit,
    onOpen: (MediaItemEntity) -> Unit,
) {
    val c = Reel.colors
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding()) {
        ReelTopBar(title = title, onBack = onBack)
        Text(
            "${items.size} ${if (items.size == 1) "title" else "titles"}".uppercase(),
            style = ReelType.mono(10.5f),
            color = c.ink2,
            modifier = Modifier.padding(horizontal = ReelSpacing.page).padding(bottom = 4.dp),
        )
        if (items.isEmpty()) {
            ReelEmptyState(title = "Nothing here", body = "No titles in this list yet.")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = navBottom + 16.dp),
            ) {
                items(items, key = { it.id }) { item ->
                    Row(
                        modifier = Modifier
                            .animateItem()
                            .fillMaxWidth()
                            .clip(ReelShapes.tile)
                            .background(Reel.colors.surface)
                            .reelClickable(pressScale = 0.985f) { onOpen(item) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier
                                .width(48.dp)
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(10.dp))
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
                                posterSubtitle(item, core).orEmpty().uppercase(),
                                style = ReelType.meta(FontWeight.Medium),
                                color = c.ink2,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        ReelButton("Open", onClick = { onOpen(item) }, small = true, style = ReelButtonStyle.Soft)
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun ReelWelcome(onFindSomething: () -> Unit, onLookAround: () -> Unit) {
    val c = Reel.colors
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = ReelSpacing.page, end = ReelSpacing.page, top = 26.dp, bottom = 26.dp + navBottom),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(c.ter),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                colorFilter = ColorFilter.tint(c.onTer),
                modifier = Modifier.size(38.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        ReelKicker("MediaTracker")
        Text(
            "Welcome to",
            style = ReelType.display(46f),
            color = c.ink,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            "your library.",
            style = ReelType.display(46f).copy(fontStyle = FontStyle.Italic),
            color = c.pri,
        )
        Text(
            "Your films and shows, tracked by you — what you're watching, what's next, and what you thought of it.",
            style = ReelType.body(14f),
            color = c.ink2,
            modifier = Modifier.padding(top = 14.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(c.pc)
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Cloud, null, tint = c.onPc, modifier = Modifier.size(18.dp))
                Text("GOT THE MAC APP TOO?", style = ReelType.meta(FontWeight.W500), color = c.onPc)
            }
            Text(
                "Open Settings → Keys on both and paste the same Sync key. Everything follows — library, progress, watch history and collections.",
                style = ReelType.body(13f),
                color = c.onPc,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Spacer(Modifier.height(26.dp))
        ReelButton(
            "Find something to watch",
            onClick = onFindSomething,
            icon = Icons.Outlined.Search,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        ReelButton(
            "Look around first",
            onClick = onLookAround,
            style = ReelButtonStyle.Soft,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
