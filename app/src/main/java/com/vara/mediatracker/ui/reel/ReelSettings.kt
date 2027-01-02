package com.vara.mediatracker.ui.reel

import com.vara.mediatracker.ui.common.LocaleDates
import com.vara.mediatracker.ui.common.rememberIs24HourFormat
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.vara.mediatracker.BuildConfig
import com.vara.mediatracker.data.backup.AutoBackupScheduler
import com.vara.mediatracker.data.backup.AutoBackupService
import com.vara.mediatracker.data.backup.AutoBackupStore
import com.vara.mediatracker.data.backup.LibraryBackupService
import com.vara.mediatracker.data.export.WatchHistoryExportService
import com.vara.mediatracker.data.sync.DigestScheduler
import com.vara.mediatracker.data.sync.NotificationScheduler
import com.vara.mediatracker.data.sync.ReleaseReminderPlanner
import com.vara.mediatracker.data.sync.SyncScheduler
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.ui.common.AppToast
import com.vara.mediatracker.ui.common.ManualSync
import com.vara.mediatracker.ui.common.rememberHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues

private fun hasNotificationPermission(context: android.content.Context): Boolean {
    if (Build.VERSION.SDK_INT < 33) return true
    return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
}

@Composable
fun ReelSettings(
    container: AppContainer,
    themeMode: Int,
    onThemeModeChanged: (Int) -> Unit,
    directionIndex: Int = 0,
    onDirectionChanged: (Int) -> Unit = {},
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    openKeys: Boolean = false,
    onOpenKeysHandled: () -> Unit = {},
) {
    // 0 = main settings, 1 = keys, 2 = more settings
    var page by rememberSaveable { mutableIntStateOf(if (openKeys) 1 else 0) }
    androidx.activity.compose.BackHandler(enabled = page != 0) { page = 0 }
    LaunchedEffect(openKeys) {
        if (openKeys) {
            page = 1
            onOpenKeysHandled()
        }
    }
    when (page) {
        1 -> ReelKeys(container = container, onBack = { page = 0 })
        else -> ReelSettingsRoot(
            container = container,
            themeMode = themeMode,
            onThemeModeChanged = onThemeModeChanged,
            directionIndex = directionIndex,
            onDirectionChanged = onDirectionChanged,
            showMore = page == 2,
            onOpenMore = { page = 2 },
            onBack = { if (page == 2) page = 0 else onBack() },
            onOpenHistory = onOpenHistory,
            onOpenKeys = { page = 1 },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReelSettingsRoot(
    container: AppContainer,
    themeMode: Int,
    onThemeModeChanged: (Int) -> Unit,
    directionIndex: Int,
    onDirectionChanged: (Int) -> Unit,
    showMore: Boolean,
    onOpenMore: () -> Unit,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenKeys: () -> Unit,
) {
    val c = Reel.colors
    val context = LocalContext.current
    val is24Hour = rememberIs24HourFormat()
    val prefs = container.preferences
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()

    var notificationsEnabled by remember { mutableStateOf(prefs.notificationsEnabled) }
    var notificationsMovies by remember { mutableStateOf(prefs.notificationsMovies) }
    var notificationsTv by remember { mutableStateOf(prefs.notificationsTv) }
    var digestEnabled by remember { mutableStateOf(prefs.digestEnabled) }
    var digestWeekday by remember { mutableStateOf(prefs.digestWeekday) }
    var digestTime by remember { mutableStateOf(prefs.digestTime) }
    var digestSheet by remember { mutableStateOf<String?>(null) }
    var autoMark by remember { mutableStateOf(prefs.autoMarkEpisodesWatched) }
    var detailPosterPalette by remember { mutableStateOf(prefs.detailPosterPalette) }
    var licensesOpen by remember { mutableStateOf(false) }
    var providerRegion by remember { mutableStateOf(prefs.providerRegion) }
    var regionSheet by remember { mutableStateOf(false) }
    var backgroundSync by remember { mutableStateOf(SyncScheduler.isEnabled(context)) }
    var lastSyncedAt by remember { mutableLongStateOf(SyncScheduler.lastSyncTimestamp(context)) }
    var syncing by remember { mutableStateOf(false) }
    var autoBackupFolder by remember { mutableStateOf(AutoBackupStore.folderUri(context)) }
    var autoBackupLast by remember { mutableLongStateOf(AutoBackupStore.lastBackupMillis(context)) }
    var autoBackupLatest by remember { mutableStateOf<String?>(null) }
    var folderSheetOpen by remember { mutableStateOf(false) }
    LaunchedEffect(autoBackupFolder, autoBackupLast) {
        autoBackupLatest = if (autoBackupFolder == null) {
            null
        } else {
            runCatching { AutoBackupService.latestBackup(context)?.second }.getOrNull()
        }
    }

    val isCloudConnected = prefs.supabaseUrl.startsWith("https://") &&
        prefs.supabaseAnonKey.isNotBlank() && prefs.syncKey.isNotBlank()
    val lastSyncLabel = if (lastSyncedAt == 0L) "Never synced" else "Synced " + android.text.format.DateUtils.getRelativeTimeSpanString(
        lastSyncedAt, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS,
        android.text.format.DateUtils.FORMAT_ABBREV_RELATIVE,
    )

    val reschedule: () -> Unit = {
        scope.launch {
            runCatching {
                NotificationScheduler.syncAll(
                    context.applicationContext,
                    ReleaseReminderPlanner.plan(container)
                )
            }
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) reschedule()
    }
    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching { WatchHistoryExportService.write(container, context, uri) }.fold(
                onSuccess = { count -> AppToast.show("Exported $count watches") },
                onFailure = { AppToast.show("Export failed: ${it.message ?: "unknown"}") },
            )
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching { LibraryBackupService.import(container, uri, context) }.fold(
                onSuccess = { summary -> AppToast.show("Restored ${summary.media} titles") },
                onFailure = { AppToast.show("Restore failed: ${it.message ?: "bad file"}") },
            )
        }
    }
    val autoBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        AutoBackupStore.persistPermission(context, uri)
        AutoBackupStore.setFolder(context, uri)
        autoBackupFolder = uri
        AutoBackupScheduler.schedule(context)
        AppToast.show("Daily backups enabled")
    }

    fun exportBackup() {
        scope.launch {
            val outcome = runCatching { LibraryBackupService.export(container, context) }
            val file = outcome.getOrElse {
                AppToast.show("Backup failed: ${it.message ?: "unknown"}")
                return@launch
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            withContext(Dispatchers.Main) {
                context.startActivity(Intent.createChooser(share, "Save library backup"))
            }
        }
    }

    fun syncNow() {
        if (syncing) return
        syncing = true
        scope.launch {
            val summary = ManualSync.run(container, context)
            withContext(Dispatchers.Main) {
                syncing = false
                if (summary != null) {
                    lastSyncedAt = SyncScheduler.lastSyncTimestamp(context)
                    AppToast.show("Synced · ${summary.outgoing} up, ${summary.incoming} down")
                } else {
                    AppToast.show("Sync failed")
                }
            }
        }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Main and More are different pages; keep their scroll positions separate so switching
    // pages always opens the next one at the top instead of inheriting the other's offset.
    val mainListState = rememberLazyListState()
    val moreListState = rememberLazyListState()
    Column(Modifier.reelScreen()) {
        ReelTopBar(title = if (showMore) "More settings" else "Settings", onBack = onBack)
        LazyColumn(
            state = if (showMore) moreListState else mainListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = navBottom + 40.dp),
        ) {
            if (!showMore) {
                item {
                    ReelGroup(title = "Appearance") {
                        Column(Modifier.padding(vertical = 10.dp)) {
                            Text("Direction", style = ReelType.body(14f, FontWeight.W600), color = c.ink)
                            Spacer(Modifier.height(8.dp))
                            DirectionPicker(
                                selected = directionIndex,
                                dark = c.isDark,
                                onSelect = { haptics.tap(); onDirectionChanged(it) },
                            )
                        }
                        ReelDivider()
                        Column(Modifier.padding(vertical = 10.dp)) {
                            Text("Theme", style = ReelType.body(14f, FontWeight.W600), color = c.ink)
                            Spacer(Modifier.height(8.dp))
                            val selected = when (themeMode) {
                                2 -> 1
                                1 -> 2
                                else -> 0
                            }
                            ReelSegmented(
                                options = listOf("System", "Light", "Dark"),
                                selected = selected,
                                onSelect = { index ->
                                    onThemeModeChanged(
                                        when (index) {
                                            1 -> 2
                                            2 -> 1
                                            else -> 0
                                        }
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        ReelDivider()
                        ReelRow(
                            title = "Poster colours on detail",
                            subtitle = if (detailPosterPalette) "Background and accents follow each title's poster" else "Using the app theme background",
                            leading = Icons.Outlined.Movie,
                            trailing = {
                                ReelSwitch(detailPosterPalette) { on ->
                                    detailPosterPalette = on
                                    prefs.detailPosterPalette = on
                                }
                            },
                        )
                    }
                }

                item {
                    ReelGroup(title = "Notifications") {
                        ReelRow(
                            title = "Release notifications",
                            subtitle = if (notificationsEnabled) "On" else "Off",
                            leading = Icons.Outlined.Notifications,
                            trailing = {
                                ReelSwitch(notificationsEnabled) { on ->
                                    notificationsEnabled = on
                                    prefs.notificationsEnabled = on
                                    if (on) {
                                        if (hasNotificationPermission(context)) reschedule()
                                        else permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        NotificationScheduler.cancelAll(context.applicationContext)
                                    }
                                }
                            },
                        )
                        if (notificationsEnabled) {
                            ReelDivider()
                            ReelRow(
                                title = "Films",
                                subtitle = "Release day for films on your wishlist",
                                leading = Icons.Outlined.Movie,
                                trailing = {
                                    ReelSwitch(notificationsMovies) { on ->
                                        notificationsMovies = on
                                        prefs.notificationsMovies = on
                                        reschedule()
                                    }
                                },
                            )
                            ReelDivider()
                            ReelRow(
                                title = "TV episodes",
                                subtitle = "New episodes of shows you follow",
                                leading = Icons.Outlined.Tv,
                                trailing = {
                                    ReelSwitch(notificationsTv) { on ->
                                        notificationsTv = on
                                        prefs.notificationsTv = on
                                        reschedule()
                                    }
                                },
                            )
                        }
                    }
                }

                item {
                    Text(
                        "SYNC",
                        style = ReelType.meta(FontWeight.W500),
                        color = c.ink2,
                        modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 6.dp),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ReelShapes.card)
                            .background(c.surface)
                            .padding(12.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .reelClickable(pressScale = 0.985f) {
                                    haptics.tap()
                                    onOpenKeys()
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(c.sc),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Outlined.Cloud, null, tint = c.onSc, modifier = Modifier.size(19.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (isCloudConnected) "Cloud connected" else "Connect cloud sync",
                                    style = ReelType.body(14f, FontWeight.W600),
                                    color = c.ink,
                                    maxLines = 1,
                                )
                                Text(
                                    if (isCloudConnected) lastSyncLabel else "Add your Supabase URL and sync key",
                                    style = ReelType.body(11.5f),
                                    color = c.ink2,
                                    maxLines = 2,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text("Keys", style = ReelType.body(11.5f), color = c.ink2)
                                Icon(
                                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = c.ink2,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        if (isCloudConnected) {
                            Spacer(Modifier.height(10.dp))
                            ReelButton(
                                text = if (syncing) "Syncing…" else "Sync now",
                                onClick = { if (!syncing) syncNow() },
                                icon = Icons.Outlined.Refresh,
                                enabled = !syncing,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                item {
                    ReelGroup(title = "More") {
                        ReelRow(
                            title = "More settings",
                            subtitle = "Digest · backups · refresh · about",
                            leading = Icons.AutoMirrored.Outlined.List,
                            onClick = onOpenMore,
                            chevron = true,
                        )
                    }
                }
            } else {
                item {
                    ReelGroup(title = "Notifications & playback") {
                        if (notificationsEnabled) {
                            ReelRow(
                                title = "Weekly digest",
                                subtitle = "A summary of what's airing and leaving",
                                leading = Icons.Outlined.CalendarMonth,
                                trailing = {
                                    ReelSwitch(digestEnabled) { on ->
                                        digestEnabled = on
                                        prefs.digestEnabled = on
                                        val appContext = context.applicationContext
                                        if (on) DigestScheduler.schedule(appContext, digestWeekday, digestTime)
                                        else DigestScheduler.cancel(appContext)
                                    }
                                },
                            )
                            if (digestEnabled) {
                                ReelDivider()
                                ReelRow(
                                    title = "Digest day",
                                    subtitle = LocaleDates.weekdayName(digestWeekday),
                                    leading = Icons.Outlined.CalendarMonth,
                                    trailingText = "Change",
                                    onClick = { digestSheet = "day" },
                                )
                                ReelDivider()
                                ReelRow(
                                    title = "Digest time",
                                    subtitle = LocaleDates.timeOfDay(digestTime, is24Hour),
                                    leading = Icons.Outlined.CalendarMonth,
                                    trailingText = "Change",
                                    onClick = { digestSheet = "time" },
                                )
                            }
                            ReelDivider()
                        }
                        ReelRow(
                            title = "Auto-mark aired episodes",
                            subtitle = "When a show completes, tick any remaining aired episodes",
                            leading = Icons.Outlined.DoneAll,
                            trailing = {
                                ReelSwitch(autoMark) { on ->
                                    autoMark = on
                                    prefs.autoMarkEpisodesWatched = on
                                }
                            },
                        )
                    }
                }

                item {
                    ReelGroup(title = "Appearance") {
                        ReelRow(
                            title = "Streaming region",
                            subtitle = providerRegion.takeIf { it.isNotBlank() }?.let { "${regionDisplayName(it)} ($it)" } ?: "Automatic",
                            leading = Icons.Outlined.CalendarMonth,
                            onClick = { regionSheet = true },
                            chevron = true,
                        )
                    }
                }

                item {
                    ReelGroup(title = "Sync") {
                        ReelRow(
                            title = "Background sync",
                            subtitle = if (backgroundSync) "Periodic sync and badge refresh on" else "Off",
                            leading = Icons.Outlined.Refresh,
                            trailing = {
                                ReelSwitch(backgroundSync) { on ->
                                    backgroundSync = on
                                    SyncScheduler.setEnabled(context, on)
                                    if (on) SyncScheduler.syncNow(context)
                                }
                            },
                        )
                    }
                }

                item {
                    ReelGroup(title = "Data") {
                        ReelRow(
                            title = "Watch history",
                            subtitle = "Every watch, grouped by day",
                            leading = Icons.Outlined.History,
                            onClick = onOpenHistory,
                            chevron = true,
                        )
                        ReelDivider()
                        ReelRow(
                            title = "Export watch history",
                            subtitle = "CSV for a spreadsheet",
                            leading = Icons.Outlined.Download,
                            onClick = { csvLauncher.launch("mediatracker-watch-history.csv") },
                        )
                        ReelDivider()
                        ReelRow(
                            title = "Back up library",
                            subtitle = "A JSON file you can restore anywhere",
                            leading = Icons.Outlined.Upload,
                            onClick = { exportBackup() },
                        )
                        ReelDivider()
                        ReelRow(
                            title = "Restore backup",
                            subtitle = "Replaces your library with a backup file",
                            leading = Icons.Outlined.Download,
                            onClick = { restoreLauncher.launch(arrayOf("application/json", "*/*")) },
                        )
                        ReelDivider()
                        ReelRow(
                            title = "Automatic backups",
                            subtitle = when {
                                autoBackupFolder == null -> "Daily JSON backup to a folder you choose"
                                autoBackupLast > 0 -> {
                                    val zoned = java.time.Instant.ofEpochMilli(autoBackupLast)
                                        .atZone(java.time.ZoneId.systemDefault())
                                    val minutes = zoned.hour * 60 + zoned.minute
                                    val time = LocaleDates.timeOfDay(minutes * 60, is24Hour)
                                    "Daily · last ${LocaleDates.mediumDate(zoned.toLocalDate())} $time"
                                }
                                else -> "Daily backup is on"
                            },
                            leading = Icons.Outlined.Cloud,
                            trailing = {
                                ReelSwitch(autoBackupFolder != null) { on ->
                                    if (on) {
                                        autoBackupLauncher.launch(null)
                                    } else {
                                        AutoBackupStore.clearFolder(context)
                                        AutoBackupScheduler.cancel(context)
                                        autoBackupFolder = null
                                        AppToast.show("Automatic backups off")
                                    }
                                }
                            },
                        )
                        if (autoBackupFolder != null) {
                            ReelDivider()
                            ReelRow(
                                title = "Backup folder",
                                subtitle = AutoBackupStore.folderDisplayName(context) ?: "Selected folder",
                                leading = Icons.Outlined.Folder,
                                onClick = { folderSheetOpen = true },
                                chevron = true,
                            )
                            ReelDivider()
                            ReelRow(
                                title = "Back up now",
                                subtitle = "Write a backup to the chosen folder",
                                leading = Icons.Outlined.Upload,
                                onClick = {
                                    scope.launch {
                                        runCatching { AutoBackupService.backup(context, container) }.fold(
                                            onSuccess = {
                                                autoBackupLast = AutoBackupStore.lastBackupMillis(context)
                                                AppToast.show("Backup saved")
                                            },
                                            onFailure = { AppToast.show("Backup failed: ${it.message ?: "unknown"}") },
                                        )
                                    }
                                },
                            )
                            autoBackupLatest?.let { latestName ->
                                ReelDivider()
                                ReelRow(
                                    title = "Restore latest backup",
                                    subtitle = latestName,
                                    leading = Icons.Outlined.Download,
                                    onClick = {
                                        scope.launch {
                                            runCatching { AutoBackupService.restoreLatest(context, container) }.fold(
                                                onSuccess = { summary -> AppToast.show("Restored ${summary.media} titles") },
                                                onFailure = { AppToast.show("Restore failed: ${it.message ?: "bad file"}") },
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }
                }

                item {
                    ReelGroup(title = "Maintenance") {
                        ReelRow(
                            title = "Refresh metadata",
                            subtitle = "Re-fetch posters, genres, networks and runtimes from TMDB",
                            leading = Icons.Outlined.Refresh,
                            onClick = {
                                SyncScheduler.enrichMetadataNow(context)
                                AppToast.show("Refreshing metadata…")
                            },
                        )
                        ReelDivider()
                        ReelRow(
                            title = "Refresh episodes",
                            subtitle = "Re-fetch seasons and air dates for every show",
                            leading = Icons.Outlined.Refresh,
                            onClick = {
                                SyncScheduler.enrichEpisodesNow(context, forceAll = true)
                                AppToast.show("Refreshing episodes…")
                            },
                        )
                        ReelDivider()
                        ReelRow(
                            title = "Refresh badges",
                            subtitle = "Recompute NEW, SOON, FINALE and the rest",
                            leading = Icons.Outlined.BugReport,
                            onClick = {
                                SyncScheduler.refreshBadgesNow(context)
                                AppToast.show("Refreshing badges…")
                            },
                        )
                    }
                }

                item {
                    ReelGroup(title = "About") {
                        ReelRow(
                            title = "MediaTracker",
                            subtitle = "Version ${BuildConfig.VERSION_NAME}",
                            leading = Icons.Outlined.Movie,
                        )
                        ReelDivider()
                        ReelRow(
                            title = "Open-source licenses",
                            subtitle = "Libraries this app is built with",
                            leading = Icons.Outlined.Description,
                            onClick = { licensesOpen = true },
                            chevron = true,
                        )
                    }
                }
            }
        }
    }

    if (folderSheetOpen) {
        ReelSheet(onDismiss = { folderSheetOpen = false }, title = "Backup folder") {
            Text(
                "Automatic backups are written to:",
                style = ReelType.body(12.5f),
                color = c.ink2,
            )
            Text(
                AutoBackupStore.folderPath(context) ?: "Not set",
                style = ReelType.body(14f, FontWeight.W600),
                color = c.ink,
                modifier = Modifier.padding(top = 6.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReelButton(
                    "Change folder",
                    onClick = {
                        folderSheetOpen = false
                        autoBackupLauncher.launch(null)
                    },
                    style = ReelButtonStyle.Tonal,
                    modifier = Modifier.weight(1f),
                )
                ReelButton(
                    "Close",
                    onClick = { folderSheetOpen = false },
                    style = ReelButtonStyle.Soft,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    digestSheet?.let { which ->
        if (which == "day") {
            ReelSheet(onDismiss = { digestSheet = null }, title = "Digest day") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"
                    ).forEachIndexed { index, name ->
                        val value = index + 1
                        ReelRow(
                            title = name,
                            trailing = if (value == digestWeekday) {
                                { Icon(Icons.Outlined.Check, "Selected", tint = c.pri, modifier = Modifier.size(20.dp)) }
                            } else null,
                            onClick = {
                                digestWeekday = value
                                prefs.digestWeekday = value
                                DigestScheduler.schedule(context.applicationContext, value, digestTime)
                                digestSheet = null
                            },
                        )
                    }
                }
            }
        } else {
            ReelSheet(onDismiss = { digestSheet = null }, title = "Digest time") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(6, 8, 9, 12, 18, 19, 20, 21, 22).forEach { hour ->
                        val seconds = hour * 3600
                        ReelChip(
                            text = LocaleDates.timeOfDay(seconds, is24Hour),
                            small = true,
                            selected = seconds == digestTime,
                            onClick = {
                                digestTime = seconds
                                prefs.digestTime = seconds
                                DigestScheduler.schedule(context.applicationContext, digestWeekday, seconds)
                                digestSheet = null
                            },
                        )
                    }
                }
            }
        }
    }

    if (licensesOpen) {
        ReelSheet(onDismiss = { licensesOpen = false }, title = "Open-source licenses") {
            Text(
                "MediaTracker is built with open-source software, used under their respective licenses:\n\n" +
                    "• Jetpack Compose, Material 3 — Apache License 2.0\n" +
                    "• AndroidX Lifecycle, Activity, WorkManager, Core — Apache License 2.0\n" +
                    "• Room — Apache License 2.0\n" +
                    "• Coil — Apache License 2.0\n" +
                    "• Ktor, kotlinx.serialization, kotlinx.coroutines — Apache License 2.0\n" +
                    "• Glance (app widget) — Apache License 2.0\n" +
                    "• Instrument Serif, IBM Plex Sans, IBM Plex Mono, Space Grotesk — SIL Open Font License 1.1\n\n" +
                    "Film and TV metadata and artwork are provided by TMDB. This product uses the TMDB API but is not endorsed or certified by TMDB. TV air-time data is provided by TVMaze.",
                style = ReelType.body(12.5f),
                color = c.ink2,
            )
            Spacer(Modifier.height(12.dp))
            ReelButton("Done", onClick = { licensesOpen = false }, modifier = Modifier.fillMaxWidth())
        }
    }

    if (regionSheet) {
        ReelSheet(onDismiss = { regionSheet = false }, title = "Streaming region") {
            ReelKicker("Used to pick where a title is streaming")
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ReelChip(
                    text = "Automatic",
                    small = true,
                    selected = providerRegion.isBlank(),
                    onClick = {
                        providerRegion = ""
                        prefs.providerRegion = ""
                        SyncScheduler.enrichMetadataNow(context)
                        regionSheet = false
                    },
                )
                ProviderRegions.forEach { code ->
                    ReelChip(
                        text = regionDisplayName(code),
                        small = true,
                        selected = providerRegion == code,
                        onClick = {
                            providerRegion = code
                            prefs.providerRegion = code
                            SyncScheduler.enrichMetadataNow(context)
                            regionSheet = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DirectionPicker(selected: Int, dark: Boolean, onSelect: (Int) -> Unit) {
    val c = Reel.colors
    val entries = listOf(
        Triple("Ultraviolet", "Aubergine, violet, mint", ULTRAVIOLET_DIRECTION),
        Triple("Daylight", "Cobalt, teal, amber", DAYLIGHT_DIRECTION),
        Triple("Peony", "Raspberry rose, teal, amber", PEONY_DIRECTION),
        Triple("Evergreen", "Forest green, coral, deep teal", EVERGREEN_DIRECTION),
    )
    // A vertical two-column grid of stretched tiles: every theme gets an "Aa"
    // specimen in its own palette and typeface, and the page scrolls vertically.
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (name, blurb, direction) ->
                    val pal = reelColorsFor(direction, dark)
                    val on = direction == selected
                    val shape = ReelShapes.tile
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(shape)
                            .background(if (on) c.pc else c.s2)
                            .then(if (on) Modifier.border(2.dp, c.pri, shape) else Modifier)
                            .reelClickable(pressScale = 0.95f) { onSelect(direction) }
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(62.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(pal.bg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "Aa",
                                style = reelDisplayStyle(
                                    direction,
                                    30f,
                                    italic = false,
                                ),
                                color = pal.ink,
                                maxLines = 1,
                            )
                        }
                        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(pal.pri, pal.pc, pal.sc, pal.ter).forEach { color ->
                                Box(Modifier.size(9.dp).clip(CircleShape).background(color))
                            }
                        }
                        Text(
                            name,
                            style = ReelType.body(13f, FontWeight.W700),
                            color = if (on) c.onPc else c.ink,
                            modifier = Modifier.padding(top = 5.dp),
                        )
                        Text(
                            blurb,
                            style = ReelType.body(10f),
                            color = if (on) c.onPc.copy(alpha = 0.8f) else c.ink2,
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 1.dp),
                        )
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

