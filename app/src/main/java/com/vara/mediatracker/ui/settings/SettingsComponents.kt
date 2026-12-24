package com.vara.mediatracker.ui.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.R
import com.vara.mediatracker.ui.m3e.*
import com.vara.mediatracker.ui.theme.ThemePresets
import java.util.Locale

// ── The shape of the page ────────────────────────────────────────────────────────────────────────

/**
 * A section: a small label, then one container of rows.
 *
 * The label is outside the container so it belongs to the page rather than to the card, which is
 * what lets the card be a single continuous plane while the page still has headings.
 */
@Composable
internal fun SettingsSection(
    label: String,
    icon: ImageVector? = null,
    tint: Color = M3EColor.accent(),
    rows: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        M3ESectionHeader(
            title = label,
            icon = icon,
            tint = tint,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp)
        )
        Spacer(Modifier.height(M3ESpacing.tightGap))
        Surface(
            shape = M3EShape.card(),
            color = M3EColor.card(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(content = rows)
        }
    }
}

/** A tinted icon plate shared by rows, cards and overview entries. */
@Composable
internal fun SettingsIconTile(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Int = 40
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = 0.14f),
        modifier = modifier.size(size.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = readableTextColor(tint, M3EColor.card()),
                modifier = Modifier.size((size * 0.5f).dp)
            )
        }
    }
}

/** A small state label: ON, Synced, a selected region, a value. */
@Composable
internal fun SettingsStatusPill(
    text: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = M3EShape.chip(),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.28f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = readableTextColor(tint, M3EColor.card()),
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/**
 * The hairline between two rows.
 *
 * Full width rather than inset past the icon: the icon column is the row's, not the page's, and a
 * divider that starts halfway across reads as a different list. Low alpha, because a divider's job
 * is to separate two things, not to become a third.
 */
@Composable
internal fun SettingsDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    )
}

/** The chevron that says a row opens something. */
@Composable
internal fun Chevron() {
    Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = M3EColor.textMuted(),
        modifier = Modifier.size(20.dp)
    )
}

/**
 * One row: symbol, name, supporting line, and whatever the row does at the end of it.
 *
 * The trailing slot is the whole interaction model. A row with no trailing content and no `onClick`
 * is a statement; a row with a chevron opens something; a row with a value is a choice already
 * made. Nothing about the row changes shape depending on which it is, which is what makes the list
 * scannable.
 */
@Composable
internal fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    emphasise: Boolean = false,
    iconTint: Color? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .heightIn(min = M3ESpacing.rowMinHeight)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIconTile(
            icon = icon,
            tint = iconTint ?: if (emphasise) M3EColor.accent() else M3EColor.textMuted()
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = M3EType.rowTitle(),
                color = if (emphasise) M3EColor.accentText(background = M3EColor.card()) else M3EColor.text(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = M3EType.rowSupporting(),
                    color = M3EColor.textMuted(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (onClick != null) {
            Spacer(Modifier.width(M3ESpacing.tightGap))
            if (trailing != null) trailing() else Chevron()
        } else if (trailing != null) {
            Spacer(Modifier.width(M3ESpacing.tightGap))
            trailing()
        }
    }
}

/** A row whose whole control is a switch. */
@Composable
internal fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    iconTint: Color? = null,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // The label is part of the target: tapping "Films" flips Films. A switch is the one
            // control users aim at the row for, and asking them to hit 40dp when the row is 300 is
            // a needless test.
            .clickable(enabled = enabled) { onToggle(!checked) }
            .heightIn(min = M3ESpacing.rowMinHeight)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .alpha(if (enabled) 1f else 0.4f),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIconTile(
            icon = icon,
            tint = iconTint ?: M3EColor.textMuted()
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = M3EType.rowTitle(),
                color = M3EColor.text(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = M3EType.rowSupporting(),
                    color = M3EColor.textMuted(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(M3ESpacing.tightGap))
        Switch(
            checked = checked,
            onCheckedChange = if (enabled) onToggle else null,
            enabled = enabled
        )
    }
}

/** One option in a picker: a tick for the chosen one, a symbol for the rest. */
@Composable
internal fun ChoiceRow(
    label: String,
    selected: Boolean,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(M3EShape.chip())
            .clickable { onClick() }
            .heightIn(min = M3ESpacing.rowMinHeight)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // The slot is always reserved, so the labels line up whether or not an option has a symbol
        // of its own.
        Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            when {
                selected -> Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = M3EColor.accent(),
                    modifier = Modifier.size(20.dp)
                )
                icon != null -> Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = M3EColor.textMuted(),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.width(M3ESpacing.inlineGap))
        Text(
            text = label,
            style = M3EType.rowTitle(),
            color = if (selected) M3EColor.accentText(background = M3EColor.card()) else M3EColor.text(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** One option in a [ChoiceDialog], named rather than positional so the call sites read as lists. */
internal data class Choice(
    val value: Int,
    val label: String,
    val icon: ImageVector? = null
)

/**
 * A picker for a short list: the same rows as the page, in a dialog.
 *
 * `custom` is for the region list, whose options carry a code rather than an index — the shared
 * path is keyed by option value, and a region's value is a string.
 */
@Composable
internal fun ChoiceDialog(
    title: String,
    options: List<Choice>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
    custom: (@Composable ColumnScope.() -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (custom != null) {
                    custom()
                } else {
                    options.forEach { option ->
                        ChoiceRow(
                            label = option.label,
                            selected = selected == option.value,
                            icon = option.icon
                        ) { onSelect(option.value) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_done)) }
        }
    )
}

/**
 * Connection state as a symbol.
 *
 * A dot with a cloud rather than a word: the colour and the glyph already say it, and a header is
 * the one place a label is pure decoration — the screen reader still gets the sentence.
 */
@Composable
internal fun ConnectionMark(connected: Boolean) {
    Surface(
        shape = CircleShape,
        color = M3EColor.card(),
        modifier = Modifier.size(40.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
                imageVector = if (connected) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                contentDescription = if (connected) {
                    stringResource(R.string.settings_cloud_connected)
                } else {
                    stringResource(R.string.settings_standalone)
                },
                tint = if (connected) M3EColor.positive() else M3EColor.textMuted(),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * "Films" and "TV" as two Material 3 Expressive toggle buttons.
 *
 * The pair used to be two full switch rows with a sentence each, which is three lines of type to
 * say "these two kinds of release can notify you". A toggle carries the same state in a control you
 * can hit, and the pair reads as one choice rather than two settings that happen to sit together.
 */
@Composable
internal fun ChannelToggles(
    movies: Boolean,
    tv: Boolean,
    enabled: Boolean,
    onMovies: (Boolean) -> Unit,
    onTv: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = M3ESpacing.cardGap, vertical = M3ESpacing.tightGap),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        ToggleButton(
            checked = movies,
            onCheckedChange = onMovies,
            enabled = enabled,
            shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
            icon = { Icon(Icons.Outlined.Movie, contentDescription = null, modifier = Modifier.size(16.dp)) },
            content = { Text(stringResource(R.string.label_films), style = M3EType.action()) }
        )
        ToggleButton(
            checked = tv,
            onCheckedChange = onTv,
            enabled = enabled,
            shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
            icon = { Icon(Icons.Outlined.Tv, contentDescription = null, modifier = Modifier.size(16.dp)) },
            content = { Text(stringResource(R.string.label_tv), style = M3EType.action()) }
        )
    }
}

/**
 * Auto / Dark / Light as one connected control.
 *
 * A segmented button rather than three rows or a dialog: the options are mutually exclusive and
 * always visible, which is exactly what a segmented control means. It also gives the screen one
 * piece of Material 3 Expressive's shape language — the row reads as a single object with a moving
 * selection, not three independent buttons.
 */
@Composable
internal fun ThemeSegmented(selected: Int, onSelect: (Int) -> Unit) {
    val options = listOf(
        Triple(0, stringResource(R.string.theme_mode_auto), Icons.Outlined.BrightnessAuto),
        Triple(1, stringResource(R.string.theme_mode_dark), Icons.Outlined.DarkMode),
        Triple(2, stringResource(R.string.theme_mode_light), Icons.Outlined.LightMode)
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        options.forEachIndexed { index, (mode, label, icon) ->
            ToggleButton(
                checked = selected == mode,
                onCheckedChange = { if (it) onSelect(mode) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .semantics { role = Role.RadioButton },
                icon = {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                content = { Text(label, style = M3EType.action()) }
            )
        }
    }
}

/**
 * The six palettes as a strip of swatches, with the one in use named under it.
 *
 * A palette is a thing you look at, so it is shown rather than listed: six circles at a size you
 * can actually judge, the chosen one ringed and checked, and its name underneath.
 */
@Composable
internal fun PaletteStrip(selected: Int, onSelect: (Int) -> Unit) {
    val presets = ThemePresets.presets
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap)
        ) {
            presets.forEachIndexed { index, preset ->
                val isSelected = selected == index
                // The chosen swatch blooms from a circle into a Material cookie shape.
                val morphProgress = animateFloatAsState(
                    targetValue = if (isSelected) 1f else 0f,
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    label = "paletteMorph"
                )
                val swatchShape = rememberMorphShape(
                    from = MaterialShapes.Circle,
                    to = MaterialShapes.Cookie4Sided,
                    progress = morphProgress
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(1f)
                        .minimumInteractiveComponentSize()
                        // Clipped before the click, so the ripple follows the shape.
                        .clip(swatchShape)
                        // A colour swatch with no name is unreachable: TalkBack announced six
                        // anonymous boxes. Role plus selected state turns the row into a radio
                        // group of palettes, and the label says which palette it is.
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onSelect(index) }
                        )
                        .semantics { contentDescription = preset.name }
                        .background(preset.accentColor, swatchShape)
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) {
                                M3EColor.text()
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                            shape = swatchShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            // The radio button's selected state already announces this.
                            contentDescription = null,
                            // Contrast against the swatch, not the page.
                            tint = if (preset.accentColor.luminance() > 0.5f) Color.Black else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(M3ESpacing.tightGap))
        Text(
            text = presets.getOrNull(selected)?.name ?: stringResource(R.string.presets_custom),
            style = M3EType.rowTitle(),
            color = M3EColor.text(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** The six palettes as labelled swatches in a 2×3 grid; chosen one ringed and checked. */
@Composable
internal fun PaletteGrid(selected: Int, onSelect: (Int) -> Unit) {
    val presets = ThemePresets.presets
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        presets.chunked(3).forEachIndexed { rowIndex, rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEachIndexed { colIndex, preset ->
                    val index = rowIndex * 3 + colIndex
                    val isSelected = index == selected
                    val swatchShape = RoundedCornerShape(18.dp, 8.dp, 18.dp, 8.dp)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .then(
                                if (isSelected) {
                                    Modifier.background(M3EColor.emphasis())
                                } else {
                                    Modifier
                                }
                            )
                            .selectable(
                                selected = isSelected,
                                role = Role.RadioButton,
                                onClick = { onSelect(index) }
                            )
                            .semantics { contentDescription = preset.name }
                            .padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .clip(swatchShape)
                                .background(preset.accentColor)
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) {
                                        M3EColor.onEmphasis().copy(alpha = 0.75f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    shape = swatchShape
                                ),
                            contentAlignment = Alignment.TopEnd
                        ) {
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .padding(5.dp)
                                        .size(18.dp)
                                        .background(M3EColor.onEmphasis(), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = M3EColor.emphasis(),
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = preset.name,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) M3EColor.onEmphasis() else M3EColor.textMuted(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** One credential. Masked fields get a reveal, because a key is pasted as often as it is read. */
@Composable
internal fun CredentialField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    masked: Boolean = false
) {
    var revealed by rememberSaveable { mutableStateOf(false) }
    TextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        shape = TextFieldDefaults.roundedShape,
        colors = TextFieldDefaults.tonalColors(),
        visualTransformation = if (masked && !revealed) {
            PasswordVisualTransformation()
        } else {
            VisualTransformation.None
        },
        trailingIcon = if (masked) {
            {
                IconButton(onClick = { revealed = !revealed }) {
                    Icon(
                        imageVector = if (revealed) {
                            Icons.Outlined.VisibilityOff
                        } else {
                            Icons.Outlined.Visibility
                        },
                        contentDescription = if (revealed) {
                            stringResource(R.string.credential_hide, label)
                        } else {
                            stringResource(R.string.credential_show, label)
                        }
                    )
                }
            }
        } else {
            null
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = M3ESpacing.tightGap)
    )
}

/**
 * The M3 time picker, in a dialog.
 *
 * It was the platform `TimePickerDialog` — the one thing in this screen that was not Material at
 * all. The platform dialog is a 2014 widget: no theme, no shape, no relation to anything around it.
 */
@Composable
internal fun TimePickerPopup(
    title: String,
    initialSeconds: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = initialSeconds / 3600,
        initialMinute = (initialSeconds % 3600) / 60,
        // 12-hour, so the clock carries its own AM/PM selector. That is how a time is read on a
        // phone, and it is what the Mac's picker shows; 24-hour was the platform default leaking
        // through rather than a decision.
        is24Hour = false
    )
    // The expressive dialog has two faces — the dial and the keypad — and the toggle that swaps
    // them lives in the dialog's own header, next to the title.
    var displayMode by remember { mutableStateOf(TimePickerDisplayMode.Picker) }

    VibrantTimePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(state.hour * 3600 + state.minute * 60)
                    onDismiss()
                }
            ) { Text(stringResource(R.string.action_set), style = M3EType.action()) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), style = M3EType.action())
            }
        },
        modeToggleButton = {
            TimePickerDialogDefaults.DisplayModeToggle(
                // The toggle reports a tap, not a target mode; swapping here keeps the dialog the
                // only thing that knows there are exactly two faces.
                onDisplayModeChange = {
                    displayMode = if (displayMode == TimePickerDisplayMode.Input) {
                        TimePickerDisplayMode.Picker
                    } else {
                        TimePickerDisplayMode.Input
                    }
                },
                displayMode = displayMode
            )
        }
    ) {
        Text(
            text = title,
            style = M3EType.rowTitle(),
            fontWeight = FontWeight.SemiBold,
            color = M3EColor.text(),
            modifier = Modifier.padding(bottom = 8.dp)
        )
        when (displayMode) {
            TimePickerDisplayMode.Input -> TimeInput(state = state)
            else -> TimePicker(state = state)
        }
    }
}

/**
 * The Mac stores weekdays 1..7 starting at Sunday; this reads them in that order.
 *
 * The names come from the platform locale rather than a hardcoded English list, so a
 * non-English device sees its own weekday names.
 */
internal val WEEKDAY_NAMES: List<String>
    get() = java.time.DayOfWeek.entries
        .map { it.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault()) }
        .let { names -> listOf(names.last()) + names.dropLast(1) }

internal fun weekdayLabel(macWeekday: Int): String =
    WEEKDAY_NAMES.getOrElse(macWeekday - 1) { WEEKDAY_NAMES.first() }



internal fun clockLabel(seconds: Int): String {
    val time = java.time.LocalTime.of(seconds / 3600 % 24, (seconds % 3600) / 60)
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "hm")
    return time.format(java.time.format.DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
}
