package com.vara.mediatracker.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.BuildConfig
import com.vara.mediatracker.R
import com.vara.mediatracker.data.sync.CloudSyncManager
import com.vara.mediatracker.ui.m3e.*
import com.vara.mediatracker.ui.theme.ExpressiveShapes
import com.vara.mediatracker.ui.theme.ThemePresets

/** The header shared by Settings and each of its subpages: back circle, eyebrow, title. */
@Composable
internal fun SettingsHeader(
    eyebrow: String,
    title: String,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = M3ESpacing.pageVertical),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            onClick = onBack,
            shape = CircleShape,
            color = M3EColor.card(),
            contentColor = M3EColor.text(),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
            modifier = Modifier.minimumInteractiveComponentSize().size(42.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        Spacer(Modifier.width(M3ESpacing.tightGap))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = eyebrow.uppercase(),
                style = M3EType.groupLabel(),
                color = M3EColor.accentText(),
                maxLines = 1
            )
            Text(
                text = title,
                style = M3EType.denseScreenTitle(),
                color = M3EColor.text(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(M3ESpacing.tightGap))
            trailing()
        }
    }
}

/** Root overview: live Appearance card plus two bento status tiles and a wide Data card. */
@Composable
internal fun SettingsOverview(
    themeMode: Int,
    preset: Int,
    notificationsEnabled: Boolean,
    notificationsTag: String,
    notificationsMeta: String,
    cloudConnected: Boolean,
    cloudTag: String?,
    cloudMeta: String,
    onOpenAppearance: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenCloudSync: () -> Unit,
    onOpenData: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        AppearanceFeatureCard(
            themeMode = themeMode,
            preset = preset,
            onClick = onOpenAppearance
        )
        Spacer(Modifier.height(M3ESpacing.cardGap))
        Text(
            text = stringResource(R.string.settings_overview_at_a_glance).uppercase(),
            style = M3EType.groupLabel(),
            color = M3EColor.textMuted(),
            modifier = Modifier
                .padding(start = 4.dp)
                .padding(bottom = M3ESpacing.tightGap)
                .semantics { heading() }
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap)
        ) {
            SettingsBentoTile(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                icon = Icons.Outlined.Notifications,
                tint = M3EColor.accent(),
                title = stringResource(R.string.settings_notifications),
                meta = notificationsMeta,
                tag = notificationsTag,
                tagColor = if (notificationsEnabled) M3EColor.positive() else M3EColor.textMuted(),
                onClick = onOpenNotifications
            )
            SettingsBentoTile(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                icon = if (cloudConnected) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                tint = if (cloudConnected) M3EColor.positive() else M3EColor.textMuted(),
                title = stringResource(R.string.settings_cloud_sync),
                meta = cloudMeta,
                tag = cloudTag,
                tagColor = M3EColor.positive(),
                onClick = onOpenCloudSync
            )
        }
        Spacer(Modifier.height(M3ESpacing.tightGap))
        SettingsWideCard(
            icon = Icons.Outlined.Save,
            tint = M3EColor.warning(),
            title = stringResource(R.string.settings_data_backup),
            meta = stringResource(R.string.settings_data_summary),
            onClick = onOpenData
        )
    }
}

@Composable
private fun AppearanceFeatureCard(
    themeMode: Int,
    preset: Int,
    onClick: () -> Unit
) {
    val presetName = ThemePresets.presets.getOrNull(preset)?.name
        ?: stringResource(R.string.presets_custom)
    val modeLabel = when (themeMode) {
        1 -> stringResource(R.string.theme_mode_dark)
        2 -> stringResource(R.string.theme_mode_light)
        else -> stringResource(R.string.theme_mode_auto)
    }
    val accent = M3EColor.accent()
    Surface(
        onClick = onClick,
        shape = ExpressiveShapes.AsymCard,
        color = M3EColor.card(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            accent.copy(alpha = 0.16f),
                            M3EColor.positive().copy(alpha = 0.07f),
                            M3EColor.card()
                        )
                    )
                )
                .padding(horizontal = 14.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_appearance).uppercase(),
                    style = M3EType.groupLabel(),
                    color = M3EColor.accentText()
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "$presetName · $modeLabel",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = M3EColor.text(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.settings_mode_palette),
                    style = MaterialTheme.typography.bodySmall,
                    color = M3EColor.textMuted(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(10.dp))
            ThemePreviewTile(modifier = Modifier.width(108.dp).height(70.dp))
            Spacer(Modifier.width(8.dp))
            Chevron()
        }
    }
}

@Composable
private fun SettingsBentoTile(
    icon: ImageVector,
    tint: Color,
    title: String,
    meta: String,
    tag: String?,
    tagColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = M3EColor.card(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        shadowElevation = 2.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        listOf(
                            tint.copy(alpha = 0.14f),
                            Color.Transparent
                        )
                    )
                )
                .padding(13.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SettingsIconBlob(icon = icon, tint = tint, size = 38.dp)
                if (tag != null) {
                    SettingsMiniTag(text = tag, color = tagColor)
                }
            }
            Spacer(Modifier.height(11.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = M3EColor.text(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = M3EColor.textMuted(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Chevron()
            }
        }
    }
}

@Composable
private fun SettingsWideCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    meta: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = M3EColor.card(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            tint.copy(alpha = 0.13f),
                            Color.Transparent
                        )
                    )
                )
                .padding(horizontal = 12.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsIconBlob(icon = icon, tint = tint, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = M3EColor.text(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = M3EColor.textMuted(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(M3ESpacing.tightGap))
            Chevron()
        }
    }
}

@Composable
private fun SettingsIconBlob(
    icon: ImageVector,
    tint: Color,
    size: androidx.compose.ui.unit.Dp = 38.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .background(tint.copy(alpha = 0.14f), RoundedCornerShape(16.dp, 8.dp, 16.dp, 8.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size * 0.48f)
        )
    }
}

@Composable
private fun SettingsMiniTag(text: String, color: Color) {
    val textColor = readableTextColor(color, M3EColor.card())
    Surface(
        shape = M3EShape.chip(),
        color = color.copy(alpha = 0.13f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.24f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = textColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun SettingsValuePill(text: String) {
    Surface(
        shape = M3EShape.chip(),
        color = M3EColor.accent().copy(alpha = 0.13f),
        border = BorderStroke(1.dp, M3EColor.accent().copy(alpha = 0.24f))
    ) {
        Text(
            text = text,
            style = M3EType.action(),
            fontWeight = FontWeight.Bold,
            color = M3EColor.accentText(),
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun SettingsActionPill(
    text: String,
    tint: Color,
    running: Boolean = false,
    runningText: String = text
) {
    val textColor = readableTextColor(tint, M3EColor.card())
    Surface(
        shape = M3EShape.chip(),
        color = tint.copy(alpha = if (running) 0.08f else 0.13f),
        border = BorderStroke(1.dp, tint.copy(alpha = if (running) 0.18f else 0.26f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (running) {
                ContainedLoadingIndicator(
                    modifier = Modifier.size(15.dp),
                    containerColor = tint.copy(alpha = 0.16f),
                    indicatorColor = tint
                )
            }
            Text(
                text = if (running) runningText else text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = textColor,
                maxLines = 1
            )
        }
    }
}

/** A miniature live preview of page/card/accent colours. */
@Composable
private fun ThemePreviewTile(
    modifier: Modifier = Modifier,
    hero: Boolean = false
) {
    val shape = RoundedCornerShape(if (hero) 20.dp else 18.dp)
    val pad = if (hero) 14.dp else 8.dp
    Box(
        modifier = modifier
            .clip(shape)
            .background(M3EColor.page())
            .then(
                Modifier.background(
                    Brush.verticalGradient(
                        listOf(
                            M3EColor.positive().copy(alpha = 0.14f),
                            Color.Transparent
                        )
                    )
                )
            )
    ) {
        Surface(
            shape = shape,
            color = Color.Transparent,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.matchParentSize()
        ) {}
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(if (hero) 8.dp else 6.dp)
                        .background(M3EColor.positive(), CircleShape)
                )
                Spacer(Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .height(if (hero) 7.dp else 5.dp)
                        .width(if (hero) 96.dp else 42.dp)
                        .background(M3EColor.text().copy(alpha = 0.72f), CircleShape)
                )
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    listOf(M3EColor.positive(), M3EColor.accent(), M3EColor.warning()).forEach { c ->
                        Box(
                            modifier = Modifier
                                .size(if (hero) 11.dp else 9.dp)
                                .background(c, CircleShape)
                        )
                    }
                }
            }
            Spacer(Modifier.height(if (hero) 12.dp else 7.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (hero) 8.dp else 5.dp)
            ) {
                ThemePreviewCard(
                    modifier = Modifier
                        .weight(1f)
                        .height(if (hero) 62.dp else 36.dp),
                    accentLineWidth = if (hero) 42.dp else 24.dp,
                    lineHeight = if (hero) 7.dp else 5.dp,
                    subWidth = if (hero) 64.dp else 36.dp,
                    secondAccent = null
                )
                ThemePreviewCard(
                    modifier = Modifier
                        .weight(1f)
                        .height(if (hero) 62.dp else 36.dp),
                    accentLineWidth = if (hero) 24.dp else 16.dp,
                    lineHeight = if (hero) 7.dp else 5.dp,
                    subWidth = if (hero) 44.dp else 26.dp,
                    secondAccent = M3EColor.positive()
                )
            }
        }
    }
}

@Composable
private fun ThemePreviewCard(
    modifier: Modifier,
    accentLineWidth: androidx.compose.ui.unit.Dp,
    lineHeight: androidx.compose.ui.unit.Dp,
    subWidth: androidx.compose.ui.unit.Dp,
    secondAccent: Color?
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(if (lineHeight > 5.dp) 14.dp else 8.dp))
            .background(M3EColor.card())
            .padding(if (lineHeight > 5.dp) 9.dp else 5.dp)
    ) {
        Box(
            modifier = Modifier
                .width(accentLineWidth)
                .height(lineHeight)
                .background(secondAccent ?: M3EColor.accent(), CircleShape)
        )
        Spacer(Modifier.height(if (lineHeight > 5.dp) 7.dp else 4.dp))
        Box(
            modifier = Modifier
                .width(subWidth)
                .height(if (lineHeight > 5.dp) 6.dp else 4.dp)
                .background(M3EColor.textMuted().copy(alpha = 0.42f), CircleShape)
        )
    }
}

@Composable
internal fun AppearanceSection(
    themeMode: Int,
    preset: Int,
    onThemeModeChanged: (Int) -> Unit,
    onPresetChanged: (Int) -> Unit
) {
    val presetName = ThemePresets.presets.getOrNull(preset)?.name
        ?: stringResource(R.string.presets_custom)
    val modeLabel = when (themeMode) {
        1 -> stringResource(R.string.theme_mode_dark)
        2 -> stringResource(R.string.theme_mode_light)
        else -> stringResource(R.string.theme_mode_auto)
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            shape = ExpressiveShapes.AsymCard,
            color = M3EColor.card(),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            shadowElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                M3EColor.positive().copy(alpha = 0.15f),
                                M3EColor.accent().copy(alpha = 0.06f),
                                M3EColor.card()
                            )
                        )
                    )
                    .padding(14.dp)
            ) {
                ThemePreviewTile(
                    modifier = Modifier.fillMaxWidth().height(132.dp),
                    hero = true
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "$presetName · $modeLabel",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = M3EColor.text(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.settings_preview_live_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = M3EColor.textMuted(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(M3ESpacing.tightGap))
                    SettingsMiniTag(
                        text = stringResource(R.string.settings_preview_active_tag),
                        color = M3EColor.positive()
                    )
                }
            }
        }
        SettingsSection(label = stringResource(R.string.settings_theme_mode)) {
            Column(modifier = Modifier.padding(M3ESpacing.cardGap)) {
                ThemeSegmented(selected = themeMode, onSelect = onThemeModeChanged)
            }
        }
        SettingsSection(label = stringResource(R.string.settings_palette)) {
            Column(modifier = Modifier.padding(14.dp)) {
                PaletteGrid(selected = preset, onSelect = onPresetChanged)
            }
        }
    }
}

@Composable
internal fun NotificationsSection(
    notificationsEnabled: Boolean,
    notificationsMovies: Boolean,
    notificationsTv: Boolean,
    notificationsAllowed: Boolean,
    digestEnabled: Boolean,
    digestWeekday: Int,
    deliverySeconds: Int,
    digestTime: Int,
    onNotificationsEnabled: (Boolean) -> Unit,
    onAllowNotifications: () -> Unit,
    onMovies: (Boolean) -> Unit,
    onTv: (Boolean) -> Unit,
    onDigestEnabled: (Boolean) -> Unit,
    onPickWeekday: () -> Unit,
    onPickDeliveryTime: () -> Unit,
    onPickDigestTime: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            shape = ExpressiveShapes.AsymCard,
            color = M3EColor.card(),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            shadowElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                M3EColor.accent().copy(alpha = 0.16f),
                                M3EColor.card()
                            )
                        )
                    )
                    .padding(horizontal = M3ESpacing.cardGap, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .background(M3EColor.accent().copy(alpha = 0.16f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = null,
                        tint = M3EColor.accent(),
                        modifier = Modifier.size(23.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_release_reminders),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = M3EColor.text(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.settings_release_reminders_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = M3EColor.textMuted(),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(M3ESpacing.tightGap))
                Switch(
                    checked = notificationsEnabled,
                    onCheckedChange = onNotificationsEnabled
                )
            }
        }

        if (notificationsEnabled && !notificationsAllowed) {
            SettingsSection(
                label = stringResource(R.string.settings_notifications),
                rows = {
                    SettingsRow(
                        icon = Icons.Outlined.Notifications,
                        title = stringResource(R.string.settings_allow_notifications),
                        subtitle = stringResource(R.string.settings_allow_notifications_sub),
                        emphasise = true,
                        iconTint = M3EColor.accent(),
                        onClick = onAllowNotifications
                    )
                }
            )
        }

        SettingsSection(label = stringResource(R.string.settings_section_release_alerts)) {
            ChannelToggles(
                movies = notificationsEnabled && notificationsMovies,
                tv = notificationsEnabled && notificationsTv,
                enabled = notificationsEnabled,
                onMovies = onMovies,
                onTv = onTv
            )
            if (notificationsEnabled) {
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Schedule,
                    title = stringResource(R.string.settings_delivery_time),
                    iconTint = M3EColor.accent(),
                    onClick = onPickDeliveryTime,
                    trailing = { SettingsValuePill(clockLabel(deliverySeconds)) }
                )
            }
        }

        SettingsSection(label = stringResource(R.string.settings_weekly_digest)) {
            SettingsSwitchRow(
                icon = Icons.Outlined.CalendarMonth,
                title = stringResource(R.string.settings_weekly_digest),
                subtitle = stringResource(R.string.settings_weekly_digest_sub),
                checked = notificationsEnabled && digestEnabled,
                enabled = notificationsEnabled,
                iconTint = M3EColor.positive(),
                onToggle = onDigestEnabled
            )
            if (notificationsEnabled && digestEnabled) {
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.CalendarMonth,
                    title = stringResource(R.string.settings_digest_day),
                    iconTint = M3EColor.positive(),
                    onClick = onPickWeekday,
                    trailing = { SettingsValuePill(weekdayLabel(digestWeekday)) }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Schedule,
                    title = stringResource(R.string.settings_digest_time),
                    iconTint = M3EColor.positive(),
                    onClick = onPickDigestTime,
                    trailing = { SettingsValuePill(clockLabel(digestTime)) }
                )
            }
        }
    }
}

@Composable
internal fun CloudSyncSection(
    isCloudConnected: Boolean,
    isTmdbConnected: Boolean,
    lastSummary: CloudSyncManager.SyncSummary?,
    lastSyncedLabel: String,
    backgroundSync: Boolean,
    onBackgroundSync: (Boolean) -> Unit,
    supabaseUrl: String,
    supabaseAnonKey: String,
    syncKey: String,
    tmdbKey: String,
    onSupabaseUrl: (String) -> Unit,
    onSupabaseAnonKey: (String) -> Unit,
    onSyncKey: (String) -> Unit,
    onTmdbKey: (String) -> Unit,
    keysExpanded: Boolean,
    onToggleKeys: () -> Unit,
    providerRegion: String,
    regionExpanded: Boolean,
    onToggleRegion: () -> Unit,
    onSelectRegion: (String) -> Unit,
    onRefreshEpisodes: () -> Unit,
    onResync: () -> Unit,
    refreshingEpisodes: Boolean = false,
    resyncing: Boolean = false,
    keysSaved: Boolean = false
) {
    val keysSummary = when {
        isCloudConnected && isTmdbConnected -> stringResource(R.string.settings_keys_cloud_tmdb)
        isCloudConnected -> stringResource(R.string.settings_keys_cloud)
        isTmdbConnected -> stringResource(R.string.settings_keys_tmdb)
        else -> stringResource(R.string.settings_keys_none)
    }
    val regionLabel = if (providerRegion.isBlank()) {
        stringResource(R.string.settings_region_auto_short)
    } else {
        regionDisplayName(providerRegion)
    }
    val statusSubtitle = if (!isCloudConnected) {
        stringResource(R.string.settings_add_keys)
    } else {
        lastSummary?.let {
            stringResource(R.string.settings_sync_summary, it.outgoing, it.incoming)
        } ?: lastSyncedLabel
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Connection hero card
        Surface(
            shape = ExpressiveShapes.AsymCard,
            color = M3EColor.card(),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            shadowElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                (if (isCloudConnected) M3EColor.positive() else M3EColor.textMuted())
                                    .copy(alpha = 0.15f),
                                M3EColor.card()
                            )
                        )
                    )
            ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            (if (isCloudConnected) M3EColor.positive() else M3EColor.textMuted())
                                .copy(alpha = 0.15f),
                            RoundedCornerShape(24.dp, 12.dp, 24.dp, 12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isCloudConnected) {
                            Icons.Outlined.CloudDone
                        } else {
                            Icons.Outlined.CloudOff
                        },
                        contentDescription = null,
                        tint = if (isCloudConnected) M3EColor.positive() else M3EColor.textMuted(),
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isCloudConnected) {
                            stringResource(R.string.settings_status_connected)
                        } else {
                            stringResource(R.string.settings_not_connected)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = M3EColor.text(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = statusSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = M3EColor.textMuted(),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isCloudConnected) {
                    Spacer(Modifier.width(M3ESpacing.tightGap))
                    SettingsMiniTag(
                        text = stringResource(R.string.settings_sync_status_synced).uppercase(),
                        color = M3EColor.positive()
                    )
                }
            }
            if (refreshingEpisodes || resyncing) {
                LinearWavyProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .padding(bottom = 10.dp),
                    color = M3EColor.accent(),
                    trackColor = M3EColor.accent().copy(alpha = 0.18f)
                )
            }
            }
        }

        SettingsSection(label = stringResource(R.string.settings_section_sync)) {
            SettingsSwitchRow(
                icon = Icons.Outlined.CloudSync,
                title = stringResource(R.string.settings_background_sync),
                subtitle = if (backgroundSync) {
                    stringResource(R.string.settings_background_sync_on)
                } else {
                    stringResource(R.string.settings_background_sync_off)
                },
                checked = backgroundSync,
                iconTint = M3EColor.accent(),
                onToggle = onBackgroundSync
            )
        }

        SettingsSection(label = stringResource(R.string.settings_maintenance)) {
            SettingsRow(
                icon = Icons.Outlined.Refresh,
                title = stringResource(R.string.settings_refresh_episodes),
                subtitle = stringResource(R.string.settings_refresh_episodes_sub),
                iconTint = M3EColor.accent(),
                onClick = onRefreshEpisodes,
                trailing = {
                    SettingsActionPill(
                        text = stringResource(R.string.settings_action_refresh),
                        tint = M3EColor.accent(),
                        running = refreshingEpisodes,
                        runningText = stringResource(R.string.settings_refreshing_action)
                    )
                }
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.Sync,
                title = stringResource(R.string.settings_resync),
                subtitle = stringResource(R.string.settings_resync_sub),
                iconTint = M3EColor.warning(),
                onClick = onResync,
                trailing = {
                    SettingsActionPill(
                        text = stringResource(R.string.settings_action_resync),
                        tint = M3EColor.warning(),
                        running = resyncing,
                        runningText = stringResource(R.string.settings_resyncing_action)
                    )
                }
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.Public,
                title = stringResource(R.string.settings_discovery_region),
                subtitle = stringResource(R.string.settings_region_where),
                iconTint = M3EColor.positive(),
                onClick = onToggleRegion,
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SettingsValuePill(regionLabel)
                        Icon(
                            imageVector = Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = M3EColor.textMuted(),
                            modifier = Modifier
                                .size(18.dp)
                                .rotate(if (regionExpanded) 180f else 0f)
                        )
                    }
                }
            )
            AnimatedVisibility(
                visible = regionExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RegionChip(
                            label = stringResource(R.string.settings_region_auto),
                            selected = providerRegion.isBlank()
                        ) { onSelectRegion("") }
                        ProviderRegions.forEach { code ->
                            RegionChip(
                                label = regionDisplayName(code),
                                selected = providerRegion == code
                            ) { onSelectRegion(code) }
                        }
                    }
                }
            }
        }

        SettingsSection(label = stringResource(R.string.settings_keys)) {
            SettingsRow(
                icon = Icons.Outlined.Key,
                title = stringResource(R.string.settings_connection_keys),
                subtitle = keysSummary,
                iconTint = M3EColor.accent(),
                onClick = onToggleKeys,
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (keysSaved) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = M3EColor.positive(),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.settings_keys_saved),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = M3EColor.positive(),
                                maxLines = 1
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = M3EColor.textMuted(),
                            modifier = Modifier
                                .size(20.dp)
                                .rotate(if (keysExpanded) 180f else 0f)
                        )
                    }
                }
            )
            AnimatedVisibility(
                visible = keysExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .padding(top = 2.dp, bottom = 14.dp)
                    ) {
                        CredentialField(
                            label = stringResource(R.string.field_supabase_url),
                            value = supabaseUrl,
                            onValueChange = onSupabaseUrl
                        )
                        CredentialField(
                            label = stringResource(R.string.field_supabase_anon_key),
                            value = supabaseAnonKey,
                            onValueChange = onSupabaseAnonKey,
                            masked = true
                        )
                        CredentialField(
                            label = stringResource(R.string.field_sync_key),
                            value = syncKey,
                            onValueChange = onSyncKey,
                            masked = true
                        )
                        CredentialField(
                            label = stringResource(R.string.field_tmdb_key),
                            value = tmdbKey,
                            onValueChange = onTmdbKey,
                            masked = true
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.settings_keys_inline_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = M3EColor.textMuted()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RegionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val selectedInk = readableTextColor(M3EColor.warning(), M3EColor.card())
    Surface(
        onClick = onClick,
        shape = M3EShape.chip(),
        color = if (selected) M3EColor.warning().copy(alpha = 0.14f) else M3EColor.card(),
        border = BorderStroke(
            1.dp,
            if (selected) M3EColor.warning().copy(alpha = 0.34f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) selectedInk else M3EColor.textMuted(),
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
internal fun DataSection(
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportCsv: () -> Unit,
    onOpenHistory: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        SettingsSection(label = stringResource(R.string.settings_backup_restore)) {
            SettingsRow(
                icon = Icons.Outlined.Save,
                title = stringResource(R.string.settings_export_library),
                subtitle = stringResource(R.string.settings_export_library_sub),
                iconTint = M3EColor.accent(),
                onClick = onExportBackup
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.UploadFile,
                title = stringResource(R.string.settings_import_backup),
                subtitle = stringResource(R.string.settings_import_backup_sub),
                iconTint = M3EColor.warning(),
                onClick = onImportBackup
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.TableChart,
                title = stringResource(R.string.settings_csv),
                subtitle = stringResource(R.string.settings_csv_sub),
                iconTint = M3EColor.positive(),
                onClick = onExportCsv
            )
        }
        SettingsSection(label = stringResource(R.string.nav_history)) {
            SettingsRow(
                icon = Icons.Outlined.History,
                title = stringResource(R.string.nav_history),
                subtitle = stringResource(R.string.settings_history_sub),
                iconTint = M3EColor.positive(),
                onClick = onOpenHistory
            )
        }
    }
}

@Composable
internal fun SettingsFooter(presetName: String) {
    Text(
        text = stringResource(R.string.settings_footer_version, BuildConfig.VERSION_NAME, presetName),
        style = M3EType.rowSupporting(),
        color = M3EColor.textMuted(),
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = M3ESpacing.tightGap)
    )
}
