package com.vara.mediatracker.ui.reel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.ui.common.LibraryCore
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues

/** The list behind Home's Coming soon rail: one row per upcoming title, soonest first. */
@Composable
fun ReelComingSoon(
    items: List<MediaItemEntity>,
    core: LibraryCore,
    onBack: () -> Unit,
    onOpen: (MediaItemEntity) -> Unit,
) {
    val c = Reel.colors
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding()) {
        ReelTopBar(title = "Coming soon", onBack = onBack)
        Text(
            "${items.size} ${if (items.size == 1) "title" else "titles"} on the way".uppercase(),
            style = ReelType.mono(10.5f),
            color = c.ink2,
            modifier = Modifier.padding(horizontal = 26.dp).padding(bottom = 6.dp),
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = navBottom + 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(items, key = { it.id }) { item ->
                Box(Modifier.animateItem()) {
                    ComingSoonRow(item = item, core = core, onClick = { onOpen(item) })
                }
            }
        }
    }
}

@Composable
private fun ComingSoonRow(
    item: MediaItemEntity,
    core: LibraryCore,
    onClick: () -> Unit,
) {
    val c = Reel.colors
    val dayParts = releaseDayParts(item, core)
    val next = if (item.isTv()) nextEpisode(item, core) else null
    val meta = if (item.isTv()) {
        val eps = episodesOf(item, core)
        val future = eps.firstOrNull { ep ->
            val ambient = ep.airstamp?.take(10) ?: ep.airDate
            val date = ambient?.let { runCatching { java.time.LocalDate.parse(it.take(10)) }.getOrNull() }
            date != null && !date.isBefore(java.time.LocalDate.now())
        }
        val target = future ?: next?.takeIf { ep ->
            val ambient = ep.airstamp?.take(10) ?: ep.airDate
            val date = ambient?.let { runCatching { java.time.LocalDate.parse(it.take(10)) }.getOrNull() }
            date != null && !date.isBefore(java.time.LocalDate.now())
        }
        listOfNotNull(
            target?.let { episodeCode(it) },
            runtimeText(target?.runtime),
            item.network,
        ).joinToString(" · ")
    } else {
        listOfNotNull("Film", yearOf(item)).joinToString(" · ")
    }
    val releaseYear = nextReleaseLocalDate(item, core)?.year
        ?.takeIf { it != java.time.LocalDate.now().year }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ReelShapes.tile)
            .background(c.surface)
            .reelClickable(pressScale = 0.98f, onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .width(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(c.pc)
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    dayParts?.first ?: "—",
                    style = ReelType.display(22f),
                    color = c.onPc,
                )
                Text(
                    listOfNotNull(dayParts?.second, releaseYear?.toString()).joinToString(" "),
                    style = ReelType.mono(8.5f, FontWeight.W600),
                    color = c.onPc.copy(alpha = 0.8f),
                )
            }
        }
        Box(
            Modifier
                .width(46.dp)
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(10.dp))
                .background(c.s3)
        ) {
            PosterArtwork(item, Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                style = ReelType.body(14.5f, FontWeight.W600),
                color = c.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (meta.isNotBlank()) {
                Text(
                    meta.uppercase(),
                    style = ReelType.mono(9.5f),
                    color = c.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}
