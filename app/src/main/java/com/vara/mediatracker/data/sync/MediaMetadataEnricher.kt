package com.vara.mediatracker.data.sync

import com.vara.mediatracker.data.api.TMDBClient
import com.vara.mediatracker.data.db.AppDatabase
import com.vara.mediatracker.data.db.MediaDao
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.TVSeasonEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Streams missing TMDB metadata into Room without blocking the rest of a pull. */
internal class MediaMetadataEnricher(
    private val db: AppDatabase,
    private val mediaDao: MediaDao
) {
    /** Media row plus any season metadata recovered from the same response. */
    private data class Enriched(val media: MediaItemEntity, val seasons: List<TVSeasonEntity>)

    suspend fun enrich(items: List<MediaItemEntity>, tmdbClient: TMDBClient) {
        // Previously this walked `chunked(10)` sequentially, so an 800-item library
        // took 80 fully serialized rounds and each round blocked the next. A shared
        // semaphore lets every item be in flight up to the cap, and results are
        // flushed in small batches so the UI fills in progressively instead of all
        // at once at the end.
        val gate = Semaphore(MAX_CONCURRENT_TMDB_FETCHES)
        val pending = Channel<Enriched>(Channel.UNLIMITED)

        coroutineScope {
            val workers = items.map { item ->
                async(Dispatchers.IO) {
                    gate.withPermit { enrichItem(tmdbClient, item) }
                        ?.let { pending.send(it) }
                }
            }
            val flusher = launch(Dispatchers.IO) {
                val mediaBatch = ArrayList<MediaItemEntity>(ENRICHMENT_FLUSH_SIZE)
                val seasonBatch = ArrayList<TVSeasonEntity>()
                for (enriched in pending) {
                    mediaBatch.add(enriched.media)
                    seasonBatch.addAll(enriched.seasons)
                    if (mediaBatch.size >= ENRICHMENT_FLUSH_SIZE) {
                        mediaBatch.forEach { media ->
                            mediaDao.updateMediaMetadata(
                                media.id, media.title, media.overview, media.posterUrl, media.backdropUrl, media.releaseDate
                            )
                        }
                        mediaBatch.clear()
                    }
                }
                if (mediaBatch.isNotEmpty()) {
                    mediaBatch.forEach { media ->
                        mediaDao.updateMediaMetadata(
                            media.id, media.title, media.overview, media.posterUrl, media.backdropUrl, media.releaseDate
                        )
                    }
                }
                if (seasonBatch.isNotEmpty()) {
                    db.seasonDao().upsertSeasons(seasonBatch)
                }
            }
            workers.awaitAll()
            pending.close()
            flusher.join()
        }
    }

    /**
     * Fetches TMDB metadata for a single item, or null if it has no resolvable TMDB id.
     *
     * Season lengths come out of the TV details payload we already paid for, so
     * recording them during sync costs no extra requests and means FINALE badges are
     * correct without ever opening a detail screen.
     */
    private suspend fun enrichItem(
        tmdbClient: TMDBClient,
        item: MediaItemEntity
    ): Enriched? {
        val tmdbId = MediaIds.tmdbIdOf(item.id)
        if (tmdbId <= 0) return null
        val isMovie = item.type.contains("Movie", ignoreCase = true)
        val details = (if (isMovie) tmdbClient.getMovieDetails(tmdbId) else tmdbClient.getTVDetails(tmdbId))
            .getOrNull()

        val showId = MediaIds.tvShowKey(item.id)
        val seasons = if (isMovie) {
            emptyList()
        } else {
            details?.seasons.orEmpty()
                .filter { it.season_number >= 1 }
                .map { season ->
                    TVSeasonEntity(
                        showId = showId,
                        seasonNumber = season.season_number,
                        episodeCount = season.episode_count ?: 0,
                        name = season.name,
                        airDate = season.air_date
                    )
                }
        }

        val poster = TMDBClient.buildPosterUrl(details?.poster_path) ?: item.posterUrl
        return Enriched(
            media = item.copy(
                title = details?.title ?: details?.name ?: item.title,
                overview = details?.overview ?: item.overview,
                posterUrl = poster,
                backdropUrl = TMDBClient.buildBackdropUrl(details?.backdrop_path) ?: item.backdropUrl,
                releaseDate = details?.release_date ?: details?.first_air_date ?: item.releaseDate
            ),
            seasons = seasons
        )
    }

    private companion object {
        /**
         * TMDB allows a generous rate, but a small in-flight cap keeps the sync well
         * inside it and leaves headroom on constrained connections. Raising this
         * dramatically is the first thing to try if enrichment is still slow.
         */
        const val MAX_CONCURRENT_TMDB_FETCHES = 16

        /** Rows written per upsert while enrichment streams in. */
        const val ENRICHMENT_FLUSH_SIZE = 25
    }
}
