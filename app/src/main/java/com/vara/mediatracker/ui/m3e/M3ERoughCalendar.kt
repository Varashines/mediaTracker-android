package com.vara.mediatracker.ui.m3e

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.R
import coil3.compose.AsyncImage
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.ui.common.LibraryCore
import com.vara.mediatracker.ui.common.LocalNowMillis
import com.vara.mediatracker.ui.common.OverlayAwareBackHandler
import com.vara.mediatracker.ui.common.rememberHaptics
import com.vara.mediatracker.ui.home.HomeEligibility
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.ln
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Release Radar, in two states.
 *
 * **Grid** is the default: the month's days, and the selected day's releases under them. It answers
 * "what is on today", which is the question a radar is asked most.
 *
 * **List** is the whole month as an agenda — every dated release, grouped by day, days with nothing
 * skipped. It answers "what does this month look like", which the grid only ever drew in heat.
 *
 * They are two states rather than one that collapses. A grid that shrinks into a week strip as you
 * scroll reads well and costs a continuous height animation over forty-two tinted cells — the
 * classic source of scroll jank — and it would have left the header with three states and two
 * meanings on one label. Two honest states and one switch is the version that can be trusted.
 *
 * The mode switch is the only control that changes mode. The month label is a label: a title that is
 * secretly a button is a button nobody presses.
 *
 * Days are shaded by how much lands on them. The weight is episodes plus films, run through log1p
 * against the busiest day of the month, so one busy Friday does not flatten every other day to
 * nothing — the Mac's scale, including its opacity bounds. In list mode the same shading appears on
 * each date's day chip, which is how the radar's shape survives without the grid.
 *
 * A release is a *resolved* date, not a stored one: the stored date is the show's first-air date,
 * years old for anything still running. Everything is placed, not only what is still to come — a
 * calendar you cannot look back through is a countdown.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun M3ERoughCalendar(
    core: LibraryCore,
    onOpen: (MediaItemEntity) -> Unit = {}
) {
    // A cold start renders the empty state before Room answers — "0 titles", "Your library is up
    // to date" — which reads as an empty library rather than a loading one.
    if (!core.loaded) {
        M3ESkeleton()
        return
    }

    // Reading the app clock is what recomposes this as it ticks, so `today` re-derives rather
    // than being fixed at first composition. The clock itself is published at minute resolution
    // (see `rememberNowMillis`), so a tick that does not cross a minute boundary invalidates
    // nothing here — which is what stops the 42 day cells rebuilding twice a minute.
    val nowMillis = LocalNowMillis.current
    val today = remember(nowMillis) { LocalDate.now() }
    var month by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    var selected by rememberSaveable { mutableStateOf(today.toString()) }
    var listMode by rememberSaveable { mutableStateOf(false) }
    var filterName by rememberSaveable { mutableStateOf(CalendarMediaFilter.All.name) }
    val filter = remember(filterName) {
        runCatching { CalendarMediaFilter.valueOf(filterName) }.getOrDefault(CalendarMediaFilter.All)
    }
    val haptics = rememberHaptics()

    // Back leaves the list, not the section. Without this the shell's handler would take back to
    // Home, because the mode is not part of the overlay stack.
    OverlayAwareBackHandler(enabled = listMode) { listMode = false }

    val zone = remember { ZoneId.systemDefault() }
    val monthLabel = remember { DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US) }
    val dayLabel = remember { DateTimeFormatter.ofPattern("d", Locale.US) }
    val fullLabel = remember { DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.US) }

    // Pure: no theme reads inside `remember`.
    //
    // Every dated episode of every show, and the release date of every film — aired, watched,
    // upcoming alike. Each gets its own entry, so the month is a schedule rather than a countdown
    // and checking an episode off elsewhere moves it in place instead of making the show vanish.
    // Off the main thread.
    //
    // This walks every title and every episode, and it used to run inside a `remember` during
    // composition — on the frame that opened the tab, on every DB change. The view model already
    // builds `core` on `Dispatchers.Default`; this derivation was the one piece still doing its work
    // on the main thread, and the most expensive one in the app.
    val events by produceState(initialValue = emptyList<CalendarEvent>(), core) {
        value = withContext(Dispatchers.Default) {
        buildList {
            for (item in core.items) {
                val isTv = item.type.contains("TV", ignoreCase = true)
                if (!isTv) {
                    // A film has one date: the day it was released.
                    val instant = HomeEligibility.nextAiringInstant(item, emptyList()) ?: continue
                    val zoned = instant.toInstant().atZone(zone)
                    add(
                        CalendarEvent(
                            item = item,
                            day = zoned.toLocalDate(),
                            time = zoned.toLocalTime().takeIf { it.hour != 0 || it.minute != 0 },
                            episodes = emptyList()
                        )
                    )
                    continue
                }

                // A show dropping three episodes in one day is one release, not three — which is
                // what the Mac shows, and what makes a binge-readable day. The heat still counts
                // the episodes, because that is what "how much lands here" means.
                val key = MediaIds.tvShowKey(item.id)
                val byDay = LinkedHashMap<LocalDate, MutableList<Pair<EpisodeEntity, ZonedDateTime>>>()
                for (episode in core.episodesByShow[key].orEmpty()) {
                    val instant = HomeEligibility.episodeInstant(item, episode) ?: continue
                    val zoned = instant.toInstant().atZone(zone)
                    byDay.getOrPut(zoned.toLocalDate()) { mutableListOf() }.add(episode to zoned)
                }
                for ((day, entries) in byDay) {
                    val earliest = entries.minByOrNull { it.second }?.second?.toLocalTime()
                    add(
                        CalendarEvent(
                            item = item,
                            day = day,
                            time = earliest?.takeIf { it.hour != 0 || it.minute != 0 },
                            episodes = entries.map { it.first }
                        )
                    )
                }
            }
        }
        }
    }
    val visibleEvents = remember(events, filter) {
        events.filter { filter.accepts(it.item.type.contains("TV", ignoreCase = true)) }
    }
    val byDay: Map<LocalDate, List<CalendarEvent>> = remember(visibleEvents) {
        visibleEvents.groupBy { it.day }
    }

    val monthValue = remember(month) { YearMonth.parse(month) }
    val monthReleases = remember(visibleEvents, monthValue) {
        visibleEvents.count { YearMonth.from(it.day) == monthValue }
    }
    // Heat: weight is episodes + films, scaled by log1p against the busiest day of the month being
    // shown — the Mac's rule, which keeps a single heavy day from flattening the rest. A grouped
    // release contributes its episode count, so grouping the rows does not change the shading.
    val weights = remember(visibleEvents) {
        val byWeight = HashMap<LocalDate, Int>()
        for (event in visibleEvents) {
            val weight = event.episodes.size.coerceAtLeast(1)
            byWeight[event.day] = (byWeight[event.day] ?: 0) + weight
        }
        byWeight
    }
    val maxWeight = remember(weights, monthValue) {
        var max = 0
        for (dayOfMonth in 1..monthValue.lengthOfMonth()) {
            val weight = weights[monthValue.atDay(dayOfMonth)] ?: 0
            if (weight > max) max = weight
        }
        max
    }
    val logMax = if (maxWeight > 0) ln(1.0 + maxWeight) else 0.0
    fun intensityOf(day: LocalDate): Float {
        val weight = weights[day] ?: 0
        if (weight == 0 || logMax == 0.0) return 0f
        return (ln(1.0 + weight) / logMax).toFloat()
    }

    val selectedDay = remember(selected) { LocalDate.parse(selected) }
    val cells = remember(monthValue) { monthCells(monthValue) }
    val releases = remember(byDay, selectedDay) { byDay[selectedDay].orEmpty() }

    // The month as an agenda: only the days that carry something, in order. Empty days are skipped
    // deliberately — an agenda that lists "nothing" nineteen times is the grid with extra steps.
    val agenda = remember(byDay, monthValue) {
        byDay.entries
            .filter { YearMonth.from(it.key) == monthValue }
            .sortedBy { it.key }
    }

    // The month steps aside when the day under it is long enough to be worth the room: three
    // releases still fit below a full month, past that the grid is what is in the way. It gates the
    // week strip — whether one pins — and nothing else.
    val collapsible = releases.size > 3

    fun stepMonth(delta: Long) {
        haptics.tap()
        val next = monthValue.plusMonths(delta)
        month = next.toString()
        // Carry the day across, clamped: stepping from the 31st to a 30-day month should land on
        // the 30th, not vanish.
        selected = next.atDay(selectedDay.dayOfMonth.coerceAtMost(next.lengthOfMonth())).toString()
    }

    val weeks = remember(cells) { cells.chunked(7) }
    val isCurrentMonth = YearMonth.from(today) == monthValue
    var filterMenuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(M3EColor.page())
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.padding(horizontal = M3ESpacing.page)) {
            Spacer(Modifier.height(M3ESpacing.pageVertical))
            val viewToggleLabel = if (listMode) {
                stringResource(R.string.calendar_view_month)
            } else {
                stringResource(R.string.calendar_view_list)
            }
            M3EScreenHeader(
                title = stringResource(R.string.calendar_title),
                eyebrow = stringResource(R.string.calendar_eyebrow),
                dense = true,
                trailing = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            Surface(
                                onClick = { filterMenuOpen = true },
                                shape = RoundedCornerShape(50),
                                color = M3EColor.card(),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .heightIn(min = 42.dp)
                                        .padding(start = 5.dp, end = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .background(
                                                M3EColor.accent().copy(alpha = 0.14f),
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.FilterList,
                                            contentDescription = null,
                                            tint = M3EColor.accent(),
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    Text(
                                        text = stringResource(filter.label),
                                        style = M3EType.action(),
                                        color = M3EColor.text(),
                                        maxLines = 1
                                    )
                                    Icon(
                                        imageVector = Icons.Default.ExpandMore,
                                        contentDescription = null,
                                        tint = M3EColor.textMuted(),
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = filterMenuOpen,
                                onDismissRequest = { filterMenuOpen = false }
                            ) {
                                CalendarMediaFilter.entries.forEach { option ->
                                    val isSelected = filter == option
                                    SelectableDropdownMenuItem(
                                        selected = isSelected,
                                        onClick = {
                                            filterMenuOpen = false
                                            if (!isSelected) {
                                                haptics.tap()
                                                filterName = option.name
                                            }
                                        },
                                        text = {
                                            Text(stringResource(option.label), style = M3EType.action())
                                        },
                                        shapes = MenuDefaults.itemShapes()
                                    )
                                }
                            }
                        }
                        M3ETooltip(text = viewToggleLabel) {
                            Surface(
                                onClick = {
                                    haptics.tap()
                                    listMode = !listMode
                                },
                                shape = CircleShape,
                                color = M3EColor.card(),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier.minimumInteractiveComponentSize().size(42.dp)
                            ) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (listMode) {
                                            Icons.Outlined.CalendarMonth
                                        } else {
                                            Icons.AutoMirrored.Filled.List
                                        },
                                        contentDescription = viewToggleLabel,
                                        tint = M3EColor.text(),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            )
            Spacer(Modifier.height(M3ESpacing.tightGap))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                M3ETooltip(text = stringResource(R.string.calendar_previous_month)) {
                    IconButton(
                        onClick = { stepMonth(-1) },
                        modifier = Modifier.minimumInteractiveComponentSize().size(38.dp)
                    ) {
                        Icon(
                            Icons.Default.ChevronLeft,
                            contentDescription = stringResource(R.string.calendar_previous_month),
                            tint = M3EColor.text(),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = M3ESpacing.tightGap)
                ) {
                    Text(
                        text = monthLabel.format(monthValue),
                        style = M3EType.sectionTitle(),
                        color = M3EColor.text(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = M3EShape.chip(),
                            color = M3EColor.warning().copy(alpha = 0.13f),
                            border = BorderStroke(1.dp, M3EColor.warning().copy(alpha = 0.24f))
                        ) {
                            Text(
                                text = pluralStringResource(
                                    R.plurals.calendar_releases,
                                    monthReleases,
                                    monthReleases
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = readableTextColor(M3EColor.warning(), M3EColor.page()),
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.calendar_across_library),
                            style = MaterialTheme.typography.bodySmall,
                            color = M3EColor.textMuted(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!isCurrentMonth) {
                    TextButton(
                        onClick = {
                            haptics.tap()
                            month = YearMonth.from(today).toString()
                            selected = today.toString()
                        }
                    ) {
                        Text(stringResource(R.string.calendar_today), style = M3EType.action())
                    }
                }
                M3ETooltip(text = stringResource(R.string.calendar_next_month)) {
                    IconButton(
                        onClick = { stepMonth(1) },
                        modifier = Modifier.minimumInteractiveComponentSize().size(38.dp)
                    ) {
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = stringResource(R.string.calendar_next_month),
                            tint = M3EColor.text(),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(M3ESpacing.tightGap))
            if (!listMode) {
                MonthGrid(
                    weeks = weeks,
                    today = today,
                    selectedDay = selectedDay,
                    dayLabel = dayLabel,
                    fullLabel = fullLabel,
                    intensityOf = { intensityOf(it) },
                    releaseCountOf = { byDay[it]?.size ?: 0 },
                    onSelect = {
                        haptics.tap()
                        selected = it.toString()
                    }
                )
                Spacer(Modifier.height(M3ESpacing.cardGap))
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = M3ESpacing.page),
            verticalArrangement = Arrangement.spacedBy(M3ESpacing.cardGap)
        ) {
            if (listMode) {
                if (agenda.isEmpty()) {
                    item {
                        EmptyState(
                            title = stringResource(R.string.calendar_quiet_title),
                            body = stringResource(R.string.calendar_quiet_body),
                            action = {
                                TextButton(onClick = {
                                    haptics.tap()
                                    listMode = false
                                }) {
                                    Text(
                                        stringResource(R.string.calendar_view_month),
                                        style = M3EType.action()
                                    )
                                }
                            }
                        )
                    }
                } else {
                    agenda.forEach { (day, dayEvents) ->
                        stickyHeader(key = "header_$day") {
                            DateHeader(
                                day = day,
                                count = dayEvents.size,
                                label = fullLabel,
                                today = today
                            )
                        }
                        items(dayEvents, key = { "event_${day}_${it.item.id}" }) { event ->
                            ReleaseRow(
                                item = event.item,
                                episodes = event.episodes,
                                time = event.time,
                                isToday = day == today,
                                onClick = { onOpen(event.item) }
                            )
                        }
                    }
                }
            } else {
                // Pinned, so the day cannot be pulled out of view while you read its releases — which
                // is exactly what happened when the fold was driven by scrolling. Opaque, because a
                // sticky header the rows show through is worse than no header.
                stickyHeader(key = "day") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(M3EColor.page())
                            .padding(vertical = M3ESpacing.tightGap),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            if (selectedDay == today) {
                                Text(
                                    text = stringResource(R.string.calendar_today).uppercase(),
                                    style = com.vara.mediatracker.ui.theme.AppTextStyles.MonoLabel,
                                    color = M3EColor.accentText()
                                )
                            }
                            Text(
                                text = fullLabel.format(selectedDay),
                                style = MaterialTheme.typography.titleSmall,
                                color = M3EColor.text(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = M3EShape.chip(),
                            color = M3EColor.card()
                        ) {
                            Text(
                                text = pluralStringResource(
                                    R.plurals.calendar_releases,
                                    releases.size,
                                    releases.size
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = M3EColor.textMuted(),
                                modifier = Modifier.padding(
                                    horizontal = M3ESpacing.tightGap,
                                    vertical = M3ESpacing.micro
                                )
                            )
                        }
                    }
                }
                if (releases.isEmpty()) {
                    item {
                        EmptyState(
                            title = stringResource(R.string.calendar_day_empty_title),
                            body = stringResource(R.string.calendar_day_empty_body),
                            action = {
                                TextButton(onClick = {
                                    haptics.tap()
                                    listMode = true
                                }) {
                                    Text(
                                        stringResource(R.string.calendar_view_list),
                                        style = M3EType.action()
                                    )
                                }
                            }
                        )
                    }
                } else {
                    items(
                        releases.sortedBy { it.time ?: LocalTime.MIDNIGHT },
                        key = { "release_${it.item.id}" }
                    ) { event ->
                        ReleaseRow(
                            item = event.item,
                            episodes = event.episodes,
                            time = event.time,
                            isToday = selectedDay == today,
                            onClick = { onOpen(event.item) }
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(LocalNavClearance.current)) }
        }
    }
}

/** A day's heading in the agenda: date, optional Today eyebrow, and a count pill. */
@Composable
private fun DateHeader(
    day: LocalDate,
    count: Int,
    label: DateTimeFormatter,
    today: LocalDate
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(M3EColor.page())
            .padding(vertical = M3ESpacing.tightGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (day == today) {
                Text(
                    text = stringResource(R.string.calendar_today).uppercase(),
                    style = com.vara.mediatracker.ui.theme.AppTextStyles.MonoLabel,
                    color = M3EColor.accentText()
                )
            }
            Text(
                text = label.format(day),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = M3EColor.text(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Surface(
            shape = M3EShape.chip(),
            color = M3EColor.card()
        ) {
            Text(
                text = pluralStringResource(R.plurals.calendar_releases, count, count),
                style = MaterialTheme.typography.bodySmall,
                color = M3EColor.textMuted(),
                modifier = Modifier.padding(
                    horizontal = M3ESpacing.tightGap,
                    vertical = M3ESpacing.micro
                )
            )
        }
    }
}

/**
 * The fill for a day, from how much lands on it.
 *
 * The Mac's opacity bounds, chosen from the palette in use rather than the system setting so a
 * forced light or dark theme still shades correctly. Shared by the cell and the chip so the two can
 * never disagree about what "busy" looks like.
 */
@Composable
private fun dayFill(intensity: Float): Color {
    if (intensity <= 0f) return MaterialTheme.colorScheme.surfaceContainerHigh
    val onDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val base = if (onDark) 0.10f else 0.09f
    val extra = if (onDark) 0.48f else 0.40f
    return M3EColor.warning().copy(alpha = base + intensity * extra)
}

/** A screen reader needs the date and what is on it, not the grid cell's isolated day number. */
internal fun calendarDayContentDescription(fullDate: String, releaseCount: Int, isToday: Boolean): String {
    val releases = when (releaseCount) {
        0 -> "No releases"
        1 -> "1 release"
        else -> "$releaseCount releases"
    }
    return buildString {
        append(fullDate)
        if (isToday) append(", today")
        append(", ")
        append(releases)
    }
}

/**
 * The month, as a card. Nothing clever.
 *
 * Takes the weeks to draw rather than a month, so week mode is one row and month mode is five or six
 * — the same composable, the same cells, one list that is shorter. The card carries
 * `animateContentSize`, so when the row count changes Compose animates the height. It asks the layout
 * how big it is and moves between the answers, which is the part I kept getting wrong by computing
 * the answers myself.
 */
@Composable
private fun MonthGrid(
    weeks: List<List<LocalDate?>>,
    today: LocalDate,
    selectedDay: LocalDate,
    dayLabel: DateTimeFormatter,
    fullLabel: DateTimeFormatter,
    intensityOf: (LocalDate) -> Float,
    releaseCountOf: (LocalDate) -> Int,
    onSelect: (LocalDate) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(30.dp, 14.dp, 30.dp, 14.dp),
        color = M3EColor.card(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth().animateContentSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            M3EColor.warning().copy(alpha = 0.055f),
                            Color.Transparent
                        )
                    )
                )
                .padding(horizontal = 11.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(CELL_GAP)
        ) {
            WeekdayHeader()
            Spacer(Modifier.height(M3ESpacing.tightGap))
            weeks.forEachIndexed { index, week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(CELL_GAP)
                ) {
                    week.forEach { day ->
                        DayCell(
                            day = day,
                            today = today,
                            selected = selectedDay,
                            intensity = day?.let(intensityOf) ?: 0f,
                            label = dayLabel,
                            fullLabel = fullLabel,
                            releaseCount = day?.let(releaseCountOf) ?: 0,
                            onSelect = onSelect,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (index < weeks.size - 1) Spacer(Modifier.height(CELL_GAP))
            }
        }
    }
}

/** The width of the selection ring. */
private val RING_WIDTH = 2.dp

/** The gap between cells. */
private val CELL_GAP = 4.dp

/** What the radar is allowed to plot: every title, films only, or shows only. */
internal enum class CalendarMediaFilter(val label: Int) {
    All(R.string.calendar_filter_all),
    Movies(R.string.calendar_filter_movies),
    Shows(R.string.calendar_filter_shows);

    fun accepts(isTv: Boolean): Boolean = when (this) {
        All -> true
        Movies -> !isTv
        Shows -> isTv
    }
}

/**
 * One dated release: the title, the day it lands, its resolved local air time, and the episodes it
 * covers — one entry for a single episode, several when a show drops a batch that day, and none for
 * a film.
 */
private data class CalendarEvent(
    val item: MediaItemEntity,
    val day: LocalDate,
    val time: LocalTime?,
    val episodes: List<EpisodeEntity>
)

/**
 * The month's days, padded with blanks to whole weeks.
 *
 * Sunday first, the Mac's convention: the two apps show the same month the same
 * way, and [WeekdayHeader] is built from the same first day.
 */
internal fun monthCells(month: YearMonth, firstDay: DayOfWeek = DayOfWeek.SUNDAY): List<LocalDate?> {
    val cells = mutableListOf<LocalDate?>()
    val leading = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
    repeat(leading) { cells.add(null) }
    for (day in 1..month.lengthOfMonth()) cells.add(month.atDay(day))
    while (cells.size % 7 != 0) cells.add(null)
    return cells
}

@Composable
private fun WeekdayHeader() {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    // Sunday first, like the Mac and like [monthCells].
    val labels = (0..6).map {
        DayOfWeek.SUNDAY.plus(it.toLong()).getDisplayName(TextStyle.NARROW, locale)
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        labels.forEach { label ->
            Text(
                text = label,
                style = com.vara.mediatracker.ui.theme.AppTextStyles.MonoLabel,
                color = M3EColor.textMuted(),
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * One day in the grid.
 *
 * Three states, matching the Mac's radar cell: a day carrying releases is tinted by how much lands
 * on it, today carries a dot beneath its number, and the selected day is ringed.
 *
 * The ring is the cell's own border, so it traces the day exactly, and it is the accent: the fill
 * underneath is the accent at varying opacity, but the border sits on the outline where the two do
 * not merge.
 */
@Composable
private fun DayCell(
    day: LocalDate?,
    today: LocalDate,
    selected: LocalDate,
    intensity: Float,
    label: DateTimeFormatter,
    fullLabel: DateTimeFormatter,
    releaseCount: Int,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    if (day == null) {
        Spacer(modifier = modifier.aspectRatio(0.9f))
        return
    }

    val isSelected = day == selected
    val isToday = day == today
    val fill = dayFill(intensity)
    val selectedColor = MaterialTheme.colorScheme.onPrimary
    val textColor = if (isSelected) {
        selectedColor
    } else {
        contentColorForFill(fill, M3EColor.card())
    }
    val shape = RoundedCornerShape(17.dp, 8.dp, 17.dp, 8.dp)
    val description = calendarDayContentDescription(
        fullDate = fullLabel.format(day),
        releaseCount = releaseCount,
        isToday = isToday
    )

    val background: Brush
    val backgroundModifier: Modifier
    if (isSelected) {
        background = Brush.linearGradient(
            listOf(
                M3EColor.accent().copy(alpha = 0.96f),
                M3EColor.positive().copy(alpha = 0.84f)
            )
        )
        backgroundModifier = Modifier.background(background, shape)
    } else {
        backgroundModifier = Modifier.background(fill, shape)
    }

    Box(
        modifier = modifier
            .aspectRatio(0.9f)
            .clip(shape)
            .then(backgroundModifier)
            .clickable { onSelect(day) }
            .semantics {
                contentDescription = description
                this.selected = isSelected
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = label.format(day),
                style = M3EType.rowSupporting(),
                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.SemiBold,
                color = textColor
            )
            if (releaseCount > 0) {
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    repeat(minOf(releaseCount, 3)) {
                        Box(
                            modifier = Modifier
                                .size(3.dp)
                                .background(textColor.copy(alpha = 0.78f), CircleShape)
                        )
                    }
                }
            }
            if (isToday && !isSelected) {
                Spacer(Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .background(M3EColor.accent(), CircleShape)
                )
            }
        }
    }
}

/** One release on the selected day. */
@Composable
private fun ReleaseRow(
    item: MediaItemEntity,
    episodes: List<EpisodeEntity>,
    time: LocalTime?,
    isToday: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val clock = releaseTimeLabel(time)
    val timeTint = if (isToday) M3EColor.warning() else M3EColor.accent()
    val typeLabel = if (item.type.contains("TV", ignoreCase = true)) "Series" else "Film"
    M3ETonalCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isToday) {
                        Modifier.background(
                            Brush.linearGradient(
                                listOf(
                                    M3EColor.warning().copy(alpha = 0.10f),
                                    Color.Transparent
                                )
                            )
                        )
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(48.dp)
                    .height(72.dp)
                    .shadow(3.dp, M3EShape.chip())
            ) {
                PosterTile(
                    posterUrl = item.posterUrl,
                    title = item.title,
                    decorative = true,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = M3EType.rowTitleStrong(),
                    color = M3EColor.text(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = releaseSupport(item.type, episodes),
                    style = M3EType.rowSupporting(),
                    color = M3EColor.textMuted(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(5.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (isToday) {
                        CalendarTag(
                            label = stringResource(R.string.calendar_today),
                            tint = M3EColor.warning()
                        )
                    }
                    CalendarTag(label = typeLabel, tint = M3EColor.accent())
                    if (!item.network.isNullOrBlank()) {
                        CalendarTag(label = item.network, tint = M3EColor.textMuted())
                    }
                }
            }
            if (clock != null) {
                Spacer(Modifier.width(M3ESpacing.tightGap))
                Surface(
                    shape = M3EShape.chip(),
                    color = timeTint.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, timeTint.copy(alpha = 0.28f))
                ) {
                    Text(
                        text = clock,
                        style = com.vara.mediatracker.ui.theme.AppTextStyles.MonoValue,
                        color = readableTextColor(timeTint, M3EColor.card()),
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarTag(label: String, tint: Color) {
    val ink = readableTextColor(tint, M3EColor.card())
    Surface(
        shape = M3EShape.chip(),
        color = tint.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.20f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = ink,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}

/**
 * The second line of a release: the slot when the database knows it, the kind of title otherwise.
 *
 * "S2E5 · 9:00 PM" is what a radar is for — the episode and when it lands. A movie, or a show
 * whose episode row has not been enriched yet, falls back to saying what it is rather than
 * inventing a time.
 */
private fun releaseTimeLabel(time: LocalTime?): String? = time?.let {
    DateTimeFormatter.ofPattern(
        android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "hm"),
        Locale.getDefault()
    ).format(it)
}

private fun releaseSupport(
    type: String,
    episodes: List<EpisodeEntity>
): String {
    if (episodes.isEmpty()) return type

    // Named individually up to three, then by season: "S2 E1, E2, E3" is a schedule, "Season 2" is
    // what you want to know once the list would stop being one — the Mac's wording.
    val season = episodes.first().seasonNumber
    return if (episodes.size > 3) {
        "Season $season"
    } else {
        val numbers = episodes.sortedBy { it.episodeNumber }.joinToString(", ") { "E${it.episodeNumber}" }
        "S$season $numbers"
    }
}
