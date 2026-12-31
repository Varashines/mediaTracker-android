package com.vara.mediatracker.data.prefs

import android.content.Context
import android.content.SharedPreferences
import com.vara.mediatracker.data.sync.SyncCheckpoints
import com.vara.mediatracker.data.sync.SyncCheckpointStore
import com.vara.mediatracker.data.sync.SyncTable
import java.security.GeneralSecurityException

/** Stores ordinary preferences separately from Keystore-encrypted, backup-excluded credentials. */
class PreferencesManager private constructor(
    private val prefs: SharedPreferences,
    private val secrets: SharedPreferences,
    private val cipher: CredentialCipher
) {
    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE),
        context.getSharedPreferences(SECRETS_FILE, Context.MODE_PRIVATE),
        AndroidCredentialCipher()
    )

    internal constructor(context: Context, cipher: CredentialCipher) : this(
        context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE),
        context.getSharedPreferences(SECRETS_FILE, Context.MODE_PRIVATE),
        cipher
    )

    init {
        // The DI and UI call sites predate per-table checkpoints. Registering the same durable
        // store here lets CloudSyncManager own checkpoint writes without expanding this change
        // into AppContainer or ManualSync. Tests can still inject their own store into the manager.
        processCheckpointStore = object : SyncCheckpointStore {
            override fun load(): SyncCheckpoints = this@PreferencesManager.syncCheckpoints
            override fun saveBlocking(value: SyncCheckpoints) =
                this@PreferencesManager.writeSyncCheckpointsBlocking(value)
        }
        migrateLegacySyncWatermark()
        migratePlaintextCredentials()
    }

    /**
     * Encrypts plaintext left by either previous storage layout. The ciphertext is committed and
     * decrypted again before either old copy is removed, so a failed write or an unavailable
     * Keystore key can never destroy the only usable credential.
     */
    private fun migratePlaintextCredentials() {
        CREDENTIAL_KEYS.forEach(::migrateCredential)
    }

    private fun migrateCredential(key: String) {
        val secretPlaintext = secrets.getString(key, null)
        val legacyPlaintext = prefs.getString(key, null)
        if (secretPlaintext.isNullOrEmpty() && legacyPlaintext.isNullOrEmpty()) {
            // Nothing left to migrate. Checking the ciphertext first would cost a
            // Keystore decrypt on every cold start for no benefit.
            return
        }

        try {
            val encryptedKey = ciphertextKey(key)
            val existingCiphertext = secrets.getString(encryptedKey, null)
            if (existingCiphertext != null && cipher.decrypt(existingCiphertext) != null) {
                removePlaintextCredential(key)
                return
            }

            val plaintext = if (!secretPlaintext.isNullOrEmpty()) secretPlaintext else legacyPlaintext!!
            if (!secrets.edit().putString(encryptedKey, cipher.encrypt(plaintext)).commit()) return

            val readBack = secrets.getString(encryptedKey, null) ?: return
            if (cipher.decrypt(readBack) != plaintext) return
            removePlaintextCredential(key)
        } catch (_: GeneralSecurityException) {
            // Keep both plaintext sources intact. A later construction can retry the migration.
        }
    }

    private fun removePlaintextCredential(key: String) {
        if (secrets.contains(key)) secrets.edit().remove(key).commit()
        if (prefs.contains(key)) prefs.edit().remove(key).commit()
    }

    private fun readCredential(key: String): String {
        secrets.getString(ciphertextKey(key), null)?.let { encrypted ->
            cipher.decrypt(encrypted)?.let { return it }
        }
        // Migration can fail without making the app unusable. Never return ciphertext as a key.
        val secretPlaintext = secrets.getString(key, null)
        val legacyPlaintext = prefs.getString(key, null)
        return when {
            !secretPlaintext.isNullOrEmpty() -> secretPlaintext
            !legacyPlaintext.isNullOrEmpty() -> legacyPlaintext
            else -> secretPlaintext ?: legacyPlaintext ?: ""
        }
    }

    private fun writeCredentials(values: Map<String, String>) {
        val encryptedValues = try {
            values.mapValues { (_, value) -> cipher.encrypt(value) }
        } catch (e: GeneralSecurityException) {
            throw IllegalStateException("Could not encrypt credentials", e)
        }

        val editor = secrets.edit()
        encryptedValues.forEach { (key, encrypted) -> editor.putString(ciphertextKey(key), encrypted) }
        if (!editor.commit()) throw IllegalStateException("Could not persist encrypted credentials")

        val verifiedKeys = encryptedValues.filter { (key, _) ->
            val readBack = secrets.getString(ciphertextKey(key), null)
            readBack != null && cipher.decrypt(readBack) == values.getValue(key)
        }.keys
        if (verifiedKeys.size != values.size) {
            throw IllegalStateException("Could not verify encrypted credentials")
        }

        val secretsEditor = secrets.edit()
        verifiedKeys.forEach { key -> if (secrets.contains(key)) secretsEditor.remove(key) }
        secretsEditor.commit()
        val prefsEditor = prefs.edit()
        verifiedKeys.forEach { key -> if (prefs.contains(key)) prefsEditor.remove(key) }
        prefsEditor.commit()
    }

    var supabaseUrl: String
        get() = readCredential("supabase_url")
        set(value) = writeCredentials(mapOf("supabase_url" to value.trim()))

    var supabaseAnonKey: String
        get() = readCredential("supabase_anon_key")
        set(value) = writeCredentials(mapOf("supabase_anon_key" to value.trim()))

    var syncKey: String
        get() = readCredential("sync_key")
        set(value) = writeCredentials(mapOf("sync_key" to value.trim()))

    var tmdbApiKey: String
        get() = readCredential("tmdb_api_key")
        set(value) = writeCredentials(mapOf("tmdb_api_key" to value.trim()))

    var lastSyncTimestamp: Long
        get() = prefs.getLong("last_sync_timestamp", 0L)
        set(value) = prefs.edit().putLong("last_sync_timestamp", value).apply()

    /**
     * Six independent server-time pull positions.
     *
     * These are not secrets, but they deliberately live in the backup-excluded preferences file:
     * restoring an old library alongside a newer checkpoint would hide cloud rows. Each table's
     * value is inclusive, because keyset pulls must revisit rows tied at the boundary timestamp.
     */
    var syncCheckpoints: SyncCheckpoints
        get() {
            val values = SyncCheckpoints.storageKeys.mapValues { (_, key) -> secrets.getString(key, null) }
            if (values.any { it.value != null }) return SyncCheckpoints(
                media = values[SyncTable.MEDIA],
                episodes = values[SyncTable.EPISODES],
                collections = values[SyncTable.COLLECTIONS],
                collectionItems = values[SyncTable.COLLECTION_ITEMS],
                cycles = values[SyncTable.CYCLES],
                events = values[SyncTable.EVENTS]
            )
            // Fallback also covers an invalid legacy value that could not be migrated: reading it
            // throws, so sync fails closed rather than quietly starting a destructive full pull.
            return SyncCheckpoints.legacy(prefs.getString("sync_watermark", null))
        }
        set(value) = writeSyncCheckpointsBlocking(value)

    /**
     * Compatibility seam for the existing Settings/Home manual-sync path. It now encodes all six
     * positions; a caller may still supply the old single ISO timestamp, which seeds every table.
     */
    var syncWatermark: String?
        get() = syncCheckpoints.takeIf { !it.isEmpty }?.encode()
        set(value) {
            if (value == null) clearSyncCheckpointBlocking()
            else writeSyncCheckpointsBlocking(SyncCheckpoints.decode(value))
        }

    private fun writeSyncCheckpointsBlocking(value: SyncCheckpoints) {
        val editor = secrets.edit()
        SyncCheckpoints.storageKeys.forEach { (table, key) ->
            val watermark = value.forTable(table)
            if (watermark == null) editor.remove(key) else editor.putString(key, watermark)
        }
        if (!editor.commit()) throw IllegalStateException("Could not persist sync checkpoints")
        val stored = syncCheckpoints
        if (stored != value) throw IllegalStateException("Could not verify sync checkpoints")
    }

    private fun migrateLegacySyncWatermark() {
        val legacy = prefs.getString("sync_watermark", null) ?: return
        if (SyncCheckpoints.storageKeys.values.any(secrets::contains)) {
            // A previous migration committed the six values but died before removing the old
            // backed-up scalar. Never let that stale scalar overwrite newer per-table progress.
            prefs.edit().remove("sync_watermark").commit()
            return
        }
        val migrated = try {
            SyncCheckpoints.decode(legacy)
        } catch (_: IllegalArgumentException) {
            return // Leave the evidence intact; a later read fails closed.
        }
        writeSyncCheckpointsBlocking(migrated)
        // Remove the backed-up copy only after the six excluded values are durable.
        prefs.edit().remove("sync_watermark").commit()
    }

    /** Clears every pull checkpoint durably before a restore transaction begins. */
    fun clearSyncCheckpointBlocking() {
        val editor = secrets.edit()
        SyncCheckpoints.storageKeys.values.forEach(editor::remove)
        if (!editor.commit()) throw IllegalStateException("Could not clear sync checkpoints")
        prefs.edit()
            .remove("sync_watermark")
            .remove("last_sync_timestamp")
            .commit()
    }

    /**
     * Whether the first-run screen has been dismissed.
     *
     * Only the *dismissal* is stored. The screen is for someone who has just installed the app and
     * has no idea what it does or how the two devices find each other, so it is shown until it is
     * answered — not keyed to an empty library, which would bring it back when a library empties.
     */
    var hasSeenWelcome: Boolean
        get() = prefs.getBoolean("has_seen_welcome", false)
        set(value) = prefs.edit().putBoolean("has_seen_welcome", value).apply()

    /**
     * ISO-3166 region the Discovery providers were last enriched for. When the device
     * region changes, providers are cleared and re-fetched so they stay region-correct.
     */
    var lastEnrichRegion: String
        get() = prefs.getString("last_enrich_region", "") ?: ""
        set(value) = prefs.edit().putString("last_enrich_region", value).apply()

    /**
     * Manual provider region override (ISO-3166, e.g. "IN"). Empty means "auto", which
     * uses the SIM country then the locale region.
     */
    var providerRegion: String
        get() = prefs.getString("provider_region", "") ?: ""
        set(value) = prefs.edit().putString("provider_region", value.trim().uppercase()).apply()

    /**
     * Theme Preset (0: Mac, 1: Trippy, 2: Chill, 3: Epic, 4: Emotional, 5: Sunset)
     * Matches the macOS AppThemeCoordinator presets.
     */
    var themePreset: Int
        get() = prefs.getInt("theme_preset", 0)
        set(value) = prefs.edit().putInt("theme_preset", value).apply()

    /** Recent search terms, newest first (max 6), persisted as a JSON array. */
    var recentSearches: List<String>
        get() = runCatching {
            val arr = org.json.JSONArray(prefs.getString("recent_searches", "[]"))
            (0 until arr.length()).mapNotNull { i -> arr.optString(i).takeIf { it.isNotBlank() } }
        }.getOrDefault(emptyList())
        set(value) {
            prefs.edit().putString("recent_searches", org.json.JSONArray(value).toString()).apply()
        }

    /**
     * Whether detail pages take their background and accents from each title's poster
     * palette. Off uses the app theme everywhere on detail.
     */
    var detailPosterPalette: Boolean
        get() = prefs.getBoolean("detail_poster_palette", true)
        set(value) = prefs.edit().putBoolean("detail_poster_palette", value).apply()

    /**
     * Theme Mode:
     * 0: System / Auto
     * 1: Dark
     * 2: Light
     */
    var themeMode: Int
        get() = prefs.getInt("theme_mode", 1) // default to dark
        set(value) = prefs.edit().putInt("theme_mode", value).apply()

    /**
     * Set once the one-shot episode key reconciliation has completed successfully.
     * The reconciler is idempotent, so a stale `false` only costs a cheap no-op scan.
     */
    var episodeKeyMigrationDone: Boolean
        get() = prefs.getBoolean("episode_key_migration_v3_done", false)
        set(value) = prefs.edit().putBoolean("episode_key_migration_v3_done", value).apply()

    /**
     * Mac parity: when a show reaches Completed, tick any remaining episodes that have
     * already aired. Off by default, same as the Mac preference.
     */
    var autoMarkEpisodesWatched: Boolean
        get() = prefs.getBoolean("auto_mark_episodes_watched", false)
        set(value) = prefs.edit().putBoolean("auto_mark_episodes_watched", value).apply()

    /**
     * Set once the one-time reopen of shows the old auto-complete rule marked Completed
     * too early has run. Idempotent, so a stale false only costs one cheap scan.
     */
    var completedShowRepairDone: Boolean
        get() = prefs.getBoolean("completed_show_repair_done", false)
        set(value) = prefs.edit().putBoolean("completed_show_repair_done", value).apply()

    /**
     * Maps any earlier direction value onto the current 0 Ultraviolet / 1 Daylight /
     * 2 Peony / 3 Evergreen set: Ultraviolet is the default for everyone.
     */
    var themeDirectionMigrated: Boolean
        get() = prefs.getBoolean("theme_direction_v5", false)
        set(value) = prefs.edit().putBoolean("theme_direction_v5", value).apply()

    fun migrateThemeDirectionIfNeeded() {
        if (themeDirectionMigrated) return
        themePreset = 0
        themeDirectionMigrated = true
    }

    /**
     * Set once Completed shows with unwatched episodes dated after completion
     * (new or upcoming seasons) have been reopened to Active. Idempotent.
     */
    var completedShowReopenDone: Boolean
        get() = prefs.getBoolean("completed_show_reopen_done", false)
        set(value) = prefs.edit().putBoolean("completed_show_reopen_done", value).apply()

    /**
     * Set once legacy taste spellings ("Loved"/"Liked"/"Disliked") have been rewritten to the
     * canonical "Love"/"Like"/"Dislike" the macOS enum understands. Idempotent if it re-runs.
     */
    var tasteCanonicalizationDone: Boolean
        get() = prefs.getBoolean("taste_canonicalization_done", false)
        set(value) = prefs.edit().putBoolean("taste_canonicalization_done", value).apply()

    /**
     * Caches the resolved network or production company for a media item so it's
     * immediately available everywhere without making repetitive TMDB calls.
     */
    fun getCachedNetwork(mediaId: String): String? {
        return prefs.getString("network_$mediaId", null)
    }

    fun setCachedNetwork(mediaId: String, networkName: String) {
        prefs.edit().putString("network_$mediaId", networkName).apply()
    }

    fun getCachedRuntime(mediaId: String): Int? {
        val rt = prefs.getInt("runtime_$mediaId", -1)
        return if (rt > 0) rt else null
    }

    fun setCachedRuntime(mediaId: String, runtimeMinutes: Int) {
        prefs.edit().putInt("runtime_$mediaId", runtimeMinutes).apply()
    }

    fun getCachedGenres(mediaId: String): String? {
        return prefs.getString("genres_$mediaId", null)
    }

    fun setCachedGenres(mediaId: String, genres: String) {
        prefs.edit().putString("genres_$mediaId", genres).apply()
    }

    fun getCachedVoteAverage(mediaId: String): Float? {
        val vote = prefs.getFloat("vote_$mediaId", -1f)
        return if (vote > 0f) vote else null
    }

    fun setCachedVoteAverage(mediaId: String, vote: Float) {
        prefs.edit().putFloat("vote_$mediaId", vote).apply()
    }

    /**
     * Notifications are global, matching the Mac: a master switch, one channel per media type,
     * and the time of day a release is announced. There is deliberately no per-title opt-in —
     * the Mac has none either, and a per-release set grew without bound while duplicating
     * information the app already holds.
     *
     * An unset master or channel reads as enabled. `getBoolean` returns the default for a key
     * that was never written, which is the same trap the Mac's `isChannelEnabled` guards
     * against: a user who has never opened the screen is not a user who turned it off.
     */
    var notificationsEnabled: Boolean
        get() = prefs.getBoolean("notifications_enabled", true)
        set(value) = prefs.edit().putBoolean("notifications_enabled", value).apply()

    var notificationsMovies: Boolean
        get() = prefs.getBoolean("notifications_movies", true)
        set(value) = prefs.edit().putBoolean("notifications_movies", value).apply()

    var notificationsTv: Boolean
        get() = prefs.getBoolean("notifications_tv", true)
        set(value) = prefs.edit().putBoolean("notifications_tv", value).apply()

    /**
     * Removes the per-title alert set left behind by the previous model. Nothing reads it now;
     * it is deleted rather than left to sit in prefs forever. Idempotent — removing an absent
     * key is a no-op.
     */
    fun clearLegacyReleaseAlerts() {
        if (prefs.contains(LEGACY_KEY_RELEASE_ALERTS)) {
            prefs.edit().remove(LEGACY_KEY_RELEASE_ALERTS).apply()
        }
    }

    /** Delivery time as seconds past local midnight. 09:00, as on the Mac. */
    var notificationsTime: Int
        get() = prefs.getInt("notifications_time", 9 * 3600)
        set(value) = prefs.edit().putInt("notifications_time", value).apply()

    /**
     * Weekly digest — the Mac's keys and its defaults too: off unless asked for, Sunday, 19:00.
     * Weekdays are stored 1..7 Sunday-first, which is the Mac's convention, not java.time's.
     */
    var digestEnabled: Boolean
        get() = prefs.getBoolean("weekly_digest_enabled", false)
        set(value) = prefs.edit().putBoolean("weekly_digest_enabled", value).apply()

    var digestWeekday: Int
        get() = prefs.getInt("weekly_digest_weekday", 1)
        set(value) = prefs.edit().putInt("weekly_digest_weekday", value).apply()

    var digestTime: Int
        get() = prefs.getInt("weekly_digest_time", 19 * 3600)
        set(value) = prefs.edit().putInt("weekly_digest_time", value).apply()

    /**
     * Set once the one-time poster-colour pull has completed *successfully*.
     *
     * The bulk colour backfill preserved each row's `updated_at`, so the watermarked pull can never
     * see those colours — this flag is what makes the one explicit fetch happen, once, instead of on
     * every launch. Only set when the fetch actually reached the cloud, so a launch without network
     * tries again rather than giving up permanently.
     */
    var themeColorPullDone: Boolean
        get() = prefs.getBoolean("theme_color_pull_done", false)
        set(value) = prefs.edit().putBoolean("theme_color_pull_done", value).apply()

    /**
     * Persists every credential in a single atomic edit. Called on a debounce rather
     * than per keystroke, so four keys commit together instead of racing each other.
     */
    fun saveCredentials(
        supabaseUrl: String,
        supabaseAnonKey: String,
        syncKey: String,
        tmdbApiKey: String
    ) {
        writeCredentials(
            linkedMapOf(
                "supabase_url" to supabaseUrl.trim(),
                "supabase_anon_key" to supabaseAnonKey.trim(),
                "sync_key" to syncKey.trim(),
                "tmdb_api_key" to tmdbApiKey.trim()
            )
        )
    }

    companion object {
        @Volatile
        private var processCheckpointStore: SyncCheckpointStore? = null

        /** Fail clearly if a manager is built without first constructing the app's preferences. */
        internal fun syncCheckpointStore(): SyncCheckpointStore =
            checkNotNull(processCheckpointStore) { "PreferencesManager has not been initialized" }
    }
}

private val CREDENTIAL_KEYS = listOf("supabase_url", "supabase_anon_key", "sync_key", "tmdb_api_key")

private fun ciphertextKey(key: String) = "${key}_ciphertext"

/** Ordinary settings remain eligible for backup. */
private const val PREFS_FILE = "media_tracker_prefs"

/** The one preferences file the backup rules exclude. */
private const val SECRETS_FILE = "media_tracker_secrets"

private const val LEGACY_KEY_RELEASE_ALERTS = "release_alerts"
