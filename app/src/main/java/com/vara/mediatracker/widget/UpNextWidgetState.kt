package com.vara.mediatracker.widget

import androidx.datastore.preferences.core.booleanPreferencesKey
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
}
