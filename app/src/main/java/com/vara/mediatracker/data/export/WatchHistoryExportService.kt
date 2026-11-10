package com.vara.mediatracker.data.export

import android.content.Context
import android.net.Uri
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Reads the ledger into flat rows and writes them through a SAF `CreateDocument` URI.
 *
 * The join happens here rather than in the composable: the Settings screen only needs to launch
 * the picker and report the row count. History is append-only, so voided events are skipped — a
 * removed watch should not reappear in a spreadsheet.
 */
object WatchHistoryExportService {

    suspend fun rows(container: AppContainer): List<WatchHistoryCsvRow> = withContext(Dispatchers.IO) {
        val items = container.mediaDao.getAllActiveMedia().first().associateBy { it.id }
        val episodes = container.mediaDao.getAllEpisodesList().associateBy { it.uniqueId }
        val cycles = container.database.watchHistoryDao().getAllCycles().associateBy { it.id }

        container.database.watchHistoryDao().getAllEvents()
            .asSequence()
            .filter { it.voidedAt == null }
            .mapNotNull { event ->
                val item = items[event.mediaId] ?: return@mapNotNull null
                val key = event.episodeId?.let(MediaIds::parseEpisodeUniqueId)
                val episode = event.episodeId?.let { episodes[it] }
                    ?: key?.let {
                        episodes[MediaIds.buildEpisodeUniqueId(it.showId, it.seasonNumber, it.episodeNumber)]
                    }
                WatchHistoryCsvRow(
                    mediaId = event.mediaId,
                    title = item.title,
                    type = item.type,
                    season = key?.seasonNumber,
                    episode = key?.episodeNumber,
                    episodeTitle = episode?.name?.takeIf { it.isNotBlank() },
                    watchedAt = event.watchedAt,
                    runtimeMinutes = event.runtimeMinutes ?: episode?.runtime,
                    source = event.source,
                    rewatch = cycles[event.cycleId]?.isRewatch == true
                )
            }
            .sortedBy { it.watchedAt }
            .toList()
    }

    /** Returns the number of data rows written. */
    suspend fun write(container: AppContainer, context: Context, uri: Uri): Int =
        withContext(Dispatchers.IO) {
            val rows = rows(container)
            val bytes = WatchHistoryCsv.encode(rows).toByteArray(Charsets.UTF_8)
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: error("Could not open the selected file")
            rows.size
        }
}
