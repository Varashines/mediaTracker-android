package com.vara.mediatracker.ui.reel

import com.vara.mediatracker.ui.common.rememberHaptics
import androidx.compose.foundation.background
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.BasicSecureTextField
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
import androidx.compose.ui.semantics.contentDescription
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
    val motionEnabled = LocalReelMotionEnabled.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressScale else 1f,
        animationSpec = if (motionEnabled) {
            spring<Float>(dampingRatio = 0.52f, stiffness = Spring.StiffnessMediumLow)
        } else {
            snap<Float>()
        },
        label = "reelPressScale",
    )
    val tint = Reel.colors.ink
    val overlay by animateFloatAsState(
        targetValue = if (pressed && enabled) 1f else 0f,
        animationSpec = if (motionEnabled) tween<Float>(durationMillis = if (pressed) 80 else 180) else snap<Float>(),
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
        Text(text, style = ReelType.meta(), color = foreground, maxLines = 1)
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
    background: Color? = null,
    foreground: Color? = null,
    shape: Shape? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = Reel.colors
    val haptics = rememberHaptics()
    val visualShape = shape ?: if (small) RoundedCornerShape(9.dp) else ReelShapes.chip
    val bg = background ?: if (selected) c.pc else c.s2
    val fg = foreground ?: if (selected) c.onPc else c.ink
    Box(
        modifier = modifier
            .then(if (onClick != null) Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp) else Modifier)
            .semantics { this.selected = selected }
            .then(
                if (onClick != null) {
                    Modifier.reelClickable(pressScale = 0.94f, role = Role.Button) {
                        haptics.tap()
                        onClick()
                    }
                } else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .height(if (small) 26.dp else 31.dp)
                .clip(visualShape)
                .background(bg)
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
            trailing?.invoke()
        }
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
    val haptics = rememberHaptics()
    Row(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(c.s2)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { index, label ->
            val on = index == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(
                        animateColorAsState(
                            targetValue = when {
                                !on -> Color.Transparent
                                primary -> c.pri
                                else -> c.surface
                            },
                            animationSpec = if (LocalReelMotionEnabled.current) {
                                tween(ReelMotion.QUICK)
                            } else {
                                snap()
                            },
                            label = "segmentedBg",
                        ).value
                    )
                    .semantics { this.selected = on }
                    .reelClickable(pressScale = 0.95f, role = Role.Tab) { haptics.tap(); onSelect(index) },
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
    val haptics = rememberHaptics()
    Row(
        modifier = modifier
            .height(44.dp)
            .clip(shape)
            .background(bg)
            .then(
                if (style == ReelButtonStyle.Outline) {
                    Modifier.border(1.5.dp, c.outline.copy(alpha = if (enabled) 1f else 0.45f), shape)
                } else Modifier
            )
            .reelClickable(
                enabled = enabled,
                pressScale = if (small) 0.94f else 0.965f,
                role = Role.Button,
            ) {
                haptics.tap()
                onClick()
            }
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
    val haptics = rememberHaptics()
    Box(
        modifier = modifier
            .size(hit)
            .reelClickable(pressScale = 0.86f, shape = CircleShape, role = Role.Button) {
                haptics.tap()
                onClick()
            },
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
    val bg by animateColorAsState(if (checked) c.pri else Color.Transparent, tween(ReelMotion.SHORT), label = "checkBg")
    val fg = when {
        checked -> c.onPri
        upcoming -> c.pri
        else -> c.outline
    }
    val borderColor = if (upcoming) c.pri else c.outline
    val motionEnabled = LocalReelMotionEnabled.current
    val pop by animateFloatAsState(
        targetValue = if (checked) 1f else 0.86f,
        animationSpec = if (motionEnabled) {
            spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium)
        } else {
            snap()
        },
        label = "checkPop",
    )
    val haptics = rememberHaptics()
    Box(
        modifier = modifier
            .size(44.dp)
            .semantics {
                role = Role.Checkbox
                toggleableState = ToggleableState(checked)
            }
            .reelClickable(pressScale = 0.86f, shape = CircleShape) {
                haptics.tap()
                onClick()
            },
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
        animationSpec = if (LocalReelMotionEnabled.current) tween<Float>(ReelMotion.PANEL) else snap<Float>(),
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
    val haptics = rememberHaptics()
    val motionEnabled = LocalReelMotionEnabled.current
    val colorSpec = if (motionEnabled) tween<Color>(ReelMotion.SHORT) else snap<Color>()
    val track by animateColorAsState(if (checked) c.pri else c.s3, colorSpec, label = "switchTrack")
    val knob by animateColorAsState(if (checked) c.onPri else c.outline, colorSpec, label = "switchKnob")
    val pos by animateFloatAsState(
        if (checked) 1f else 0f,
        if (motionEnabled) spring<Float>(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow) else snap<Float>(),
        label = "switchPos",
    )
    val travel = with(LocalDensity.current) { (42.dp - 6.dp - 18.dp).toPx() }
    Box(
        modifier = modifier
            .size(width = 48.dp, height = 44.dp)
            .semantics {
                role = Role.Switch
                toggleableState = ToggleableState(checked)
            }
            .reelClickable(pressScale = 0.9f, shape = RoundedCornerShape(22.dp)) { haptics.toggle(); onCheckedChange(!checked) },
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
    val actionText = actionLabel ?: "See all"
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 8.dp)
            .then(
                if (onAction != null) {
                    Modifier
                        .semantics(mergeDescendants = true) {
                            contentDescription = "$title, $actionText"
                        }
                        .reelClickable(pressScale = 0.985f, role = Role.Button, onClick = onAction)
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
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(c.s2)
                    .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    actionText,
                    style = ReelType.body(11.5f, FontWeight.W600),
                    color = c.ink,
                    maxLines = 1,
                )
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = c.ink2,
                    modifier = Modifier.size(15.dp),
                )
            }
        } else if (actionLabel != null) {
            Text(
                actionLabel,
                style = ReelType.meta(FontWeight.W600),
                color = c.ink2,
                maxLines = 1,
            )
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
            .padding(start = ReelSpacing.page, end = 8.dp, top = 4.dp, bottom = 2.dp),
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
            maxSize = 28f,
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
    val haptics = rememberHaptics()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.reelClickable(pressScale = 0.985f) {
                        haptics.tap()
                        onClick()
                    }
                } else Modifier,
            )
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
                style = ReelType.meta(FontWeight.W500),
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
    val textState = rememberTextFieldState(value)
    LaunchedEffect(value) {
        if (textState.text.toString() != value) textState.setTextAndPlaceCursorAtEnd(value)
    }
    LaunchedEffect(textState) {
        snapshotFlow { textState.text.toString() }.collect { next ->
            if (next != value) onValueChange(next)
        }
    }
    val fieldModifier = modifier
        .fillMaxWidth()
        .clip(shape)
        .background(c.s2)
        .then(if (focused) Modifier.border(2.dp, c.pri, shape) else Modifier)
    val decorator = TextFieldDecorator { inner ->
        Column(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
        ) {
            Text(label.uppercase(), style = ReelType.micro(FontWeight.W500), color = c.ink2)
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
    }
    if (secret) {
        BasicSecureTextField(
            state = textState,
            modifier = fieldModifier,
            textStyle = ReelType.body(14f, FontWeight.W600).copy(color = c.ink),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
            onKeyboardAction = { onImeAction?.invoke() },
            cursorBrush = SolidColor(c.pri),
            textObfuscationMode = if (revealed) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
            decorator = decorator,
        )
    } else {
        BasicTextField(
            state = textState,
            modifier = fieldModifier,
            textStyle = ReelType.body(14f, FontWeight.W600).copy(color = c.ink),
            cursorBrush = SolidColor(c.pri),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
            onKeyboardAction = { onImeAction?.invoke() },
            lineLimits = TextFieldLineLimits.SingleLine,
            decorator = decorator,
        )
    }
}

// ---------------------------------------------------------------------------
// Posters
// ---------------------------------------------------------------------------

/** Width of the expanded-layout navigation rail; shared with the status-bar backdrop in ReelRoot. */
val REEL_NAV_RAIL_WIDTH = 76.dp

/** Root modifier for a full-screen Reel surface: page colour, edge-to-edge insets. */
@Composable
fun Modifier.reelScreen(): Modifier =
    this.fillMaxSize().background(Reel.colors.bg).statusBarsPadding()

/**
 * Full-size hit blocker for an overlay. Place it as a sibling BEHIND the overlay content (never
 * as a parent wrapper): it catches touches on empty space so they cannot reach the still-composed
 * screen underneath, while the content's LazyColumns own their scroll gestures uninterrupted.
 */
fun Modifier.reelBlockTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
}
