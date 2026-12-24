package com.vara.mediatracker.ui.detail

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.R
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.ReminderOverrideEntity
import com.vara.mediatracker.ui.m3e.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Date

/**
 * How long the sheet takes to fill in, once the poster has landed.
 *
 * The poster's own travel is [M3E_DETAIL_ARRIVAL_MILLIS], shared with the shell's sheet rise; this
 * runs after it, so the order reads as: the sheet arrives carrying the poster, and then the rest of
 * the title fills in behind it.
 */
internal const val REVEAL_MILLIS = 380

/**
 * One stage of the reveal: 0 before [from], 1 after [to], linear between.
 *
 * Stages rather than four animations, so they cannot drift apart — one clock, four windows.
 */
internal fun revealStage(progress: Float, from: Float, to: Float): Float =
    ((progress - from) / (to - from)).coerceIn(0f, 1f)

/**
 * A labelled pill showing the current value, in the colour that value means.
 *
 * The tint does the work: a Completed title's pill is green, a Dropped one is red, a loved one
 * carries the taste colour — so the state is legible before the word is read.
 */
@Composable
internal fun PickerPill(
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp, 10.dp, 20.dp, 10.dp),
        color = tint.copy(alpha = 0.18f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.55f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = M3ESpacing.inlineGap, vertical = M3ESpacing.tightGap),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                style = M3EType.rowSupporting(),
                color = M3EColor.textMuted(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = value,
                    style = M3EType.rowTitleStrong(),
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = tint
                )
            }
        }
    }
}

/**
 * The taste as a single emoji.
 *
 * A reaction is recognised, not read — nobody needs the word "Like" next to a thumbs-up — which is
 * what lets it be small beside a status pill rather than competing with it for the same room.
 * Nothing chosen shows the neutral face held back, so it reads as set to nothing rather than as
 * broken.
 */
@Composable
internal fun TastePill(
    taste: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val unset = taste.equals("None", ignoreCase = true)
    val tint = tasteTint(taste)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp, 10.dp, 20.dp, 10.dp),
        color = if (unset) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            tint.copy(alpha = 0.18f)
        },
        border = BorderStroke(
            1.dp,
            if (unset) MaterialTheme.colorScheme.outlineVariant else tint.copy(alpha = 0.5f)
        ),
        modifier = modifier
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Text(
                text = tasteEmoji(taste),
                fontSize = 28.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    // Width rather than padding, so the glyph is centred on the pill: an emoji
                    // carries its own side bearing, and padding around it only centres that box.
                    .fillMaxWidth()
                    .alpha(if (unset) 0.4f else 1f)
            )
        }
    }
}

/** The glyph for a reaction: the face for it, and a neutral one when there is none. */
private fun tasteEmoji(taste: String): String = when {
    taste.equals("Love", ignoreCase = true) -> "\uD83D\uDE0D"
    taste.equals("Like", ignoreCase = true) -> "\uD83D\uDC4D"
    taste.equals("Dislike", ignoreCase = true) -> "\uD83D\uDC4E"
    else -> "\uD83D\uDE10"
}

/**
 * The reminder control. A bell rather than a labelled pill: the state (on, paused, snoozed) is
 * one glyph, and the sheet behind it is where the words are.
 */
@Composable
internal fun ReminderPill(
    override: ReminderOverrideEntity?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val paused = override?.paused == true
    val snoozed = (override?.snoozedUntilMillis ?: 0L) > System.currentTimeMillis()
    val active = !paused && !snoozed
    val tint = if (active) M3EColor.accent() else M3EColor.textMuted()
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp, 10.dp, 20.dp, 10.dp),
        color = if (active) tint.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            1.dp,
            if (active) tint.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
                imageVector = if (active) Icons.Outlined.Notifications else Icons.Outlined.NotificationsOff,
                contentDescription = if (active) {
                            stringResource(R.string.detail_reminders_on)
                        } else {
                            stringResource(R.string.detail_reminders_paused)
                        },
                tint = tint
            )
        }
    }
}

/** Poster, eyebrow and the editorial title — the display heading this app uses everywhere. */
@Composable
internal fun Title(
    item: MediaItemEntity,
    byline: String? = null,
    heroFrom: Rect? = null,
    reveal: Animatable<Float, *>? = null,
    heroGrow: Animatable<Float, *>? = null,
    heroPlayed: MutableState<Boolean>? = null,
    titleAlpha: Float = 1f,
    sheetRise: State<Float>? = null,
    sheetHeight: Dp = 0.dp,
    below: @Composable (() -> Unit)? = null
) {
    // The poster grows from where the tapped tile was. Not a shared element — the tile is already
    // gone by the time this composes — so the geometry is carried across instead, and the poster is
    // drawn at the old rectangle and animated to its own.
    //
    // Both rectangles are in root coordinates, so the difference between them is exactly the offset
    // and scale to start from. Where the target is not known yet (first frame) or the origin is not
    // this title's, the animation is skipped and the poster simply appears.
    var target by remember { mutableStateOf(Rect.Zero) }
    val grow = heroGrow ?: remember { Animatable(1f) }
    // Only ever plays once, and the flag that says so lives above the tabs rather than in here —
    // otherwise leaving and returning to the tab would start it again.
    LaunchedEffect(heroFrom, target) {
        val played = heroPlayed?.value == true
        if (heroFrom != null && target != Rect.Zero && target.width > 0f && !played) {
            heroPlayed?.value = true
            grow.snapTo(0f)
            grow.animateTo(1f, tween(durationMillis = M3E_DETAIL_ARRIVAL_MILLIS))
        } else if (grow.value == 0f) {
            grow.snapTo(1f)
        }
    }
    // Everything is beside the poster: the heading, and the row of controls under it.
    Row(verticalAlignment = Alignment.Top) {
        AsyncImage(
            model = item.posterUrl,
            // The editorial title beside the poster already names this content.
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(132.dp)
                .aspectRatio(2f / 3f)
                .onGloballyPositioned { target = it.boundsInRoot() }
                .graphicsLayer {
                    val origin = heroFrom
                    val p = grow.value
                    if (origin != null && p < 1f && target.width > 0f) {
                        // Read in the draw phase, so the animation redraws without recomposing.
                        scaleX = 1f + (origin.width / target.width - 1f) * (1f - p)
                        scaleY = 1f + (origin.height / target.height - 1f) * (1f - p)
                        translationX = (origin.left - target.left) * (1f - p)
                        // The sheet's travel is cancelled out of the flight, so the poster moves in
                        // screen coordinates and the sheet rises to meet it — rather than the poster
                        // being carried down a screen and flying back up.
                        translationY = (origin.top - target.top) * (1f - p) -
                            (1f - (sheetRise?.value ?: 1f)) * sheetHeight.toPx()
                    }
                }
                .shadow(10.dp, RoundedCornerShape(26.dp, 12.dp, 26.dp, 12.dp))
                .clip(RoundedCornerShape(26.dp, 12.dp, 26.dp, 12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .border(
                    1.dp,
                    Color.White.copy(alpha = 0.12f),
                    RoundedCornerShape(26.dp, 12.dp, 26.dp, 12.dp)
                )
        )
        Spacer(Modifier.width(M3ESpacing.cardGap))
        // The poster above is exempt on purpose: it is the thing travelling, so it has to be there
        // from the start. Everything beside and below it fills in.
        Column(
            modifier = Modifier
                .weight(1f)
                // Two fades: the reveal as the sheet arrives, and the hand-off to the compact bar as
                // the section leaves. The title beside the poster is what becomes the title at the
                // top, so they cross rather than one replacing the other.
                .graphicsLayer {
                    alpha = revealStage(reveal?.value ?: 1f, 0f, 0.45f) * titleAlpha
                }
        ) {
            Text(
                text = item.title,
                style = M3EType.screenTitle(),
                color = M3EColor.text(),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
            if (byline != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = byline,
                    style = M3EType.rowSupporting(),
                    color = M3EColor.accentText(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(M3ESpacing.tightGap))
            Text(
                text = buildString {
                    append(item.type)
                    item.releaseDate?.take(4)?.let { if (it.isNotBlank()) append(" · ").append(it) }
                },
                style = M3EType.rowSupporting(),
                color = M3EColor.textMuted()
            )
            if (below != null) {
                Spacer(Modifier.height(M3ESpacing.cardGap))
                Box(modifier = Modifier.graphicsLayer { alpha = revealStage(reveal?.value ?: 1f, 0.25f, 0.7f) }) {
                    below()
                }
            }
        }
    }
}

/**
 * What stands in for the action when there is nothing to act on yet.
 *
 * A card rather than a disabled button: a greyed-out button says "you cannot do this", and the point
 * here is the opposite — there is nothing to do *because* it has not happened. The accent and the
 * calendar glyph carry it instead.
 */
@Composable
internal fun UpcomingNotice(
    icon: ImageVector,
    text: String
) {
    M3ETonalCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(M3ESpacing.cardGap),
            verticalAlignment = Alignment.CenterVertically,
            // Centred as a group, and built the same way as the action it replaces: same glyph size,
            // same gap, same type role. The two are the same element in different states, so they
            // should not sit differently — the button only looked right because a Button centres its
            // own content for free.
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = M3EColor.accent(),
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(M3ESpacing.tightGap))
            Text(
                text = text,
                style = M3EType.action(),
                color = M3EColor.text(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * The next episode as a compact media card: artwork, code, name and the action.
 *
 * The Cards app puts the one thing you came to do on the card face itself; this is the same
 * move for a show's next episode, sized to sit inside the folding header. An episode that has
 * not aired yet has no check action — the schedule icon and landing line say when it lands.
 */
@Composable
internal fun UpNextEpisodeCard(
    item: MediaItemEntity,
    episode: EpisodeEntity,
    upcoming: Boolean,
    upcomingAt: Date?,
    onMarkWatched: () -> Unit
) {
    val artworkUrl = remember(item.id) { item.backdropUrl ?: item.posterUrl }
    val supporting = if (upcoming) {
        landingLabel(episode.airDate ?: episode.airstamp, upcomingAt)
    } else {
        landingLabel(episode.airDate ?: episode.airstamp, null) ?: indianDate(episode.airDate)
    }
    M3ETonalCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = if (upcoming) null else onMarkWatched
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(M3ESpacing.inlineGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(84.dp)
                    .aspectRatio(16f / 9f)
                    .clip(M3EShape.chip())
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            ) {
                if (artworkUrl != null) {
                    AsyncImage(
                        model = artworkUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(Modifier.width(M3ESpacing.inlineGap))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(
                        R.string.detail_up_next_code,
                        episode.seasonNumber,
                        episode.episodeNumber
                    ),
                    style = M3EType.action(),
                    color = M3EColor.accentText(background = M3EColor.card()),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = episode.name.ifBlank {
                        stringResource(R.string.detail_episode_number, episode.episodeNumber)
                    },
                    style = M3EType.rowTitleStrong(),
                    color = M3EColor.text(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (supporting != null) {
                    Text(
                        text = supporting,
                        style = M3EType.rowSupporting(),
                        color = M3EColor.textMuted(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(M3ESpacing.tightGap))
            if (upcoming) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = stringResource(R.string.detail_next_not_aired),
                    tint = M3EColor.accent(),
                    modifier = Modifier.size(22.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = stringResource(
                        R.string.detail_mark_watched_full,
                        episode.seasonNumber,
                        episode.episodeNumber
                    ),
                    tint = M3EColor.accent(),
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

/**
 * The top section in miniature: the name, and the one thing you might want to do.
 *
 * Marking the next episode is the reason half these visits happen, so it rides in the folded row
 * rather than being scrolled out of reach — a tick with the episode when there is one to mark, a
 * clock with the episode when it has not aired, and nothing when there is nothing to say. The same
 * `upcoming` rule decides this and the big action, so the two cannot disagree.
 */
@Composable
internal fun CompactTitleRow(
    title: String,
    nextEpisode: EpisodeEntity?,
    upcoming: EpisodeEntity?,
    visible: Float,
    onMarkWatched: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // The layer comes before the background, and that order is the whole of it.
            //
            // Modifiers apply outside-in, so a background written first is painted by a node *outside*
            // the alpha layer — the fill stayed at full opacity while only its contents faded, and at
            // rest that was a page-coloured strip sitting over the header. Inside the layer, the fill
            // fades with the row, which is what makes it opaque at the end and absent at the start.
            .graphicsLayer { alpha = visible }
            // Opaque at the end, because it sits over the section that is fading out. Without a
            // background the blurred content shows through the row replacing it, and the two read as
            // one muddled thing instead of a hand-off.
            .background(M3EColor.page())
            .padding(vertical = M3ESpacing.tightGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = M3EType.rowTitleStrong(),
            color = M3EColor.text(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(M3ESpacing.tightGap))
        val waiting = upcoming != null
        val episode = upcoming ?: nextEpisode
        if (episode != null) {
            Surface(
                onClick = { if (!waiting) onMarkWatched() },
                // The chip is deliberately small on a folded header, but its touch target is not:
                // 4dp of vertical padding around a 16dp icon is a 26dp target, well under the 48dp
                // every control here has to offer. This raises the target without the visual weight.
                modifier = Modifier.minimumInteractiveComponentSize(),
                enabled = !waiting,
                shape = M3EShape.chip(),
                color = M3EColor.accent().copy(alpha = if (waiting) 0.12f else 0.18f),
                contentColor = M3EColor.accent()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = M3ESpacing.rowGap, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (waiting) Icons.Default.Schedule else Icons.Default.Check,
                        contentDescription = if (waiting) {
                            stringResource(R.string.detail_next_not_aired)
                        } else {
                            stringResource(
                                R.string.detail_mark_watched_full,
                                episode.seasonNumber,
                                episode.episodeNumber
                            )
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(M3ESpacing.micro))
                    Text(
                        text = stringResource(R.string.detail_episode_code, episode.seasonNumber, episode.episodeNumber),
                        style = M3EType.action()
                    )
                }
            }
        }
    }
}

/** How far the top section blurs as it folds. Enough to read as depth, not as damage. */
internal val BLUR_MAX = 10.dp

/** How far the finger travels to fold the top section. */
internal val COLLAPSE_DISTANCE = 96.dp

/** What the folded row is worth. A constant, because the fold needs a number to move between. */
internal val COLLAPSED_HEIGHT = 52.dp

/** One emphasised action, deliberately the largest element on the screen. */
@Composable
internal fun PrimaryAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    tint: Color? = null,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = tintedButtonColors(tint ?: M3EColor.accent()),
        modifier = Modifier
            .fillMaxWidth()
            .height(M3ESpacing.rowMinHeight)
    ) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(M3ESpacing.tightGap))
        Text(text = label, style = M3EType.action())
    }
}

/**
 * The fixed, folding detail header: poster and editorial title, tracking controls, primary action,
 * compact title row, and section chips. Motion and picker state remain owned by the detail screen.
 */
@Composable
internal fun DetailHeader(
    item: MediaItemEntity,
    byline: String?,
    isTv: Boolean,
    heroFrom: Rect?,
    reveal: Animatable<Float, *>,
    heroGrow: Animatable<Float, *>,
    heroPlayed: MutableState<Boolean>,
    sheetRise: State<Float>?,
    sheetHeight: Dp,
    reminderOverride: ReminderOverrideEntity?,
    upcoming: EpisodeEntity?,
    upcomingAt: Date?,
    showUnreleased: Boolean,
    nextEpisode: EpisodeEntity?,
    nextEpisodeBlocked: Boolean = false,
    sections: List<DetailSection>,
    pagerState: PagerState,
    collapse: Float,
    expandedHeight: Float,
    onExpandedHeight: (Float) -> Unit,
    density: Density,
    collapseConnection: NestedScrollConnection,
    scope: CoroutineScope,
    onOpenStatus: () -> Unit,
    onOpenTaste: () -> Unit,
    onOpenReminder: () -> Unit,
    onOpenCollections: () -> Unit,
    onToggleMovie: () -> Unit,
    onEpisodeWatched: (EpisodeEntity) -> Unit
) {
        Column(modifier = Modifier.padding(horizontal = M3ESpacing.page)) {
        // Measured unbounded, so the height it reports is the content's own and not the height this
        // box is deciding. Measuring a value that is also an output of the same layout is what
        // jittered the calendar; here the box is outside the scroller as well, so there is nothing
        // for it to chase.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // Wraps its content until there is a measurement to fold with.
                //
                // The height comes from measuring this box's own child, so on the first frames there
                // is no number yet — and a box told to be zero tall clips its contents away, which is
                // why the poster vanished entirely rather than merely folding. Wrapping first means
                // the content is on screen, the measurement lands, and the fold takes over from
                // there.
                .then(
                    if (expandedHeight > 0f) {
                        Modifier.height(
                            with(density) {
                                val collapsed = COLLAPSED_HEIGHT.toPx()
                                (collapsed + (expandedHeight - collapsed) * (1f - collapse)).toDp()
                            }
                        )
                    } else {
                        Modifier
                    }
                )
                .clipToBounds()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(unbounded = true)
                    .onGloballyPositioned {
                        if (collapse == 0f && it.size.height > 0) {
                            onExpandedHeight(it.size.height.toFloat())
                        }
                    }
                    // Faded the whole way, and blurred only while it is in motion.
                    //
                    // The fade is what actually takes the section away, so it runs from the first
                    // pixel of the drag to the last. The blur is a transition effect and nothing
                    // else: it peaks halfway through and returns to zero as the section finishes
                    // leaving, because blurring something that is already gone is work for nothing.
                    .graphicsLayer { alpha = 1f - collapse }
                    .blur(BLUR_MAX * (4f * collapse * (1f - collapse)))
            ) {
    Spacer(Modifier.height(M3ESpacing.tightGap))

    // All of it beside the poster. In the controls row, status takes 70% of the width,
    // taste 25%, and the last 5% is left as space: a reaction is a glyph and does not need
    // the room a state does, but the tenth that was reserved for nothing read as a gap.
    Title(
        item = item,
        byline = byline,
        heroFrom = heroFrom,
        reveal = reveal,
        heroGrow = heroGrow,
        heroPlayed = heroPlayed,
        sheetRise = sheetRise,
        sheetHeight = sheetHeight
    ) {
        Row(
            modifier = Modifier.height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap)
        ) {
            PickerPill(
                label = stringResource(R.string.detail_status),
                value = item.state,
                tint = statusTint(item.state),
                modifier = Modifier.weight(0.64f).fillMaxHeight(),
                onClick = { onOpenStatus() }
            )
            TastePill(
                taste = item.taste,
                modifier = Modifier.weight(0.24f).fillMaxHeight(),
                onClick = { onOpenTaste() }
            )
            ReminderPill(
                override = reminderOverride,
                modifier = Modifier.weight(0.12f).fillMaxHeight(),
                onClick = { onOpenReminder() }
            )
        }
    }
    Spacer(Modifier.height(M3ESpacing.cardGap))

    // A Column, not a Box: this is a spacer, an action and a row of chips, and a Box draws
    // its children at the same offset — which is what put the watch button on top of the
    // section chips.
    Column(modifier = Modifier.graphicsLayer { alpha = revealStage(reveal.value, 0.4f, 0.85f) }) {
    if (upcoming != null) {
        // An unaired episode carries the same card with a schedule mark instead of the
        // watched action; the landing line in the card already says when it arrives.
        UpNextEpisodeCard(
            item = item,
            episode = upcoming,
            upcoming = true,
            upcomingAt = upcomingAt,
            onMarkWatched = {}
        )
    } else if (showUnreleased) {
        // Same shape for a film, and for a show with no episodes at all — where the first
        // air date is the date that matters. No time is known for either, so it is just the
        // day.
        UpcomingNotice(
            icon = Icons.Default.Schedule,
            text = landingLabel(item.releaseDate, null).orEmpty()
        )
    } else if (isTv && nextEpisode != null) {
        UpNextEpisodeCard(
            item = item,
            episode = nextEpisode,
            upcoming = false,
            upcomingAt = null,
            onMarkWatched = { onEpisodeWatched(nextEpisode) }
        )
    } else if (isTv) {
        PrimaryAction(
            label = if (nextEpisodeBlocked) {
                stringResource(R.string.detail_episodes_syncing)
            } else {
                stringResource(R.string.detail_everything_watched)
            },
            icon = Icons.Default.Check,
            enabled = false,
            onClick = {}
        )
    } else {
        val watched = item.state.equals("Completed", ignoreCase = true)
        PrimaryAction(
            label = if (watched) {
                stringResource(R.string.detail_watched)
            } else {
                stringResource(R.string.detail_mark_watched)
            },
            icon = if (watched) Icons.Default.Check else Icons.Default.Bookmark,
            enabled = true,
            onClick = { onToggleMovie() }
        )
    }
    Spacer(Modifier.height(M3ESpacing.tightGap))
    // Collection membership is the one thing the card grid could not do. It sits under
    // the primary action rather than taking a fourth slot beside status/taste/reminder,
    // which would squeeze the three controls that belong to the title itself.
    TextButton(
        onClick = onOpenCollections,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = Icons.Default.Bookmarks,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(M3ESpacing.tightGap))
        Text(stringResource(R.string.collection_add_title), style = M3EType.action())
    }
    }
            }
            // What it folds into: the title, and the one action worth reaching. Faded in as the
            // section fades out, so it reads as the same words moving rather than a swap.
            CompactTitleRow(
                title = item.title,
                nextEpisode = nextEpisode,
                upcoming = upcoming,
                // It waits for the header to be most of the way gone.
                //
                // Fading in from the first pixel meant the title row sat over the poster for the
                // first half of the fold — both visible, one on top of the other. Holding it back
                // until the header has faded to a third turns the overlap into a hand-off: by the
                // time this appears there is nothing behind it to obscure.
                visible = ((collapse - 0.5f) * 2f).coerceIn(0f, 1f),
                onMarkWatched = { nextEpisode?.let { onEpisodeWatched(it) } }
            )
        }
            Spacer(Modifier.height(M3ESpacing.cardGap))
            // The chips, always here. They are the only way to reach the other two tabs,
            // and a fixed top section is what makes "frozen" true rather than nearly true.
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(5.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        sections.forEachIndexed { index, candidate ->
                            val selectedTab = pagerState.currentPage == index
                            val tabShape = RoundedCornerShape(50)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(tabShape)
                                    .then(
                                        if (selectedTab) {
                                            Modifier.background(
                                                Brush.linearGradient(
                                                    listOf(
                                                        M3EColor.accent().copy(alpha = 0.95f),
                                                        M3EColor.positive().copy(alpha = 0.84f)
                                                    )
                                                ),
                                                tabShape
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable {
                                        scope.launch { pagerState.animateScrollToPage(index) }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(candidate.label),
                                    style = M3EType.action(),
                                    fontWeight = if (selectedTab) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selectedTab) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        M3EColor.textMuted()
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
        }
}
