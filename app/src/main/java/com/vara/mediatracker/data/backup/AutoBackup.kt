package com.vara.mediatracker.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.vara.mediatracker.MediaTrackerApp
import com.vara.mediatracker.di.AppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Persisted SAF folder and last-run timestamp for automatic backups. */
object AutoBackupStore {
    private const val PREFS = "auto_backup_prefs"
    private const val KEY_TREE = "tree_uri"
    private const val KEY_LAST = "last_backup_ms"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun folderUri(context: Context): Uri? =
        prefs(context).getString(KEY_TREE, null)?.let { runCatching { Uri.parse(it) }.getOrNull() }

    fun setFolder(context: Context, uri: Uri) {
        prefs(context).edit().putString(KEY_TREE, uri.toString()).apply()
    }

    fun clearFolder(context: Context) {
        prefs(context).edit().remove(KEY_TREE).apply()
    }

    fun lastBackupMillis(context: Context): Long =
        prefs(context).getLong(KEY_LAST, 0L)

    /** Full SAF tree path (e.g. primary:Documents/Backups), or null when unset. */
    fun folderPath(context: Context): String? {
        val uri = folderUri(context) ?: return null
        return runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
            ?.substringAfter(':')
            ?.let { Uri.decode(it) }
            ?: "Selected folder"
    }

    /** Human label for the chosen SAF folder (last path segment), or null when unset. */
    fun folderDisplayName(context: Context): String? {
        val uri = folderUri(context) ?: return null
        val tree = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return "Selected folder"
        val path = tree.substringAfter(':', tree).trim('/')
        val last = path.split('/').lastOrNull()?.takeIf { it.isNotBlank() }
        return last?.let { Uri.decode(it) } ?: "Selected folder"
    }

    fun recordBackup(context: Context, millis: Long) {
        prefs(context).edit().putLong(KEY_LAST, millis).apply()
    }

    /** Take and remember the write permission for a freshly picked folder. */
    fun persistPermission(context: Context, uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, flags)
        }
    }
}

object AutoBackupScheduler {
    const val WORK_NAME = "mediatracker-auto-backup"
    const val NOW_WORK_NAME = "mediatracker-auto-backup-now"

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(1, TimeUnit.DAYS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .build(),
            )
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
    }

    /** Re-register after boot/update when the user has previously chosen a folder. */
    fun ensureScheduled(context: Context) {
        if (AutoBackupStore.folderUri(context) != null) schedule(context)
    }
}

/** Writes one timestamped JSON backup into the user-approved SAF folder and prunes older ones. */
object AutoBackupService {
    const val PREFIX = "mediatracker-auto-"
    private const val KEEP = 5

    private fun listBackups(context: Context, tree: Uri): List<Pair<String, String>> {
        val resolver = context.contentResolver
        val parentId = DocumentsContract.getTreeDocumentId(tree)
        val out = mutableListOf<Pair<String, String>>()
        resolver.query(
            DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId),
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            ),
            null,
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0) ?: continue
                val display = cursor.getString(1) ?: continue
                if (display.startsWith(PREFIX) && display.endsWith(".json")) {
                    out += id to display
                }
            }
        }
        return out.sortedByDescending { it.second }
    }

    /** Newest automatic backup in the chosen folder, or null when none exists. */
    suspend fun latestBackup(context: Context): Pair<Uri, String>? = withContext(Dispatchers.IO) {
        val tree = AutoBackupStore.folderUri(context) ?: return@withContext null
        val newest = listBackups(context, tree).firstOrNull() ?: return@withContext null
        DocumentsContract.buildDocumentUriUsingTree(tree, newest.first) to newest.second
    }

    suspend fun restoreLatest(context: Context, container: AppContainer): ImportSummary {
        val latest = latestBackup(context) ?: error("No automatic backup found")
        return LibraryBackupService.import(container, latest.first, context)
    }

    suspend fun backup(context: Context, container: AppContainer): String = withContext(Dispatchers.IO) {
        val tree = AutoBackupStore.folderUri(context)
            ?: error("No automatic backup folder selected")
        val bytes = LibraryBackupService.exportJson(container)
        val resolver = context.contentResolver
        val parentId = DocumentsContract.getTreeDocumentId(tree)
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, parentId)
        val stamp = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date())
        val name = "${PREFIX}${stamp}.json"

        val children = listBackups(context, tree)

        val docUri = DocumentsContract.createDocument(resolver, parent, "application/json", name)
            ?: error("Could not create backup file in the selected folder")
        resolver.openOutputStream(docUri, "w")?.use { it.write(bytes) }
            ?: error("Could not open the backup file for writing")

        // Names sort chronologically; drop everything older than the newest KEEP files.
        children.drop((KEEP - 1).coerceAtLeast(0)).forEach { (id, _) ->
            runCatching {
                val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
                DocumentsContract.deleteDocument(resolver, uri)
            }
        }
        AutoBackupStore.recordBackup(context, System.currentTimeMillis())
        name
    }
}

class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        if (AutoBackupStore.folderUri(applicationContext) == null) return Result.success()
        val app = applicationContext as? MediaTrackerApp ?: return Result.success()
        return try {
            AutoBackupService.backup(applicationContext, app.container)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
