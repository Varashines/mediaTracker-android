package com.vara.mediatracker.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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

/** Root overview: the featured Appearance card with the live palette swatches. */
@Composable
internal fun SettingsOverview(
    themeMode: Int,
    preset: Int,
    notificationsSummary: String,
    cloudSummary: String,
    cloudConnected: Boolean,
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
            text = stringResource(R.string.settings_overview_library).uppercase(),
            style = M3EType.groupLabel(),
            color = M3EColor.textMuted(),
            modifier = Modifier
                .padding(start = 4.dp)
                .padding(bottom = M3ESpacing.tightGap)
                .semantics { heading() }
        )
        Column(verticalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap)) {
            SettingsCategoryCard(
                icon = Icons.Outlined.Notifications,
                tint = M3EColor.accent(),
                title = stringResource(R.string.settings_notifications),
                meta = notificationsSummary,
                onClick = onOpenNotifications
            )
            SettingsCategoryCard(
                icon = if (cloudConnected) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                tint = if (cloudConnected) M3EColor.positive() else M3EColor.textMuted(),
                title = stringResource(R.string.settings_cloud_sync),
                meta = cloudSummary,
                status = if (cloudConnected) {
                    stringResource(R.string.settings_sync_status_synced)
                } else {
                    null
                },
                onClick = onOpenCloudSync
            )
            SettingsCategoryCard(
                icon = Icons.Outlined.Save,
                tint = M3EColor.warning(),
                title = stringResource(R.string.settings_data_backup),
                meta = stringResource(R.string.settings_data_summary),
                onClick = onOpenData
            )
        }
    }
}

@Composable
private fun AppearanceFeatureCard(
    themeMode: Int,
    preset: Int,
    onClick: () -> Unit
) {
    val presets = ThemePresets.presets
    val presetName = presets.getOrNull(preset)?.name ?: stringResource(R.string.presets_custom)
    val modeLabel = when (themeMode) {
        1 -> stringResource(R.string.theme_mode_dark)
        2 -> stringResource(R.string.theme_mode_light)
        else -> stringResource(R.string.theme_mode_auto)
    }
    val accent = M3EColor.accent()
    val shape = ExpressiveShapes.AsymCard
    Surface(
        onClick = onClick,
        shape = shape,
        color = M3EColor.card(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            accent.copy(alpha = 0.20f),
                            M3EColor.positive().copy(alpha = 0.08f),
                            M3EColor.card()
                        )
                    )
                )
                .padding(horizontal = M3ESpacing.cardGap, vertical = M3ESpacing.cardGap),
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
            Spacer(Modifier.width(M3ESpacing.tightGap))
            Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
                val offsets = listOf(-1, 1, 2)
                offsets.forEachIndexed { index, delta ->
                    val swatchPreset = presets.getOrNull(((preset + delta) % presets.size + presets.size) % presets.size)
                    val swatchColor = swatchPreset?.accentColor ?: M3EColor.accent()
                    Box(
                        modifier = Modifier
                            .size(if (index == 1) 42.dp else 34.dp)
                            .rotate(if (index == 0) -12f else if (index == 1) 4f else -3f)
                            .clip(RoundedCornerShape(38f))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        swatchColor.copy(alpha = 0.95f),
                                        swatchColor.copy(alpha = 0.55f)
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (index == 1) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .background(M3EColor.card(), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = swatchColor,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.width(M3ESpacing.tightGap))
            Chevron()
        }
    }
}

@Composable
private fun SettingsCategoryCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    meta: String,
    onClick: () -> Unit,
    status: String? = null
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = M3EColor.card(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(tint.copy(alpha = 0.14f), RoundedCornerShape(16.dp, 8.dp, 16.dp, 8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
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
            if (status != null) {
                Spacer(Modifier.width(M3ESpacing.tightGap))
                Surface(
                    shape = M3EShape.chip(),
                    color = M3EColor.positive().copy(alpha = 0.13f),
                    contentColor = M3EColor.positive()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .background(M3EColor.positive(), CircleShape)
                        )
                        Text(
                            text = status,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                }
            }
            Spacer(Modifier.width(M3ESpacing.tightGap))
            Chevron()
        }
    }
}

/** A small rounded value pill, used for the selected time/weekday at the end of a row. */
@Composable
private fun SettingsValuePill(text: String) {
    Surface(
        shape = M3EShape.chip(),
        color = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Text(
            text = text,
            style = M3EType.action(),
            color = M3EColor.text(),
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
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
    SettingsSection(
        label = stringResource(R.string.settings_appearance),
        rows = {
            // The theme and the palette are the two things this screen exists to change, so
            // they are the controls themselves rather than rows that open another surface.
            // A choice you can see and tap beats a choice you have to open, and it removes
            // two dialogs from the screen's vocabulary.
            Column(modifier = Modifier.padding(M3ESpacing.cardGap)) {
                ThemeSegmented(
                    selected = themeMode,
                    onSelect = onThemeModeChanged
                )
                Spacer(Modifier.height(M3ESpacing.cardGap))
                PaletteStrip(
                    selected = preset,
                    onSelect = onPresetChanged
                )
            }
        }
    )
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
    Column(modifier = Modifier.fillMaxWidth()) {
        // The master switch gets its own expressive card: it controls everything below it.
        Surface(
            shape = ExpressiveShapes.AsymCard,
            color = M3EColor.card(),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                M3EColor.accent().copy(alpha = 0.12f),
                                M3EColor.card()
                            )
                        )
                    )
                    .padding(horizontal = M3ESpacing.cardGap, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .background(M3EColor.accent().copy(alpha = 0.15f), CircleShape),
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
                        style = MaterialTheme.typography.titleSmall,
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
            Spacer(Modifier.height(M3ESpacing.tightGap))
            SettingsSection(
                label = stringResource(R.string.settings_notifications),
                rows = {
                    SettingsRow(
                        icon = Icons.Outlined.Notifications,
                        title = stringResource(R.string.settings_allow_notifications),
                        subtitle = stringResource(R.string.settings_allow_notifications_sub),
                        emphasise = true,
                        onClick = onAllowNotifications
                    )
                }
            )
        }

        Spacer(Modifier.height(M3ESpacing.tightGap))
        SettingsSection(
            label = stringResource(R.string.settings_notify_about),
            rows = {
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
                        onClick = onPickDeliveryTime,
                        trailing = { SettingsValuePill(clockLabel(deliverySeconds)) }
                    )
                }
            }
        )

        Spacer(Modifier.height(M3ESpacing.tightGap))
        SettingsSection(
            label = stringResource(R.string.settings_weekly_digest),
            rows = {
                SettingsSwitchRow(
                    icon = Icons.Outlined.Schedule,
                    title = stringResource(R.string.settings_weekly_digest),
                    subtitle = stringResource(R.string.settings_weekly_digest_sub),
                    checked = notificationsEnabled && digestEnabled,
                    enabled = notificationsEnabled,
                    onToggle = onDigestEnabled
                )
                if (notificationsEnabled && digestEnabled) {
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Outlined.CalendarMonth,
                        title = stringResource(R.string.settings_digest_day),
                        onClick = onPickWeekday,
                        trailing = { SettingsValuePill(weekdayLabel(digestWeekday)) }
                    )
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Outlined.Schedule,
                        title = stringResource(R.string.settings_digest_time),
                        onClick = onPickDigestTime,
                        trailing = { SettingsValuePill(clockLabel(digestTime)) }
                    )
                }
            }
        )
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
    onOpenKeys: () -> Unit,
    onOpenMaintenance: () -> Unit
) {
    SettingsSection(
        label = stringResource(R.string.settings_cloud_sync),
        rows = {
            // Sync itself lives on Home, where the library it acts on is. What stays here
            // is the state: the last result, and whether this device is connected at all.
            SettingsRow(
                icon = if (isCloudConnected) {
                    Icons.Outlined.CloudSync
                } else {
                    Icons.Outlined.CloudOff
                },
                title = if (isCloudConnected) {
                    stringResource(R.string.settings_last_sync)
                } else {
                    stringResource(R.string.settings_not_connected)
                },
                subtitle = if (!isCloudConnected) {
                    stringResource(R.string.settings_add_keys)
                } else {
                    lastSummary?.let {
                        stringResource(R.string.settings_sync_summary, it.outgoing, it.incoming)
                    } ?: lastSyncedLabel
                }
            )
            SettingsDivider()
            SettingsSwitchRow(
                icon = Icons.Outlined.Schedule,
                title = stringResource(R.string.settings_background_sync),
                subtitle = if (backgroundSync) {
                    stringResource(R.string.settings_background_sync_on)
                } else {
                    stringResource(R.string.settings_background_sync_off)
                },
                checked = backgroundSync,
                onToggle = onBackgroundSync
            )
            SettingsDivider()
            // Four fields behind one key: they are set once and never read, so they get a
            // row rather than a page of their own.
            SettingsRow(
                icon = Icons.Outlined.Key,
                title = stringResource(R.string.settings_keys),
                subtitle = when {
                    isCloudConnected && isTmdbConnected -> stringResource(R.string.settings_keys_cloud_tmdb)
                    isCloudConnected -> stringResource(R.string.settings_keys_cloud)
                    isTmdbConnected -> stringResource(R.string.settings_keys_tmdb)
                    else -> stringResource(R.string.settings_keys_none)
                },
                onClick = onOpenKeys
            )
            SettingsDivider()
            // Diagnostics, not decisions: pulling everything again or re-fetching episode
            // data is something you do when something is wrong, so it lives one level down
            // rather than taking two of the four rows on the everyday screen.
            SettingsRow(
                icon = Icons.Outlined.Tune,
                title = stringResource(R.string.settings_maintenance),
                subtitle = stringResource(R.string.settings_maintenance_sub),
                onClick = onOpenMaintenance
            )
        }
    )
}

@Composable
internal fun DataSection(
    onOpenBackup: () -> Unit,
    onExportCsv: () -> Unit,
    onOpenHistory: () -> Unit
) {
    SettingsSection(
        label = stringResource(R.string.settings_data),
        rows = {
            // Cloud sync restores a library only while another device still holds it. This
            // is the copy that survives an uninstall, a lost phone, or a bad sync.
            SettingsRow(
                icon = Icons.Outlined.Save,
                title = stringResource(R.string.settings_backup),
                subtitle = stringResource(R.string.settings_backup_sub),
                onClick = onOpenBackup
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.TableChart,
                title = stringResource(R.string.settings_csv),
                subtitle = stringResource(R.string.settings_csv_sub),
                onClick = onExportCsv
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.History,
                title = stringResource(R.string.nav_history),
                subtitle = stringResource(R.string.settings_history_sub),
                onClick = onOpenHistory
            )
        }
    )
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

@Composable
internal fun SettingsVersionPill() {
    Surface(
        shape = M3EShape.chip(),
        color = M3EColor.card()
    ) {
        Text(
            text = "v${BuildConfig.VERSION_NAME}",
            style = M3EType.groupLabel(),
            color = M3EColor.textMuted(),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}
