package com.vara.mediatracker.data.sync

import androidx.room.withTransaction
import com.vara.mediatracker.data.api.TMDBClient
import com.vara.mediatracker.data.api.TVMazeClient
import com.vara.mediatracker.data.api.TVMazeEpisodeRef
import com.vara.mediatracker.data.api.TVMazeShowInfo
import com.vara.mediatracker.data.db.AppDatabase
import com.vara.mediatracker.data.TrackingLogic
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.TVSeasonEntity
import com.vara.mediatracker.util.WireTime
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Fetches one show's episodes — air dates, air times and the exact air instant.
 *
 * Mirrors the Mac's refresh path: TMDB supplies the season structure, stills, runtimes and
 * announced episodes; TVMaze supplies the precise air instant, timezone/service and
 * episodes TMDB has not published yet. Both lists are reconciled into a union rather than
 * one replacing the other — critical for upcoming premieres where TVMaze has a schedule
 * before TMDB's season endpoint has episodes.
 *
 * Extracted from the enrichment worker so the detail screen can ask for the same thing
 * when it opens a show that has no episodes yet.
 */
object EpisodeEnrichment {

    /** Fetches every season of one show. @return true when anything was stored. */
    suspend fun enrichShow(
        db: AppDatabase,
        tmdb: TMDBClient,
        tvmaze: TVMazeClient,
        show: MediaItemEntity
    ): Boolean {
        val tmdbId = MediaIds.tmdbIdOf(show.id)
        if (tmdbId <= 0) return false
        val showId = MediaIds.tvShowKey(show.id)

        // TMDB details are preferred, but TVMaze alone can still supply episodes and a
        // schedule if TMDB is temporarily unavailable or the title has not been fully
        // populated there yet.
        val details = tmdb.getTVDetails(tmdbId).getOrNull()
        val isThai = show.language == "th" || details?.original_language == "th"

        val tvMazeId = resolveTvMazeId(
            tmdb = tmdb,
            tvmaze = tvmaze,
            tmdbId = tmdbId,
            title = show.title,
            originalTitle = details?.original_name,
            releaseDate = details?.first_air_date ?: show.releaseDate,
            language = details?.original_language ?: show.language
        )

        var showInfo: TVMazeShowInfo? = null
        val mazeEpisodes = ArrayList<TVMazeEpisodeRef>()
        if (tvMazeId != null && tvMazeId > 0) {
            showInfo = tvmaze.showInfo(tvMazeId).getOrNull()
            mazeEpisodes += tvmaze.episodes(tvMazeId).getOrNull().orEmpty()
            // If the schedule knows a next episode that the episodes endpoint has not
            // listed yet, keep it as a synthetic row so the premiere is still visible.
            showInfo?.let { info ->
                val nextSeason = info.nextSeason
                val nextNumber = info.nextNumber
                if (nextSeason != null && nextNumber != null &&
                    mazeEpisodes.none { it.season == nextSeason && it.number == nextNumber }
                ) {
                    mazeEpisodes += TVMazeEpisodeRef(
                        season = nextSeason,
                        number = nextNumber,
                        airdate = info.nextAirdate,
                        airtime = info.nextAirtime,
                        airstamp = info.nextAirstamp,
                        name = info.nextName
                    )
                }
            }
        }

        val existing = db.mediaDao().getEpisodesListForShow(showId).associateBy {
            "${it.seasonNumber}_${it.episodeNumber}"
        }

        val tmdbSeasons = details?.seasons.orEmpty()
            .filter { it.season_number >= 1 }
            .associateBy { it.season_number }
        val mazeBySeason = mazeEpisodes
            .filter { (it.season ?: 0) >= 1 && (it.number ?: 0) > 0 }
            .groupBy { it.season!! }

        val seasonNumbers = (tmdbSeasons.keys + mazeBySeason.keys).sorted()
        if (seasonNumbers.isEmpty()) {
            // No season metadata from either source; still persist the show's TVMaze
            // schedule if it gave us one.
            val resolvedShowInfo = showInfo
            if (resolvedShowInfo == null) return false
            db.withTransaction {
                db.mediaDao().updateEpisodeSchedule(
                    id = show.id,
                    nextAiringInstant = nextAiringInstant(show, resolvedShowInfo, emptyMap()),
                    timezone = resolvedShowInfo.timezone ?: show.timezone,
                    network = resolvedShowInfo.network ?: show.network
                )
            }
            return true
        }

        // Fetch the seasons concurrently (bounded): sequentially a 10-season show costs
        // ~2.5s of round-trips, which the enrichment budget cannot afford.
        val episodesBySeason = coroutineScope {
            val gate = Semaphore(5)
            seasonNumbers.map { seasonNumber ->
                async {
                    gate.withPermit {
                        tmdb.getSeasonDetails(tmdbId, seasonNumber)
                            .getOrNull()
                            ?.episodes
                            .orEmpty()
                    }
                }
            }.awaitAll()
        }.let { fetched -> seasonNumbers.zip(fetched).toMap() }

        val newEpisodes = ArrayList<EpisodeEntity>()
        val seasonRows = ArrayList<TVSeasonEntity>()
        val reconciledBySeason = LinkedHashMap<Int, List<ReconciledEpisode>>()

        for (seasonNumber in seasonNumbers) {
            val tmdbEps = episodesBySeason[seasonNumber].orEmpty()
            val mazeEps = mazeBySeason[seasonNumber].orEmpty()
            val preferMazeList = isThai && mazeEps.isNotEmpty()
            val reconciled = EpisodeReconciler.reconcileSeason(
                seasonNumber = seasonNumber,
                tmdbEpisodes = tmdbEps,
                tvmazeEpisodes = mazeEps,
                preferTVMazeList = preferMazeList
            )
            if (reconciled.isEmpty()) continue
            reconciledBySeason[seasonNumber] = reconciled

            val tmdbSeason = tmdbSeasons[seasonNumber]
            val episodeCount = if (preferMazeList) {
                reconciled.size
            } else {
                tmdbSeason?.episode_count?.takeIf { it > 0 } ?: reconciled.size
            }
            val seasonAirDate = tmdbSeason?.air_date?.takeIf { it.isNotBlank() }
                ?: reconciled.mapNotNull { it.airDate?.takeIf(String::isNotBlank) }.minOrNull()
            seasonRows += TVSeasonEntity(
                showId = showId,
                seasonNumber = seasonNumber,
                episodeCount = episodeCount,
                name = tmdbSeason?.name,
                airDate = seasonAirDate
            )

            for (ep in reconciled) {
                val prior = existing["${ep.seasonNumber}_${ep.episodeNumber}"]
                newEpisodes += EpisodeEntity(
                    uniqueId = prior?.uniqueId
                        ?: MediaIds.buildEpisodeUniqueId(showId, ep.seasonNumber, ep.episodeNumber),
                    showId = showId,
                    seasonNumber = ep.seasonNumber,
                    episodeNumber = ep.episodeNumber,
                    name = ep.name ?: prior?.name ?: "",
                    overview = ep.overview ?: prior?.overview ?: "",
                    stillPath = ep.stillPath ?: prior?.stillPath,
                    // Watch state is the user's, never overwritten by a refresh.
                    isWatched = prior?.isWatched ?: false,
                    watchedDate = prior?.watchedDate,
                    airDate = ep.airDate ?: prior?.airDate,
                    airTime = ep.airTime ?: prior?.airTime,
                    airstamp = ep.airstamp ?: prior?.airstamp,
                    runtime = ep.runtime ?: prior?.runtime,
                    updatedAt = prior?.updatedAt
                )
            }
        }

        val resolvedShowInfo = showInfo
        if (newEpisodes.isEmpty() && seasonRows.isEmpty() && resolvedShowInfo == null) return false
        db.withTransaction {
            if (resolvedShowInfo != null) {
                db.mediaDao().updateEpisodeSchedule(
                    id = show.id,
                    nextAiringInstant = nextAiringInstant(show, resolvedShowInfo, reconciledBySeason),
                    timezone = resolvedShowInfo.timezone ?: show.timezone,
                    network = resolvedShowInfo.network ?: show.network
                )
            }

            if (newEpisodes.isNotEmpty()) {
                // IGNORE protects a row created by sync/user activity during the network calls;
                // the metadata-only update below then fills columns without touching watch state.
                db.mediaDao().insertNewEpisodes(newEpisodes)
                newEpisodes.forEach { episode ->
                    db.mediaDao().updateEpisodeMetadata(
                        uniqueId = episode.uniqueId,
                        name = episode.name,
                        overview = episode.overview,
                        stillPath = episode.stillPath,
                        airDate = episode.airDate,
                        airTime = episode.airTime,
                        airstamp = episode.airstamp,
                        runtime = episode.runtime
                    )
                }
            }

            // An authoritative list means rows it omits should go — except watched ones.
            if (isThai && mazeEpisodes.isNotEmpty() && newEpisodes.isNotEmpty()) {
                db.mediaDao().pruneUnwatchedEpisodes(showId, newEpisodes.map { it.uniqueId })
            }
            if (seasonRows.isNotEmpty()) db.seasonDao().upsertSeasons(seasonRows)

            // A Completed show that gains a new/upcoming episode dated after its
            // completion is resuming, not still finished — mirror the Mac's reopen rule.
            val refreshedShow = db.mediaDao().getMediaById(show.id)
            if (refreshedShow != null) {
                val allEpisodes = db.mediaDao().getEpisodesListForShow(showId)
                if (TrackingLogic.shouldReopenCompletedShow(refreshedShow, allEpisodes)) {
                    db.mediaDao().updateState(show.id, "Active", WireTime.now())
                }
            }
        }
        return true
    }

    private fun nextAiringInstant(
        show: MediaItemEntity,
        info: TVMazeShowInfo,
        reconciledBySeason: Map<Int, List<ReconciledEpisode>>
    ): String? {
        return info.nextAirstamp?.takeIf { it.isNotBlank() }
            ?: info.nextAirdate?.takeIf { it.isNotBlank() }?.let { "${it.take(10)}T00:00:00Z" }
            ?: show.nextAiringInstant
            ?: reconciledBySeason.values.flatten()
                .mapNotNull { it.airstamp?.takeIf(String::isNotBlank) }
                .firstOrNull()
    }

    /**
     * TMDB -> TVDB -> TVMaze, falling back to a title search when the show has no
     * TVDB id. A title search is verified by release date, language and exact title,
     * exactly like the Mac, so ambiguous names cannot bind to the wrong show.
     */
    private suspend fun resolveTvMazeId(
        tmdb: TMDBClient,
        tvmaze: TVMazeClient,
        tmdbId: Int,
        title: String,
        originalTitle: String?,
        releaseDate: String?,
        language: String?
    ): Int? {
        // 1. The TVDB id, when TMDB has one. Exact, and the usual path.
        tmdb.getTVExternalIds(tmdbId).getOrNull()?.tvdb_id?.let { id ->
            tvmaze.lookupByTvDbId(id).getOrNull()?.let { return it }
        }

        // 2. The title as this app knows it.
        tvmaze.searchShowByTitle(title, releaseDate, language).getOrNull()?.let { return it }

        // 3. The title as it airs.
        val original = originalTitle?.trim()
        if (!original.isNullOrBlank() && !original.equals(title, ignoreCase = true)) {
            tvmaze.searchShowByTitle(original, releaseDate, language).getOrNull()?.let { return it }
        }
        return null
    }
}
