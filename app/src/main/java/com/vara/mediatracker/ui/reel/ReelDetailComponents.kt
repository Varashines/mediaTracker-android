package com.vara.mediatracker.ui.reel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.vara.mediatracker.data.TrackingLogic
import com.vara.mediatracker.data.WatchHistoryRecorder
import com.vara.mediatracker.data.api.TMDBCastMember
import com.vara.mediatracker.data.api.TMDBClient
import com.vara.mediatracker.data.api.TMDBSearchItem
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.ReminderOverrideEntity
import com.vara.mediatracker.data.model.Taste
import com.vara.mediatracker.data.model.TVSeasonEntity
import com.vara.mediatracker.data.badge.SmartBadge
import com.vara.mediatracker.data.sync.PlannedRelease
import com.vara.mediatracker.data.sync.ReleaseReminderPlanner
import com.vara.mediatracker.data.sync.ReminderOverrides
import com.vara.mediatracker.ui.common.rememberCountdownText
import com.vara.mediatracker.data.sync.EpisodeEnrichment
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.ui.common.AppToast
import com.vara.mediatracker.ui.common.rememberHaptics
import com.vara.mediatracker.ui.home.HomeEligibility
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith

@Composable
internal fun OverflowItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    danger: Boolean = false,
) {
    val c = Reel.colors
    val fg = when {
        !enabled -> c.ink2.copy(alpha = 0.45f)
        danger -> c.err
        else -> c.ink
    }
    Row(
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlighted && enabled) c.pc else Color.Transparent)
            .reelClickable(enabled = enabled, pressScale = 0.96f, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, tint = if (highlighted && enabled) c.onPc else fg, modifier = Modifier.size(18.dp))
        Text(
            text,
            style = ReelType.body(12.5f, FontWeight.W600),
            color = if (highlighted && enabled) c.onPc else fg,
            maxLines = 1,
        )
    }
}

@Composable
internal fun PillButton(
    text: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .height(26.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(bg)
            .reelClickable(pressScale = 0.98f, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(13.dp))
        Text(text, style = ReelType.body(11.5f, FontWeight.W600), color = fg, maxLines = 1)
    }
}

@Composable
internal fun EpisodeCardItem(
    item: MediaItemEntity,
    ep: EpisodeEntity,
    isNext: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Reel.colors
    val done = ep.isWatched
    val shape = RoundedCornerShape(18.dp)
    val bg = if (isNext) c.pc else c.surface
    val fg = if (isNext) c.onPc else if (done) c.ink2 else c.ink
    val sub = if (isNext) c.onPc.copy(alpha = 0.82f) else c.ink2
    val meta = listOfNotNull(
        "S${ep.seasonNumber} E${ep.episodeNumber}",
        runtimeText(ep.runtime),
        episodesDateLabel(item, ep),
    ).joinToString(" · ")
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .then(
                if (isNext) Modifier.border(2.dp, c.pri, shape)
                else Modifier.border(1.dp, c.line, shape)
            )
            .padding(start = 9.dp, end = 12.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    when {
                        isNext -> c.pri
                        done -> c.pc
                        else -> c.s2
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                String.format(Locale.US, "%02d", ep.episodeNumber),
                style = ReelType.display(if (isNext) 25f else 23f),
                color = when {
                    isNext -> c.onPri
                    done -> c.onPc
                    else -> c.ink
                },
            )
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    ep.name.takeIf { it.isNotBlank() } ?: "Episode ${ep.episodeNumber}",
                    style = ReelType.body(if (isNext) 15.5f else 14.5f, FontWeight.W600),
                    color = fg,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isNext) ReelBadge("UP NEXT", c.pri, c.onPri)
            }
            Text(meta, style = ReelType.mono(9.5f), color = sub, modifier = Modifier.padding(top = 2.dp))
        }
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(if (done) c.pri else Color.Transparent)
                .then(
                    if (!done) Modifier.border(2.dp, if (isNext) c.onPc else c.outline, CircleShape) else Modifier
                )
                .reelClickable(pressScale = 0.86f, onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            when {
                done -> Icon(Icons.Outlined.Check, "Watched", tint = c.onPri, modifier = Modifier.size(16.dp))
                isNext -> Icon(Icons.Outlined.PlayArrow, "Up next", tint = c.onPc, modifier = Modifier.size(16.dp))
                else -> Unit
            }
        }
    }
}

@Composable
internal fun ReelTabsRow(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Reel.colors
    val density = LocalDensity.current
    var bounds by remember { mutableStateOf(listOf<Pair<Int, Int>>()) }
    val indX by animateDpAsState(
        targetValue = with(density) { (bounds.getOrNull(selected)?.first ?: 0).toDp() },
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 500f),
        label = "tabX",
    )
    val indW by animateDpAsState(
        targetValue = with(density) { (bounds.getOrNull(selected)?.second ?: 0).toDp() },
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 500f),
        label = "tabW",
    )
    Box(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            labels.forEachIndexed { index, label ->
                val on = index == selected
                Box(
                    modifier = Modifier
                        .onGloballyPositioned { coords ->
                            val x = coords.positionInParent().x.toInt()
                            val w = coords.size.width
                            val next = bounds.toMutableList()
                            while (next.size <= index) next.add(0 to 0)
                            if (next[index] != (x to w)) {
                                next[index] = x to w
                                bounds = next
                            }
                        }
                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                        .reelClickable(pressScale = 0.95f) { onSelect(index) }
                        .padding(bottom = 9.dp),
                ) {
                    Text(label, style = ReelType.display(21f), color = if (on) c.ink else c.ink2)
                }
            }
        }
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .offset(x = indX)
                .width(indW)
                .height(2.dp)
                .background(c.pri)
        )
    }
}

/** Fades and nudges a tab's content in when the selected tab changes. */
@Composable
internal fun Modifier.tabEnter(tab: Int): Modifier {
    val alpha = remember(tab) { Animatable(0f) }
    val shift = remember(tab) { Animatable(14f) }
    LaunchedEffect(tab) {
        alpha.snapTo(0f)
        shift.snapTo(14f)
        launch { alpha.animateTo(1f, androidx.compose.animation.core.tween(ReelMotion.SHORT)) }
        shift.animateTo(0f, androidx.compose.animation.core.tween(ReelMotion.EXIT))
    }
    return this.graphicsLayer {
        this.alpha = alpha.value
        translationY = shift.value
    }
}

internal fun revealStage(progress: Float, from: Float, to: Float): Float =
    ((progress - from) / (to - from)).coerceIn(0f, 1f)

internal fun Modifier.stageAlpha(reveal: State<Float>?, from: Float, to: Float): Modifier =
    if (reveal == null) this else this.graphicsLayer { alpha = revealStage(reveal.value, from, to) }

@Composable
internal fun CastCard(member: TMDBCastMember) {
    val c = Reel.colors
    val tones = listOf(c.pc, c.sc, c.tc, c.gc, c.s2)
    val tone = tones[(member.id.hashCode() and Int.MAX_VALUE) % tones.size]
    val url = member.profile_path?.takeIf { it.isNotBlank() }?.let { path ->
        if (path.startsWith("http")) path else "https://image.tmdb.org/t/p/w185$path"
    }
    Column(Modifier.width(84.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .clip(RoundedCornerShape(14.dp))
                .background(tone),
            contentAlignment = Alignment.Center,
        ) {
            val initials = member.name.split(" ").filter { it.isNotBlank() }.take(2)
                .joinToString("") { it.take(1).uppercase() }
            Text(initials, style = ReelType.display(24f), color = c.ink)
            if (url != null) {
                AsyncImage(
                    model = url,
                    contentDescription = member.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize().clip(RoundedCornerShape(14.dp)),
                )
            }
        }
        Text(
            member.name,
            style = ReelType.body(11.5f, FontWeight.W600),
            color = c.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        member.character?.takeIf { it.isNotBlank() }?.let { role ->
            Text(
                role.uppercase(Locale.US),
                style = ReelType.mono(8.5f),
                color = c.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
    }
}

@Composable
internal fun RelatedGridCard(result: TMDBSearchItem, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Reel.colors
    val title = result.title ?: result.name.orEmpty()
    val year = (result.release_date ?: result.first_air_date)?.take(4)?.takeIf { it.length == 4 }
    val kind = if (result.media_type == "movie") "FILM" else "TV"
    Column(modifier = modifier.reelClickable(pressScale = 0.96f, onClick = onClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(ReelShapes.poster)
                .background(c.s3)
        ) {
            val url = TMDBClient.buildPosterUrl(result.poster_path)
            if (url != null) {
                AsyncImage(model = url, contentDescription = title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(title.take(1).uppercase(), style = ReelType.display(26f), color = c.ink2)
                }
            }
        }
        Text(
            title,
            style = ReelType.body(11.5f, FontWeight.W600),
            color = c.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            listOfNotNull(kind, year).joinToString(" · "),
            style = ReelType.mono(9.5f),
            color = c.ink2,
            maxLines = 1,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
internal fun StatusTasteSheet(
    status: String,
    taste: String,
    progress: Double?,
    isTv: Boolean,
    onStatus: (String) -> Unit,
    onTaste: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = Reel.colors
    val statuses = remember(progress, isTv) {
        if (isTv) availableStatuses(progress) else listOf("Wishlist", "Active", "On Hold", "Dropped", "Re-watching", "Completed")
    }
    val tastes = listOf("Love" to "Loved", "Like" to "Liked", "None" to "No taste", "Dislike" to "Disliked")
    ReelSheet(onDismiss = onDismiss, title = "Status & taste") {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column {
                ReelKicker("Status")
                FlowRow(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    statuses.forEach { s ->
                        val on = s.equals(status, ignoreCase = true)
                        val (tintBg, tintFg) = statusColors(s)
                        PillButton(
                            text = stateLabel(s),
                            bg = if (on) tintBg else c.s2,
                            fg = if (on) tintFg else c.ink2,
                            icon = if (on) Icons.Outlined.Check else null,
                            onClick = { onStatus(s); onDismiss() },
                        )
                    }
                }
            }
            Column {
                ReelKicker("Taste")
                FlowRow(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    tastes.forEach { (value, label) ->
                        val on = value.equals(taste, ignoreCase = true) || (value == "None" && taste.isEmpty())
                        val tone = when (value) {
                            "Love" -> c.tc to c.onTc
                            "Like" -> c.sc to c.onSc
                            "Dislike" -> c.ec to c.onEc
                            else -> c.s3 to c.ink
                        }
                        PillButton(
                            text = "${tasteEmoji(value)} $label",
                            bg = if (on) tone.first else c.s2,
                            fg = if (on) tone.second else c.ink2,
                            onClick = { onTaste(if (value == "None") "None" else value); onDismiss() },
                        )
                    }
                }
            }
        }
    }
}

internal fun parseShareCardColor(hex: String?): Int? {
    val raw = hex?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val withHash = if (raw.startsWith("#")) raw else "#$raw"
    return runCatching { android.graphics.Color.parseColor(withHash) }.getOrNull()
}
