package com.vara.mediatracker.ui.reel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.ui.common.LibraryCore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues

private data class ReelHistoryEntry(
    val id: String,
    val mediaId: String,
    val at: String,
    val title: String,
    val season: Int?,
    val episode: Int?,
    val rewatch: Boolean,
    val item: MediaItemEntity?,
)

private val historyDayFmt = DateTimeFormatter.ofPattern("EEE · d MMM", Locale.US)

private fun historyDayLabel(day: String): String {
    val date = runCatching { LocalDate.parse(day) }.getOrNull() ?: return day
    val today = LocalDate.now()
    return when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> {
            val sameYear = date.year == today.year
            val fmt = if (sameYear) historyDayFmt else DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)
            date.format(fmt)
        }
    }
}

private fun rangeLabel(group: List<ReelHistoryEntry>): String {
    val eps = group.filter { it.season != null && it.episode != null }
        .sortedBy { it.episode }
    if (eps.isEmpty()) return "${group.size} watches"
    val seasons = eps.mapNotNull { it.season }.distinct()
    val first = eps.first()
    val last = eps.last()
    return if (seasons.size == 1 && first.season == last.season) {
        if (eps.size == 1) "S${first.season} E${first.episode}"
        else "S${first.season} E${first.episode}–E${last.episode} · ${eps.size} episodes"
    } else {
        "${eps.size} episodes"
    }
}

@Composable
fun ReelHistory(
    container: AppContainer,
    core: LibraryCore,
    onOpen: (MediaItemEntity) -> Unit,
    onBack: () -> Unit,
) {
    val c = Reel.colors
    val byId = remember(core.items) { core.items.associateBy { it.id } }
    val entries by produceState(emptyList<ReelHistoryEntry>(), core.items) {
        value = withContext(Dispatchers.Default) {
            val dao = container.database.watchHistoryDao()
            val cycles = runCatching { dao.getAllCycles() }.getOrDefault(emptyList()).associateBy { it.id }
            val seen = mutableSetOf<String>()
            val out = mutableListOf<ReelHistoryEntry>()
            runCatching { dao.getAllEvents() }.getOrDefault(emptyList()).forEach { event ->
                if (event.voidedAt != null) return@forEach
                val cycle = cycles[event.cycleId]
                val item = byId[event.mediaId]
                val key = event.episodeId?.let { runCatching { MediaIds.parseEpisodeUniqueId(it) }.getOrNull() }
                val identity = "${event.cycleId}|${key?.let { "${it.showId}_${it.seasonNumber}_${it.episodeNumber}" } ?: "movie"}"
                if (!seen.add(identity)) return@forEach
                out += ReelHistoryEntry(
                    id = event.id,
                    mediaId = event.mediaId,
                    at = event.watchedAt,
                    title = item?.title ?: event.mediaId,
                    season = key?.seasonNumber,
                    episode = key?.episodeNumber,
                    rewatch = cycle?.isRewatch == true,
                    item = item,
                )
            }
            out.sortedByDescending { it.at }.take(300)
        }
    }
    val byDay = remember(entries) { entries.groupBy { it.at.take(10) } }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding()) {
        ReelTopBar(title = "Watch history", onBack = onBack)
        Text(
            if (entries.isEmpty()) "Nothing logged yet" else "${entries.size} ${if (entries.size == 1) "watch" else "watches"}",
            style = ReelType.mono(10.5f),
            color = c.ink2,
            modifier = Modifier.padding(horizontal = 26.dp).padding(bottom = 4.dp),
        )
        if (entries.isEmpty()) {
            ReelEmptyState(
                title = "No watches yet",
                body = "Mark an episode or a film watched and it lands here, newest first.",
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = navBottom + 36.dp),
            ) {
                byDay.forEach { (day, dayEntries) ->
                    item(key = "day_$day") {
                        Text(
                            historyDayLabel(day).uppercase(),
                            style = ReelType.mono(10f, FontWeight.W600),
                            color = c.ink2,
                            modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
                        )
                    }
                    val groups = dayEntries.groupBy { it.mediaId }.values.toList()
                    groups.forEach { group ->
                        val first = group.first()
                        item(key = "g_${day}_${first.mediaId}") {
                            val label = if (group.size > 1) rangeLabel(group) else null
                            val episodeText = label ?: first.let { entry ->
                                when {
                                    entry.season != null && entry.episode != null -> "S${entry.season} E${entry.episode}"
                                    else -> "Film"
                                }
                            }
                            TimelineEntry(
                                entry = first,
                                detail = episodeText,
                                rewatch = group.any { it.rewatch },
                                onClick = first.item?.let { { onOpen(it) } },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineEntry(
    entry: ReelHistoryEntry,
    detail: String,
    rewatch: Boolean,
    onClick: (() -> Unit)?,
) {
    val c = Reel.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.reelClickable(pressScale = 0.98f, onClick = onClick) else Modifier)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Timeline rail: dot + outline tile.
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(14.dp)) {
            Box(
                Modifier
                    .padding(top = 5.dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (rewatch) c.ter else c.pri)
            )
            Box(
                Modifier
                    .padding(top = 3.dp)
                    .width(2.dp)
                    .height(34.dp)
                    .background(c.line)
            )
        }
        Box(
            Modifier
                .size(34.dp)
                .clip(ReelShapes.small)
                .background(c.s2),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.material3.Icon(
                Icons.Outlined.History,
                null,
                tint = c.ink2,
                modifier = Modifier.size(17.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    entry.title,
                    style = ReelType.body(13.5f, FontWeight.W600),
                    color = c.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (rewatch) ReelBadge("REWATCH", c.tc, c.onTc)
            }
            Text(
                detail.uppercase(),
                style = ReelType.mono(9.5f),
                color = c.ink2,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
    }
}
