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

@Composable
internal fun ReelKeys(container: AppContainer, onBack: () -> Unit) {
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
    Column(Modifier.reelScreen().padding(bottom = navBottom)) {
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
                    Text("Saved", style = ReelType.meta(FontWeight.Medium), color = c.ink2)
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
internal fun StatusPill(label: String, connected: Boolean) {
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
            style = ReelType.meta(),
            color = if (connected) c.onGc else c.ink2,
        )
    }
}

@Composable
internal fun RevealIcon(revealed: Boolean, onToggle: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(ReelShapes.small)
            .reelClickable(pressScale = 0.85f, onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (revealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
            contentDescription = if (revealed) "Hide" else "Show",
            tint = Reel.colors.ink2,
            modifier = Modifier.size(20.dp),
        )
    }
}
