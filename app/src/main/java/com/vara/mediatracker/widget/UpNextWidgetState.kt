package com.vara.mediatracker.widget

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/** Primitive snapshot written by [UpNextWidgetUpdater]; the Glance composition reads only these. */
object UpNextWidgetState {
    val mediaId = stringPreferencesKey("media_id")
    val title = stringPreferencesKey("title")
    val subtitle = stringPreferencesKey("subtitle")
    val dateLabel = stringPreferencesKey("date_label")
    val posterPath = stringPreferencesKey("poster_path")
    val accent = stringPreferencesKey("accent")
    val hasData = booleanPreferencesKey("has_data")
    val themeBg = intPreferencesKey("theme_bg")
    val themeInk = intPreferencesKey("theme_ink")
    val themeInk2 = intPreferencesKey("theme_ink2")
    val themeAccent = intPreferencesKey("theme_accent")
    val themeBadgeBg = intPreferencesKey("theme_badge_bg")
    val themeBadgeFg = intPreferencesKey("theme_badge_fg")
}
