package com.vara.mediatracker.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.vara.mediatracker.MediaTrackerApp
import com.vara.mediatracker.ui.home.UpNextResolver
import com.vara.mediatracker.ui.reel.reelColorsForContext
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Refreshes every placed Up next widget from Room.
 *
 * Called from the app's pause, the sync worker, the badge worker, and the widget receiver. The
 * poster is prefetched only when the next title (or its poster URL) changes; the rest is a small
 * preferences snapshot that `provideGlance` can read without touching the database.
 */
object UpNextWidgetUpdater {

    suspend fun update(context: Context) = withContext(Dispatchers.IO) {
        val ids = runCatching {
            GlanceAppWidgetManager(context).getGlanceIds(UpNextWidget::class.java)
        }.getOrDefault(emptyList())
        if (ids.isEmpty()) return@withContext

        val app = context.applicationContext as? MediaTrackerApp ?: return@withContext
        val palette = reelColorsForContext(
            context,
            directionIndex = app.container.preferences.themePreset,
            themeMode = app.container.preferences.themeMode,
        )
        val item = runCatching { UpNextResolver.resolve(app.container) }.getOrNull()
        val poster = item?.let { next ->
            UpNextPosterCache.ensure(context, next.mediaId, next.posterUrl)
        }

        for (id in ids) {
            updateAppWidgetState(context, PreferencesGlanceStateDefinition, id) { current ->
                current.toMutablePreferences().apply {
                    clear()
                    this[UpNextWidgetState.themeBg] = palette.bg.toArgb()
                    this[UpNextWidgetState.themeInk] = palette.ink.toArgb()
                    this[UpNextWidgetState.themeInk2] = palette.ink2.toArgb()
                    this[UpNextWidgetState.themeAccent] = palette.pri.toArgb()
                    this[UpNextWidgetState.themeBadgeBg] = palette.pc.toArgb()
                    this[UpNextWidgetState.themeBadgeFg] = palette.onPc.toArgb()
                    if (item == null) {
                        this[UpNextWidgetState.hasData] = false
                    } else {
                        this[UpNextWidgetState.mediaId] = item.mediaId
                        this[UpNextWidgetState.title] = item.title
                        this[UpNextWidgetState.subtitle] = item.subtitle
                        this[UpNextWidgetState.dateLabel] = item.dateLabel
                        this[UpNextWidgetState.accent] = item.accentHex ?: "#0A84FF"
                        poster?.let { this[UpNextWidgetState.posterPath] = it.absolutePath }
                        this[UpNextWidgetState.hasData] = true
                    }
                }
            }
            UpNextWidget().update(context, id)
        }
    }
}
