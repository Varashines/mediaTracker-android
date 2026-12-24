package com.vara.mediatracker.ui.m3e

import com.vara.mediatracker.ui.detail.DetailSheet
import com.vara.mediatracker.ui.library.*
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FadeThroughNavigationTransitions
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.vara.mediatracker.R
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalDensity
import com.vara.mediatracker.data.TrackingLogic
import com.vara.mediatracker.data.sync.SyncScheduler
import com.vara.mediatracker.ui.common.AppToast
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.ui.common.LibraryViewModel
import com.vara.mediatracker.ui.common.LocalOverlayOpen
import com.vara.mediatracker.ui.common.ManualSync
import com.vara.mediatracker.ui.common.UpNextShortcut
import com.vara.mediatracker.ui.common.rememberHaptics
import com.vara.mediatracker.di.AppContainer

/** Section indices, so the bar can name the three it shows and the three it hides. */
internal const val HOME = 0
internal const val CALENDAR = 1
internal const val LIBRARY = 2
internal const val SETTINGS = 3

/**
 * What is open over the sections, or nothing.
 *
 * One slot rather than four booleans. With four, "which is on top" had to be decided by a priority
 * order written out twice — in the render and in the back handler — and nothing cleared the others
 * when one was set. So tapping Settings while Search was open set a flag and changed nothing on
 * screen, because Search outranked it. With one slot there is no order to keep in step: opening
 * replaces, and back closes.
 */
private sealed interface Overlay {
    data class Detail(val item: MediaItemEntity) : Overlay
    data class Titles(
        val title: String,
        val items: List<MediaItemEntity>,
        val subtitle: ListSubtitle,
        val layout: ListLayout
    ) : Overlay
    data object Hub : Overlay
    data object Finished : Overlay
    data object Search : Overlay
    data object History : Overlay
}

@Composable
fun M3ERoughScreen(
    container: AppContainer,
    onThemePresetChanged: (Int) -> Unit = {},
    onThemeModeChanged: (Int) -> Unit = {},
    /** A title a notification asked to open, if any. */
    initialMediaId: String? = null,
    onInitialMediaOpened: () -> Unit = {},
    /** A launcher shortcut ("calendar", "search", "up_next"), if the app was opened from one. */
    initialShortcut: String? = null,
    onInitialShortcutHandled: () -> Unit = {}
) {
    // The same activity-scoped holder the shipping shell collects: the library joined once per DB
    // change off the UI thread, plus Home's own derivations. Querying Room here instead would mean
    // a second build of the same data, and — because it was a one-shot read — a shell that never
    // noticed anything the app wrote.
    val libraryVm: LibraryViewModel = viewModel(factory = LibraryViewModel.factory(container))
    val core by libraryVm.core.collectAsStateWithLifecycle()
    val home by libraryVm.home.collectAsStateWithLifecycle()
    val library = core.items
    var section by rememberSaveable { mutableIntStateOf(0) }
    // Settings is a section, but Back means "where I came from", not always Home.
    var settingsOrigin by rememberSaveable { mutableIntStateOf(HOME) }
    // A one-shot request from Search's "needs a key" state. Held here because Search is
    // an overlay and Settings is a section; the overlay cannot reach inside it.
    var openKeysOnSettings by rememberSaveable { mutableStateOf(false) }
    // A stack, not a slot. One slot meant a title opened from Finished came back to Library — the
    // section — because the screen you actually came from had nowhere to be remembered.
    var stack by remember { mutableStateOf(listOf<Overlay>()) }
    val overlay = stack.lastOrNull()

    // A reminder names one title, so landing on Home and asking the user to find it again would
    // waste the only advantage the notification has. Waits for the library to arrive, then opens
    // the detail and consumes the request so it cannot reopen on the next recomposition.
    // A shortcut is a request for one screen. Applied once, then consumed, so a later
    // recomposition does not drag the user back to the calendar after they have moved on.
    LaunchedEffect(initialShortcut) {
        when (initialShortcut) {
            "calendar" -> section = CALENDAR
            "search" -> stack = listOf(Overlay.Search)
            "up_next" -> section = HOME
        }
        if (initialShortcut != null) onInitialShortcutHandled()
    }

    LaunchedEffect(initialMediaId, library) {
        val id = initialMediaId ?: return@LaunchedEffect
        if (library.isEmpty()) return@LaunchedEffect
        library.firstOrNull { it.id == id }?.let { stack = listOf(Overlay.Detail(it)) }
        onInitialMediaOpened()
    }
    // The Hub's tab outlives the Hub, so it lives here — and so does the only control that changes
    // it, which is the pair of icons in the nav bar.
    var hubTab by rememberSaveable { mutableIntStateOf(0) }
    // The detail is the one overlay that is a sheet rather than a replacement, so it is worth
    // naming: the render, the bar's remove button and the confirm dialog all key off it.
    val detail = overlay as? Overlay.Detail
    val haptics = rememberHaptics()
    val context = LocalContext.current
    val resources = LocalResources.current

    // The launcher shortcut is refreshed from the same derivation Home already computed, so the
    // label can never describe a different "up next" than the rail does.
    LaunchedEffect(home.resumeItems.firstOrNull()?.id, home.resumeItems.size) {
        val next = home.resumeItems.firstOrNull()
        UpNextShortcut.update(context, next, next?.let { nextEpisodeSubtitle(it, core) })
    }

    // A manual sync is the one action on Home, so its in-flight state lives with the shell rather
    // than inside the header — the button must keep showing progress while the list scrolls.
    var syncing by remember { mutableStateOf(false) }
    // Delete is the one action here with a real undo — the row is soft-deleted, not gone — so it gets
    // a Snackbar with an action rather than the fire-and-forget toast used everywhere else.
    val snackbar = remember { SnackbarHostState() }

    val density = LocalDensity.current

    // The bar's height is the only unknown: the gap it keeps above the system bar and the system
    // bar's own height are both known, and the three together are the room a list must leave at its
    // foot. A single constant was right under gesture navigation and short by a system bar's worth
    // under three-button navigation, which put the last row under the bar.
    val heroOrigin = remember { HeroOrigin() }
    val scope = rememberCoroutineScope()
    // What the confirm dialog is about. Holding the item rather than a boolean means the dialog
    // cannot outlive the thing it is asking about.
    var deleteTarget by remember { mutableStateOf<MediaItemEntity?>(null) }
    var navHeight by remember { mutableStateOf(0.dp) }
    // Back unwinds one step at a time: a title opened from Finished returns to Finished, and
    // Finished returns to Library. A plain handler: the predictive version needs the screen
    // underneath composed during the gesture, which this shell deliberately does not do.
    BackHandler(enabled = stack.isNotEmpty()) { stack = stack.dropLast(1) }

    // With nothing open, back from a section that is not Home goes Home rather than leaving the app
    // — what a bottom bar sets the expectation of everywhere else. Back at Home still exits.
    //
    // Gated on the stack being empty, so exactly one of these is ever enabled.
    BackHandler(enabled = stack.isEmpty() && section != HOME) {
        section = if (section == SETTINGS) settingsOrigin else HOME
    }

    // Shared by the compact capsule and the expanded rail, so the two navigation layouts
    // cannot disagree about where Back, Search or Remove goes.
    val navParentLabel = when {
        // Sentinels, not display text: the nav translates these when it renders.
        overlay is Overlay.Search -> "Close"
        overlay != null -> when (val below = stack.getOrNull(stack.size - 2)) {
            is Overlay.Detail -> below.item.title
            is Overlay.Titles -> below.title
            Overlay.Hub -> stringResource(R.string.nav_parent_hub)
            Overlay.Finished -> stringResource(R.string.nav_parent_finished)
            else -> sectionLabel(section)
        }
        else -> null
    }
    val navParentIcon = if (overlay is Overlay.Search) {
        Icons.Default.Close
    } else {
        Icons.AutoMirrored.Filled.ArrowBack
    }
    val navOnSelect: (Int) -> Unit = { target ->
        if (target != section || stack.isNotEmpty()) haptics.tap()
        if (target == SETTINGS && section != SETTINGS) settingsOrigin = section
        stack = emptyList()
        section = target
    }
    val navOnSearch: () -> Unit = {
        haptics.tap()
        stack = stack + Overlay.Search
    }
    val navOnDelete: (() -> Unit)? = detail?.let { current -> { deleteTarget = current.item } }
    val navSettingsStale = remember(syncing) {
        val last = SyncScheduler.lastSyncTimestamp(context)
        last == 0L || System.currentTimeMillis() - last > TimeUnit.HOURS.toMillis(24)
    }
    // The IME can cover the capsule without changing any of the shell's own state. Read
    // the inset so Search only loses the bar while the keyboard is actually up.
    val imeVisible = WindowInsets.ime.getBottom(density) > 0

    // System bars and display cutouts are applied once here and consumed for every screen
    // below, so each screen's own statusBarsPadding/navigationBarsPadding becomes a no-op and
    // landscape cutouts or three-button navigation can never cover content.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(M3EColor.page())
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val sizeClass = windowSizeClassFor(maxWidth)
            val expanded = sizeClass >= M3WindowSizeClass.EXPANDED
            // Material's list-detail: at expanded and wider an open item gets a supporting pane
            // beside the list it came from. With nothing open the content keeps the whole window.
            val twoPane = shouldUseTwoPanes(sizeClass, hasSupportingPane = stack.isNotEmpty())
            val primaryPaneWidth = primaryPaneWidthFor(sizeClass)
            // The shell consumes system bars, so the floating bar already sits above the nav bar;
            // a list only has to leave room for the measured bar and its gap (or, at expanded and
            // wider, the standard page foot).
            val navClearance = when {
                expanded -> M3ESpacing.pageVertical
                navHeight > 0.dp -> navHeight + M3ESpacing.navGap
                else -> M3ESpacing.bottomInset
            }

            CompositionLocalProvider(
                LocalWindowSizeClass provides sizeClass,
                LocalPageMargin provides pageMarginFor(sizeClass)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // The expanded rail is part of the layout, so content starts after its gutter.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = if (expanded) ExpandedNavGutter else 0.dp)
                    ) {
                        // Each section keeps its own state — the calendar's month, the detail's
                        // season, a search query — because leaving a section and returning
                        // otherwise resets it and makes the whole thing feel like a demo.
                        val holder = rememberSaveableStateHolder()
                        // A second holder for the overlay stack. Without it, pushing a list on top
                        // of the Hub took the Hub out of the composition and its tab came back as
                        // Smart — the state had nowhere to be kept. Keyed by depth, so each step
                        // remembers its own.
                        val overlayHolder = rememberSaveableStateHolder()
                        CompositionLocalProvider(
                            LocalNavClearance provides navClearance,
                            LocalHeroOrigin provides heroOrigin,
                            // Calendar remains composed beneath a Detail sheet. Its own back
                            // handler must yield while that sheet is open instead of changing the
                            // calendar's mode behind it.
                            LocalOverlayOpen provides (overlay != null)
                        ) {
                            val sectionContent: @Composable (Int) -> Unit = { currentSection ->
                                when (currentSection) {
                                    HOME -> HomeSection(
                                        core = core,
                                        home = home,
                                        syncing = syncing,
                                        onSync = {
                                            if (syncing) return@HomeSection
                                            syncing = true
                                            haptics.tap()
                                            scope.launch {
                                                val summary = ManualSync.run(container, context)
                                                withContext(Dispatchers.Main) {
                                                    syncing = false
                                                    AppToast.show(
                                                        if (summary == null) {
                                                            resources.getString(R.string.home_sync_failed)
                                                        } else {
                                                            resources.getString(
                                                                R.string.home_synced,
                                                                summary.outgoing,
                                                                summary.incoming
                                                            )
                                                        }
                                                    )
                                                }
                                            }
                                        },
                                        onOpen = { stack = stack + Overlay.Detail(it) },
                                        onSeeAll = { title, items, kind ->
                                            stack = stack + Overlay.Titles(
                                                title,
                                                items,
                                                kind,
                                                when (kind) {
                                                    ListSubtitle.Arrival -> ListLayout.ComingSoon
                                                    ListSubtitle.None -> ListLayout.Grid
                                                    ListSubtitle.Episode -> ListLayout.Rows
                                                }
                                            )
                                        },
                                        onSearch = { stack = stack + Overlay.Search }
                                    )
                                    CALENDAR -> M3ERoughCalendar(
                                        core = core,
                                        onOpen = { stack = stack + Overlay.Detail(it) }
                                    )
                                    LIBRARY -> LibrarySection(
                                        core = core,
                                        onOpen = { stack = stack + Overlay.Detail(it) },
                                        onHub = { stack = stack + Overlay.Hub },
                                        onSearch = { stack = stack + Overlay.Search }
                                    )
                                    else -> M3ERoughSettings(
                                        container = container,
                                        // The arrow goes where the system back goes: the section
                                        // Settings was opened from, falling back to Home.
                                        onBack = { section = settingsOrigin },
                                        onThemePresetChanged = onThemePresetChanged,
                                        onThemeModeChanged = onThemeModeChanged,
                                        onOpenHistory = { stack = stack + Overlay.History },
                                        openKeysOnOpen = openKeysOnSettings,
                                        onOpenKeysHandled = { openKeysOnSettings = false }
                                    )
                                }
                            }

                            // Shared by the compact overlay renderer and both panes of the wide
                            // layout, so navigation and actions cannot diverge between them.
                            val overlayContent: @Composable (Overlay) -> Unit = { item ->
                                when (item) {
                                    is Overlay.Detail -> M3ERoughDetail(
                                        item = item.item,
                                        container = container,
                                        // In a pane the poster has no sheet to fly up from; the
                                        // reveal snaps to visible instead of waiting on a flight.
                                        heroFrom = null,
                                        sheetRise = null,
                                        sheetHeight = 0.dp,
                                        // Opening a related title pushes another detail; in the
                                        // supporting pane it replaces this one, and Back returns.
                                        onOpenMedia = { stack = stack + Overlay.Detail(it) }
                                    )
                                    is Overlay.Titles -> M3ERoughList(
                                        list = SectionList(
                                            item.title,
                                            item.items,
                                            item.subtitle,
                                            item.layout
                                        ),
                                        core = core,
                                        onOpen = { stack = stack + Overlay.Detail(it) },
                                        onBack = { stack = stack.dropLast(1) }
                                    )
                                    Overlay.Hub -> M3ERoughHub(
                                        container = container,
                                        core = core,
                                        snackbar = snackbar,
                                        tab = hubTab,
                                        onTabChange = { hubTab = it },
                                        onBack = { stack = stack.dropLast(1) },
                                        onOpenList = { title, items, kind, layout ->
                                            stack = stack + Overlay.Titles(title, items, kind, layout)
                                        }
                                    )
                                    Overlay.Finished -> FinishedSection(
                                        library = library,
                                        onOpen = { stack = stack + Overlay.Detail(it) }
                                    )
                                    Overlay.History -> M3ERoughHistory(
                                        container = container,
                                        core = core,
                                        onOpen = { stack = stack + Overlay.Detail(it) }
                                    )
                                    Overlay.Search -> M3ERoughSearch(
                                        library = library,
                                        container = container,
                                        onOpen = { stack = stack + Overlay.Detail(it) },
                                        onBack = { stack = stack.dropLast(1) },
                                        // Straight to the section that holds the key, with the
                                        // overlay stack cleared: leaving Search underneath would
                                        // mean backing out of Settings lands on a search that still
                                        // cannot run.
                                        onOpenSettings = {
                                            openKeysOnSettings = true
                                            settingsOrigin = section
                                            stack = emptyList()
                                            section = SETTINGS
                                        }
                                    )
                                }
                            }

                            if (twoPane) {
                                // Split panes: the screen that opened the top item (or the current
                                // section) stays in the fixed primary pane; the top overlay — a
                                // detail, a pushed list, the Hub, Search — takes the flexible
                                // supporting pane. This is the Material list-detail layout.
                                Row(modifier = Modifier.fillMaxSize()) {
                                    Box(
                                        modifier = Modifier
                                            .width(primaryPaneWidth)
                                            .fillMaxHeight()
                                    ) {
                                        val primaryOverlay = stack.getOrNull(stack.size - 2)
                                        if (primaryOverlay != null) {
                                            overlayHolder.SaveableStateProvider(
                                                "pane_${stack.size - 2}_${overlayKey(primaryOverlay)}"
                                            ) {
                                                overlayContent(primaryOverlay)
                                            }
                                        } else {
                                            holder.SaveableStateProvider(section) {
                                                sectionContent(section)
                                            }
                                        }
                                    }
                                    Spacer(Modifier.width(M3ESpacing.paneGap))
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                    ) {
                                        val supportingOverlay = stack.last()
                                        overlayHolder.SaveableStateProvider(
                                            "pane_${stack.lastIndex}_${overlayKey(supportingOverlay)}"
                                        ) {
                                            overlayContent(supportingOverlay)
                                        }
                                    }
                                }
                            } else {
                                // Compact and medium windows use one pane. A detail is still the
                                // rising sheet over the section it came from; every other overlay
                                // replaces the screen.
                                if (overlay == null || detail != null) {
                                    FadeIn(key = section) {
                                        holder.SaveableStateProvider(section) {
                                            // While the detail sheet is up the section stays
                                            // composed underneath — that is what gives the sheet
                                            // something to slide over — but it is not what the user
                                            // is looking at. Without this, TalkBack reads the grid
                                            // behind the sheet and can activate it.
                                            Box(
                                                if (detail != null) {
                                                    Modifier.clearAndSetSemantics {}
                                                } else {
                                                    Modifier
                                                }
                                            ) {
                                                sectionContent(section)
                                            }
                                        }
                                    }
                                }

                                if (detail != null) {
                                    DetailSheet(onDismiss = { stack = stack.dropLast(1) }) { rise, sheetHeight ->
                                        // The overlay holder still wraps it: pushing a related
                                        // title on top takes this one out of the composition, and
                                        // without somewhere to keep its season and pickers they
                                        // would reset on the way back.
                                        overlayHolder.SaveableStateProvider(stack.lastIndex) {
                                            M3ERoughDetail(
                                                item = detail.item,
                                                container = container,
                                                // Only if this detail was opened from that title's
                                                // poster. Read here rather than passed through
                                                // every tap handler: the push is what makes it
                                                // relevant, and the id makes a stale rectangle
                                                // harmless.
                                                heroFrom = if (heroOrigin.itemId == detail.item.id) {
                                                    heroOrigin.rect
                                                } else {
                                                    null
                                                },
                                                sheetRise = rise,
                                                sheetHeight = sheetHeight,
                                                onOpenMedia = { stack = stack + Overlay.Detail(it) }
                                            )
                                        }
                                    }
                                } else {
                                    AnimatedContent(
                                        targetState = overlay,
                                        transitionSpec = { FadeThroughNavigationTransitions.transform() },
                                        label = "overlay"
                                    ) { currentOverlay ->
                                        if (currentOverlay != null) {
                                            overlayHolder.SaveableStateProvider(overlayKey(currentOverlay)) {
                                                overlayContent(currentOverlay)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Removing is the one irreversible thing reachable from here, and it is not
                    // local: the deletion is pushed to the cloud, so the title leaves every
                    // device. "Remove" usually means "take it off this list", so the dialog says
                    // what it actually does.
                    deleteTarget?.let { target ->
                        AlertDialog(
                            onDismissRequest = { deleteTarget = null },
                            title = { Text(stringResource(R.string.home_remove_title, target.title)) },
                            text = {
                                Text(
                                    stringResource(R.string.home_remove_body)
                                )
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    deleteTarget = null
                                    haptics.toggle()
                                    scope.launch {
                                        val removedAt = TrackingLogic.isoNow()
                                        container.database.mediaDao().softDelete(target.id, removedAt)
                                        container.syncManager().pushMediaDeletes(listOf(target))
                                        val result = snackbar.showSnackbar(
                                            message = resources.getString(R.string.home_removed, target.title),
                                            actionLabel = resources.getString(R.string.action_undo),
                                            duration = SnackbarDuration.Short
                                        )
                                        if (result == SnackbarResult.ActionPerformed) {
                                            val restoredAt = TrackingLogic.isoNow()
                                            container.database.mediaDao().restore(target.id, restoredAt)
                                            // The row goes back up with the flag cleared, so the
                                            // other device sees a normal title again rather than
                                            // a tombstone.
                                            container.syncManager().pushMediaBatch(
                                                listOf(
                                                    target.copy(
                                                        isSoftDeleted = false,
                                                        lastInteractionDate = restoredAt,
                                                        lastStateChangeDate = restoredAt
                                                    )
                                                )
                                            )
                                            AppToast.show(resources.getString(R.string.home_restored, target.title))
                                        }
                                    }
                                    // Leave after the dialog has gone. Dismissing in the same
                                    // frame as the content change is the jitter the rest of the
                                    // app avoids.
                                    scope.launch {
                                        delay(250)
                                        stack = emptyList()
                                    }
                                }) { Text(stringResource(R.string.action_remove)) }
                            },
                            dismissButton = {
                                TextButton(onClick = { deleteTarget = null }) { Text(stringResource(R.string.action_keep)) }
                            }
                        )
                    }

                    // Above the bar, so it never covers the thing it is talking about.
                    SnackbarHost(
                        hostState = snackbar,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 96.dp)
                    )

                    // First run. Held as local state as well as the stored flag: the flag is what
                    // survives a restart, the state is what dismisses it now — reading the
                    // preference directly in composition would not recompose when it changes.
                    var showWelcome by remember { mutableStateOf(!container.preferences.hasSeenWelcome) }
                    if (showWelcome) {
                        WelcomeDialog(
                            onFindSomething = {
                                container.preferences.hasSeenWelcome = true
                                showWelcome = false
                                stack = stack + Overlay.Search
                            },
                            onDismiss = {
                                container.preferences.hasSeenWelcome = true
                                showWelcome = false
                            }
                        )
                    }

                    // While an overlay is open no section is current — Settings was being lit
                    // *alongside* Home, which made it look like a child of whichever section you
                    // happened to be in.
                    //
                    // Search carries its own visible Close above the keyboard now, so the bar does
                    // not need to sit under the IME offering a second, hidden one. It comes back
                    // when the keyboard is dismissed.
                    // The Hub owns both its tabs and its back arrow, so the floating bar hides
                    // there rather than repeating the way back. The expanded rail stays for the
                    // wider window.
                    //
                    // Deliberate deviation from Material's NavigationBar: the floating capsule is
                    // this app's M3 Expressive navigation signature on compact and medium windows.
                    // It still follows the per-breakpoint navigation guidance — capsule/bar below
                    // 840dp, standard navigation rail at expanded and wider — and keeps every
                    // destination reachable.
                    if (!expanded && !(overlay is Overlay.Search && imeVisible) && overlay !is Overlay.Hub) {
                        FloatingNav(
                            selected = if (overlay == null) section else -1,
                            onSelect = navOnSelect,
                            onSearch = navOnSearch,
                            searching = overlay is Overlay.Search,
                            parentLabel = navParentLabel,
                            parentIcon = navParentIcon,
                            onBackToParent = { stack = stack.dropLast(1) },
                            onDelete = navOnDelete,
                            calendarBadge = null,
                            settingsStale = navSettingsStale,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(bottom = M3ESpacing.navGap)
                                .onSizeChanged { navHeight = with(density) { it.height.toDp() } }
                        )
                    }

                    if (expanded) {
                        ExpandedNavRail(
                            selected = if (overlay == null) section else -1,
                            onSelect = navOnSelect,
                            onSearch = navOnSearch,
                            searching = overlay is Overlay.Search,
                            parentLabel = navParentLabel,
                            parentIcon = navParentIcon,
                            onBackToParent = { stack = stack.dropLast(1) },
                            onDelete = navOnDelete,
                            calendarBadge = null,
                            settingsStale = navSettingsStale,
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = M3ESpacing.tightGap)
                        )
                    }
                }
            }
        }
    }
}

private fun overlayKey(overlay: Overlay): String = when (overlay) {
    is Overlay.Detail -> "detail_${overlay.item.id}"
    is Overlay.Titles -> "titles_${overlay.title}_${overlay.items.size}_${overlay.subtitle}_${overlay.layout}"
    Overlay.Hub -> "hub"
    Overlay.Finished -> "finished"
    Overlay.Search -> "search"
    Overlay.History -> "history"
}

/** Which supporting line an opened list shows. Shared with the Hub, which pushes lists too. */
internal enum class ListSubtitle { Episode, Arrival, None }

/**
 * How an opened list presents its titles.
 *
 * A rail pushes rows, because the line beside each poster is the point of it — the episode you are
 * on, when the next one lands. A facet pushes the Library's grid, because you are browsing rather
 * than resuming, and artwork is what you browse by.
 */
internal enum class ListLayout { Rows, Grid, ComingSoon }
