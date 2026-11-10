package com.vara.mediatracker.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.vara.mediatracker.BuildConfig
import com.vara.mediatracker.data.db.MEDIA_TRACKER_DATABASE_VERSION
import com.vara.mediatracker.data.model.CollectionEntity
import com.vara.mediatracker.data.model.CollectionItemEntity
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.WatchCycleEntity
import com.vara.mediatracker.data.model.WatchEventEntity
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.util.WireTime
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
        val db = container.database
        val media = container.mediaDao.getAllActiveMedia().first()
        val episodes = container.mediaDao.getAllEpisodesList()
        val collections = db.collectionDao().getAllCollections()
        val collectionItems = db.collectionDao().getAllCollectionItems()
        val cycles = db.watchHistoryDao().getAllCycles()
        val events = db.watchHistoryDao().getAllEvents()

        val backup = LibraryBackup(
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
        val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val file = File(context.cacheDir, "mediatracker-$stamp.json")
        file.writeText(json.encodeToString(LibraryBackup.serializer(), backup))
        file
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
    suspend fun apply(container: AppContainer, backup: LibraryBackup): ImportSummary =
        withContext(Dispatchers.IO) {
            // Re-check: apply is public, and a caller must not be able to skip the envelope rules.
            validationError(backup)?.let { error(it) }
            val now = WireTime.now()

            // One transaction: a half-applied backup is a library that is neither the old one nor
            // the new one, and the user has no way to tell which rows landed.
            container.database.withTransaction {
                // Restoring is an edit made now, and it has to be recorded as one or the next sync
                // quietly undoes it. The pull keeps a row only when the local edit is at least as
                // new as the cloud's, and the restore carries the timestamps the file was written
                // with — so without this every title the cloud had touched since the export came
                // back and replaced what was just restored.
                //
                // The cost is that a restored title sorts as recently interacted-with. That is the
                // honest reading: the user did just choose this state for it.
                container.mediaDao.upsertMedia(
                    backup.media.map { it.copy(lastInteractionDate = now) }
                )
                container.mediaDao.upsertEpisodes(backup.episodes)
                container.database.collectionDao().upsertCollections(backup.collections)
                container.database.collectionDao().upsertCollectionItems(backup.collectionItems)
                container.database.watchHistoryDao().upsertCycles(backup.cycles)
                container.database.watchHistoryDao().upsertEvents(backup.events)
            }

            // And the watermark has to go with it. It records how far this device has read, and it
            // is newer than the file — so leaving it meant the restored rows were behind it and
            // were never pushed, while the pull still asked only for changes after it. Clearing it
            // forces the next sync to compare everything once, in both directions.
            container.preferences.syncWatermark = null
            summaryOf(backup)
        }

    /** Convenience for callers that do not need the confirmation step. */
    suspend fun import(container: AppContainer, uri: Uri, context: Context): ImportSummary {
        val parsed = read(container, uri, context)
        return apply(container, parsed.backup)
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
