package com.vara.mediatracker.ui.m3e

import com.vara.mediatracker.ui.settings.*
import androidx.compose.animation.AnimatedContent
import androidx.compose.material3.HorizontalSharedAxisNavigationTransitions
import android.Manifest
import androidx.activity.compose.BackHandler
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.vara.mediatracker.data.backup.LibraryBackupService
import com.vara.mediatracker.data.backup.ParsedBackup
import com.vara.mediatracker.data.export.WatchHistoryExportService
import com.vara.mediatracker.ui.common.ManualSync
import com.vara.mediatracker.data.sync.CloudSyncManager
import com.vara.mediatracker.data.sync.DigestScheduler
import com.vara.mediatracker.data.sync.NotificationScheduler
import com.vara.mediatracker.data.sync.ReleaseReminderPlanner
import com.vara.mediatracker.data.sync.SyncScheduler
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.ui.common.AppToast
import com.vara.mediatracker.ui.common.LocalNowMillis
import com.vara.mediatracker.ui.common.rememberHaptics
import com.vara.mediatracker.ui.theme.ThemePresets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.vara.mediatracker.R
import java.time.LocalDate

/**
 * Settings, as a grouped list.
 *
 * The screen is a small number of sections, each a label over one container of rows. A row is an
 * icon, a name, and — where the name alone is not the whole story — a supporting line that says
 * what it does or what it is currently set to. The control lives at the end of the row it belongs
 * to, so a switch or a value is read in the same glance as the thing it changes.
 *
 * This is deliberately the most conventional screen in the app. Every other screen is somewhere to
 * look; this one is somewhere to find a switch, and the fastest way to find a switch is for it to be
 * where the last forty apps put theirs.
 *
 * Nothing was dropped from the previous screen: the palette and theme mode moved into rows that
 * open a picker, the notification channels moved from four tiles into four rows, sync previews its
 * impact before it runs, and the four credentials stay behind one key row because they are set once
 * and never read.
 */
private enum class SettingsPage { Root, Appearance, Notifications, CloudSync, Data }

@Composable
fun M3ERoughSettings(
    container: AppContainer,
    onBack: () -> Unit,
    onThemePresetChanged: (Int) -> Unit,
    onThemeModeChanged: (Int) -> Unit,
    onOpenHistory: () -> Unit = {},
    /** Open the credential sheet immediately — used by Search's "needs a key" route. */
    openKeysOnOpen: Boolean = false,
    onOpenKeysHandled: () -> Unit = {}
) {
    var pageName by rememberSaveable { mutableStateOf(SettingsPage.Root.name) }
    val page = runCatching { SettingsPage.valueOf(pageName) }.getOrDefault(SettingsPage.Root)
    fun go(target: SettingsPage) { pageName = target.name }
    val prefs = container.preferences
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptics = rememberHaptics()

    // ── Appearance ───────────────────────────────────────────────────────────────────────────
    var themeMode by rememberSaveable { mutableIntStateOf(prefs.themeMode) }
    var preset by rememberSaveable { mutableIntStateOf(prefs.themePreset) }

    // ── Notifications ────────────────────────────────────────────────────────────────────────
    var notificationsEnabled by rememberSaveable { mutableStateOf(prefs.notificationsEnabled) }
    var notificationsMovies by rememberSaveable { mutableStateOf(prefs.notificationsMovies) }
    var notificationsTv by rememberSaveable { mutableStateOf(prefs.notificationsTv) }
    var deliverySeconds by rememberSaveable { mutableIntStateOf(prefs.notificationsTime) }
    var digestEnabled by rememberSaveable { mutableStateOf(prefs.digestEnabled) }
    var digestWeekday by rememberSaveable { mutableIntStateOf(prefs.digestWeekday) }
    var digestTime by rememberSaveable { mutableIntStateOf(prefs.digestTime) }
    var pickingWeekday by rememberSaveable { mutableStateOf(false) }
    // 0 = notification delivery, 1 = digest time, null = closed. One slot, like the overlay stack:
    // two pickers cannot be open at once by construction.
    var timePicker by rememberSaveable { mutableStateOf<Int?>(null) }
    var notificationsAllowed by remember { mutableStateOf(hasNotificationPermission(context)) }

    // ── Sync ─────────────────────────────────────────────────────────────────────────────────
    var keysExpanded by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openKeysOnOpen) {
        if (openKeysOnOpen) {
            pageName = SettingsPage.CloudSync.name
            keysExpanded = true
            onOpenKeysHandled()
        }
    }
    var backgroundSync by rememberSaveable { mutableStateOf(SyncScheduler.isEnabled(context)) }
    var lastSyncedAt by remember { mutableLongStateOf(SyncScheduler.lastSyncTimestamp(context)) }
    var lastSummary by remember { mutableStateOf<CloudSyncManager.SyncSummary?>(null) }

    // The parsed file, held only while the confirmation dialog is open. Not saveable: the JSON is
    // cheap to read again if the process dies, and restoring a dialog is worse than re-picking.
    var pendingImport by remember { mutableStateOf<ParsedBackup?>(null) }

    // ── Discovery ────────────────────────────────────────────────────────────────────────────
    var providerRegion by rememberSaveable { mutableStateOf(prefs.providerRegion) }
    var regionExpanded by rememberSaveable { mutableStateOf(false) }

    // Credentials are staged locally and written on a debounce, so a key pasted or retyped commits
    // once instead of on every keystroke. Restarting the effect on each change is the debounce.
    var supabaseUrl by rememberSaveable { mutableStateOf(prefs.supabaseUrl) }
    var supabaseAnonKey by rememberSaveable { mutableStateOf(prefs.supabaseAnonKey) }
    var syncKey by rememberSaveable { mutableStateOf(prefs.syncKey) }
    var tmdbKey by rememberSaveable { mutableStateOf(prefs.tmdbApiKey) }
    var keysEdited by remember { mutableStateOf(false) }
    var keysSaved by remember { mutableStateOf(false) }
    LaunchedEffect(supabaseUrl, supabaseAnonKey, syncKey, tmdbKey) {
        if (keysEdited) {
            delay(400)
            prefs.saveCredentials(supabaseUrl, supabaseAnonKey, syncKey, tmdbKey)
            keysSaved = true
            keysEdited = false
        }
    }
    var refreshingEpisodes by remember { mutableStateOf(false) }
    var resyncing by remember { mutableStateOf(false) }

    val closeSettings: () -> Unit = {
        prefs.saveCredentials(supabaseUrl, supabaseAnonKey, syncKey, tmdbKey)
        onBack()
    }
    BackHandler {
        if (page != SettingsPage.Root) {
            haptics.tap()
            go(SettingsPage.Root)
        } else {
            closeSettings()
        }
    }

    val scope = rememberCoroutineScope()

    // Read through the shared clock, so the wording ages on its own — "just now" becomes "5 minutes
    // ago" without the screen having to be reopened. The clock is published at minute resolution,
    // so this recomposes once a minute rather than on every 30-second tick.
    val nowMillis = LocalNowMillis.current
    val lastSyncedLabel = remember(lastSyncedAt, nowMillis) {
        if (lastSyncedAt == 0L) {
            resources.getString(R.string.settings_never_synced)
        } else {
            resources.getString(
                R.string.settings_last_synced,
                DateUtils.getRelativeTimeSpanString(
                lastSyncedAt,
                nowMillis,
                DateUtils.MINUTE_IN_MILLIS,
                DateUtils.FORMAT_ABBREV_RELATIVE
            )
            )
        }
    }
    val isCloudConnected = supabaseUrl.startsWith("https://") && supabaseAnonKey.isNotBlank() && syncKey.isNotBlank()
    val isTmdbConnected = tmdbKey.isNotBlank()
    val notificationsTag = stringResource(
        if (notificationsEnabled) R.string.settings_tag_on else R.string.settings_tag_off
    )
    val notificationsMeta = when {
        !notificationsEnabled -> stringResource(R.string.settings_notifications_summary_off)
        digestEnabled -> stringResource(
            R.string.settings_digest_short,
            weekdayLabel(digestWeekday),
            clockLabel(digestTime)
        )
        else -> stringResource(R.string.settings_notifications_summary_on)
    }
    val cloudSummary = if (isCloudConnected) {
        stringResource(R.string.settings_sync_connected_summary, lastSyncedLabel)
    } else {
        stringResource(R.string.settings_add_keys)
    }
    val cloudTag = if (isCloudConnected) {
        stringResource(R.string.settings_sync_status_synced).uppercase()
    } else {
        null
    }

    val reschedule: () -> Unit = {
        scope.launch {
            NotificationScheduler.syncAll(
                context.applicationContext,
                ReleaseReminderPlanner.plan(container)
            )
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsAllowed = granted
        if (granted) reschedule()
    }

    // Backup import is a document picker rather than an extension check: a backup restored on a
    // new phone comes from wherever the user put it (Drive, email, a USB stick). Read first, then
    // confirm: replacing a library is destructive and the counts are the only way to know what
    // the file actually contains.
    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val outcome = runCatching { LibraryBackupService.read(container, uri, context) }
            withContext(Dispatchers.Main) {
                outcome.fold(
                    onSuccess = { pendingImport = it },
                    onFailure = { AppToast.show(
                        resources.getString(R.string.settings_import_failed, it.message ?: "bad file")
                    ) }
                )
            }
        }
    }

    // CSV is export-only and goes through SAF, so it never needs the FileProvider or storage
    // permission. The spreadsheet is a view of the ledger, not another backup format.
    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val outcome = runCatching { WatchHistoryExportService.write(container, context, uri) }
            withContext(Dispatchers.Main) {
                outcome.fold(
                    onSuccess = { count -> AppToast.show(
                            context.resources.getQuantityString(
                                R.plurals.settings_exported_events,
                                count,
                                count
                            )
                        ) },
                    onFailure = { AppToast.show(
                            resources.getString(R.string.settings_csv_export_failed, it.message ?: "unknown")
                        ) }
                )
            }
        }
    }

    // The digest is periodic work, so a change re-registers it rather than re-planning a list.
    // Values are passed in rather than read back from the state: a handler that has just changed
    // one would otherwise re-register the old value it captured before the change.
    fun applyDigest(enabled: Boolean, weekday: Int, time: Int) {
        val appContext = context.applicationContext
        if (enabled) {
            DigestScheduler.schedule(appContext, weekday, time)
        } else {
            DigestScheduler.cancel(appContext)
        }
    }

    fun exportBackup() {
        scope.launch {
            val outcome = runCatching { LibraryBackupService.export(container, context) }
            val file = outcome.getOrElse {
                withContext(Dispatchers.Main) { AppToast.show(
                    resources.getString(R.string.settings_export_failed, it.message ?: "unknown")
                ) }
                return@launch
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            withContext(Dispatchers.Main) {
                context.startActivity(Intent.createChooser(share, resources.getString(R.string.settings_save_backup)))
            }
        }
    }

    /** Pulls everything again. The only sync Settings offers now; the everyday one is on Home. */
    fun resync() {
        if (resyncing) return
        resyncing = true
        scope.launch {
            val summary = ManualSync.run(container, context, resetWatermark = true)
            withContext(Dispatchers.Main) {
                resyncing = false
                if (summary != null) {
                    lastSyncedAt = SyncScheduler.lastSyncTimestamp(context)
                    lastSummary = summary
                    AppToast.show(
                        resources.getString(
                            R.string.home_synced,
                            summary.outgoing,
                            summary.incoming
                        )
                    )
                } else {
                    AppToast.show(resources.getString(R.string.settings_sync_failed))
                }
            }
        }
    }

    val headerBack: () -> Unit = {
        haptics.tap()
        if (page == SettingsPage.Root) closeSettings() else go(SettingsPage.Root)
    }

    AnimatedContent(
        targetState = page,
        // Fills its parent so the capped reading column can be centered in the window instead of
        // hugging the leading edge.
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            if (targetState.ordinal > initialState.ordinal) {
                HorizontalSharedAxisNavigationTransitions.forwardTransform()
            } else {
                HorizontalSharedAxisNavigationTransitions.backwardTransform()
            }
        },
        label = "settingsPage",
        contentAlignment = Alignment.TopCenter
    ) { current ->
        LazyColumn(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = M3ESpacing.readableWidth)
                .fillMaxWidth()
                .background(M3EColor.page())
                .statusBarsPadding()
                .padding(horizontal = M3ESpacing.page),
            verticalArrangement = Arrangement.spacedBy(M3ESpacing.cardGap)
        ) {
            when (current) {
                SettingsPage.Root -> {
                    item {
                        SettingsHeader(
                            eyebrow = stringResource(R.string.settings_eyebrow),
                            title = stringResource(R.string.settings_title),
                            onBack = headerBack
                        )
                    }
                    item {
                        SettingsOverview(
                            themeMode = themeMode,
                            preset = preset,
                            notificationsEnabled = notificationsEnabled,
                            notificationsTag = notificationsTag,
                            notificationsMeta = notificationsMeta,
                            cloudConnected = isCloudConnected,
                            cloudTag = cloudTag,
                            cloudMeta = cloudSummary,
                            onOpenAppearance = { haptics.tap(); go(SettingsPage.Appearance) },
                            onOpenNotifications = { haptics.tap(); go(SettingsPage.Notifications) },
                            onOpenCloudSync = { haptics.tap(); go(SettingsPage.CloudSync) },
                            onOpenData = { haptics.tap(); go(SettingsPage.Data) }
                        )
                    }
                    item { SettingsFooter(presetName = ThemePresets.getPreset(preset).name) }
                }

                SettingsPage.Appearance -> {
                    item {
                        SettingsHeader(
                            eyebrow = stringResource(R.string.settings_title),
                            title = stringResource(R.string.settings_appearance),
                            onBack = headerBack
                        )
                    }
                    item {
                        AppearanceSection(
                            themeMode = themeMode,
                            preset = preset,
                            onThemeModeChanged = { mode ->
                                haptics.tap()
                                themeMode = mode
                                prefs.themeMode = mode
                                onThemeModeChanged(mode)
                            },
                            onPresetChanged = { index ->
                                haptics.tap()
                                preset = index
                                prefs.themePreset = index
                                onThemePresetChanged(index)
                            }
                        )
                    }
                }

                SettingsPage.Notifications -> {
                    item {
                        SettingsHeader(
                            eyebrow = stringResource(R.string.settings_title),
                            title = stringResource(R.string.settings_notifications),
                            onBack = headerBack
                        )
                    }
                    item {
                        NotificationsSection(
                            notificationsEnabled = notificationsEnabled,
                            notificationsMovies = notificationsMovies,
                            notificationsTv = notificationsTv,
                            notificationsAllowed = notificationsAllowed,
                            digestEnabled = digestEnabled,
                            digestWeekday = digestWeekday,
                            deliverySeconds = deliverySeconds,
                            digestTime = digestTime,
                            onNotificationsEnabled = { enabled ->
                                haptics.toggle()
                                notificationsEnabled = enabled
                                prefs.notificationsEnabled = enabled
                                if (enabled) {
                                    if (hasNotificationPermission(context)) {
                                        reschedule()
                                    } else {
                                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                } else {
                                    NotificationScheduler.cancelAll(context.applicationContext)
                                }
                            },
                            onAllowNotifications = {
                                haptics.tap()
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            },
                            onMovies = { on ->
                                haptics.toggle()
                                notificationsMovies = on
                                prefs.notificationsMovies = on
                                reschedule()
                            },
                            onTv = { on ->
                                haptics.toggle()
                                notificationsTv = on
                                prefs.notificationsTv = on
                                reschedule()
                            },
                            onDigestEnabled = { on ->
                                haptics.toggle()
                                digestEnabled = on
                                prefs.digestEnabled = on
                                applyDigest(on, digestWeekday, digestTime)
                            },
                            onPickWeekday = { haptics.tap(); pickingWeekday = true },
                            onPickDeliveryTime = { haptics.tap(); timePicker = 0 },
                            onPickDigestTime = { haptics.tap(); timePicker = 1 }
                        )
                    }
                }

                SettingsPage.CloudSync -> {
                    item {
                        SettingsHeader(
                            eyebrow = stringResource(R.string.settings_title),
                            title = stringResource(R.string.settings_cloud_sync),
                            onBack = headerBack
                        )
                    }
                    item {
                        CloudSyncSection(
                            isCloudConnected = isCloudConnected,
                            isTmdbConnected = isTmdbConnected,
                            lastSummary = lastSummary,
                            lastSyncedLabel = lastSyncedLabel,
                            backgroundSync = backgroundSync,
                            onBackgroundSync = { enabled ->
                                haptics.toggle()
                                backgroundSync = enabled
                                SyncScheduler.setEnabled(context, enabled)
                                if (enabled) SyncScheduler.syncNow(context)
                            },
                            supabaseUrl = supabaseUrl,
                            supabaseAnonKey = supabaseAnonKey,
                            syncKey = syncKey,
                            tmdbKey = tmdbKey,
                            onSupabaseUrl = { if (supabaseUrl != it) { supabaseUrl = it; keysEdited = true; keysSaved = false } },
                            onSupabaseAnonKey = { if (supabaseAnonKey != it) { supabaseAnonKey = it; keysEdited = true; keysSaved = false } },
                            onSyncKey = { if (syncKey != it) { syncKey = it; keysEdited = true; keysSaved = false } },
                            onTmdbKey = { if (tmdbKey != it) { tmdbKey = it; keysEdited = true; keysSaved = false } },
                            keysExpanded = keysExpanded,
                            onToggleKeys = {
                                haptics.tap()
                                keysExpanded = !keysExpanded
                            },
                            providerRegion = providerRegion,
                            regionExpanded = regionExpanded,
                            onToggleRegion = {
                                haptics.tap()
                                regionExpanded = !regionExpanded
                            },
                            onSelectRegion = { code ->
                                haptics.tap()
                                providerRegion = code
                                prefs.providerRegion = code
                                SyncScheduler.enrichMetadataNow(context)
                                regionExpanded = false
                            },
                            onRefreshEpisodes = {
                                if (!refreshingEpisodes) {
                                    haptics.tap()
                                    refreshingEpisodes = true
                                    SyncScheduler.enrichEpisodesNow(context, forceAll = true)
                                    AppToast.show(resources.getString(R.string.settings_refreshing_episodes))
                                    scope.launch {
                                        delay(1500)
                                        refreshingEpisodes = false
                                    }
                                }
                            },
                            onResync = {
                                if (!resyncing) {
                                    haptics.tap()
                                    AppToast.show(resources.getString(R.string.settings_pulling_cloud))
                                    resync()
                                }
                            },
                            refreshingEpisodes = refreshingEpisodes,
                            resyncing = resyncing,
                            keysSaved = keysSaved
                        )
                    }
                }

                SettingsPage.Data -> {
                    item {
                        SettingsHeader(
                            eyebrow = stringResource(R.string.settings_title),
                            title = stringResource(R.string.settings_data_backup),
                            onBack = headerBack
                        )
                    }
                    item {
                        DataSection(
                            onExportBackup = {
                                haptics.tap()
                                exportBackup()
                            },
                            onImportBackup = {
                                haptics.tap()
                                backupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            onExportCsv = {
                                haptics.tap()
                                csvLauncher.launch("mediatracker-watch-history-${LocalDate.now()}.csv")
                            },
                            onOpenHistory = {
                                haptics.tap()
                                onOpenHistory()
                            }
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(LocalNavClearance.current)) }
        }
    }

    pendingImport?.let { parsed ->
        RestoreBackupDialog(
            parsed = parsed,
            onDismiss = { pendingImport = null },
            onRestore = { backup ->
                pendingImport = null
                scope.launch {
                    val outcome = runCatching { LibraryBackupService.apply(container, backup, context) }
                    withContext(Dispatchers.Main) {
                        outcome.fold(
                            onSuccess = { restored ->
                                AppToast.show(
                                    resources.getString(
                                        R.string.settings_restored,
                                        restored.media,
                                        restored.episodes,
                                        restored.events
                                    )
                                )
                            },
                            onFailure = {
                                AppToast.show(
                                    resources.getString(R.string.settings_import_failed, it.message ?: "bad file")
                                )
                            }
                        )
                    }
                }
            }
        )
    }

    timePicker?.let { which ->
        NotificationTimePicker(
            which = which,
            deliverySeconds = deliverySeconds,
            digestTime = digestTime,
            onDismiss = { timePicker = null },
            onConfirm = { seconds ->
                if (which == 0) {
                    deliverySeconds = seconds
                    prefs.notificationsTime = seconds
                    reschedule()
                } else {
                    digestTime = seconds
                    prefs.digestTime = seconds
                    applyDigest(true, digestWeekday, seconds)
                }
            }
        )
    }

    if (pickingWeekday) {
        DigestWeekdayPicker(
            selected = digestWeekday,
            onSelect = { day ->
                haptics.tap()
                digestWeekday = day
                prefs.digestWeekday = day
                applyDigest(true, day, digestTime)
                pickingWeekday = false
            },
            onDismiss = { pickingWeekday = false }
        )
    }

}

private fun hasNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED

