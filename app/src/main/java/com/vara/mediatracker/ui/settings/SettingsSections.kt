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

/** Root overview: the same tonal cards and row vocabulary as the rest of Settings. */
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
    val presetName = ThemePresets.presets.getOrNull(preset)?.name
        ?: stringResource(R.string.presets_custom)
    val modeLabel = when (themeMode) {
        1 -> stringResource(R.string.theme_mode_dark)
        2 -> stringResource(R.string.theme_mode_light)
        else -> stringResource(R.string.theme_mode_auto)
    }
    val accent = ThemePresets.getPreset(preset).accentColor
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        M3ETonalCard(modifier = Modifier.fillMaxWidth(), onClick = onOpenAppearance) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsIconTile(icon = Icons.Outlined.Palette, tint = accent)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_appearance),
                        style = M3EType.rowTitle(),
                        color = M3EColor.text(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$presetName · $modeLabel",
                        style = M3EType.rowSupporting(),
                        color = M3EColor.textMuted(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .clip(M3EShape.chip())
                        .background(M3EColor.page())
                        .padding(5.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .background(accent, CircleShape)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Chevron()
            }
        }

        M3ETonalCard(modifier = Modifier.fillMaxWidth(), onClick = onOpenNotifications) {
            SettingsRow(
                icon = Icons.Outlined.Notifications,
                title = stringResource(R.string.settings_notifications),
                subtitle = notificationsMeta,
                iconTint = M3EColor.accent(),
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SettingsStatusPill(
                            text = notificationsTag,
                            tint = if (notificationsEnabled) M3EColor.positive() else M3EColor.textMuted()
                        )
                        Chevron()
                    }
                }
            )
        }

        M3ETonalCard(modifier = Modifier.fillMaxWidth(), onClick = onOpenCloudSync) {
            SettingsRow(
                icon = if (cloudConnected) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                title = stringResource(R.string.settings_cloud_sync),
                subtitle = cloudMeta,
                iconTint = if (cloudConnected) M3EColor.positive() else M3EColor.textMuted(),
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (cloudTag != null) {
                            SettingsStatusPill(text = cloudTag, tint = M3EColor.positive())
                        }
                        Chevron()
                    }
                }
            )
        }

        M3ETonalCard(modifier = Modifier.fillMaxWidth(), onClick = onOpenData) {
            SettingsRow(
                icon = Icons.Outlined.Save,
                title = stringResource(R.string.settings_data_backup),
                subtitle = stringResource(R.string.settings_data_summary),
                iconTint = M3EColor.warning(),
                trailing = { Chevron() }
            )
        }
    }
}

@Composable
private fun SettingsValuePill(text: String) {
    SettingsStatusPill(text = text, tint = M3EColor.accent())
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

@Composable
internal fun AppearanceSection(
    themeMode: Int,
    preset: Int,
    onThemeModeChanged: (Int) -> Unit,
    onPresetChanged: (Int) -> Unit
) {
    val accent = ThemePresets.getPreset(preset).accentColor
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        M3ETonalCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SettingsIconTile(
                        icon = Icons.Outlined.Palette,
                        tint = accent,
                        size = 36
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.settings_preview_live_sub),
                        style = M3EType.rowSupporting(),
                        color = M3EColor.textMuted(),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppearanceSwatch(
                        color = M3EColor.page(),
                        border = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.weight(1f)
                    )
                    AppearanceSwatch(
                        color = M3EColor.card(),
                        border = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.weight(1f),
                        accentDot = accent
                    )
                    AppearanceSwatch(
                        color = accent,
                        border = accent,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        SettingsSection(
            label = stringResource(R.string.settings_theme_mode),
            icon = Icons.Outlined.BrightnessAuto,
            tint = M3EColor.accent()
        ) {
            Column(modifier = Modifier.padding(M3ESpacing.cardGap)) {
                ThemeSegmented(selected = themeMode, onSelect = onThemeModeChanged)
            }
        }
        SettingsSection(
            label = stringResource(R.string.settings_palette),
            icon = Icons.Outlined.ColorLens,
            tint = accent
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                PaletteGrid(selected = preset, onSelect = onPresetChanged)
            }
        }
    }
}

@Composable
private fun AppearanceSwatch(
    color: Color,
    border: Color,
    modifier: Modifier = Modifier,
    accentDot: Color? = null
) {
    Surface(
        modifier = modifier.height(42.dp),
        shape = RoundedCornerShape(14.dp),
        color = color,
        border = BorderStroke(1.dp, border)
    ) {
        if (accentDot != null) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .background(accentDot, RoundedCornerShape(7.dp))
                )
                Spacer(Modifier.width(4.dp))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height(4.dp)
                            .background(M3EColor.textMuted().copy(alpha = 0.5f), RoundedCornerShape(2.dp))
                    )
                    Box(
                        modifier = Modifier
                            .width(12.dp)
                            .height(3.dp)
                            .background(M3EColor.textMuted().copy(alpha = 0.3f), RoundedCornerShape(2.dp))
                    )
                }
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
        M3ETonalCard(modifier = Modifier.fillMaxWidth()) {
            SettingsSwitchRow(
                icon = Icons.Outlined.Notifications,
                title = stringResource(R.string.settings_release_reminders),
                subtitle = stringResource(R.string.settings_release_reminders_sub),
                checked = notificationsEnabled,
                iconTint = M3EColor.accent(),
                onToggle = onNotificationsEnabled
            )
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

        SettingsSection(
                label = stringResource(R.string.settings_section_release_alerts),
                icon = Icons.Outlined.NotificationsActive,
                tint = M3EColor.accent()
            ) {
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

        SettingsSection(
                label = stringResource(R.string.settings_weekly_digest),
                icon = Icons.Outlined.CalendarMonth,
                tint = M3EColor.positive()
            ) {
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
        M3ETonalCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsRow(
                    icon = if (isCloudConnected) {
                        Icons.Outlined.CloudDone
                    } else {
                        Icons.Outlined.CloudOff
                    },
                    title = if (isCloudConnected) {
                        stringResource(R.string.settings_status_connected)
                    } else {
                        stringResource(R.string.settings_not_connected)
                    },
                    subtitle = statusSubtitle,
                    iconTint = if (isCloudConnected) M3EColor.positive() else M3EColor.textMuted(),
                    trailing = if (isCloudConnected) {
                        {
                            SettingsStatusPill(
                                text = stringResource(R.string.settings_sync_status_synced).uppercase(),
                                tint = M3EColor.positive()
                            )
                        }
                    } else {
                        null
                    }
                )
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

        SettingsSection(
                label = stringResource(R.string.settings_section_sync),
                icon = Icons.Outlined.CloudSync,
                tint = M3EColor.accent()
            ) {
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

        SettingsSection(
                label = stringResource(R.string.settings_maintenance),
                icon = Icons.Outlined.Build,
                tint = M3EColor.warning()
            ) {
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

        SettingsSection(
                label = stringResource(R.string.settings_keys),
                icon = Icons.Outlined.Key,
                tint = M3EColor.accent()
            ) {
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
    val selectedInk = M3EColor.onEmphasis()
    Surface(
        onClick = onClick,
        shape = M3EShape.chip(),
        color = if (selected) M3EColor.emphasis() else M3EColor.card(),
        border = BorderStroke(
            1.dp,
            if (selected) M3EColor.onEmphasis().copy(alpha = 0.28f)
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
        SettingsSection(
                label = stringResource(R.string.settings_backup_restore),
                icon = Icons.Outlined.Save,
                tint = M3EColor.accent()
            ) {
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
        SettingsSection(
                label = stringResource(R.string.nav_history),
                icon = Icons.Outlined.History,
                tint = M3EColor.positive()
            ) {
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
