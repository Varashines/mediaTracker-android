package com.vara.mediatracker.ui.reel

import androidx.compose.foundation.background
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.vara.mediatracker.data.badge.SmartBadge
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.ui.common.rememberHaptics
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role

/**
 * A poster card as the study builds it: artwork in a 2:3 frame with optional status badge
 * and progress bar inside the frame, the title under it, and a mono sub-line.
 */
@Composable
fun ReelPosterCard(
    item: MediaItemEntity,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    badge: SmartBadge? = null,
    progress: Float? = null,
    width: Dp? = 98.dp,
    titleInside: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val c = Reel.colors
    Column(
        modifier = modifier
            .then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .then(if (onClick != null) Modifier.reelClickable(pressScale = 0.96f, onClick = onClick) else Modifier)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(ReelShapes.poster)
                .background(c.s3),
        ) {
            PosterArtwork(item, Modifier.fillMaxSize())
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.55f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.32f)
                        )
                    )
            )
            if (titleInside) {
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 9.dp, end = 9.dp, bottom = if (progress != null) 16.dp else 9.dp)
                ) {
                    Text(item.title, style = ReelType.display(15f), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (badge != null) {
                Box(Modifier.align(Alignment.TopStart).padding(8.dp)) { SmartBadgeTag(badge) }
            }
            if (progress != null) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 8.dp, end = 8.dp, bottom = 7.dp)
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.28f))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White)
                    )
                }
            }
        }
        if (!titleInside) {
            Text(
                item.title,
                style = ReelType.body(11.5f, FontWeight.W600),
                color = c.ink,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp),
            )
            if (subtitle != null) {
                Text(
                    subtitle.uppercase(),
                    style = ReelType.meta(FontWeight.Medium),
                    color = c.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

private fun parseHexColor(hex: String?): Color? =
    hex?.takeIf { it.isNotBlank() }?.let {
        runCatching { Color(android.graphics.Color.parseColor(it.trim())) }.getOrNull()
    }

@Composable
private fun placeholderColors(item: MediaItemEntity): Pair<Color, Color> {
    val c = Reel.colors
    val start = remember(item.themeColorHex) { parseHexColor(item.themeColorHex) } ?: c.s3
    val end = remember(item.themeSecondaryColorHex, item.themeMutedColorHex, start) {
        parseHexColor(item.themeSecondaryColorHex)
            ?: parseHexColor(item.themeMutedColorHex)
            ?: lerp(start, if (start.luminance() > 0.55f) Color.Black else Color.White, 0.28f)
    }
    return start to end
}

@Composable
fun PosterArtwork(item: MediaItemEntity, modifier: Modifier = Modifier) {
    val url = item.customPosterUrl?.takeIf { it.isNotBlank() } ?: item.posterUrl
    val (start, end) = placeholderColors(item)
    val brush = remember(start, end) { Brush.linearGradient(listOf(start, end)) }
    Box(
        modifier = modifier.background(brush),
        contentAlignment = Alignment.Center,
    ) {
        if (!url.isNullOrBlank()) {
            val context = LocalPlatformContext.current
            val request = remember(url) {
                ImageRequest.Builder(context).data(url).crossfade(180).build()
            }
            AsyncImage(
                model = request,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            Text(
                item.title.take(1).uppercase(),
                style = ReelType.display(34f),
                color = if (start.luminance() > 0.55f) {
                    Color.Black.copy(alpha = 0.65f)
                } else {
                    Color.White.copy(alpha = 0.9f)
                },
            )
        }
    }
}

@Composable
fun BackdropArtwork(item: MediaItemEntity, modifier: Modifier = Modifier) {
    val url = item.backdropUrl?.takeIf { it.isNotBlank() } ?: item.posterUrl
    val (start, end) = placeholderColors(item)
    val brush = remember(start, end) { Brush.linearGradient(listOf(start, end)) }
    Box(modifier = modifier.background(brush)) {
        if (!url.isNullOrBlank()) {
            val context = LocalPlatformContext.current
            val request = remember(url) {
                ImageRequest.Builder(context).data(url).crossfade(180).build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Sheets
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Reel.colors
    val state = rememberBottomSheetState(initialValue = SheetValue.Hidden)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        shape = ReelShapes.sheet,
        containerColor = c.surface,
        contentColor = c.ink,
        scrimColor = c.scrim,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 8.dp, bottom = 8.dp)
                    .size(width = 32.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(c.outline.copy(alpha = 0.5f))
            )
        },
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
        ) {
            if (title != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        ReelAutoTitle(text = title, maxSize = 23f, minSize = 13f, maxLines = 2, color = c.ink)
                        if (subtitle != null) {
                            Text(subtitle, style = ReelType.body(12f), color = c.ink2, modifier = Modifier.padding(top = 3.dp))
                        }
                    }
                    headerAction?.invoke()
                }
            }
            content()
        }
    }
}

// ---------------------------------------------------------------------------
// Menus
// ---------------------------------------------------------------------------

/** Shared dropdown surface for overflow and picker menus. */
@Composable
fun ReelMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Reel.colors
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        offset = DpOffset(0.dp, 6.dp),
        containerColor = c.surface,
        shape = RoundedCornerShape(20.dp),
        content = content,
    )
}

@Composable
fun ReelMenuItem(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    danger: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = Reel.colors
    val haptics = rememberHaptics()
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
            .reelClickable(enabled = enabled, pressScale = 0.96f) {
                haptics.tap()
                onClick()
            }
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
            modifier = Modifier.weight(1f, fill = false),
        )
        trailing?.invoke()
    }
}

// ---------------------------------------------------------------------------
// Navigation bar
// ---------------------------------------------------------------------------

const val REEL_TAB_HOME = 0
const val REEL_TAB_LIBRARY = 1
const val REEL_TAB_CALENDAR = 2
const val REEL_TAB_EXPLORE = 3

internal data class NavItem(val label: String, val icon: ImageVector, val tab: Int)

// Order and icons follow the pre-redesign floating capsule: Home, Calendar, Library, Explore.
internal val navItems = listOf(
    NavItem("Home", Icons.Outlined.Home, REEL_TAB_HOME),
    NavItem("Calendar", Icons.Outlined.CalendarMonth, REEL_TAB_CALENDAR),
    NavItem("Library", Icons.Outlined.GridView, REEL_TAB_LIBRARY),
    NavItem("Explore", Icons.Outlined.Explore, REEL_TAB_EXPLORE),
)

@Composable
fun ReelNavBar(
    selected: Int,
    onSelect: (Int) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    searching: Boolean = false,
) {
    val c = Reel.colors
    val haptics = rememberHaptics()
    val motionEnabled = LocalReelMotionEnabled.current
    val pillShape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .shadow(10.dp, pillShape)
                .clip(pillShape)
                .background(c.dock.copy(alpha = 1f))
                .border(1.dp, c.line, pillShape)
                .padding(6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            navItems.forEach { item ->
                val on = item.tab == selected
                val pillBg = animateColorAsState(
                    if (on) c.pri else Color.Transparent,
                    if (motionEnabled) tween(ReelMotion.QUICK) else snap(),
                    label = "navPill",
                ).value
                val itemShape = RoundedCornerShape(999.dp)
                val iconScale by animateFloatAsState(
                    targetValue = if (on) 1.06f else 1f,
                    animationSpec = if (motionEnabled) {
                        spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow)
                    } else {
                        snap()
                    },
                    label = "navIconScale",
                )
                // The label's AnimatedVisibility drives the row width, so the pill's
                // clip + background are laid out at the changing width each frame.
                // (animateContentSize used to report the target size to the clip and
                // painted square corners while the label expanded.)
                val horizontalPad by animateDpAsState(
                    targetValue = if (on) 16.dp else 12.dp,
                    animationSpec = if (motionEnabled) tween(ReelMotion.QUICK) else snap(),
                    label = "navPad",
                )
                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .shadow(
                            elevation = if (on) 6.dp else 0.dp,
                            shape = itemShape,
                            ambientColor = c.pri,
                            spotColor = c.pri,
                        )
                        .clip(itemShape)
                        .background(pillBg)
                        .then(
                            if (on) Modifier.border(1.dp, c.onPri.copy(alpha = 0.22f), itemShape)
                            else Modifier,
                        )
                        .semantics {
                            this.selected = on
                            stateDescription = item.label
                        }
                        .reelClickable(pressScale = 0.86f, shape = itemShape, role = Role.Tab) {
                            haptics.tap()
                            onSelect(item.tab)
                        }
                        .padding(horizontal = horizontalPad),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        item.icon,
                        contentDescription = item.label,
                        tint = if (on) c.onPri else c.ink2,
                        modifier = Modifier
                            .size(21.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            },
                    )
                    AnimatedVisibility(
                        visible = on,
                        enter = if (motionEnabled) {
                            fadeIn(tween(ReelMotion.QUICK)) + expandHorizontally(tween(ReelMotion.QUICK))
                        } else {
                            EnterTransition.None
                        },
                        exit = if (motionEnabled) {
                            fadeOut(tween(ReelMotion.FAST)) + shrinkHorizontally(tween(ReelMotion.QUICK))
                        } else {
                            ExitTransition.None
                        },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.width(7.dp))
                            Text(
                                item.label,
                                style = ReelType.body(12.5f, FontWeight.Bold),
                                color = c.onPri,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        // Search is an action, not a destination: its own elevated circle beside the capsule.
        Box(
            modifier = Modifier
                .size(50.dp)
                .shadow(10.dp, CircleShape)
                .clip(CircleShape)
                .background(if (searching) c.pri else c.dock.copy(alpha = 1f))
                .border(1.dp, if (searching) c.onPri.copy(alpha = 0.22f) else c.line, CircleShape)
                .reelClickable(pressScale = 0.88f, shape = CircleShape, role = Role.Button) {
                    haptics.tap()
                    onSearch()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.Search,
                contentDescription = "Search",
                tint = if (searching) c.onPri else c.ink2,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun ReelNavRail(
    selected: Int,
    onSelect: (Int) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    searching: Boolean = false,
) {
    val c = Reel.colors
    val haptics = rememberHaptics()
    Box(
        modifier = modifier
            .width(REEL_NAV_RAIL_WIDTH)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 8.dp, vertical = 10.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(10.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp))
                .background(c.dock.copy(alpha = 1f))
                .border(1.dp, c.line, RoundedCornerShape(28.dp))
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            navItems.forEach { item ->
                val on = item.tab == selected
                RailItem(
                    icon = item.icon,
                    label = item.label,
                    selected = on,
                    onClick = {
                        haptics.tap()
                        onSelect(item.tab)
                    },
                )
            }
            Spacer(Modifier.height(2.dp))
            ReelDivider()
            Spacer(Modifier.height(2.dp))
            RailItem(
                icon = Icons.Outlined.Search,
                label = "Search",
                selected = searching,
                onClick = {
                    haptics.tap()
                    onSearch()
                },
            )
        }
    }
}

@Composable
private fun RailItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val c = Reel.colors
    val itemShape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(itemShape)
            .background(if (selected) c.pri else Color.Transparent)
            .then(if (selected) Modifier.border(1.dp, c.onPri.copy(alpha = 0.22f), itemShape) else Modifier)
            .semantics { this.selected = selected }
            .reelClickable(pressScale = 0.93f, role = Role.Tab, onClick = onClick)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (selected) c.onPri else c.ink2,
            modifier = Modifier.size(21.dp),
        )
        Text(
            label,
            style = ReelType.body(9.5f, FontWeight.W600),
            color = if (selected) c.onPri else c.ink2,
            maxLines = 1,
        )
    }
}

@Composable
fun ReelStar(value: Float?, modifier: Modifier = Modifier) {
    if (value == null || value <= 0f) return
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Icon(Icons.Outlined.Star, null, tint = Reel.colors.pri, modifier = Modifier.size(13.dp))
        Text(String.format(java.util.Locale.US, "%.1f", value), style = ReelType.mono(10.5f, FontWeight.W600), color = Reel.colors.ink2)
    }
}

@Composable
fun ReelSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    onSearch: (() -> Unit)? = null,
) {
    val c = Reel.colors
    val textState = rememberTextFieldState(query)
    LaunchedEffect(query) {
        if (textState.text.toString() != query) textState.setTextAndPlaceCursorAtEnd(query)
    }
    LaunchedEffect(textState) {
        snapshotFlow { textState.text.toString() }.collect { value ->
            if (value != query) onQueryChange(value)
        }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(23.dp))
            .background(c.s2)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Outlined.Search, null, tint = c.ink2, modifier = Modifier.size(19.dp))
        BasicTextField(
            state = textState,
            modifier = Modifier.weight(1f).then(
                if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier,
            ),
            textStyle = ReelType.body(13.5f, FontWeight.W600).copy(color = c.ink),
            cursorBrush = SolidColor(c.pri),
            keyboardOptions = KeyboardOptions(
                imeAction = if (onSearch != null) ImeAction.Search else ImeAction.Default,
            ),
            onKeyboardAction = { onSearch?.invoke() },
            lineLimits = TextFieldLineLimits.SingleLine,
            decorator = TextFieldDecorator { inner ->
                Box {
                    if (query.isEmpty()) {
                        Text(placeholder, style = ReelType.body(13.5f, FontWeight.W500), color = c.ink2)
                    }
                    inner()
                }
            },
        )
        trailing?.invoke()
    }
}

@Composable
fun ReelSkeleton(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    color: Color = Reel.colors.s2,
) {
    if (!LocalReelMotionEnabled.current) {
        Box(modifier.clip(shape).background(color.copy(alpha = 0.8f)))
        return
    }
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeletonAlpha",
    )
    Box(modifier.clip(shape).background(color.copy(alpha = alpha)))
}

@Composable
fun ReelSpinner(modifier: Modifier = Modifier) {
    androidx.compose.material3.CircularProgressIndicator(
        modifier = modifier.size(22.dp),
        strokeWidth = 2.5.dp,
        color = Reel.colors.pri,
    )
}

@Composable
fun ReelPageHeader(
    kicker: String,
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val c = Reel.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = ReelSpacing.page, end = 8.dp, top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Column(Modifier.weight(1f)) {
            ReelKicker(kicker)
            ReelAutoTitle(
                text = title,
                maxSize = 28f,
                minSize = 15f,
                maxLines = 1,
                color = c.ink,
                modifier = Modifier.padding(top = 2.dp).semantics { heading() },
            )
        }
        actions()
    }
}

@Composable
fun ReelEmptyState(title: String, body: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    val c = Reel.colors
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = ReelSpacing.page, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ReelAutoTitle(text = title, maxSize = 23f, minSize = 13f, maxLines = 2, color = c.ink)
        Text(body, style = ReelType.body(13f), color = c.ink2)
        if (action != null) Box(Modifier.padding(top = 6.dp)) { action() }
    }
}

/** Width of the expanded-layout navigation rail; shared with the status-bar backdrop in ReelRoot. */
