package com.vara.mediatracker.ui.reel

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.data.TrackingLogic
import com.vara.mediatracker.ui.common.rememberCountdownText
import java.util.Date
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.ui.common.AppToast
import com.vara.mediatracker.ui.common.HomeData
import com.vara.mediatracker.ui.common.ManualSync
import com.vara.mediatracker.ui.common.LibraryCore
import com.vara.mediatracker.ui.common.rememberHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars

@Composable
fun ReelHome(
    container: AppContainer,
    core: LibraryCore,
    home: HomeData,
    onOpen: (MediaItemEntity) -> Unit,
    onSeeAll: (String, List<MediaItemEntity>) -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onCalendar: () -> Unit,
    onSeeComingSoon: () -> Unit,
) {
    val c = Reel.colors
    val haptics = rememberHaptics()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = container.preferences
    val cloudConnected = prefs.supabaseUrl.startsWith("https://") &&
        prefs.supabaseAnonKey.isNotBlank() && prefs.syncKey.isNotBlank()
    var syncing by remember { mutableStateOf(false) }

    fun syncNow() {
        if (syncing) return
        syncing = true
        haptics.tap()
        scope.launch {
            val summary = ManualSync.run(container, context)
            withContext(Dispatchers.Main) {
                syncing = false
                AppToast.show(
                    if (summary == null) "Sync failed"
                    else "Synced · ${summary.outgoing} up, ${summary.incoming} down"
                )
            }
        }
    }
    var reminderFor by remember { mutableStateOf<MediaItemEntity?>(null) }
    var collectionFor by remember { mutableStateOf<MediaItemEntity?>(null) }

    val featured = home.resumeItems.firstOrNull()
    val featuredProgress = featured?.let { home.showProgressMap[it.id] }
    val featuredEpisode = featuredProgress?.nextEpisode
    val rail = home.resumeItems.drop(1)

    fun markFeatured() {
        val item = featured ?: return
        container.appScope.launch {
            if (item.isTv()) {
                val ep = featuredEpisode ?: return@launch
                TrackingLogic.markEpisodeWatched(container, ep, true) { }
            } else {
                TrackingLogic.toggleMovieWatched(container, item) { }
            }
        }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(Modifier.reelScreen()) {
        // Pinned tab header, matching Library, Explore and Calendar.
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                ReelKicker(todayLabel())
                Text("Up next", style = ReelType.display(32f), color = c.ink, modifier = Modifier.padding(top = 4.dp))
            }
            if (cloudConnected) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(c.s2)
                        .reelClickable(enabled = !syncing, pressScale = 0.88f) { syncNow() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (syncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.2.dp,
                            color = c.pri,
                        )
                    } else {
                        Icon(
                            Icons.Outlined.Cloud,
                            contentDescription = "Sync with cloud",
                            tint = c.ink,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
            }
            ReelAvatar(onClick = onSettings)
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = navBottom + 88.dp),
        ) {
        if (!home.loaded) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp)) {
                    ReelSkeleton(Modifier.fillMaxWidth().height(190.dp), shape = ReelShapes.card)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ReelSkeleton(Modifier.weight(1f).height(44.dp), shape = ReelShapes.buttonSmall)
                        ReelSkeleton(Modifier.size(44.dp), shape = CircleShape)
                        ReelSkeleton(Modifier.size(44.dp), shape = CircleShape)
                    }
                    ReelSkeleton(Modifier.padding(top = 24.dp).width(170.dp).height(24.dp), shape = RoundedCornerShape(8.dp))
                    Row(
                        modifier = Modifier.padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        repeat(3) {
                            Column {
                                ReelSkeleton(Modifier.width(104.dp).height(156.dp), shape = ReelShapes.poster)
                                ReelSkeleton(Modifier.padding(top = 8.dp).width(82.dp).height(12.dp), shape = RoundedCornerShape(4.dp))
                                ReelSkeleton(Modifier.padding(top = 5.dp).width(60.dp).height(9.dp), shape = RoundedCornerShape(4.dp))
                            }
                        }
                    }
                }
            }
        }
        if (featured != null) {
            item {
                Box(Modifier.padding(horizontal = 16.dp).padding(top = 16.dp)) {
                    TicketCard(
                        item = featured,
                        episodeTitle = featuredEpisode?.name?.takeIf { it.isNotBlank() },
                        code = featuredEpisode?.let { episodeCode(it) },
                        runtime = runtimeText(featuredEpisode?.runtime),
                        subtitle = if (featured.isTv() && featuredEpisode != null) {
                            "${featured.title.uppercase()} · SEASON ${featuredEpisode.seasonNumber} · EP ${featuredEpisode.episodeNumber}"
                        } else {
                            listOfNotNull("FILM", yearOf(featured)).joinToString(" · ").uppercase()
                        },
                        progress = watchProgress(featured, core),
                        progressLabel = featuredProgress?.let { watchedLabel(it.watchedEpisodes, it.totalEpisodes) },
                        onClick = { onOpen(featured) },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val label = when {
                        featured.isTv() && featuredEpisode != null -> "Mark ${episodeCode(featuredEpisode)} watched"
                        featured.isTv() -> "Everything watched"
                        else -> "Mark watched"
                    }
                    val canMark = !featured.isTv() || featuredEpisode != null
                    ReelButton(
                        text = label,
                        onClick = { markFeatured() },
                        style = ReelButtonStyle.Primary,
                        small = true,
                        enabled = canMark,
                        icon = Icons.Outlined.Check,
                        modifier = Modifier.weight(1f),
                    )
                    ReelIconBtn(
                        Icons.Outlined.Notifications, { reminderFor = featured },
                        style = IconBtnStyle.Tonal, size = 38.dp, contentDescription = "Reminders"
                    )
                    ReelIconBtn(
                        Icons.Outlined.Add, { collectionFor = featured },
                        style = IconBtnStyle.Soft, size = 38.dp, contentDescription = "Add to collection"
                    )
                }
            }
        } else if (home.loaded) {
            item {
                Box(Modifier.padding(horizontal = 16.dp).padding(top = 10.dp)) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(ReelShapes.card)
                            .background(c.surface)
                            .padding(18.dp)
                    ) {
                        ReelKicker("Nothing queued")
                        Text("You're all caught up", style = ReelType.display(26f), color = c.ink, modifier = Modifier.padding(top = 6.dp))
                        Text(
                            "Add something from search, or check what's coming soon in the calendar.",
                            style = ReelType.body(13f), color = c.ink2, modifier = Modifier.padding(top = 4.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReelButton("Find something", onSearch, small = true, icon = Icons.Outlined.Search)
                            ReelButton("Calendar", onCalendar, style = ReelButtonStyle.Soft, small = true)
                        }
                    }
                }
            }
        }

        if (rail.isNotEmpty()) {
            item {
                ReelSectionHead(
                    title = "Continue watching",
                    onAction = { onSeeAll("Continue watching", home.resumeItems) },
                    modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp),
                )
            }
            item {
                LazyRow(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(rail, key = { it.id }) { item ->
                        ReelPosterCard(
                            item = item,
                            subtitle = posterSubtitle(item, core),
                            badge = core.badges[item.id]?.badge,
                            progress = watchProgress(item, core),
                            onClick = { onOpen(item) },
                        )
                    }
                }
            }
        }

        if (home.loaded) {
            item {
                ReelSectionHead(
                    title = "Coming soon",
                    onAction = if (home.comingSoonItems.isNotEmpty()) onSeeComingSoon else null,
                    modifier = Modifier.padding(horizontal = 16.dp).padding(top = 12.dp),
                )
            }
            if (home.comingSoonItems.isNotEmpty()) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(home.comingSoonItems, key = { it.id }) { item ->
                            val target = remember(item, core) { comingSoonTarget(item, core) }
                            val targetDate = target.instant ?: target.date?.let { date ->
                                runCatching {
                                    Date.from(date.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant())
                                }.getOrNull()
                            }
                            val countdown = rememberCountdownText(targetDate)
                            ReelPosterCard(
                                item = item,
                                subtitle = listOfNotNull(
                                    comingSoonLabel(item, core, target),
                                    countdown?.takeIf { it != "Today" },
                                ).joinToString(" · "),
                                badge = core.badges[item.id]?.badge,
                                onClick = { onOpen(item) },
                            )
                        }
                    }
                }
            } else {
                item {
                    Column(
                        Modifier
                            .padding(horizontal = 16.dp)
                            .fillMaxWidth()
                            .clip(ReelShapes.card)
                            .background(c.surface)
                            .padding(14.dp)
                    ) {
                        Text("Nothing on the horizon", style = ReelType.body(13.5f, FontWeight.W600), color = c.ink)
                        Text(
                            "Upcoming seasons and release dates from your library show up here once their dates are known.",
                            style = ReelType.body(12f),
                            color = c.ink2,
                            modifier = Modifier.padding(top = 3.dp),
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
    collectionFor?.let { item ->
        CollectionsPickerSheet(container = container, mediaId = item.id, onDismiss = { collectionFor = null })
    }
}

@Composable
private fun TicketCard(
    item: MediaItemEntity,
    episodeTitle: String?,
    code: String?,
    runtime: String?,
    subtitle: String,
    progress: Float?,
    progressLabel: String?,
    onClick: () -> Unit,
) {
    val c = Reel.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ReelShapes.card)
            .background(c.surface)
            .reelClickable(pressScale = 0.975f, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(78.dp)
                    .aspectRatio(2f / 3f)
                    .clip(ReelShapes.poster)
                    .background(c.s3)
            ) {
                PosterArtwork(item, Modifier.fillMaxSize())
            }
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ReelBadge("UP NEXT", c.s2, c.ink)
                    val meta = listOfNotNull(code, runtime).joinToString(" · ")
                    if (meta.isNotEmpty()) {
                        Text(meta, style = ReelType.mono(10.5f, FontWeight.W600), color = c.ink2, maxLines = 1)
                    }
                }
                ReelAutoTitle(
                    text = episodeTitle ?: item.title,
                    maxSize = 26f,
                    minSize = 13f,
                    maxLines = 2,
                    color = c.ink,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Text(
                    subtitle,
                    style = ReelType.mono(10.5f),
                    color = c.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 5.dp),
                )
                if (progress != null) {
                    ReelMeter(progress, Modifier.fillMaxWidth().padding(top = 9.dp), track = c.s2, fill = c.pri)
                    if (progressLabel != null) {
                        Text(
                            progressLabel,
                            style = ReelType.mono(10.5f),
                            color = c.ink2,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
        // Ticket notches cut into the card's sides.
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .size(20.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(c.bg)
        )
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .size(20.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(c.bg)
        )
    }
}
