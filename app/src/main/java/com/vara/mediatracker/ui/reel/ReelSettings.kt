package com.vara.mediatracker.ui.reel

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Download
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
    var page by rememberSaveable { mutableIntStateOf(if (openKeys) 1 else 0) }
    androidx.activity.compose.BackHandler(enabled = page == 1) { page = 0 }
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
            onBack = onBack,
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
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenKeys: () -> Unit,
) {
    val c = Reel.colors
    val context = LocalContext.current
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
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding()) {
        ReelTopBar(title = "Settings", onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = navBottom + 40.dp),
        ) {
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
                                haptics.tap()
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
                        trailing = {
                            ReelSwitch(detailPosterPalette) { on ->
                                haptics.toggle()
                                detailPosterPalette = on
                                prefs.detailPosterPalette = on
                            }
                        },
                    )
                    ReelDivider()
                    ReelRow(
                        title = "Streaming region",
                        subtitle = providerRegion.takeIf { it.isNotBlank() }?.let { "${regionDisplayName(it)} ($it)" } ?: "Automatic",
                        onClick = { regionSheet = true },
                        chevron = true,
                    )
                }
            }

            item {
                ReelGroup(title = "Play & notify") {
                    ReelRow(
                        title = "Release notifications",
                        subtitle = if (notificationsEnabled) "On" else "Off",
                        leading = Icons.Outlined.Notifications,
                        trailing = {
                            ReelSwitch(notificationsEnabled) { on ->
                                haptics.toggle()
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
                            trailing = {
                                ReelSwitch(notificationsTv) { on ->
                                    notificationsTv = on
                                    prefs.notificationsTv = on
                                    reschedule()
                                }
                            },
                        )
                        ReelDivider()
                        ReelRow(
                            title = "Weekly digest",
                            subtitle = "A summary of what's airing and leaving",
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
                                subtitle = weekdayName(digestWeekday),
                                trailingText = "Change",
                                onClick = { digestSheet = "day" },
                            )
                            ReelDivider()
                            ReelRow(
                                title = "Digest time",
                                subtitle = clockLabel(digestTime),
                                trailingText = "Change",
                                onClick = { digestSheet = "time" },
                            )
                        }
                    }
                    ReelDivider()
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
                ReelGroup(title = "Sync") {
                    ReelRow(
                        title = if (isCloudConnected) "Cloud sync" else "Connect cloud sync",
                        subtitle = if (isCloudConnected) lastSyncLabel else "Add your Supabase URL and sync key",
                        leading = Icons.Outlined.Cloud,
                        trailingText = if (isCloudConnected) "CONNECTED" else null,
                        onClick = onOpenKeys,
                        chevron = true,
                    )
                    ReelDivider()
                    ReelRow(
                        title = "Keys",
                        subtitle = "TMDB, Supabase and sync key",
                        leading = Icons.Outlined.Key,
                        onClick = onOpenKeys,
                        chevron = true,
                    )
                    if (isCloudConnected) {
                        ReelDivider()
                        ReelRow(
                            title = if (syncing) "Syncing…" else "Sync now",
                            subtitle = "Push and pull library changes",
                            leading = Icons.Outlined.Refresh,
                            onClick = { if (!syncing) syncNow() },
                        )
                        ReelDivider()
                        ReelRow(
                            title = "Background sync",
                            subtitle = if (backgroundSync) "Periodic sync and badge refresh on" else "Off",
                            trailing = {
                                ReelSwitch(backgroundSync) { on ->
                                    backgroundSync = on
                                    haptics.toggle()
                                    SyncScheduler.setEnabled(context, on)
                                    if (on) SyncScheduler.syncNow(context)
                                }
                            },
                        )
                    }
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
                        onClick = { restoreLauncher.launch(arrayOf("application/json", "*/*")) },
                    )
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
                            text = clockLabel(seconds),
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
private fun ReelKeys(container: AppContainer, onBack: () -> Unit) {
    val c = Reel.colors
    val prefs = container.preferences
    var supabaseUrl by rememberSaveable { mutableStateOf(prefs.supabaseUrl) }
    var supabaseAnonKey by rememberSaveable { mutableStateOf(prefs.supabaseAnonKey) }
    var syncKey by rememberSaveable { mutableStateOf(prefs.syncKey) }
    var tmdbKey by rememberSaveable { mutableStateOf(prefs.tmdbApiKey) }
    var revealUrl by remember { mutableStateOf(false) }
    var revealAnon by remember { mutableStateOf(false) }
    var revealSync by remember { mutableStateOf(false) }
    var revealTmdb by remember { mutableStateOf(false) }
    var edited by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }

    LaunchedEffect(supabaseUrl, supabaseAnonKey, syncKey, tmdbKey) {
        if (edited) {
            delay(400)
            prefs.saveCredentials(supabaseUrl, supabaseAnonKey, syncKey, tmdbKey)
            saved = true
            edited = false
        }
    }

    val cloudConnected = supabaseUrl.startsWith("https://") && supabaseAnonKey.isNotBlank() && syncKey.isNotBlank()
    val tmdbConnected = tmdbKey.isNotBlank()

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().padding(bottom = navBottom)) {
        ReelTopBar(title = "Keys", onBack = {
            prefs.saveCredentials(supabaseUrl, supabaseAnonKey, syncKey, tmdbKey)
            onBack()
        })
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusPill("Cloud sync", cloudConnected)
                StatusPill("TMDB", tmdbConnected)
                Spacer(Modifier.weight(1f))
                if (saved) {
                    Text("Saved", style = ReelType.mono(10f), color = c.ink2)
                }
            }
            Text(
                "Cloud sync brings your library, progress and watch history across from the Mac app and your other devices. TMDB adds real posters, overviews and recommendations.",
                style = ReelType.body(12f),
                color = c.ink2,
            )
            ReelField(
                label = "TMDB API key",
                value = tmdbKey,
                onValueChange = { tmdbKey = it.trim(); edited = true; saved = false },
                placeholder = "v3 API key or v4 read token",
                secret = true,
                revealed = revealTmdb,
                keyboardType = KeyboardType.Password,
                trailing = { RevealIcon(revealTmdb) { revealTmdb = !revealTmdb } },
            )
            ReelKicker("Sync", modifier = Modifier.padding(top = 4.dp))
            ReelField(
                label = "Supabase URL",
                value = supabaseUrl,
                onValueChange = { supabaseUrl = it.trim(); edited = true; saved = false },
                placeholder = "https://your-project.supabase.co",
                keyboardType = KeyboardType.Uri,
                trailing = { RevealIcon(revealUrl) { revealUrl = !revealUrl } },
            )
            ReelField(
                label = "Supabase anon key",
                value = supabaseAnonKey,
                onValueChange = { supabaseAnonKey = it.trim(); edited = true; saved = false },
                placeholder = "eyJhbGci…",
                secret = true,
                revealed = revealAnon,
                keyboardType = KeyboardType.Password,
                trailing = { RevealIcon(revealAnon) { revealAnon = !revealAnon } },
            )
            ReelField(
                label = "Sync key",
                value = syncKey,
                onValueChange = { syncKey = it.trim(); edited = true; saved = false },
                placeholder = "The same key as the Mac app",
                secret = true,
                revealed = revealSync,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
                onImeAction = {
                    prefs.saveCredentials(supabaseUrl, supabaseAnonKey, syncKey, tmdbKey)
                    saved = true
                },
                trailing = { RevealIcon(revealSync) { revealSync = !revealSync } },
            )
            Text(
                "Keys save automatically as you type. The sync key is shown in the Mac app under Settings → Keys.",
                style = ReelType.body(11.5f),
                color = c.ink2,
            )
        }
    }
}

@Composable
private fun StatusPill(label: String, connected: Boolean) {
    val c = Reel.colors
    Row(
        modifier = Modifier
            .clip(ReelShapes.badge)
            .background(if (connected) c.gc else c.s2)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            "$label · ${if (connected) "Connected" else "Not set"}",
            style = ReelType.mono(9.5f, FontWeight.W600),
            color = if (connected) c.onGc else c.ink2,
        )
    }
}

@Composable
private fun RevealIcon(revealed: Boolean, onToggle: () -> Unit) {
    Icon(
        if (revealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
        if (revealed) "Hide" else "Show",
        tint = Reel.colors.ink2,
        modifier = Modifier.size(20.dp).clip(ReelShapes.small).reelClickable(pressScale = 0.85f, onClick = onToggle),
    )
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

private fun weekdayName(macWeekday: Int): String = listOf(
    "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"
).getOrElse((macWeekday - 1).coerceIn(0, 6)) { "Monday" }

private fun clockLabel(secondsOfDay: Int): String {
    val totalMinutes = (secondsOfDay / 60).coerceIn(0, 24 * 60 - 1)
    val hour24 = totalMinutes / 60
    val minute = totalMinutes % 60
    val suffix = if (hour24 >= 12) "PM" else "AM"
    val hour12 = when (val h = hour24 % 12) { 0 -> 12; else -> h }
    return String.format(java.util.Locale.US, "%d:%02d %s", hour12, minute, suffix)
}
