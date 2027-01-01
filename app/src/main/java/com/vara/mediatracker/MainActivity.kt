package com.vara.mediatracker

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import com.vara.mediatracker.ui.common.AppToastHost
import com.vara.mediatracker.ui.common.LibraryViewModel
import com.vara.mediatracker.widget.UpNextWidgetUpdater
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import coil3.compose.AsyncImage
import com.vara.mediatracker.data.db.EpisodeKeyReconciler
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.ui.common.LocalNowMillis
import com.vara.mediatracker.ui.common.rememberNowMillis
import com.vara.mediatracker.data.sync.SyncScheduler
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.ui.reel.ReelRoot
import com.vara.mediatracker.ui.reel.ReelTheme
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat

private const val EXTRA_SHORTCUT = "shortcut"

/** Sent by a notification (and once by a widget) to open one title. */
internal const val EXTRA_OPEN_MEDIA = "com.vara.mediatracker.extra.OPEN_MEDIA"

private const val CalendarTab = 4

private const val STATE_OPEN_MEDIA = "pending_open_media"
private const val STATE_SHORTCUT = "pending_shortcut"

class MainActivity : ComponentActivity() {

    private val container: AppContainer by lazy { (application as MediaTrackerApp).container }

    /**
     * A title a notification asked us to open. Held as state rather than read once, because a tap
     * while the app is already open arrives through [onNewIntent] and has to move the screen that
     * is on top.
     */
    private var pendingOpenMedia by mutableStateOf<String?>(null)

    /** A launcher shortcut ("calendar", "search") that asked for a particular screen. */
    private var pendingShortcut by mutableStateOf<String?>(null)

    override fun onStart() {
        super.onStart()
        // Background sync keeps the library fresh while the app is closed; this covers
        // the gap when the periodic run has not landed yet.
        SyncScheduler.syncOnForeground(this)
        // TVMaze air-time backfill, so the Radar/Coming Soon show real times promptly.
        SyncScheduler.enrichOnForeground(this)
        // Badges expire on a timer, so refresh them when the app opens.
        SyncScheduler.refreshBadgesOnForeground(this)
    }

    override fun onPause() {
        super.onPause()
        // The launcher is not watching while the app is foregrounded. Refresh the widget here
        // rather than on every DB change, so a binge does not write the widget once per episode.
        container.appScope.launch {
            UpNextWidgetUpdater.update(applicationContext)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingOpenMedia = intent.getStringExtra(EXTRA_OPEN_MEDIA)
        pendingShortcut = intent.getStringExtra(EXTRA_SHORTCUT)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(STATE_OPEN_MEDIA, pendingOpenMedia)
        outState.putString(STATE_SHORTCUT, pendingShortcut)
        super.onSaveInstanceState(outState)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Before super.onCreate: the theme swap has to happen while the window is still being
        // created, or the splash is dismissed into a frame of the wrong background.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            pendingOpenMedia = savedInstanceState.getString(STATE_OPEN_MEDIA)
            pendingShortcut = savedInstanceState.getString(STATE_SHORTCUT)
        } else {
            pendingOpenMedia = intent?.getStringExtra(EXTRA_OPEN_MEDIA)
            pendingShortcut = intent?.getStringExtra(EXTRA_SHORTCUT)
        }
        // Draw edge to edge: both system bars are transparent and the app's own
        // surfaces paint behind them (the list, the dock and detail backdrops all
        // run to the physical edges of the screen).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        container.preferences.migrateThemeDirectionIfNeeded()
        setContent {
            var currentThemePreset by remember { mutableIntStateOf(container.preferences.themePreset.takeIf { it in 0..3 } ?: 0) }
            var currentThemeMode by remember { mutableIntStateOf(container.preferences.themeMode) }
            val systemDark = isSystemInDarkTheme()
            val darkIcons = when (currentThemeMode) {
                1 -> true
                2 -> false
                else -> systemDark
            }
            // System icon colour follows the app's theme mode, not the system setting.
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !darkIcons
                    isAppearanceLightNavigationBars = !darkIcons
                }
            }

            ReelTheme(themeMode = currentThemeMode, directionIndex = currentThemePreset) {
                // Single app-wide clock so countdown labels stay live without each
                // card owning its own ticker coroutine.
                CompositionLocalProvider(LocalNowMillis provides rememberNowMillis()) {
                    Box(Modifier.fillMaxSize()) {
                        ReelRoot(
                            container = container,
                            themeMode = currentThemeMode,
                            onThemeModeChanged = { newMode ->
                                container.preferences.themeMode = newMode
                                currentThemeMode = newMode
                            },
                            directionIndex = currentThemePreset,
                            onDirectionChanged = { newDirection ->
                                container.preferences.themePreset = newDirection
                                currentThemePreset = newDirection
                            },
                            initialMediaId = pendingOpenMedia,
                            onInitialMediaOpened = {
                                pendingOpenMedia = null
                                intent?.removeExtra(EXTRA_OPEN_MEDIA)
                            },
                            initialShortcut = pendingShortcut,
                            onInitialShortcutHandled = {
                                pendingShortcut = null
                                intent?.removeExtra(EXTRA_SHORTCUT)
                            }
                        )
                        // The app's only feedback channel. `AppToast.show` has always worked and
                        // its host was always built — it was just never composed, so every sync,
                        // import and export failure, and every "Marked S2 E5 watched", went
                        // nowhere. Composed here rather than in the screen so it survives
                        // navigation and covers anything added later.
                        AppToastHost(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(top = 12.dp)
                        )
                    }
                }
            }
        }
    }
}
