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
            title = { Text("Keys") },
            text = {
                // Scrollable: four fields plus the note can outgrow a small window, and a dialog
                // that cannot scroll simply cuts the last one off.
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = "The four this app syncs with. Stored on this device only.",
                        style = M3EType.rowSupporting(),
                        color = M3EColor.textMuted()
                    )
                    CredentialField(
                        label = "Supabase URL",
                        value = supabaseUrl,
                        onValueChange = onSupabaseUrl
                    )
                    CredentialField(
                        label = "Supabase anon key",
                        value = supabaseAnonKey,
                        onValueChange = onSupabaseAnonKey,
                        masked = true
                    )
                    CredentialField(
                        label = "Sync key",
                        value = syncKey,
                        onValueChange = onSyncKey,
                        masked = true
                    )
                    CredentialField(
                        label = "TMDB API key",
                        value = tmdbKey,
                        onValueChange = onTmdbKey,
                        masked = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSave()
                }) { Text("Done") }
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
                text = "Maintenance",
                style = M3EType.sectionTitle(),
                color = M3EColor.text(),
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(M3ESpacing.tightGap))
            Text(
                "For when something looks wrong, not for every day.",
                style = M3EType.rowSupporting(),
                color = M3EColor.textMuted()
            )
            Spacer(Modifier.height(M3ESpacing.cardGap))
            SettingsRow(
                icon = Icons.Outlined.Refresh,
                title = "Refresh episodes",
                subtitle = "Fetch episode data again",
                onClick = {
                    onRefreshEpisodes()
                }
            )
            SettingsDivider()
            // The watermark makes a sync cheap and also makes a bad pull permanent: once it
            // covers every table, "nothing newer" means a wrong local state is never corrected.
            SettingsRow(
                icon = Icons.Outlined.Sync,
                title = "Resync from cloud",
                subtitle = "Pull everything, ignoring what it already has",
                onClick = {
                    onResync()
                }
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.Public,
                title = "Discovery region",
                subtitle = if (providerRegion.isBlank()) {
                    "Auto — follow this device"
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
                text = "Backup",
                style = M3EType.sectionTitle(),
                color = M3EColor.text(),
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(M3ESpacing.tightGap))
            Text(
                "A file on your own storage is the copy that survives an uninstall or a lost phone.",
                style = M3EType.rowSupporting(),
                color = M3EColor.textMuted()
            )
            Spacer(Modifier.height(M3ESpacing.cardGap))
            SettingsRow(
                icon = Icons.Outlined.Save,
                title = "Export library",
                subtitle = "One JSON file you can keep anywhere",
                onClick = {
                    onExport()
                }
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.UploadFile,
                title = "Import backup",
                subtitle = "Restore from a file — replaces matching titles",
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
            title = { Text("Restore backup?") },
            text = {
                Text(
                    "This replaces matching titles with the file's copy. " +
                        "${summary.media} titles, ${summary.episodes} episodes, " +
                        "${summary.collections} collections and ${summary.events} history events.",
                    style = M3EType.rowSupporting()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { onRestore(parsed.backup) }
                ) { Text("Restore") }
            },
            dismissButton = {
                TextButton(onClick = { onDismiss() }) { Text("Cancel") }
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
            title = if (which == 0) "Delivery time" else "Digest time",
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
            title = "Digest day",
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
            title = "Discovery region",
            // The region is keyed by a code rather than a position in the list, so this list is
            // built by hand instead of from the shared option shape.
            options = emptyList(),
            selected = -1,
            onSelect = { },
            onDismiss = { onDismiss() },
            custom = {
                ChoiceRow(
                    label = "Auto — follow this device",
                    selected = providerRegion.isBlank(),
                    onClick = {
                        onSelect("")
                    }
                )
                ProviderRegions.forEach { code ->
                    ChoiceRow(
                        label = "${regionDisplayName(code)} ($code)",
                        selected = providerRegion == code,
                        onClick = {
                            onSelect(code)
                        }
                    )
                }
            }
        )
}
