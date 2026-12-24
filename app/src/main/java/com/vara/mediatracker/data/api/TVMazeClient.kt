package com.vara.mediatracker.data.api

import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Date

/**
 * Show-level TVMaze metadata: the timezone and network name that feed the shared
 * [com.vara.mediatracker.util.AirTimeResolver], plus the next airing instant and the
 * schedule's next episode slot.
 */
data class TVMazeShowInfo(
    val timezone: String?,
    val network: String?,
    val nextAirstamp: String?,
    val nextSeason: Int? = null,
    val nextNumber: Int? = null,
    val nextName: String? = null,
    val nextAirdate: String? = null,
    val nextAirtime: String? = null
)

/** One episode from TVMaze's `/shows/{id}/episodes`, keyed by season + number. */
data class TVMazeEpisodeRef(
    val season: Int?,
    val number: Int?,
    val airdate: String?,
    val airtime: String?,
    val airstamp: String?,
    val name: String? = null,
    val summary: String? = null,
    val runtime: Int? = null
)

/** One candidate row from TVMaze's title search, used to verify the right show. */
internal data class TVMazeSearchCandidate(
    val id: Int,
    val name: String,
    val premiered: String?,
    val language: String?
)

/**
 * TVMaze client, used for one thing: the precise instant an episode airs.
 *
 * TMDB does not return `air_time` on `/tv/{id}/season/{n}` at all — verified against a
 * live response, where the field is absent from the episode keys entirely. Parsing a
 * bare `air_date` therefore places an episode at midnight, up to a day before it
 * actually airs, which is enough to push `daysSinceAir` across BadgeEngine's 3-day
 * premiere boundary and turn a PREMIERE into a NEW. TVMaze publishes `airstamp`, a full
 * ISO instant, which is what the macOS app uses for its `cachedNextAiringDate`.
 *
 * TVMaze needs no API key.
 */
class TVMazeClient(private val client: HttpClient) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** TVMaze show id from a TVDB id, which TMDB exposes via external_ids. */
    suspend fun lookupByTvDbId(tvDbId: Int): Result<Int> = runCatching {
        val obj = getJsonObject("$BASE/lookup/shows?thetvdb=$tvDbId")
        obj["id"]?.jsonPrimitive?.intOrNull
            ?: error("No TVMaze match for tvdb $tvDbId")
    }

    /**
     * Title search, verifying the candidate the same way the Mac does: exact normalised
     * title, matching language, and a premiere within seven days of the release date this
     * app knows. A wrong TVMaze id is worse than no id — it would attach another show's
     * schedule and episodes.
     */
    suspend fun searchShowByTitle(
        title: String,
        releaseDate: String? = null,
        language: String? = null
    ): Result<Int> = runCatching {
        val arr = getJsonArray("$BASE/search/shows?q=${encodeQuery(title)}")
        val candidates = arr.mapNotNull { element ->
            val show = element.jsonObject["show"]?.jsonObject ?: return@mapNotNull null
            val id = show["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            TVMazeSearchCandidate(
                id = id,
                name = show["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                premiered = show["premiered"]?.jsonPrimitive?.contentOrNull,
                language = show["language"]?.jsonPrimitive?.contentOrNull
            )
        }
        (bestTVMazeMatch(title, releaseDate, language, candidates)
            ?: fallbackTVMazeMatch(title, releaseDate, language, candidates))
            ?.id
            ?: error("No verified TVMaze match for '$title'")
    }

    /**
     * The next episode a show will air, as a real instant.
     *
     * @return the airing instant, or null when nothing is scheduled.
     */
    suspend fun nextEpisodeInstant(tvMazeId: Int): Result<Date?> = runCatching {
        val show = getJsonObject("$BASE/shows/$tvMazeId?embed=nextepisode")
        val next = show.obj("_embedded")?.obj("nextepisode")
        parseInstant(next?.string("airstamp"))
    }

    /**
     * Show-level air metadata: the broadcast timezone and network name (for the
     * streaming drop-time rules) plus the next airing instant, in one request.
     */
    suspend fun showInfo(tvMazeId: Int): Result<TVMazeShowInfo> = runCatching {
        val show = getJsonObject("$BASE/shows/$tvMazeId?embed=nextepisode")
        val network = show.obj("network")
        val webChannel = show.obj("webChannel")
        val timezone = network?.obj("country")?.string("timezone")
            ?: webChannel?.obj("country")?.string("timezone")
        val next = show.obj("_embedded")?.obj("nextepisode")
        TVMazeShowInfo(
            timezone = timezone,
            network = network?.string("name") ?: webChannel?.string("name"),
            nextAirstamp = next?.string("airstamp"),
            nextSeason = next?.int("season"),
            nextNumber = next?.int("number"),
            nextName = next?.string("name"),
            nextAirdate = next?.string("airdate"),
            nextAirtime = next?.string("airtime")?.takeIf { it.isNotBlank() }
        )
    }

    /**
     * Every episode of a show with its real air `airstamp`, local `airtime`, name, summary
     * and runtime.
     *
     * This is the piece TMDB cannot provide on its own: its season payload has no
     * `air_time`, and for new/upcoming shows TVMaze can publish episodes before TMDB's
     * season endpoint does. The Mac unions both sources; Android now has the same data.
     */
    suspend fun episodes(tvMazeId: Int): Result<List<TVMazeEpisodeRef>> = runCatching {
        val arr = getJsonArray("$BASE/shows/$tvMazeId/episodes")
        arr.mapNotNull { element ->
            val o = element as? JsonObject ?: return@mapNotNull null
            TVMazeEpisodeRef(
                season = o.int("season"),
                number = o.int("number"),
                airdate = o.string("airdate"),
                airtime = o.string("airtime")?.takeIf { it.isNotBlank() },
                airstamp = o.string("airstamp"),
                name = o.string("name")?.takeIf { it.isNotBlank() },
                summary = o.string("summary")?.let(::stripHtml)?.takeIf { it.isNotBlank() },
                runtime = o.int("runtime")
            )
        }
    }

    private fun parseInstant(airstamp: String?): Date? {
        if (airstamp.isNullOrBlank()) return null
        return runCatching { Date.from(Instant.parse(airstamp)) }.getOrNull()
    }

    private suspend fun getJsonObject(url: String): JsonObject =
        json.parseToJsonElement(get(url)).jsonObject

    private suspend fun getJsonArray(url: String): JsonArray =
        json.parseToJsonElement(get(url)) as JsonArray

    private suspend fun get(url: String): String = client.get(url).body()

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.obj(key: String): JsonObject? =
        this[key] as? JsonObject

    private fun encodeQuery(value: String): String =
        // String overload (API 1); the Charset overload is API 33 and would need desugaring.
        java.net.URLEncoder.encode(value, "UTF-8")

    companion object {
        const val BASE = "https://api.tvmaze.com"
        const val MIN_TITLE_SIMILARITY = 0.72

        /**
         * Mirrors macOS `APIClient.bestTVMazeMatch`: exact normalised title, matching
         * language and premiere within seven days of the release date. Candidates that
         * cannot verify the date/language are refused rather than guessed.
         */
        internal fun bestTVMazeMatch(
            title: String,
            releaseDate: String?,
            language: String?,
            candidates: List<TVMazeSearchCandidate>
        ): TVMazeSearchCandidate? {
            val target = normalizedTitle(title)
            val wantLang = language?.trim()?.lowercase().orEmpty()
            val wantDate = releaseDate?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            return candidates.firstOrNull { candidate ->
                if (normalizedTitle(candidate.name) != target) return@firstOrNull false
                if (wantLang.isNotEmpty()) {
                    val haveLang = candidate.language?.lowercase().orEmpty()
                    if (!matchesLanguage(wantLang, haveLang)) return@firstOrNull false
                }
                if (wantDate != null) {
                    val premiered = candidate.premiered?.take(10)
                        ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                        ?: return@firstOrNull false
                    if (kotlin.math.abs(ChronoUnit.DAYS.between(wantDate, premiered)) > 7) {
                        return@firstOrNull false
                    }
                }
                true
            }
        }

        /**
         * A strict date match can fail when TMDB's first-air date disagrees with TVMaze's
         * premiere (upcoming shows are often entered earlier on one side). For an exact
         * title there is still a safe fallback: require the same language when any exact
         * candidate matches it, and pick the closest premiere date; if only one exact
         * title exists at all, use it.
         */
        internal fun fallbackTVMazeMatch(
            title: String,
            releaseDate: String?,
            language: String?,
            candidates: List<TVMazeSearchCandidate>
        ): TVMazeSearchCandidate? {
            val target = normalizedTitle(title)
            val exact = candidates.filter { normalizedTitle(it.name) == target }
            if (exact.isEmpty()) return null
            val wantLang = language?.trim()?.lowercase().orEmpty()
            val sameLanguage = if (wantLang.isEmpty()) {
                emptyList()
            } else {
                exact.filter { matchesLanguage(wantLang, it.language?.lowercase().orEmpty()) }
            }
            val pool = if (sameLanguage.isNotEmpty()) sameLanguage else exact
            if (pool.size == 1) return pool.first()
            val wantDate = releaseDate?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ?: return pool.firstOrNull()
            return pool.minByOrNull { candidate ->
                val premiered = candidate.premiered?.take(10)
                    ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                if (premiered == null) Long.MAX_VALUE
                else kotlin.math.abs(ChronoUnit.DAYS.between(wantDate, premiered))
            }
        }

        private fun normalizedTitle(title: String): String =
            title.lowercase().trim().replace(Regex("\\s+"), " ")

        private fun matchesLanguage(tmdbCode: String, tvmazeLanguage: String): Boolean {
            val code = tmdbCode.take(2).lowercase()
            val lang = tvmazeLanguage.lowercase()
            return when (code) {
                "en" -> lang == "english"
                "zh" -> lang == "chinese" || lang == "mandarin" || lang == "cantonese"
                "th" -> lang == "thai"
                "ko" -> lang == "korean"
                "ja" -> lang == "japanese"
                "hi" -> lang == "hindi"
                "te" -> lang == "telugu"
                "ta" -> lang == "tamil"
                "es" -> lang == "spanish"
                "fr" -> lang == "french"
                "de" -> lang == "german"
                "it" -> lang == "italian"
                "pt" -> lang == "portuguese"
                else -> lang.contains(code)
            }
        }

        private fun stripHtml(value: String): String =
            value.replace(Regex("<[^>]+>"), "").trim()
    }
}
