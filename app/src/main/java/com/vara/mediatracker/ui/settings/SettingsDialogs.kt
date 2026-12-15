package com.vara.mediatracker.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import com.vara.mediatracker.R
import com.vara.mediatracker.data.backup.LibraryBackup
import com.vara.mediatracker.data.backup.ParsedBackup
import com.vara.mediatracker.ui.m3e.*


@Composable
internal fun KeysDialog(
    supabaseUrl: String,
    supabaseAnonKey: String,
    syncKey: String,
    tmdbKey: String,
    onSupabaseUrl: (String) -> Unit,
    onSupabaseAnonKey: (String) -> Unit,
    onSyncKey: (String) -> Unit,
    onTmdbKey: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
        AlertDialog(
            onDismissRequest = { onDismiss() },
            title = { Text(stringResource(R.string.settings_keys)) },
            text = {
                // Scrollable: four fields plus the note can outgrow a small window, and a dialog
                // that cannot scroll simply cuts the last one off.
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = stringResource(R.string.settings_keys_note),
                        style = M3EType.rowSupporting(),
                        color = M3EColor.textMuted()
                    )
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
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSave()
                }) { Text(stringResource(R.string.action_done)) }
            }
        )
}

@Composable
internal fun MaintenanceSheet(
    providerRegion: String,
    onDismiss: () -> Unit,
    onRefreshEpisodes: () -> Unit,
    onResync: () -> Unit,
    onPickRegion: () -> Unit
) {
        M3ESheet(onDismiss = { onDismiss() }) {
            Text(
                text = stringResource(R.string.settings_maintenance),
                style = M3EType.sectionTitle(),
                color = M3EColor.text(),
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(M3ESpacing.tightGap))
            Text(
                stringResource(R.string.settings_maintenance_note),
                style = M3EType.rowSupporting(),
                color = M3EColor.textMuted()
            )
            Spacer(Modifier.height(M3ESpacing.cardGap))
            SettingsRow(
                icon = Icons.Outlined.Refresh,
                title = stringResource(R.string.settings_refresh_episodes),
                subtitle = stringResource(R.string.settings_refresh_episodes_sub),
                onClick = {
                    onRefreshEpisodes()
                }
            )
            SettingsDivider()
            // The watermark makes a sync cheap and also makes a bad pull permanent: once it
            // covers every table, "nothing newer" means a wrong local state is never corrected.
            SettingsRow(
                icon = Icons.Outlined.Sync,
                title = stringResource(R.string.settings_resync),
                subtitle = stringResource(R.string.settings_resync_sub),
                onClick = {
                    onResync()
                }
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.Public,
                title = stringResource(R.string.settings_discovery_region),
                subtitle = if (providerRegion.isBlank()) {
                    stringResource(R.string.settings_region_auto)
                } else {
                    regionDisplayName(providerRegion)
                },
                onClick = {
                    onPickRegion()
                }
            )
        }
}

@Composable
internal fun BackupSheet(
    onDismiss: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit
) {
        M3ESheet(onDismiss = { onDismiss() }) {
            Text(
                text = stringResource(R.string.settings_backup),
                style = M3EType.sectionTitle(),
                color = M3EColor.text(),
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(M3ESpacing.tightGap))
            Text(
                stringResource(R.string.settings_backup_note),
                style = M3EType.rowSupporting(),
                color = M3EColor.textMuted()
            )
            Spacer(Modifier.height(M3ESpacing.cardGap))
            SettingsRow(
                icon = Icons.Outlined.Save,
                title = stringResource(R.string.settings_export_library),
                subtitle = stringResource(R.string.settings_export_library_sub),
                onClick = {
                    onExport()
                }
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.UploadFile,
                title = stringResource(R.string.settings_import_backup),
                subtitle = stringResource(R.string.settings_import_backup_sub),
                onClick = {
                    onImport()
                }
            )
        }
}

@Composable
internal fun RestoreBackupDialog(
    parsed: ParsedBackup,
    onDismiss: () -> Unit,
    onRestore: (LibraryBackup) -> Unit
) {
        val summary = parsed.summary
        AlertDialog(
            onDismissRequest = { onDismiss() },
            title = { Text(stringResource(R.string.settings_restore_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.settings_restore_body,
                        summary.media,
                        summary.episodes,
                        summary.collections,
                        summary.events
                    ),
                    style = M3EType.rowSupporting()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { onRestore(parsed.backup) }
                ) { Text(stringResource(R.string.action_restore)) }
            },
            dismissButton = {
                TextButton(onClick = { onDismiss() }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
}

@Composable
internal fun NotificationTimePicker(
    which: Int,
    deliverySeconds: Int,
    digestTime: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
        TimePickerPopup(
            title = if (which == 0) {
                stringResource(R.string.settings_delivery_time)
            } else {
                stringResource(R.string.settings_digest_time)
            },
            initialSeconds = if (which == 0) deliverySeconds else digestTime,
            onDismiss = { onDismiss() },
            onConfirm = onConfirm
        )
}

@Composable
internal fun DigestWeekdayPicker(
    selected: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
        ChoiceDialog(
            title = stringResource(R.string.settings_digest_day),
            options = (1..7).map { day -> Choice(day, weekdayLabel(day)) },
            selected = selected,
            onSelect = { day ->
                onSelect(day)
            },
            onDismiss = { onDismiss() }
        )
}

@Composable
internal fun RegionPickerDialog(
    providerRegion: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
        ChoiceDialog(
            title = stringResource(R.string.settings_discovery_region),
            // The region is keyed by a code rather than a position in the list, so this list is
            // built by hand instead of from the shared option shape.
            options = emptyList(),
            selected = -1,
            onSelect = { },
            onDismiss = { onDismiss() },
            custom = {
                ChoiceRow(
                    label = stringResource(R.string.settings_region_auto),
                    selected = providerRegion.isBlank(),
                    onClick = {
                        onSelect("")
                    }
                )
                ProviderRegions.forEach { code ->
                    ChoiceRow(
                        label = stringResource(R.string.settings_region_option, regionDisplayName(code), code),
                        selected = providerRegion == code,
                        onClick = {
                            onSelect(code)
                        }
                    )
                }
            }
        )
}
