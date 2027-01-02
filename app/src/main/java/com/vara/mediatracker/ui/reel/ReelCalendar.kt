package com.vara.mediatracker.ui.reel

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.onClick as semanticsOnClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.ui.common.LibraryCore
import com.vara.mediatracker.ui.common.LocaleDates
import com.vara.mediatracker.ui.common.rememberIs24HourFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues

internal data class ReelRelease(
    val item: MediaItemEntity,
    val episode: EpisodeEntity?,
    val date: LocalDate,
)

/** Every dated release in the library: films by release date, episodes by air date. */
internal fun buildReelReleases(core: LibraryCore): Map<LocalDate, List<ReelRelease>> {
    val out = mutableMapOf<LocalDate, MutableList<ReelRelease>>()
    fun add(release: ReelRelease) {
        out.getOrPut(release.date) { mutableListOf() }.add(release)
    }
    core.items.forEach { item ->
        if (item.isTv()) {
            val eps = core.episodesByShow[MediaIds.tvShowKey(item.id)]
                ?: core.episodesByShow[item.id]
                ?: emptyList()
            eps.forEach { ep ->
                val date = episodeLocalDate(item, ep) ?: return@forEach
                add(ReelRelease(item, ep, date))
            }
        } else {
            val date = releaseLocalDate(item) ?: return@forEach
            add(ReelRelease(item, null, date))
        }
    }
    return out.mapValues { (_, list) ->
        list.sortedWith(compareBy({ it.item.title.lowercase() }, { it.episode?.seasonNumber ?: 0 }, { it.episode?.episodeNumber ?: 0 }))
    }
}

/** One row in the agenda: a title and every episode of it releasing the same day. */
internal data class ReelReleaseGroup(
    val item: MediaItemEntity,
    val date: LocalDate,
    val episodes: List<EpisodeEntity>,
)

internal fun groupReelReleases(events: List<ReelRelease>): List<ReelReleaseGroup> =
    events.groupBy { it.item.id }
        .map { (_, list) ->
            val first = list.first()
            ReelReleaseGroup(
                item = first.item,
                date = first.date,
                episodes = list.mapNotNull { it.episode }
                    .sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber })),
            )
        }
        .sortedBy { it.item.title.lowercase() }

@Composable
fun ReelCalendar(
    container: AppContainer,
    core: LibraryCore,
    onOpen: (MediaItemEntity) -> Unit,
) {
    val c = Reel.colors
    val is24Hour = rememberIs24HourFormat()
    val firstDayOfWeek = remember { LocaleDates.firstDayOfWeek() }
    val weekdayInitials = remember { LocaleDates.weekdayInitials() }
    val today = remember { LocalDate.now() }
    var month by rememberSaveable { mutableStateOf(YearMonth.from(LocalDate.now()).toString()) }
    var monthSlide by remember { mutableIntStateOf(1) }
    var selectedIso by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var listMode by rememberSaveable { mutableStateOf(false) }
    var releaseFilter by rememberSaveable { mutableIntStateOf(0) }
    var reminderFor by remember { mutableStateOf<MediaItemEntity?>(null) }

    ReelBackHandler(enabled = listMode) { listMode = false }

    val currentMonth = remember(month) { runCatching { YearMonth.parse(month) }.getOrDefault(YearMonth.from(today)) }
    val selected = remember(selectedIso) { runCatching { LocalDate.parse(selectedIso) }.getOrNull() }
    var releases by remember { mutableStateOf<Map<LocalDate, List<ReelRelease>>?>(null) }
    LaunchedEffect(core.items, core.episodesByShow) {
        // Building the month index walks every episode; keep it off the main thread.
        releases = withContext(Dispatchers.Default) { buildReelReleases(core) }
    }
    val releaseMap = releases.orEmpty()
    val releasesLoading = releases == null
    val visibleReleases = remember(releaseMap, releaseFilter) {
        filterReelReleases(releaseMap, releaseFilter)
    }
    val dayEvents = selected?.let { visibleReleases[it] }.orEmpty()
    val dayGroups = remember(dayEvents) { groupReelReleases(dayEvents) }
    val monthEvents = remember(visibleReleases, currentMonth) {
        visibleReleases.entries
            .filter { (date, _) -> YearMonth.from(date) == currentMonth }
            .sortedBy { it.key }
            .map { it.key to it.value }
    }
    val monthCount = remember(monthEvents) { monthEvents.sumOf { it.second.size } }

    fun moveMonth(delta: Long) {
        monthSlide = if (delta >= 0) 1 else -1
        val next = currentMonth.plusMonths(delta)
        month = next.toString()
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    @Composable
    fun Header() {
        ReelPageHeader(kicker = "Release radar", title = "Calendar") {
            ReelIconBtn(
                if (listMode) Icons.Outlined.CalendarMonth else Icons.AutoMirrored.Outlined.ViewList,
                { listMode = !listMode },
                style = if (listMode) IconBtnStyle.Tonal else IconBtnStyle.Soft,
                contentDescription = if (listMode) "Month grid" else "List the whole month",
            )
            ReelChip(
                "Today",
                small = true,
                selected = true,
                onClick = {
                    val nowMonth = YearMonth.from(LocalDate.now())
                    monthSlide = 1
                    month = nowMonth.toString()
                    selectedIso = LocalDate.now().toString()
                },
            )
        }
    }

    @Composable
    fun MonthRow() {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReelIconBtn(
                Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                { moveMonth(-1) },
                style = IconBtnStyle.Soft,
                size = 36.dp,
                contentDescription = "Previous month",
            )
            Text(
                monthTitle(currentMonth),
                style = ReelType.display(24f),
                color = c.ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            ReelIconBtn(
                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                { moveMonth(1) },
                style = IconBtnStyle.Soft,
                size = 36.dp,
                contentDescription = "Next month",
            )
        }
    }

    @Composable
    fun FilterRow() {
        Box(Modifier.padding(horizontal = ReelSpacing.page).padding(bottom = 6.dp)) {
            ReelSegmented(
                options = listOf("All", "Films", "TV"),
                selected = releaseFilter,
                onSelect = { releaseFilter = it },
                primary = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    @Composable
    fun MonthBlock() {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                weekdayInitials.forEach { label ->
                    Text(
                        label,
                        style = ReelType.meta(FontWeight.Medium),
                        color = c.ink2,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            AnimatedContent(
                targetState = currentMonth,
                transitionSpec = {
                    if (monthSlide >= 0) {
                        (slideInHorizontally(tween(ReelMotion.PANEL, easing = FastOutSlowInEasing)) { it / 3 } + fadeIn(tween(ReelMotion.SHORT)))
                            .togetherWith(slideOutHorizontally(tween(ReelMotion.EXIT, easing = FastOutSlowInEasing)) { -it / 3 } + fadeOut(tween(ReelMotion.FAST)))
                    } else {
                        (slideInHorizontally(tween(ReelMotion.PANEL, easing = FastOutSlowInEasing)) { -it / 3 } + fadeIn(tween(ReelMotion.SHORT)))
                            .togetherWith(slideOutHorizontally(tween(ReelMotion.EXIT, easing = FastOutSlowInEasing)) { it / 3 } + fadeOut(tween(ReelMotion.FAST)))
                    }
                },
                label = "calendarMonth",
            ) { shownMonth ->
                Column {
                    monthCells(shownMonth, firstDayOfWeek).chunked(7).forEach { week ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.5.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            week.forEach { date ->
                                if (date == null) {
                                    Spacer(Modifier.weight(1f).height(42.dp))
                                } else {
                                    val count = visibleReleases[date]?.size ?: 0
                                    CalendarDayCell(
                                        date = date,
                                        releaseCount = count,
                                        inMonth = YearMonth.from(date) == shownMonth,
                                        selected = date == selected,
                                        today = date == today,
                                        onClick = { selectedIso = date.toString() },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegendDot(c.seq2, "1 release")
                LegendDot(c.seq3, "2 or more")
                Box(Modifier.size(10.dp).clip(RoundedCornerShape10).background(c.pri))
                Text("Selected", style = ReelType.meta(FontWeight.Medium), color = c.ink2)
            }
        }
    }

    Box(Modifier.reelScreen()) {
        if (!listMode) {
            // One scroll container for the month grid and the agenda, so the fixed header
            // stack (now including the type filter) can never crowd the agenda off-screen.
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = navBottom + 88.dp),
            ) {
                item(key = "cal_header") { Header() }
                item(key = "cal_month_row") { MonthRow() }
                item(key = "cal_filter") { FilterRow() }
                item(key = "cal_month_block") { MonthBlock() }
                stickyHeader(key = "agenda_head_$selectedIso", contentType = "agenda_head") {
                        Column(Modifier.fillMaxWidth().background(c.bg).padding(horizontal = 16.dp).padding(top = 6.dp)) {
                            ReelSectionHead(title = selected?.let { dayTitle(it) } ?: "Agenda")
                        }
                    }
                    if (releasesLoading) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = ReelSpacing.page, vertical = 18.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ReelSpinner(Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Text("Building release radar…", style = ReelType.body(12.5f), color = c.ink2)
                            }
                        }
                    } else if (dayEvents.isEmpty()) {
                        item {
                            Text(
                                "Nothing opens or airs this day.",
                                style = ReelType.body(13f),
                                color = c.ink2,
                                modifier = Modifier.padding(horizontal = ReelSpacing.page, vertical = 6.dp),
                            )
                        }
                    } else {
                        items(dayGroups.size, key = { idx -> "day_${dayGroups[idx].item.id}" }) { index ->
                            val group = dayGroups[index]
                            ReleaseRow(
                                group = group,
                                onClick = { onOpen(group.item) },
                                onRemind = { reminderFor = group.item },
                                modifier = Modifier.padding(horizontal = ReelSpacing.page),
                                is24Hour = is24Hour,
                            )
                        }
                    }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = navBottom + 88.dp),
            ) {
                item { Header() }
                item { MonthRow() }
                item { FilterRow() }
                if (releasesLoading) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ReelSpinner(Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("Building release radar…", style = ReelType.body(12.5f), color = c.ink2)
                        }
                    }
                } else if (monthEvents.isEmpty()) {
                    item {
                        ReelEmptyState(
                            title = "Nothing in ${monthTitle(currentMonth)}",
                            body = "No films open or episodes air in this month from your library. Try the arrows above to look at another month.",
                        )
                    }
                } else {
                    item {
                        Text(
                            "$monthCount ${if (monthCount == 1) "release" else "releases"} in ${monthTitle(currentMonth)}".uppercase(),
                            style = ReelType.meta(FontWeight.Medium),
                            color = c.ink2,
                            modifier = Modifier.padding(horizontal = ReelSpacing.page).padding(top = 6.dp, bottom = 2.dp),
                        )
                    }
                    monthEvents.forEach { (date, events) ->
                        stickyHeader(key = "list_head_$date", contentType = "list_date_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(c.bg)
                                    .padding(horizontal = ReelSpacing.page)
                                    .padding(top = 14.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    (if (date == today) "Today · " else "") + dayTitle(date).uppercase(),
                                    style = ReelType.mono(10.5f, FontWeight.W600),
                                    color = if (date == today) c.pri else c.ink2,
                                )
                                Box(Modifier.weight(1f).height(1.dp).background(c.line))
                                Text("${events.size}", style = ReelType.meta(FontWeight.Medium), color = c.ink2)
                            }
                        }
                        val groups = groupReelReleases(events)
                        items(groups.size, key = { idx -> "list_ev_${date}_${groups[idx].item.id}" }) { idx ->
                            val group = groups[idx]
                            ReleaseRow(
                                group = group,
                                onClick = { onOpen(group.item) },
                                onRemind = { reminderFor = group.item },
                                modifier = Modifier.padding(horizontal = ReelSpacing.page),
                                is24Hour = is24Hour,
                            )
                        }
                    }
                }
            }
        }
    }

    reminderFor?.let { item ->
        RemindersSheet(item = item, container = container, onDismiss = { reminderFor = null })
    }
}

/** 0 = all, 1 = films, 2 = TV. Empty day buckets are dropped so counts stay honest. */
internal fun filterReelReleases(
    releases: Map<LocalDate, List<ReelRelease>>,
    typeFilter: Int,
): Map<LocalDate, List<ReelRelease>> {
    if (typeFilter == 0) return releases
    return releases.mapValues { (_, list) ->
        list.filter { event ->
            if (typeFilter == 1) !event.item.isTv() else event.item.isTv()
        }
    }.filterValues { it.isNotEmpty() }
}

private val RoundedCornerShape10 = androidx.compose.foundation.shape.RoundedCornerShape(10.dp)

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape10).background(color))
        Text(label, style = ReelType.meta(FontWeight.Medium), color = Reel.colors.ink2)
    }
}

@Composable
private fun CalendarDayCell(
    date: LocalDate,
    releaseCount: Int,
    inMonth: Boolean,
    selected: Boolean,
    today: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Reel.colors
    val bg = when {
        selected -> c.pri
        !inMonth -> Color.Transparent
        releaseCount >= 2 -> c.seq3
        releaseCount == 1 -> c.seq2
        else -> c.s2
    }
    val fg = when {
        selected -> c.onPri
        !inMonth -> c.outline
        else -> c.ink
    }
    val describedAs = buildString {
        append(LocaleDates.mediumDate(date))
        append(", ")
        append(
            when (releaseCount) {
                0 -> "no releases"
                1 -> "1 release"
                else -> "$releaseCount releases"
            },
        )
        if (today) append(", today")
    }
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape10)
            .background(bg)
            .then(if (today) Modifier.border(2.dp, if (selected) c.onPri else c.ink, RoundedCornerShape10) else Modifier)
            .reelClickable(pressScale = 0.9f, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = describedAs
                this.selected = selected
                role = Role.Button
                semanticsOnClick(label = null) {
                    onClick()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                date.dayOfMonth.toString(),
                style = ReelType.body(12f, if (inMonth) FontWeight.W600 else FontWeight.W500),
                color = fg,
            )
            if (releaseCount > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    repeat(minOf(releaseCount, 3)) {
                        Box(
                            Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(if (selected) c.onPri else c.ter)
                        )
                    }
                }
            }
        }
    }
}

/** Compact code list for a grouped drop, e.g. "S2 E1–E3"; splits if several seasons. */
private fun groupedEpisodeSummary(episodes: List<EpisodeEntity>): String =
    episodes.groupBy { it.seasonNumber }.toSortedMap().entries.joinToString(" · ") { (season, list) ->
        val numbers = list.map { it.episodeNumber }.sorted()
        val consecutive = numbers.size > 1 && numbers.zipWithNext().all { (a, b) -> b == a + 1 }
        val codes = when {
            numbers.size == 1 -> "E${numbers[0]}"
            consecutive -> "E${numbers.first()}–E${numbers.last()}"
            else -> numbers.joinToString(", ") { "E$it" }
        }
        "S$season $codes"
    }

@Composable
internal fun ReleaseRow(
    group: ReelReleaseGroup,
    onClick: () -> Unit,
    onRemind: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    is24Hour: Boolean = false,
) {
    val c = Reel.colors
    val item = group.item
    val episodes = group.episodes
    val ep = episodes.singleOrNull()
    val grouped = episodes.size > 1
    val title = when {
        grouped -> item.title
        ep != null -> ep.name.takeIf { it.isNotBlank() } ?: "Episode ${ep.episodeNumber}"
        else -> item.title
    }
    val heading = if (ep != null && !grouped) item.title else null
    val meta = when {
        grouped -> listOfNotNull(
            groupedEpisodeSummary(episodes),
            "${episodes.size} episodes",
            episodeLocalTime(item, episodes.first(), is24Hour),
        ).joinToString(" · ")
        ep != null -> listOfNotNull(
            "S${ep.seasonNumber} E${ep.episodeNumber}",
            runtimeText(ep.runtime),
            episodeLocalTime(item, ep, is24Hour),
        ).joinToString(" · ")
        else -> listOfNotNull("Film", yearOf(item)).joinToString(" · ")
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .reelClickable(pressScale = 0.98f, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .width(44.dp)
                .aspectRatio(2f / 3f)
                .clip(ReelShapes.small)
                .background(c.s3)
        ) {
            PosterArtwork(item, Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f)) {
            if (heading != null) {
                Text(
                    heading,
                    style = ReelType.body(11.5f, FontWeight.W600),
                    color = c.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                title,
                style = ReelType.body(14f, FontWeight.W600),
                color = c.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                meta.uppercase(),
                style = ReelType.meta(FontWeight.Medium),
                color = c.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (grouped) {
            ReelBadge("${episodes.size} EPS", c.pc, c.onPc)
        }
        if (onRemind != null) {
            ReelIconBtn(
                Icons.Outlined.Notifications,
                onRemind,
                style = IconBtnStyle.Soft,
                size = 36.dp,
                contentDescription = "Remind me",
            )
        }
    }
}
