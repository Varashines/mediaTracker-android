package com.vara.mediatracker.ui.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.R
import com.vara.mediatracker.data.model.ReminderOverrideEntity
import com.vara.mediatracker.data.sync.PlannedRelease
import com.vara.mediatracker.ui.m3e.*
import com.vara.mediatracker.ui.theme.LocalSemanticColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pause, snooze and skip for one title.
 *
 * The options are deliberately few: this is a "stop telling me about this" control, not a second
 * settings screen. Everything writes an override and replans globally, so a change takes effect
 * immediately rather than at the next sync.
 */
@Composable
internal fun ReminderSheet(
    isTv: Boolean,
    override: ReminderOverrideEntity?,
    nextRelease: PlannedRelease?,
    nowMillis: Long,
    onDismiss: () -> Unit,
    onPausedChange: (Boolean) -> Unit,
    onSnooze: (Int) -> Unit,
    onSkip: () -> Unit,
    onReset: () -> Unit
) {
    val paused = override?.paused == true
    val snoozedUntil = override?.snoozedUntilMillis?.takeIf { it > nowMillis }

    M3ESheet(onDismiss = onDismiss) {
            Text(
                stringResource(R.string.detail_reminders),
                style = M3EType.sectionTitle(),
                color = M3EColor.text()
            )
            Spacer(Modifier.height(M3ESpacing.tightGap))
            Text(
                if (isTv) {
                    stringResource(R.string.detail_new_episodes)
                } else {
                    stringResource(R.string.detail_release_day)
                },
                style = M3EType.rowSupporting(),
                color = M3EColor.textMuted()
            )
            Spacer(Modifier.height(M3ESpacing.cardGap))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.detail_remind_me), style = M3EType.rowTitle())
                    Text(
                        if (paused) {
                            stringResource(R.string.detail_reminders_paused_title)
                        } else {
                            stringResource(R.string.detail_reminders_are_on)
                        },
                        style = M3EType.rowSupporting(),
                        color = M3EColor.textMuted()
                    )
                }
                Switch(checked = !paused, onCheckedChange = onPausedChange)
            }

            if (snoozedUntil != null) {
                Spacer(Modifier.height(M3ESpacing.tightGap))
                Text(
                    stringResource(R.string.detail_snoozed_until, formatReminderDate(snoozedUntil)),
                    style = M3EType.rowSupporting(),
                    color = M3EColor.textMuted()
                )
            }

            if (nextRelease != null && !paused) {
                Spacer(Modifier.height(M3ESpacing.cardGap))
                Text(
                    stringResource(
                        R.string.detail_next_release,
                        nextRelease.subtitle,
                        nextRelease.key.substringAfterLast('@')
                    ),
                    style = M3EType.rowSupporting(),
                    color = M3EColor.textMuted()
                )
                Spacer(Modifier.height(M3ESpacing.tightGap))
                TextButton(onClick = { onSnooze(1) }) {
                    Text(stringResource(R.string.detail_snooze_day))
                }
                TextButton(onClick = { onSnooze(7) }) {
                    Text(stringResource(R.string.detail_snooze_week))
                }
                TextButton(onClick = onSkip) {
                    Text(stringResource(R.string.detail_skip_release))
                }
            } else if (!paused) {
                Spacer(Modifier.height(M3ESpacing.cardGap))
                Text(
                    stringResource(R.string.detail_no_upcoming),
                    style = M3EType.rowSupporting(),
                    color = M3EColor.textMuted()
                )
            }

            if (paused || snoozedUntil != null || override?.skippedReleaseKeys?.isNotEmpty() == true) {
                Spacer(Modifier.height(M3ESpacing.tightGap))
                TextButton(onClick = onReset) {
                    Text(stringResource(R.string.detail_remind_again))
                }
            }
    }
}

internal fun formatReminderDate(epochMillis: Long): String {
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "MdHm")
    return java.time.Instant.ofEpochMilli(epochMillis)
        .atZone(java.time.ZoneId.systemDefault())
        .format(java.time.format.DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
}

/** One popup for one decision: a row of chips, applied as it is chosen. */
@Composable
internal fun ChoicePicker(
    title: String,
    options: List<String>,
    selected: String,
    tintFor: @Composable (String) -> Color,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    /**
     * When set, the options are drawn as a grid of that many columns instead of wrapping chips.
     *
     * For a list of numbers. A chip has to carry its own meaning, so a season chip said "Season 10"
     * — and that is what made it too wide for a third of a dialog and too long to line up. With the
     * dialog titled "Season", a cell only needs the number, and a number is small enough to be a
     * cell in a table rather than a chip in a row.
     */
    columns: Int? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            // Capped and scrollable here rather than in one caller, so a list too long for the dialog
            // scrolls instead of being cut off — and so every picker has the same geometry. The
            // season list was showing up to season 22 and losing the rest, with nothing to say there
            // was more.
            Box(
                modifier = Modifier
                    .heightIn(max = 300.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                val pick: (String) -> Unit = {
                    onSelect(it)
                    // Choosing is the whole interaction. A Done button asks you to confirm a decision
                    // you made a moment ago and cannot have meant differently.
                    onDismiss()
                }
                if (columns != null) {
                    NumberGrid(options, selected, tintFor, pick, columns)
                } else {
                    ChoiceRow(options, selected, tintFor, pick)
                }
            }
        },
        // Empty on purpose: selecting closes it, and so does tapping outside.
        confirmButton = {}
    )
}

/**
 * Numbers as a table.
 *
 * Roomier than a chip row on purpose: a cell is a target you aim at, and a number you are hunting for
 * — season 24 of 31 — is found by position, so the position has to be legible. A larger figure in a
 * square cell with real air around it is a lookup; a row of small chips is a search.
 */
@Composable
internal fun NumberGrid(
    options: List<String>,
    selected: String,
    tintFor: @Composable (String) -> Color,
    onSelect: (String) -> Unit,
    columns: Int
) {
    Column(verticalArrangement = Arrangement.spacedBy(M3ESpacing.cardGap)) {
        options.chunked(columns).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(M3ESpacing.cardGap)
            ) {
                row.forEach { option ->
                    val isSelected = option.equals(selected, ignoreCase = true)
                    val tint = tintFor(option)
                    Surface(
                        onClick = { onSelect(option) },
                        shape = M3EShape.card(),
                        color = if (isSelected) tint.copy(alpha = 0.20f) else M3EColor.card(),
                        contentColor = if (isSelected) tint else M3EColor.text(),
                        border = if (isSelected) BorderStroke(2.dp, tint) else null,
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = option,
                                style = M3EType.rowTitleStrong()
                            )
                        }
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** The app's six tracking states, raw values — what sync and the Mac both read. */
internal val TrackingStatuses = listOf(
    "Wishlist", "Active", "Completed", "On Hold", "Dropped", "Re-watching"
)

/**
 * Which states the picker offers at a given progress, mirroring macOS's
 * `MediaItem.availableStates(for:progress:)`.
 *
 * A finished title can only be Completed or Re-watching; a started one cannot go back
 * to Wishlist; a fresh one can be anything.
 */
internal fun availableStatuses(progress: Double?): List<String> {
    val value = progress ?: 0.0
    return when {
        value >= 1.0 -> listOf("Completed", "Re-watching")
        value > 0.0 -> listOf("Active", "On Hold", "Dropped", "Re-watching", "Completed")
        else -> TrackingStatuses
    }
}

/**
 * A row of chips wrapping to as many lines as it needs.
 *
 * Each option carries its own tint, so a selected chip says what it means — a finished title reads
 * green, a dropped one red, a loved one the taste colour — rather than every selection looking
 * alike. That is Material's colour tactic: colour as information, not decoration.
 */
@Composable
internal fun ChoiceRow(
    options: List<String>,
    selected: String,
    tintFor: @Composable (String) -> Color,
    onSelect: (String) -> Unit
) {
    // Dynamic, with a floor.
    //
    // Fixed columns were wrong twice over: three of them made "Season 10" wider than its third of the
    // dialog, so it ellipsised, and the count that suits "1" does not suit "Re-watching". A `FlowRow`
    // sizes each chip to its own label and wraps where it runs out — dynamic, and nothing truncates.
    //
    // The floor is what keeps it from looking accidental. Without it, a list of one- and two-digit
    // seasons packs tight and a list with "Re-watching" in it goes ragged; with it, every chip is at
    // least a comfortable tap and the rows read as rows whatever the labels are.
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap),
        verticalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap)
    ) {
        options.forEach { option ->
            val isSelected = option.equals(selected, ignoreCase = true)
            val tint = tintFor(option)
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(option) },
                label = {
                    Text(
                        text = option,
                        style = M3EType.action(),
                        color = if (isSelected) tint else M3EColor.textMuted(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                },
                shape = M3EShape.chip(),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = Color.Transparent,
                    labelColor = M3EColor.textMuted(),
                    selectedContainerColor = tint.copy(alpha = 0.18f),
                    selectedLabelColor = tint,
                    selectedLeadingIconColor = tint
                ),
                modifier = Modifier.widthIn(min = 76.dp)
            )
        }
    }
}

/** Status colour by meaning: what the state *is*, not just that it is selected. */
@Composable
internal fun statusTint(state: String): Color = when {
    state.equals("Completed", true) -> M3EColor.positive()
    state.equals("Active", true) -> M3EColor.accent()
    state.equals("Re-watching", true) -> M3EColor.accent()
    state.equals("On Hold", true) -> M3EColor.warning()
    state.equals("Dropped", true) -> MaterialTheme.colorScheme.error
    else -> M3EColor.textMuted()
}

/** Taste colour, matching the reaction tones the real detail uses. */
@Composable
internal fun tasteTint(taste: String): Color {
    val semantic = LocalSemanticColors.current
    return when {
        taste.equals("Love", true) -> semantic.loved
        taste.equals("Like", true) -> semantic.liked
        taste.equals("Dislike", true) -> semantic.disliked
        else -> M3EColor.textMuted()
    }
}
