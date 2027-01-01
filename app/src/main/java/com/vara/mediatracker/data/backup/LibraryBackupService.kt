package com.vara.mediatracker.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.vara.mediatracker.BuildConfig
import com.vara.mediatracker.data.badge.BadgeComputer
import com.vara.mediatracker.data.db.MEDIA_TRACKER_DATABASE_VERSION
import com.vara.mediatracker.data.model.CollectionEntity
import com.vara.mediatracker.data.model.CollectionItemEntity
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.WatchCycleEntity
import com.vara.mediatracker.data.model.WatchEventEntity
import com.vara.mediatracker.data.sync.NotificationScheduler
import com.vara.mediatracker.data.sync.ReleaseReminderPlanner
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.widget.UpNextWidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The whole library as one JSON file.
 *
 * This exists for the case cloud sync cannot cover: the phone is lost, the app is uninstalled, or
 * the credentials are gone. Sync restores a library only while a device with the same sync key
 * exists; a file on the user's own storage restores it with nothing else in the loop.
 *
 * It is a *backup*, not a sync format. Ids are the room primary keys and are preserved, so
 * importing into a library that already has the same title replaces it rather than duplicating it —
 * which also makes importing an old backup a safe undo for a bad edit.
 *
 * Version 2 adds a format tag, a format version, the app version, and an explicit count manifest.
 * A future file therefore cannot be decoded as a current one just because the JSON happens to
 * share field names. Version 1 files, which had only `schema` and `app`, still import.
 */
@Serializable
data class BackupCounts(
    val media: Int = 0,
    val episodes: Int = 0,
    val collections: Int = 0,
    val collectionItems: Int = 0,
    val cycles: Int = 0,
    val events: Int = 0
)

@Serializable
data class LibraryBackup(
    /** Null in a version-1 file; [LibraryBackupService.FORMAT] in a version-2 file. */
    val format: String? = null,
    /** Null in a version-1 file; the format version in a version-2 file. */
    val version: Int? = null,
    val schema: Int = 1,
    val app: String = "MediaTracker",
    val appVersion: String? = null,
    val exportedAt: String,
    val counts: BackupCounts? = null,
    val media: List<MediaItemEntity> = emptyList(),
    val episodes: List<EpisodeEntity> = emptyList(),
    val collections: List<CollectionEntity> = emptyList(),
    val collectionItems: List<CollectionItemEntity> = emptyList(),
    val cycles: List<WatchCycleEntity> = emptyList(),
    val events: List<WatchEventEntity> = emptyList()
)

data class ImportSummary(
    val media: Int,
    val episodes: Int,
    val collections: Int,
    val collectionItems: Int,
    val cycles: Int,
    val events: Int
) {
    /** Kept for callers that only care about the history size. */
    val history: Int get() = events
}

/** A validated file, ready to be applied. */
data class ParsedBackup(
    val backup: LibraryBackup,
    val summary: ImportSummary
)

object LibraryBackupService {

    const val FORMAT = "mediatracker-backup"
    const val CURRENT_FORMAT_VERSION = 2

    /** Larger files are rejected before decoding, so a bad pick cannot exhaust memory. */
    const val MAX_BACKUP_BYTES = 16 * 1024 * 1024

    private const val READ_CHUNK = 8 * 1024

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    /**
     * Writes to the cache directory rather than asking for storage permission: the file is handed
     * straight to the system share sheet, which grants the receiving app read access to this one
     * URI. Nothing needs `WRITE_EXTERNAL_STORAGE`, which has not been grantable for years anyway.
     */
    suspend fun export(container: AppContainer, context: Context): File = withContext(Dispatchers.IO) {
        val bytes = exportJson(container)
        val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val dir = File(context.cacheDir, "backups").apply { mkdirs() }
        // Keep only the newest export; stale exports are deleted before writing a new one.
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "mediatracker-$stamp-${System.currentTimeMillis()}.json")
        file.writeBytes(bytes)
        file
    }

    /** Consistent JSON snapshot of the whole library, shared by manual and automatic backups. */
    suspend fun exportJson(container: AppContainer): ByteArray = withContext(Dispatchers.IO) {
        // One Room transaction gives the file a consistent snapshot across media,
        // episodes, collections, and history instead of mixing six points in time.
        val backup = container.database.withTransaction {
            val media = container.mediaDao.getAllActiveMedia().first()
            val episodes = container.mediaDao.getAllEpisodesList()
            val collections = container.database.collectionDao().getAllCollections()
            val collectionItems = container.database.collectionDao().getAllCollectionItems()
            val cycles = container.database.watchHistoryDao().getAllCycles()
            val events = container.database.watchHistoryDao().getAllEvents()
            LibraryBackup(
                format = FORMAT,
                version = CURRENT_FORMAT_VERSION,
                schema = MEDIA_TRACKER_DATABASE_VERSION,
                app = "MediaTracker",
                appVersion = BuildConfig.VERSION_NAME,
                exportedAt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date()),
                counts = BackupCounts(
                    media = media.size,
                    episodes = episodes.size,
                    collections = collections.size,
                    collectionItems = collectionItems.size,
                    cycles = cycles.size,
                    events = events.size
                ),
                media = media,
                episodes = episodes,
                collections = collections,
                collectionItems = collectionItems,
                cycles = cycles,
                events = events
            )
        }
        val bytes = json.encodeToString(LibraryBackup.serializer(), backup).toByteArray(Charsets.UTF_8)
        check(bytes.size <= MAX_BACKUP_BYTES) {
            "This library is too large for a MediaTracker backup file"
        }
        bytes
    }

    /**
     * Reads and validates a file without changing the database, so the UI can show the counts and
     * ask before replacing anything.
     */
    suspend fun read(container: AppContainer, uri: Uri, context: Context): ParsedBackup =
        withContext(Dispatchers.IO) {
            val text = readBounded(context, uri)
            val backup = json.decodeFromString(LibraryBackup.serializer(), text)
            validationError(backup)?.let { error(it) }
            ParsedBackup(backup = backup, summary = summaryOf(backup))
        }

    /** Applies a file that already passed [read]. */
    suspend fun apply(container: AppContainer, backup: LibraryBackup, context: Context): ImportSummary =
        withContext(Dispatchers.IO) {
            // Re-check: apply is public, and a caller must not be able to skip the envelope rules.
            validationError(backup)?.let { error(it) }

            // One transaction: a half-applied backup is a library that is neither the old one nor
            // the new one, and the user has no way to tell which rows landed.
            container.database.withTransaction {
                // A restore is a deliberate local edit. Clear the pull checkpoint durably before
                // applying so a crash cannot leave restored rows behind an already-advanced watermark.
                container.preferences.clearSyncCheckpointBlocking()

                container.mediaDao.upsertMedia(
                    backup.media.map { it.copy(syncDirty = true, syncRevision = it.syncRevision + 1) }
                )
                container.mediaDao.upsertEpisodes(
                    backup.episodes.map { it.copy(syncDirty = true, syncRevision = it.syncRevision + 1) }
                )
                container.database.collectionDao().upsertCollections(
                    backup.collections.map { it.copy(syncDirty = true, syncRevision = it.syncRevision + 1) }
                )
                container.database.collectionDao().upsertCollectionItems(
                    backup.collectionItems.map { it.copy(syncDirty = true, syncRevision = it.syncRevision + 1) }
                )
                container.database.watchHistoryDao().upsertCycles(
                    backup.cycles.map { it.copy(syncDirty = true, syncRevision = it.syncRevision + 1) }
                )
                container.database.watchHistoryDao().upsertEvents(
                    backup.events.map { it.copy(syncDirty = true, syncRevision = it.syncRevision + 1) }
                )
            }

            // Derived state is not in the file; rebuild it after the restore commits.
            BadgeComputer.recompute(container.database)
            UpNextWidgetUpdater.update(context)
            NotificationScheduler.syncAll(context, ReleaseReminderPlanner.plan(container))
            summaryOf(backup)
        }

    /** Convenience for callers that do not need the confirmation step. */
    suspend fun import(container: AppContainer, uri: Uri, context: Context): ImportSummary {
        val parsed = read(container, uri, context)
        return apply(container, parsed.backup, context)
    }

    /**
     * Null when the file is safe to apply; otherwise a message written for the user.
     *
     * Internal rather than private so the format rules can be unit-tested without a Context.
     */
    internal fun validationError(backup: LibraryBackup): String? {
        if (backup.app != "MediaTracker") return "That file is not a MediaTracker backup"

        val version = backup.version
        if (backup.format == null) {
            // Version 1: no envelope. Only the old schema is known to this decoder.
            if (version != null && version != 1) return "Unsupported backup version"
            if (backup.schema != 1) return "Unsupported backup schema"
            if (backup.counts != null) return "A version-1 backup cannot carry counts"
            return null
        }

        if (backup.format != FORMAT) return "That file is not a MediaTracker backup"
        if (version == null || version !in 1..CURRENT_FORMAT_VERSION) {
            return "This backup was written by a newer version of MediaTracker"
        }
        if (backup.schema !in 1..MEDIA_TRACKER_DATABASE_VERSION) {
            return "This backup uses a newer database schema"
        }

        val counts = backup.counts ?: return "The backup is missing its count manifest"
        if (counts.media != backup.media.size ||
            counts.episodes != backup.episodes.size ||
            counts.collections != backup.collections.size ||
            counts.collectionItems != backup.collectionItems.size ||
            counts.cycles != backup.cycles.size ||
            counts.events != backup.events.size
        ) {
            return "The backup is incomplete"
        }
        return null
    }

    private fun summaryOf(backup: LibraryBackup) = ImportSummary(
        media = backup.media.size,
        episodes = backup.episodes.size,
        collections = backup.collections.size,
        collectionItems = backup.collectionItems.size,
        cycles = backup.cycles.size,
        events = backup.events.size
    )

    private fun readBounded(context: Context, uri: Uri): String {
        val input = context.contentResolver.openInputStream(uri)
            ?: error("Could not read the selected file")
        return input.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(READ_CHUNK)
            var total = 0
            while (true) {
                val read = stream.read(buffer)
                if (read == -1) break
                total += read
                if (total > MAX_BACKUP_BYTES) {
                    error("Backup is larger than ${MAX_BACKUP_BYTES / (1024 * 1024)} MB")
                }
                output.write(buffer, 0, read)
            }
            output.toString(Charsets.UTF_8.name())
        }
    }
}
