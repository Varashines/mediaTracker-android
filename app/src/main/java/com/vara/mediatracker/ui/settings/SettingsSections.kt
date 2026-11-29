package com.vara.mediatracker.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.data.sync.CloudSyncManager
import com.vara.mediatracker.ui.m3e.*


@Composable
internal fun SettingsHeader(
    isCloudConnected: Boolean,
    onBack: () -> Unit
) {
    Spacer(Modifier.height(M3ESpacing.pageVertical))

    // A plain way out, then the title. The arrow sits where it does on every other Android
    // screen, and it goes where the system back gesture goes: the section that opened
    // Settings, or Home when it was opened from elsewhere.
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = {
                onBack()
            },
            // Pulled left by its own touch padding, so the glyph — not the 48dp box — lines
            // up with the page margin above the title and with the cards below it.
            modifier = Modifier.offset(x = (-12).dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = M3EColor.text()
            )
        }
        Spacer(Modifier.weight(1f))
        ConnectionMark(connected = isCloudConnected)
    }
    Spacer(Modifier.height(M3ESpacing.tightGap))
    Text(
        text = "Settings",
        style = M3EType.denseScreenTitle(),
        color = M3EColor.text(),
        modifier = Modifier.semantics { heading() }
    )
}

@Composable
internal fun AppearanceSection(
    themeMode: Int,
    preset: Int,
    onThemeModeChanged: (Int) -> Unit,
    onPresetChanged: (Int) -> Unit
) {
    SettingsSection(
        label = "Appearance",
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
    SettingsSection(
        label = "Notifications",
        rows = {
            SettingsSwitchRow(
                icon = Icons.Outlined.Notifications,
                title = "Release reminders",
                subtitle = "Something on your list is out today",
                checked = notificationsEnabled,
                onToggle = onNotificationsEnabled
            )

            // The permission is asked for from the row it affects, and only while that row
            // is on and Android has not already granted it.
            if (notificationsEnabled && !notificationsAllowed) {
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Notifications,
                    title = "Allow notifications",
                    subtitle = "Android needs your permission",
                    emphasise = true,
                    onClick = onAllowNotifications
                )
            }

            SettingsDivider()
            // Two channels, one row. They are the same kind of choice (which releases
            // interrupt you) so they read as a pair, and as toggles their state is visible
            // without a second line of explanation.
            ChannelToggles(
                movies = notificationsEnabled && notificationsMovies,
                tv = notificationsEnabled && notificationsTv,
                enabled = notificationsEnabled,
                onMovies = onMovies,
                onTv = onTv
            )
            SettingsDivider()
            SettingsSwitchRow(
                icon = Icons.Outlined.Schedule,
                title = "Weekly digest",
                subtitle = "One summary of the week, on a day you pick",
                checked = notificationsEnabled && digestEnabled,
                enabled = notificationsEnabled,
                onToggle = onDigestEnabled
            )

            if (notificationsEnabled && digestEnabled) {
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Schedule,
                    title = "Digest day",
                    subtitle = weekdayLabel(digestWeekday),
                    onClick = onPickWeekday
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Schedule,
                    title = "Digest time",
                    subtitle = clockLabel(digestTime),
                    onClick = onPickDigestTime
                )
            }

            if (notificationsEnabled) {
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Schedule,
                    title = "Delivery time",
                    subtitle = clockLabel(deliverySeconds),
                    onClick = onPickDeliveryTime
                )
            }
        }
    )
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
        label = "Cloud sync",
        rows = {
            // Sync itself lives on Home, where the library it acts on is. What stays here
            // is the state: the last result, and whether this device is connected at all.
            SettingsRow(
                icon = if (isCloudConnected) {
                    Icons.Outlined.CloudSync
                } else {
                    Icons.Outlined.CloudOff
                },
                title = if (isCloudConnected) "Last sync" else "Not connected",
                subtitle = if (!isCloudConnected) {
                    "Add your keys to sync with the Mac"
                } else {
                    lastSummary?.let {
                        "↑ ${it.outgoing} sent · ↓ ${it.incoming} received"
                    } ?: lastSyncedLabel
                }
            )
            SettingsDivider()
            SettingsSwitchRow(
                icon = Icons.Outlined.Schedule,
                title = "Background sync",
                subtitle = if (backgroundSync) {
                    "Every 30 minutes, while closed"
                } else {
                    "Off — sync only when you ask"
                },
                checked = backgroundSync,
                onToggle = onBackgroundSync
            )
            SettingsDivider()
            // Four fields behind one key: they are set once and never read, so they get a
            // row rather than a page of their own.
            SettingsRow(
                icon = Icons.Outlined.Key,
                title = "Keys",
                subtitle = when {
                    isCloudConnected && isTmdbConnected -> "Cloud and TMDB"
                    isCloudConnected -> "Cloud only"
                    isTmdbConnected -> "TMDB only"
                    else -> "Not set — sync is off"
                },
                onClick = onOpenKeys
            )
            SettingsDivider()
            // Diagnostics, not decisions: pulling everything again or re-fetching episode
            // data is something you do when something is wrong, so it lives one level down
            // rather than taking two of the four rows on the everyday screen.
            SettingsRow(
                icon = Icons.Outlined.Tune,
                title = "Maintenance",
                subtitle = "Refresh episodes · resync · region",
                onClick = onOpenMaintenance
            )
        }
    )
}

@Composable
internal fun DataSection(
    onOpenBackup: () -> Unit,
    onExportCsv: () -> Unit
) {
    SettingsSection(
        label = "Data",
        rows = {
            // Cloud sync restores a library only while another device still holds it. This
            // is the copy that survives an uninstall, a lost phone, or a bad sync.
            SettingsRow(
                icon = Icons.Outlined.Save,
                title = "Backup",
                subtitle = "Export a file, or restore one",
                onClick = onOpenBackup
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.TableChart,
                title = "Watch history CSV",
                subtitle = "One row per watch, for spreadsheets",
                onClick = onExportCsv
            )
        }
    )
}

@Composable
internal fun SettingsFooter(presetName: String) {
    Text(
        text = "MediaTracker · $presetName",
        style = M3EType.rowSupporting(),
        color = M3EColor.textMuted(),
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = M3ESpacing.tightGap)
    )
}
