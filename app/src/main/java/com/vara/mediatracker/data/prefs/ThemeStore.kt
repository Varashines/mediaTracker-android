package com.vara.mediatracker.data.prefs

import android.content.Context
import com.vara.mediatracker.ui.reel.ReelColors
import com.vara.mediatracker.ui.reel.reelColorsForContext

/** Read-only access to the appearance preferences for code outside composition (widgets, notifications). */
object ThemeStore {
    const val PREFS_FILE = "media_tracker_prefs"
    const val KEY_PRESET = "theme_preset"
    const val KEY_MODE = "theme_mode"

    fun themePrefs(context: Context): Pair<Int, Int> {
        val prefs = context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_PRESET, 0) to prefs.getInt(KEY_MODE, 1)
    }

    fun reelColors(context: Context): ReelColors {
        val (preset, mode) = themePrefs(context)
        return reelColorsForContext(context, preset, mode)
    }
}
