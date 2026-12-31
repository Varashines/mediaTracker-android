package com.vara.mediatracker.ui.reel

import androidx.compose.foundation.background
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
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
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.vara.mediatracker.data.badge.SmartBadge
import com.vara.mediatracker.data.model.MediaItemEntity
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

// ---------------------------------------------------------------------------
// Touch feedback
// ---------------------------------------------------------------------------

/**
 * Clickable with tactile feedback: a springy press-down scale plus the theme ripple.
 * Used by every interactive Reel element so taps visibly answer on the element itself.
 */
@Composable
fun Modifier.reelClickable(
    enabled: Boolean = true,
    pressScale: Float = 0.96f,
    shape: Shape? = null,
    role: Role? = null,
    onClick: () -> Unit,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressScale else 1f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMediumLow),
        label = "reelPressScale",
    )
    val tint = Reel.colors.ink
    val overlay by animateFloatAsState(
        targetValue = if (pressed && enabled) 1f else 0f,
        animationSpec = tween(durationMillis = if (pressed) 80 else 180),
        label = "reelPressOverlay",
    )
    val cornerShape = shape ?: RoundedCornerShape(14.dp)
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin.Center
        }
        .drawWithContent {
            drawContent()
            if (overlay > 0f) {
                val radius = when (cornerShape) {
                    is RoundedCornerShape -> cornerShape.topStart.toPx(size, this)
                    else -> 0f
                }
                drawRoundRect(
                    color = tint.copy(alpha = 0.14f * overlay),
                    topLeft = androidx.compose.ui.geometry.Offset.Zero,
                    size = size,
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
                )
            }
        }
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            role = role,
            onClick = onClick,
        )
}

/** Auto-fitting display title: starts at [maxSize] and steps down to [minSize] until the
 *  whole title fits in [maxLines]; keeps the active theme's display face and leading. */
@Composable
fun ReelAutoTitle(
    text: String,
    maxSize: Float,
    minSize: Float,
    modifier: Modifier = Modifier,
    maxLines: Int = 2,
    color: Color = Reel.colors.ink,
    italic: Boolean = false,
) {
    val preset = Reel.colors.preset
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val widthPx = if (constraints.hasBoundedWidth) constraints.maxWidth else null
        val size = remember(text, widthPx, preset, maxSize, minSize, maxLines, italic) {
            if (widthPx == null || widthPx <= 0) return@remember maxSize
            var chosen = minSize
            var candidate = maxSize
            while (candidate >= minSize) {
                val style = reelDisplayStyle(preset, candidate, italic)
                val result = measurer.measure(
                    text = AnnotatedString(text),
                    style = style,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = maxLines,
                    constraints = Constraints(maxWidth = widthPx),
                )
                if (!result.hasVisualOverflow && result.lineCount <= maxLines) {
                    chosen = candidate
                    break
                }
                candidate -= 1f
            }
            chosen
        }
        Text(
            text = text,
            style = reelDisplayStyle(preset, size, italic).copy(color = color),
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---------------------------------------------------------------------------
// Small labels and tags
// ---------------------------------------------------------------------------

@Composable
fun ReelKicker(text: String, modifier: Modifier = Modifier, color: Color = Reel.colors.ink2) {
    Text(text.uppercase(), modifier = modifier, style = ReelType.mono(10.5f), color = color)
}

@Composable
fun ReelBadge(text: String, background: Color, foreground: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(ReelShapes.badge)
            .background(background)
            .padding(horizontal = 6.dp)
            .height(18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = ReelType.mono(9f, FontWeight.W600), color = foreground, maxLines = 1)
    }
}

@Composable
fun SmartBadgeTag(badge: SmartBadge, modifier: Modifier = Modifier) {
    val c = Reel.colors
    ReelBadge(badge.label, c.badgeColor(badge), c.onBadge, modifier)
}

@Composable
fun ReelChip(
    text: String,
    selected: Boolean = false,
    small: Boolean = false,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val c = Reel.colors
    val shape = if (small) RoundedCornerShape(9.dp) else ReelShapes.chip
    val bg = if (selected) c.pc else c.s2
    val fg = if (selected) c.onPc else c.ink
    Row(
        modifier = modifier
            .height(if (small) 26.dp else 31.dp)
            .clip(shape)
            .background(bg)
            .semantics { this.selected = selected }
            .then(if (onClick != null) Modifier.reelClickable(pressScale = 0.94f, role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = if (small) 9.dp else 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(14.dp))
        Text(
            text,
            style = ReelType.body(if (small) 11f else 12f, FontWeight.W600),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ReelSegmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
) {
    val c = Reel.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(c.s2)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { index, label ->
            val on = index == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        animateColorAsState(
                            targetValue = when {
                                !on -> Color.Transparent
                                primary -> c.pri
                                else -> c.surface
                            },
                            animationSpec = tween(180),
                            label = "segmentedBg",
                        ).value
                    )
                    .semantics { this.selected = on }
                    .reelClickable(pressScale = 0.95f, role = Role.Tab) { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = ReelType.body(11.5f, FontWeight.W600),
                    color = when {
                        on && primary -> c.onPri
                        on -> c.ink
                        else -> c.ink2
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Buttons
// ---------------------------------------------------------------------------

enum class ReelButtonStyle { Primary, Tonal, Soft, Outline }

@Composable
fun ReelButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ReelButtonStyle = ReelButtonStyle.Primary,
    small: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val c = Reel.colors
    val height = if (small) 34.dp else 44.dp
    val shape = if (small) ReelShapes.buttonSmall else ReelShapes.button
    val bg = when (style) {
        ReelButtonStyle.Primary -> c.pri
        ReelButtonStyle.Tonal -> c.pc
        ReelButtonStyle.Soft -> c.s2
        ReelButtonStyle.Outline -> Color.Transparent
    }
    val fg = when (style) {
        ReelButtonStyle.Primary -> c.onPri
        ReelButtonStyle.Tonal -> c.onPc
        ReelButtonStyle.Soft -> c.ink
        ReelButtonStyle.Outline -> c.ink
    }.let { if (enabled) it else it.copy(alpha = 0.45f) }
    Row(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(bg)
            .then(
                if (style == ReelButtonStyle.Outline) {
                    Modifier.border(1.5.dp, c.outline.copy(alpha = if (enabled) 1f else 0.45f), shape)
                } else Modifier
            )
            .reelClickable(enabled = enabled, pressScale = if (small) 0.94f else 0.965f, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (small) 12.dp else 17.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(if (small) 15.dp else 17.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text,
            style = ReelType.body(if (small) 12f else 13.5f, FontWeight.W700),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

enum class IconBtnStyle { Soft, Tonal, Ter, Plain }

@Composable
fun ReelIconBtn(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: IconBtnStyle = IconBtnStyle.Soft,
    size: Dp = 36.dp,
    contentDescription: String? = null,
) {
    val c = Reel.colors
    val bg = when (style) {
        IconBtnStyle.Soft -> c.s2
        IconBtnStyle.Tonal -> c.pc
        IconBtnStyle.Ter -> c.ter
        IconBtnStyle.Plain -> Color.Transparent
    }
    val fg = when (style) {
        IconBtnStyle.Soft -> c.ink
        IconBtnStyle.Tonal -> c.onPc
        IconBtnStyle.Ter -> c.onTer
        IconBtnStyle.Plain -> c.ink
    }
    val hit = if (size < 44.dp) 44.dp else size
    Box(
        modifier = modifier
            .size(hit)
            .reelClickable(pressScale = 0.86f, shape = CircleShape, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.size(size).clip(CircleShape).background(bg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription, tint = fg, modifier = Modifier.size(size * 0.5f))
        }
    }
}

/** A compact circle with a self-drawn glyph, used for episode check toggles. */
@Composable
fun ReelCheckCircle(
    checked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    upcoming: Boolean = false,
) {
    val c = Reel.colors
    val bg by animateColorAsState(if (checked) c.pri else Color.Transparent, tween(200), label = "checkBg")
    val fg = when {
        checked -> c.onPri
        upcoming -> c.pri
        else -> c.outline
    }
    val borderColor = if (upcoming) c.pri else c.outline
    val pop by animateFloatAsState(
        targetValue = if (checked) 1f else 0.86f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "checkPop",
    )
    Box(
        modifier = modifier
            .size(40.dp)
            .semantics {
                role = Role.Checkbox
                toggleableState = ToggleableState(checked)
            }
            .reelClickable(pressScale = 0.86f, shape = CircleShape, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer { scaleX = pop; scaleY = pop }
                .clip(CircleShape)
                .background(bg)
                .then(if (!checked) Modifier.border(1.5.dp, borderColor, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Icon(Icons.Outlined.Check, null, tint = fg, modifier = Modifier.size(13.dp))
            else if (upcoming) Box(Modifier.size(8.dp).clip(CircleShape).background(fg))
        }
    }
}

@Composable
fun ReelMeter(progress: Float, modifier: Modifier = Modifier, track: Color, fill: Color, height: Dp = 6.dp) {
    val shown by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(260),
        label = "meterFill",
    )
    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(track),
    ) {
        Box(
            Modifier
                .fillMaxWidth(shown)
                .height(height)
                .clip(RoundedCornerShape(height / 2))
                .background(fill)
        )
    }
}

@Composable
fun ReelSwitch(checked: Boolean, modifier: Modifier = Modifier, onCheckedChange: (Boolean) -> Unit) {
    val c = Reel.colors
    val track by animateColorAsState(if (checked) c.pri else c.s3, tween(200), label = "switchTrack")
    val knob by animateColorAsState(if (checked) c.onPri else c.outline, tween(200), label = "switchKnob")
    val pos by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow), label = "switchPos")
    val travel = with(LocalDensity.current) { (42.dp - 6.dp - 18.dp).toPx() }
    Box(
        modifier = modifier
            .size(width = 48.dp, height = 44.dp)
            .semantics {
                role = Role.Switch
                toggleableState = ToggleableState(checked)
            }
            .reelClickable(pressScale = 0.9f, shape = RoundedCornerShape(22.dp)) { onCheckedChange(!checked) },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 42.dp, height = 24.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(track)
                .padding(3.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .size(18.dp)
                    .graphicsLayer { translationX = pos * travel }
                    .clip(CircleShape)
                    .background(knob)
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Section head, top bar, rows, groups
// ---------------------------------------------------------------------------

@Composable
fun ReelSectionHead(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = Reel.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 8.dp)
            .then(
                if (onAction != null) {
                    Modifier.reelClickable(pressScale = 0.985f, role = Role.Button, onClick = onAction)
                } else Modifier
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            title,
            style = ReelType.display(21f),
            color = c.ink,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (onAction != null) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(c.s2),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = c.ink2,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
fun ReelTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backIcon: ImageVector = Icons.AutoMirrored.Outlined.ArrowBack,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val c = Reel.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (onBack != null) {
            ReelIconBtn(backIcon, onBack, style = IconBtnStyle.Plain, contentDescription = "Back")
        } else {
            Spacer(Modifier.width(8.dp))
        }
        ReelAutoTitle(
            text = title,
            maxSize = 32f,
            minSize = 15f,
            maxLines = 1,
            color = c.ink,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        actions()
    }
}

/** A settings-style row inside a [ReelGroup] or standalone. */
@Composable
fun ReelRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: ImageVector? = null,
    leadingBg: Color? = null,
    trailingText: String? = null,
    chevron: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = Reel.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.reelClickable(pressScale = 0.985f, onClick = onClick) else Modifier)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (leading != null) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(leadingBg ?: c.s2),
                contentAlignment = Alignment.Center,
            ) {
                Icon(leading, null, tint = if (leadingBg != null) c.ink else c.ink2, modifier = Modifier.size(17.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = ReelType.body(14f, FontWeight.W600),
                color = c.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = ReelType.body(11.5f),
                    color = c.ink2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailingText != null) {
            Text(trailingText, style = ReelType.body(11.5f), color = c.ink2, maxLines = 1)
        }
        trailing?.invoke()
        if (chevron) {
            Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                null,
                tint = c.ink2,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun ReelGroup(
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Reel.colors
    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null) {
            Text(
                title.uppercase(),
                style = ReelType.mono(10f, FontWeight.W500),
                color = c.ink2,
                modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 6.dp),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(ReelShapes.card)
                .background(c.surface)
                .padding(horizontal = 12.dp, vertical = 2.dp),
            content = content,
        )
    }
}

@Composable
fun ReelDivider(color: Color = Reel.colors.line) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(color))
}

/** A tonal input field: mono label above a value. */
@Composable
fun ReelField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    focused: Boolean = false,
    secret: Boolean = false,
    revealed: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: androidx.compose.ui.text.input.ImeAction = androidx.compose.ui.text.input.ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = Reel.colors
    val shape = ReelShapes.field
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = ReelType.body(14f, FontWeight.W600).copy(color = c.ink),
        cursorBrush = SolidColor(c.pri),
        visualTransformation = if (secret && !revealed) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(onAny = { onImeAction?.invoke() }),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.s2)
            .then(if (focused) Modifier.border(2.dp, c.pri, shape) else Modifier),
        decorationBox = { inner ->
            Column(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            ) {
                Text(label.uppercase(), style = ReelType.mono(9.5f, FontWeight.W500), color = c.ink2)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty()) {
                            Text(placeholder, style = ReelType.body(14f, FontWeight.W500), color = c.ink2.copy(alpha = 0.6f))
                        }
                        inner()
                    }
                    trailing?.invoke()
                }
            }
        },
    )
}

// ---------------------------------------------------------------------------
// Posters
// ---------------------------------------------------------------------------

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

@Composable
fun PosterArtwork(item: MediaItemEntity, modifier: Modifier = Modifier) {
    val url = item.customPosterUrl?.takeIf { it.isNotBlank() } ?: item.posterUrl
    if (!url.isNullOrBlank()) {
        val context = LocalPlatformContext.current
        val request = remember(url) {
            ImageRequest.Builder(context).data(url).crossfade(180).build()
        }
        AsyncImage(
            model = request,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        val c = Reel.colors
        Box(modifier = modifier.background(c.s3), contentAlignment = Alignment.Center) {
            Text(
                item.title.take(1).uppercase(),
                style = ReelType.display(34f),
                color = c.ink2
            )
        }
    }
}

@Composable
fun BackdropArtwork(item: MediaItemEntity, modifier: Modifier = Modifier) {
    val url = item.backdropUrl?.takeIf { it.isNotBlank() } ?: item.posterUrl
    if (!url.isNullOrBlank()) {
        val context = LocalPlatformContext.current
        val request = remember(url) {
            ImageRequest.Builder(context).data(url).crossfade(180).build()
        }
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        Box(modifier = modifier.background(Reel.colors.s3))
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
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
// Navigation bar
// ---------------------------------------------------------------------------

const val REEL_TAB_HOME = 0
const val REEL_TAB_LIBRARY = 1
const val REEL_TAB_CALENDAR = 2
const val REEL_TAB_EXPLORE = 3

private data class NavItem(val label: String, val icon: ImageVector)

private val navItems = listOf(
    NavItem("Home", Icons.Outlined.Home),
    NavItem("Library", Icons.Outlined.GridView),
    NavItem("Calendar", Icons.Outlined.CalendarMonth),
    NavItem("Explore", Icons.Outlined.Explore),
)

@Composable
fun ReelNavBar(
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Reel.colors
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(10.dp, shape)
                .clip(shape)
                .background(c.dock.copy(alpha = 1f))
                .border(1.dp, c.line, shape)
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            navItems.forEachIndexed { index, item ->
                val on = index == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .semantics { this.selected = on }
                        .reelClickable(pressScale = 0.92f, role = Role.Tab) { onSelect(index) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(48.dp)
                            .height(26.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(animateColorAsState(if (on) c.pc else Color.Transparent, tween(180), label = "navPill").value),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            item.icon,
                            contentDescription = null,
                            tint = if (on) c.onPc else c.ink2,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Text(
                        item.label,
                        style = ReelType.body(10f, FontWeight.W600),
                        color = if (on) c.ink else c.ink2,
                    )
                }
            }
        }
    }
}

@Composable
fun ReelNavRail(
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Reel.colors
    Column(
        modifier = modifier
            .width(76.dp)
            .background(c.dock)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        navItems.forEachIndexed { index, item ->
            val on = index == selected
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .semantics { this.selected = on }
                    .reelClickable(pressScale = 0.93f, role = Role.Tab) { onSelect(index) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(46.dp)
                        .height(27.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(animateColorAsState(if (on) c.pc else Color.Transparent, tween(180), label = "railPill").value),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        item.icon,
                        contentDescription = null,
                        tint = if (on) c.onPc else c.ink2,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Text(
                    item.label,
                    style = ReelType.body(10f, FontWeight.W600),
                    color = if (on) c.ink else c.ink2,
                )
            }
        }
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
) {
    val c = Reel.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(c.s2)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Outlined.Search, null, tint = c.ink2, modifier = Modifier.size(17.dp))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = ReelType.body(13f, FontWeight.W500).copy(color = c.ink),
            cursorBrush = SolidColor(c.pri),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box {
                    if (query.isEmpty()) Text(placeholder, style = ReelType.body(13f, FontWeight.W500), color = c.ink2)
                    inner()
                }
            },
        )
        trailing?.invoke()
    }
}

@Composable
fun ReelInlineText(text: String, modifier: Modifier = Modifier, style: TextStyle, color: Color = Reel.colors.ink) {
    Text(text, modifier = modifier, style = style, color = color)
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
fun ReelBackHeader(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    ReelTopBar(title = title, onBack = onBack, actions = actions)
}

@Composable
fun ReelCloseButton(onClick: () -> Unit) {
    ReelIconBtn(Icons.Outlined.Close, onClick, size = 32.dp, contentDescription = "Close")
}

/**
 * The phone top bar from the study: a mono kicker over a serif page title, actions on the right.
 */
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
            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 2.dp),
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
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ReelAutoTitle(text = title, maxSize = 23f, minSize = 13f, maxLines = 2, color = c.ink)
        Text(body, style = ReelType.body(13f), color = c.ink2)
        if (action != null) Box(Modifier.padding(top = 6.dp)) { action() }
    }
}
