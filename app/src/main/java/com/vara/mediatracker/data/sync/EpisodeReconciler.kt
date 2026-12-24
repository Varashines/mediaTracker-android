package com.vara.mediatracker.data.sync

import com.vara.mediatracker.data.api.TMDBEpisodeItem
import com.vara.mediatracker.data.api.TVMazeEpisodeRef

/** One episode after TMDB + TVMaze have been reconciled for a season. */
internal data class ReconciledEpisode(
    val seasonNumber: Int,
    val episodeNumber: Int,
    val name: String?,
    val overview: String?,
    val airDate: String?,
    val airTime: String?,
    val airstamp: String?,
    val stillPath: String?,
    val runtime: Int?
)

/**
 * Mirrors macOS `RuntimeFallback.reconcile`:
 * - TMDB and TVMaze are unioned for every show, not only Thai ones.
 * - TVMaze adds episodes TMDB's season endpoint does not have yet (critical for upcoming
 *   premieres, where TVMaze publishes the schedule before TMDB fills the season).
 * - Matching episodes merge: TVMaze improves placeholder names and fills missing
 *   overviews, air dates and air times; TMDB stays the runtime and still authority.
 * - Thai shows still use TVMaze's list as authoritative, with TMDB supplying stills and
 *   runtimes for matching episode numbers.
 */
internal object EpisodeReconciler {

    fun reconcileSeason(
        seasonNumber: Int,
        tmdbEpisodes: List<TMDBEpisodeItem>,
        tvmazeEpisodes: List<TVMazeEpisodeRef>,
        preferTVMazeList: Boolean = false
    ): List<ReconciledEpisode> {
        val validMaze = tvmazeEpisodes
            .filter { (it.season == null || it.season == seasonNumber) && (it.number ?: 0) > 0 }
            .sortedBy { it.number ?: 0 }
        val tmdbByNumber = tmdbEpisodes.associateBy { it.episode_number }

        if (preferTVMazeList && validMaze.isNotEmpty()) {
            return validMaze.map { maze ->
                val number = maze.number ?: 0
                val tmdb = tmdbByNumber[number]
                ReconciledEpisode(
                    seasonNumber = seasonNumber,
                    episodeNumber = number,
                    name = nonEmpty(maze.name) ?: nonEmpty(tmdb?.name),
                    overview = nonEmpty(maze.summary) ?: nonEmpty(tmdb?.overview),
                    airDate = nonEmpty(maze.airdate) ?: nonEmpty(tmdb?.air_date),
                    airTime = nonEmpty(maze.airtime) ?: nonEmpty(tmdb?.air_time),
                    airstamp = nonEmpty(maze.airstamp),
                    stillPath = tmdb?.still_path,
                    runtime = tmdb?.runtime ?: maze.runtime
                )
            }
        }

        val mazeByNumber = validMaze.associateBy { it.number ?: 0 }
        val tmdbNumbers = tmdbEpisodes.map { it.episode_number }.toSet()

        val merged = tmdbEpisodes.sortedBy { it.episode_number }.map { tmdb ->
            val maze = mazeByNumber[tmdb.episode_number]
            val tmdbName = nonEmpty(tmdb.name)
            val mazeName = nonEmpty(maze?.name)
            val useMazeName = mazeName != null &&
                (tmdbName == null || isPlaceholderTitle(tmdbName, tmdb.episode_number))
            ReconciledEpisode(
                seasonNumber = seasonNumber,
                episodeNumber = tmdb.episode_number,
                name = if (useMazeName) mazeName else tmdbName,
                overview = nonEmpty(tmdb.overview) ?: nonEmpty(maze?.summary),
                airDate = nonEmpty(maze?.airdate) ?: nonEmpty(tmdb.air_date),
                airTime = nonEmpty(maze?.airtime) ?: nonEmpty(tmdb.air_time),
                airstamp = nonEmpty(maze?.airstamp),
                stillPath = tmdb.still_path,
                runtime = tmdb.runtime ?: maze?.runtime
            )
        }

        val extras = validMaze
            .filter { (it.number ?: 0) !in tmdbNumbers }
            .map { maze ->
                val number = maze.number ?: 0
                ReconciledEpisode(
                    seasonNumber = seasonNumber,
                    episodeNumber = number,
                    name = nonEmpty(maze.name),
                    overview = nonEmpty(maze.summary),
                    airDate = nonEmpty(maze.airdate),
                    airTime = nonEmpty(maze.airtime),
                    airstamp = nonEmpty(maze.airstamp),
                    stillPath = null,
                    runtime = maze.runtime
                )
            }

        return (merged + extras).sortedBy { it.episodeNumber }
    }

    private fun nonEmpty(value: String?): String? =
        value?.trim()?.takeIf { it.isNotEmpty() }

    private fun isPlaceholderTitle(title: String, episodeNumber: Int): Boolean {
        val normalized = title.trim().lowercase()
        return normalized == "episode $episodeNumber" || normalized == "ep $episodeNumber"
    }
}
