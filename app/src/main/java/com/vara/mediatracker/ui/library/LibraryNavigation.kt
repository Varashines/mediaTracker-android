package com.vara.mediatracker.ui.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.R
import com.vara.mediatracker.ui.m3e.*
import com.vara.mediatracker.ui.m3e.CALENDAR
import com.vara.mediatracker.ui.m3e.HOME
import com.vara.mediatracker.ui.m3e.LIBRARY

/**
 * A poster tile.
 *
 * The tonal plate is painted underneath on purpose: while an image loads — or when a title has
 * none — the tile keeps the card tone instead of showing the page through as a black hole.
 */
/** The width a screen gives up when the expanded navigation rail is present. */
internal val ExpandedNavGutter = 96.dp

/**
 * Navigation on a wide window: a rail where the floating capsule would waste the side.
 *
 * M3's own rail composition, with the same four destinations and the same contextual
 * entries as [FloatingNav]. Keeping one set of handlers means the two layouts cannot
 * drift on where Back, Search or Remove goes.
 */
@Composable
internal fun ExpandedNavRail(
    selected: Int,
    onSelect: (Int) -> Unit,
    onSearch: () -> Unit,
    searching: Boolean,
    parentLabel: String? = null,
    parentIcon: ImageVector = Icons.AutoMirrored.Filled.ArrowBack,
    onBackToParent: () -> Unit = {},
    hubTab: Int? = null,
    onHubTab: (Int) -> Unit = {},
    onDelete: (() -> Unit)? = null,
    calendarBadge: Int? = null,
    settingsStale: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .width(ExpandedNavGutter - M3ESpacing.tightGap)
            .fillMaxHeight()
            .statusBarsPadding()
            .navigationBarsPadding(),
        shape = RoundedCornerShape(32.dp),
        color = M3EColor.card(),
        shadowElevation = 8.dp
    ) {
        NavigationRail(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            modifier = Modifier.fillMaxHeight()
        ) {
            if (parentLabel != null) {
                NavigationRailItem(
                    selected = true,
                    onClick = onBackToParent,
                    icon = { Icon(parentIcon, contentDescription = null) },
                    label = {
                        Text(
                            text = if (parentLabel == "Close") {
                                stringResource(R.string.nav_parent_close)
                            } else {
                                stringResource(R.string.nav_back)
                            },
                            style = M3EType.action(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
                if (hubTab != null) {
                    NavigationRailItem(
                        selected = hubTab == 0,
                        onClick = { onHubTab(0) },
                        icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                        label = { Text(stringResource(R.string.hub_tab_smart), style = M3EType.action()) }
                    )
                    NavigationRailItem(
                        selected = hubTab == 1,
                        onClick = { onHubTab(1) },
                        icon = { Icon(Icons.Default.Bookmarks, contentDescription = null) },
                        label = { Text(stringResource(R.string.hub_tab_lists), style = M3EType.action()) }
                    )
                }
            } else {
                NavigationRailItem(
                    selected = selected == HOME,
                    onClick = { onSelect(HOME) },
                    icon = { Icon(Icons.Default.Home, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_home), style = M3EType.action()) }
                )
                NavigationRailItem(
                    selected = selected == CALENDAR,
                    onClick = { onSelect(CALENDAR) },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (calendarBadge != null && calendarBadge > 0) {
                                    Badge { Text("$calendarBadge") }
                                }
                            }
                        ) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null)
                        }
                    },
                    label = { Text(stringResource(R.string.nav_calendar), style = M3EType.action()) }
                )
                NavigationRailItem(
                    selected = selected == LIBRARY,
                    onClick = { onSelect(LIBRARY) },
                    icon = { Icon(Icons.Default.VideoLibrary, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_library), style = M3EType.action()) }
                )
                NavigationRailItem(
                    selected = selected == SETTINGS,
                    onClick = { onSelect(SETTINGS) },
                    icon = {
                        BadgedBox(badge = { if (settingsStale) Badge() }) {
                            Icon(Icons.Default.Settings, contentDescription = null)
                        }
                    },
                    label = { Text(stringResource(R.string.nav_settings), style = M3EType.action()) }
                )
            }

            Spacer(Modifier.weight(1f))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            NavigationRailItem(
                selected = searching,
                onClick = onSearch,
                icon = { Icon(Icons.Default.Search, contentDescription = null) },
                label = { Text(stringResource(R.string.nav_search), style = M3EType.action()) }
            )
            if (onDelete != null) {
                NavigationRailItem(
                    selected = false,
                    onClick = onDelete,
                    icon = {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    label = { Text(stringResource(R.string.action_remove), style = M3EType.action()) }
                )
            }
        }
    }
}

/**
 * The floating capsule navigation: the headline M3E cue. The active item carries a contained
 * pill with a stroke; the rest are bare icons.
 */
@Composable
internal fun FloatingNav(
    selected: Int,
    onSelect: (Int) -> Unit,
    onSearch: () -> Unit,
    searching: Boolean,
    /** Where the back pill goes, when what is on screen is not one of the four. */
    parentLabel: String? = null,
    parentIcon: ImageVector = Icons.AutoMirrored.Filled.ArrowBack,
    onBackToParent: () -> Unit = {},
    /** Set when the Hub is the screen: its two tabs, as icons beside the way back. */
    hubTab: Int? = null,
    onHubTab: (Int) -> Unit = {},
    /** Removes the title on screen. Null when there is nothing to remove. */
    onDelete: (() -> Unit)? = null,
    /** Upcoming releases, for the Calendar pill. */
    calendarBadge: Int? = null,
    /** Something worth looking at in Settings — a dot, not a number. */
    settingsStale: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = M3EColor.card(),
            shadowElevation = 12.dp,
            // Takes only what it needs from the row, but may use the room the search button
            // leaves. A fixed 300dp cap truncated the active label ("Settin…") on ordinary
            // phones once the system font scale went up.
            modifier = Modifier.weight(1f, fill = false)
        ) {
            Row(
                modifier = Modifier.padding(M3ESpacing.tightGap),
                horizontalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (parentLabel != null) {
                    // Not one of the four: a title, Hub, Finished or a pushed list. The bar says
                    // where it goes instead of offering four places that are behind the screen.
                    NavPill(
                        icon = parentIcon,
                        label = if (parentLabel == "Close") {
                            stringResource(R.string.nav_parent_close)
                        } else {
                            stringResource(R.string.nav_back_to, parentLabel)
                        },
                        active = true,
                        onClick = onBackToParent
                    )
                    if (hubTab != null) {
                        // The Hub's two are peers of each other and of where you came from, so they
                        // sit in the bar beside the way out rather than floating under the title.
                        VerticalDivider(
                            modifier = Modifier
                                .height(24.dp)
                                .padding(horizontal = 2.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        HubTabIcons(selected = hubTab, onSelect = onHubTab)
                    }
                } else {
                NavPill(
                    Icons.Default.Home,
                    stringResource(R.string.nav_home),
                    selected == HOME
                ) { onSelect(HOME) }
                NavPill(
                    Icons.Default.CalendarMonth,
                    stringResource(R.string.nav_calendar),
                    selected == CALENDAR,
                    badgeCount = calendarBadge
                ) {
                    onSelect(CALENDAR)
                }
                NavPill(
                    Icons.Default.VideoLibrary,
                    stringResource(R.string.nav_library),
                    selected == LIBRARY
                ) {
                    onSelect(LIBRARY)
                }
                // Settings is a section like the other three, not an overlay. It was the fourth
                // button but behaved differently — no lit pill, and back closed it — which is what
                // made it feel like it belonged to whichever section you came from.
                NavPill(
                    Icons.Default.Settings,
                    stringResource(R.string.nav_settings),
                    selected == SETTINGS,
                    badgeDot = settingsStale
                ) {
                    onSelect(SETTINGS)
                }
                }
            }
        }

        // Remove, between the capsule and search: an action, not a place, and the one destructive
        // thing here. It takes the error colour so it does not read as a third destination.
        if (onDelete != null) {
            M3ETooltip(text = stringResource(R.string.action_remove_from_library)) {
                Surface(
                    onClick = onDelete,
                    shape = RoundedCornerShape(50),
                    color = M3EColor.card(),
                    shadowElevation = 12.dp,
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = stringResource(R.string.action_remove_from_library),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        // Search, on its own: an action rather than a place you stay. Lit while the overlay is
        // open, because then it is the only thing on screen saying where you are.
        M3ETooltip(text = stringResource(R.string.nav_search)) {
            Surface(
                onClick = onSearch,
                shape = RoundedCornerShape(50),
                color = if (searching) M3EColor.accent().copy(alpha = 0.16f) else M3EColor.card(),
                shadowElevation = 12.dp,
                modifier = Modifier.size(56.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = stringResource(R.string.nav_search),
                        tint = if (searching) M3EColor.accent() else M3EColor.textMuted()
                    )
                }
            }
        }
    }
}

/** One section in the bar: icon always, name only when it is the current one. */
@Composable
internal fun HubTabIcons(selected: Int, onSelect: (Int) -> Unit) {
    HubTabIconsRow(selected = selected, onSelect = onSelect)
}

@Composable
internal fun HubTabIconsRow(selected: Int, onSelect: (Int) -> Unit) {
    IconToggleButton(
        checked = selected == 0,
        onCheckedChange = { onSelect(0) }
    ) {
        Icon(
            imageVector = Icons.Default.AutoAwesome,
            contentDescription = stringResource(R.string.hub_tab_smart),
            tint = if (selected == 0) M3EColor.accent() else M3EColor.textMuted()
        )
    }
    IconToggleButton(
        checked = selected == 1,
        onCheckedChange = { onSelect(1) }
    ) {
        Icon(
            imageVector = Icons.Default.Bookmarks,
            contentDescription = stringResource(R.string.collections_title),
            tint = if (selected == 1) M3EColor.accent() else M3EColor.textMuted()
        )
    }
}

@Composable
internal fun NavPill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    badgeCount: Int? = null,
    badgeDot: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        // 10dp of vertical padding plus the icon lands at ~44dp. One dp short of the minimum is
        // still short, and this is the control used most often in the app.
        modifier = Modifier.minimumInteractiveComponentSize(),
        shape = RoundedCornerShape(50),
        color = if (active) M3EColor.accent().copy(alpha = 0.16f) else M3EColor.card()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (active) 16.dp else 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap)
        ) {
            val tint = if (active) M3EColor.accent() else M3EColor.textMuted()
            // A badge says what is waiting in a place you have not opened — a count for a number of
            // things, a dot for "something", because "how many" is not useful for a stale sync.
            if (badgeCount != null || badgeDot) {
                BadgedBox(
                    badge = {
                        if (badgeCount != null) {
                            Badge { Text("$badgeCount") }
                        } else {
                            Badge()
                        }
                    }
                ) {
                    Icon(imageVector = icon, contentDescription = label, tint = tint)
                }
            } else {
                Icon(imageVector = icon, contentDescription = label, tint = tint)
            }
            if (active) {
                Text(
                    text = label,
                    style = M3EType.action(),
                    // Text at 12sp on the page: the raw accent is a fill colour and fails AA here.
                    color = M3EColor.accentText(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** The bar's name for a section, so the back pill can say where it goes. */
@Composable
internal fun sectionLabel(index: Int): String = when (index) {
    HOME -> stringResource(R.string.nav_home)
    CALENDAR -> stringResource(R.string.nav_calendar)
    LIBRARY -> stringResource(R.string.nav_library)
    else -> stringResource(R.string.nav_settings)
}
