package com.vara.mediatracker.data.sync

import kotlinx.serialization.Serializable

@Serializable
data class RemoteMedia(
    val user_id: String,
    val media_id: String,
    val type: String,
    val state: String,
    val taste: String = "None",
    val custom_poster_url: String? = null,
    val is_soft_deleted: Boolean = false,
    val last_interaction_date: String? = null,
    val last_state_change_date: String? = null,
    /** When the title joined the library — the Mac's `dateAdded`. Never moves on a watch. */
    val date_added: String? = null,
    /**
     * The Mac's extracted poster palette.
     *
     * Read-only on this device: the Mac authors them, so they ride along on a pull and are not
     * part of the push payload at all. Being absent is what keeps a push from clearing them — the
     * server only writes the columns it is sent.
     */
    val theme_color_hex: String? = null,
    val theme_muted_color_hex: String? = null,
    val theme_secondary_color_hex: String? = null,
    val updated_at: String? = null
)

/**
 * A media row as it goes *up*, which is not the same shape as a row coming down.
 *
 * The upload type has no palette fields at all, rather than palette fields that are null. kotlinx
 * omits a property whose value is its default, so a batch of `RemoteMedia` objects disagreed about
 * their key set — one title with a taste, one without, one carrying a custom poster — and PostgREST
 * rejects that in full with PGRST102, the same 400 the Mac was failing on.
 *
 * Setting `encodeDefaults` fixes the keys, and sending `theme_color_hex = null` to fix them would be
 * worse: a null is an instruction to clear the column, so every Android sync would wipe the palette
 * the Mac extracted. A type that does not have the columns cannot say anything about them, which is
 * what this device actually means.
 */
@Serializable
data class RemoteMediaPush(
    val user_id: String,
    val media_id: String,
    val type: String,
    val state: String,
    val taste: String,
    val is_soft_deleted: Boolean,
    val last_interaction_date: String?,
    val last_state_change_date: String?,
    val date_added: String?,
    val updated_at: String?
)

@Serializable
data class RemoteEpisode(
    val user_id: String,
    val episode_id: String,
    val show_id: String,
    val season_number: Int,
    val episode_number: Int,
    val is_watched: Boolean,
    val watched_date: String? = null,
    val updated_at: String? = null
)

@Serializable
data class RemoteCollection(
    val user_id: String,
    val collection_id: String,
    val name: String,
    val system_image: String = "folder",
    val notes: String? = null,
    val is_pinned: Boolean = false,
    val is_smart: Boolean = false,
    val smart_rules: String? = null,
    val completed_item_ids: List<String> = emptyList(),
    val is_deleted: Boolean = false,
    val updated_at: String? = null
)

@Serializable
data class RemoteCollectionItem(
    val user_id: String,
    val collection_id: String,
    val media_id: String,
    val is_deleted: Boolean = false,
    val updated_at: String? = null
)

/*
 * Watch history payloads carry *no* default values on purpose: kotlinx.serialization omits
 * fields that equal their default (and the app's Json has encodeDefaults = false), so a batch
 * mixing rows with and without `episode_id` would send objects with different keys and
 * PostgREST rejects that with PGRST102 "All object keys must match".
 */
@Serializable
data class RemoteWatchCycle(
    val user_id: String,
    val cycle_id: String,
    val media_id: String,
    val kind: String,
    val started_at: String,
    val completed_at: String?,
    val state: String,
    val is_rewatch: Boolean,
    val is_complete: Boolean,
    val scope_episode_ids: List<String>,
    val is_backfilled: Boolean,
    val updated_at: String?
)

@Serializable
data class RemoteWatchEvent(
    val user_id: String,
    val event_id: String,
    val cycle_id: String,
    val media_id: String,
    val episode_id: String?,
    val watched_at: String,
    val source: String,
    val timezone_identifier: String?,
    val runtime_minutes: Int?,
    val voided_at: String?,
    val deduplication_key: String,
    val is_backfilled: Boolean,
    val updated_at: String?
)
