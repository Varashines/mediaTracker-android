package com.vara.mediatracker.ui.reel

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
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.ui.common.LibraryCore
import java.time.LocalDate
import java.time.YearMonth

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
                val iso = ep.airstamp?.take(10) ?: ep.airDate
                val date = iso?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() } ?: return@forEach
                add(ReelRelease(item, ep, date))
            }
        } else {
            val iso = item.nextAiringInstant?.take(10) ?: item.releaseDate?.take(10)
            val date = iso?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return@forEach
            add(ReelRelease(item, null, date))
        }
    }
    return out.mapValues { (_, list) ->
        list.sortedWith(compareBy({ it.item.title.lowercase() }, { it.episode?.seasonNumber ?: 0 }, { it.episode?.episodeNumber ?: 0 }))
    }
}

@Composable
fun ReelCalendar(
    container: AppContainer,
    core: LibraryCore,
    onOpen: (MediaItemEntity) -> Unit,
) {
    val c = Reel.colors
    val today = remember { LocalDate.now() }
    var month by rememberSaveable { mutableStateOf(YearMonth.from(LocalDate.now()).toString()) }
    var selectedIso by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var sheetOpen by remember { mutableStateOf(false) }
    var listMode by rememberSaveable { mutableStateOf(false) }
    var reminderFor by remember { mutableStateOf<MediaItemEntity?>(null) }

    ReelBackHandler(enabled = listMode && !sheetOpen) { listMode = false }

    val currentMonth = remember(month) { runCatching { YearMonth.parse(month) }.getOrDefault(YearMonth.from(today)) }
    val selected = remember(selectedIso) { runCatching { LocalDate.parse(selectedIso) }.getOrNull() }
    val releases = remember(core.items, core.episodesByShow) { buildReelReleases(core) }
    val cells = remember(currentMonth) { monthCells(currentMonth) }
    val dayEvents = selected?.let { releases[it] }.orEmpty()
    val monthEvents = remember(releases, currentMonth) {
        releases.entries
            .filter { (date, _) -> YearMonth.from(date) == currentMonth }
            .sortedBy { it.key }
            .map { it.key to it.value }
    }
    val monthCount = remember(monthEvents) { monthEvents.sumOf { it.second.size } }

    fun moveMonth(delta: Long) {
        val next = currentMonth.plusMonths(delta)
        month = next.toString()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.bg),
        contentPadding = PaddingValues(bottom = 104.dp),
    ) {
        item {
            ReelPageHeader(kicker = "Release radar", title = "Calendar") {
                ReelIconBtn(
                    if (listMode) Icons.Outlined.CalendarMonth else Icons.Outlined.ViewList,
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
                        month = nowMonth.toString()
                        selectedIso = LocalDate.now().toString()
                    },
                )
            }
        }
        item {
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
        if (!listMode) {
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                        listOf("S", "M", "T", "W", "T", "F", "S").forEach { label ->
                            Text(
                                label,
                                style = ReelType.mono(9.5f),
                                color = c.ink2,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    cells.chunked(7).forEach { week ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.5.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            week.forEach { date ->
                                if (date == null) {
                                    Spacer(Modifier.weight(1f).height(42.dp))
                                } else {
                                    val count = releases[date]?.size ?: 0
                                    CalendarDayCell(
                                        date = date,
                                        releaseCount = count,
                                        inMonth = YearMonth.from(date) == currentMonth,
                                        selected = date == selected,
                                        today = date == today,
                                        onClick = {
                                            selectedIso = date.toString()
                                            if (YearMonth.from(date) == currentMonth) sheetOpen = true
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LegendDot(c.seq2, "1 release")
                        LegendDot(c.seq3, "2 or more")
                        Box(Modifier.size(10.dp).clip(RoundedCornerShape10).background(c.pri))
                        Text("Selected", style = ReelType.mono(9.5f), color = c.ink2)
                    }
                }
            }
            item {
                ReelSectionHead(
                    title = selected?.let { dayTitle(it) } ?: "Agenda",
                    modifier = Modifier.padding(horizontal = 18.dp).padding(top = 10.dp),
                )
            }
            if (dayEvents.isEmpty()) {
                item {
                    Text(
                        "Nothing opens or airs this day.",
                        style = ReelType.body(13f),
                        color = c.ink2,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                    )
                }
            } else {
                items(dayEvents.size) { index ->
                    val release = dayEvents[index]
                    ReleaseRow(
                        release = release,
                        onClick = { onOpen(release.item) },
                        onRemind = { reminderFor = release.item },
                        modifier = Modifier.padding(horizontal = 18.dp),
                    )
                }
            }
        } else {
            if (monthEvents.isEmpty()) {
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
                        style = ReelType.mono(10f),
                        color = c.ink2,
                        modifier = Modifier.padding(horizontal = 18.dp).padding(top = 6.dp, bottom = 2.dp),
                    )
                }
                monthEvents.forEach { (date, events) ->
                    item(key = "list_head_$date") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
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
                            Text("${events.size}", style = ReelType.mono(10f), color = c.ink2)
                        }
                    }
                    items(events.size, key = { idx ->
                        val rel = events[idx]
                        "list_ev_${date}_${rel.item.id}_${rel.episode?.uniqueId ?: "film"}"
                    }) { idx ->
                        val release = events[idx]
                        ReleaseRow(
                            release = release,
                            onClick = { onOpen(release.item) },
                            onRemind = { reminderFor = release.item },
                            modifier = Modifier.padding(horizontal = 18.dp),
                        )
                    }
                }
            }
        }
    }

    if (sheetOpen && selected != null) {
        val events = releases[selected].orEmpty()
        ReelSheet(
            onDismiss = { sheetOpen = false },
            title = dayTitle(selected),
            subtitle = when (events.size) {
                0 -> "No releases"
                1 -> "1 release"
                else -> "${events.size} releases"
            },
        ) {
            if (events.isEmpty()) {
                Text(
                    "Nothing opens or airs this day.",
                    style = ReelType.body(13f),
                    color = c.ink2,
                    modifier = Modifier.padding(vertical = 10.dp),
                )
            } else {
                events.forEach { release ->
                    ReleaseRow(
                        release = release,
                        onClick = {
                            sheetOpen = false
                            onOpen(release.item)
                        },
                        onRemind = {
                            sheetOpen = false
                            reminderFor = release.item
                        },
                    )
                }
            }
        }
    }

    reminderFor?.let { item ->
        RemindersSheet(item = item, container = container, onDismiss = { reminderFor = null })
    }
}

private val RoundedCornerShape10 = androidx.compose.foundation.shape.RoundedCornerShape(10.dp)

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape10).background(color))
        Text(label, style = ReelType.mono(9.5f), color = Reel.colors.ink2)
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
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape10)
            .background(bg)
            .then(if (today) Modifier.border(2.dp, if (selected) c.onPri else c.ink, RoundedCornerShape10) else Modifier)
            .clickable(onClick = onClick),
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

@Composable
internal fun ReleaseRow(
    release: ReelRelease,
    onClick: () -> Unit,
    onRemind: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val c = Reel.colors
    val item = release.item
    val ep = release.episode
    val title = if (ep != null) ep.name.takeIf { it.isNotBlank() } ?: "Episode ${ep.episodeNumber}" else item.title
    val heading = if (ep != null) item.title else item.title
    val meta = if (ep != null) {
        listOfNotNull(
            "S${ep.seasonNumber} E${ep.episodeNumber}",
            runtimeText(ep.runtime),
            airTimeLabel(ep.airTime),
        ).joinToString(" · ")
    } else {
        listOfNotNull("Film", yearOf(item)).joinToString(" · ")
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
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
            if (ep != null) {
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
                style = ReelType.mono(9.5f),
                color = c.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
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
