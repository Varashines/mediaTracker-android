package com.vara.mediatracker.ui.library

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.Taste
import java.util.Locale

/**
 * The Library's filters: status, badges, genres, languages, networks, release years and
 * providers, plus a sort and a group-by. Mirrors the Mac's library facets
 * (`MediaFilterPredicates`), so the same title is found by the same choices on both.
 */
/**
 * `@Immutable`: a snapshot of the filter state, all `val`, and the sets are rebuilt on every change
 * rather than mutated. The compiler cannot infer that — `Set` is an interface — so without this the
 * class reads as unstable and every screen taking it as a parameter recomposes on any parent change.
 */
@Immutable
data class LibraryFilters(
    val type: String = TYPE_ALL,
    val state: String = STATE_ALL,
    /** Canonical taste values ("Love", "Like", "Dislike"); empty means any. */
    val tastes: Set<String> = emptySet(),
    val badges: Set<String> = emptySet(),
    val genres: Set<String> = emptySet(),
    val languages: Set<String> = emptySet(),
    val networks: Set<String> = emptySet(),
    val years: Set<Int> = emptySet(),
    val providers: Set<String> = emptySet(),
    val sort: String = SORT_RECENT,
    val groupBy: String = GROUP_NONE
) {
    /** Number of active facet selections, for the Filters button badge. */
    val activeCount: Int
        get() = badges.size + genres.size + languages.size +
            networks.size + years.size + providers.size + tastes.size

    /** The selected values for one multi-select facet. */
    fun selection(facet: LibraryFacet): Set<String> = when (facet) {
        LibraryFacet.GENRE -> genres
        LibraryFacet.LANGUAGE -> languages
        LibraryFacet.NETWORK -> networks
        LibraryFacet.YEAR -> years.map { it.toString() }.toSet()
        LibraryFacet.PROVIDER -> providers
    }

    /** Adds or removes one facet value. */
    fun toggle(facet: LibraryFacet, value: String): LibraryFilters {
        fun Set<String>.toggled() = if (value in this) this - value else this + value
        return when (facet) {
            LibraryFacet.GENRE -> copy(genres = genres.toggled())
            LibraryFacet.LANGUAGE -> copy(languages = languages.toggled())
            LibraryFacet.NETWORK -> copy(networks = networks.toggled())
            LibraryFacet.PROVIDER -> copy(providers = providers.toggled())
            LibraryFacet.YEAR -> {
                val year = value.toIntOrNull() ?: return this
                copy(years = if (year in years) years - year else years + year)
            }
        }
    }

    /** Drops every facet selection but keeps type, state, sort and grouping. */
    fun clearedFacets(): LibraryFilters = copy(
        tastes = emptySet(),
        badges = emptySet(),
        genres = emptySet(),
        languages = emptySet(),
        networks = emptySet(),
        years = emptySet(),
        providers = emptySet()
    )

    companion object {
        const val TYPE_ALL = "All"
        const val STATE_ALL = "All"

        const val SORT_RECENT = "Recently added"
        const val SORT_TITLE = "Title"
        const val SORT_RELEASE = "Release date"
        const val SORT_WATCHED = "Recently watched"

        const val GROUP_NONE = "None"
        const val GROUP_STATUS = "Status"
        const val GROUP_GENRE = "Genre"
        const val GROUP_DECADE = "Decade"
        const val GROUP_NETWORK = "Network"
        const val GROUP_YEAR = "Year"
        const val GROUP_LANGUAGE = "Language"

        val SORTS = listOf(SORT_RECENT, SORT_TITLE, SORT_RELEASE, SORT_WATCHED)
        val GROUPS = listOf(
            GROUP_NONE, GROUP_STATUS, GROUP_GENRE, GROUP_DECADE, GROUP_NETWORK, GROUP_YEAR, GROUP_LANGUAGE
        )
        val STATES = listOf(
            STATE_ALL, "Watching", "Wishlist", "On Hold", "Completed", "Dropped", "Re-watching", "Loved"
        )
    }
}

/**
 * Persists the filter set across section switches.
 *
 * A plain `remember` is lost the moment the Library leaves the composition (opening any
 * title does it), and `LibraryFilters` is a data class of sets with no built-in saver.
 * Values are joined with a separator that cannot appear in a genre or provider name.
 */
val LibraryFiltersSaver: Saver<LibraryFilters, Any> = listSaver(
    save = { f ->
        listOf(
            f.type,
            f.state,
            f.sort,
            f.groupBy,
            f.badges.joinToString(SEP),
            f.genres.joinToString(SEP),
            f.languages.joinToString(SEP),
            f.networks.joinToString(SEP),
            f.years.joinToString(SEP),
            f.providers.joinToString(SEP),
            f.tastes.joinToString(SEP)
        )
    },
    restore = { values ->
        fun saved(index: Int): Set<String> =
            values[index].split(SEP).filter { it.isNotEmpty() }.toSet()
        LibraryFilters(
            type = values[0],
            state = values[1],
            sort = values[2],
            groupBy = values[3],
            tastes = if (values.size > 10) saved(10) else emptySet(),
            badges = saved(4),
            genres = saved(5),
            languages = saved(6),
            networks = saved(7),
            years = saved(8).mapNotNull { it.toIntOrNull() }.toSet(),
            providers = saved(9)
        )
    }
)

private const val SEP = "\u001F"

/** Facets the filter sheet offers as multi-select chip groups. */
enum class LibraryFacet(val title: String) {
    GENRE("Genres"),
    LANGUAGE("Languages"),
    NETWORK("Networks"),
    YEAR("Years"),
    PROVIDER("Providers")
}

/** Pure filtering / sorting / grouping over the library, so it can be unit-tested. */
object LibraryQuery {

    fun apply(
        items: List<MediaItemEntity>,
        query: String,
        filters: LibraryFilters,
        badgeLabels: Map<String, String> = emptyMap()
    ): List<MediaItemEntity> {
        val q = query.trim()
        val filtered = items.filter { item ->
            if (item.isSoftDeleted) return@filter false
            (q.isEmpty() || item.title.contains(q, ignoreCase = true)) &&
                matchesType(item, filters.type) &&
                matchesState(item, filters.state) &&
                (filters.tastes.isEmpty() || filters.tastes.any { it.equals(item.taste, ignoreCase = true) }) &&
                (filters.badges.isEmpty() || badgeLabels[item.id] in filters.badges) &&
                (filters.genres.isEmpty() || filters.genres.any { csvContains(item.genres, it) }) &&
                (filters.languages.isEmpty() || filters.languages.any { it.equals(item.language, ignoreCase = true) }) &&
                (filters.networks.isEmpty() || filters.networks.any { it.equals(item.network, ignoreCase = true) }) &&
                (filters.years.isEmpty() || yearOf(item.releaseDate)?.let { it in filters.years } == true) &&
                (filters.providers.isEmpty() || filters.providers.any { csvContains(item.providers, it) })
        }
        return sort(filtered, filters.sort)
    }

    fun sort(items: List<MediaItemEntity>, sort: String): List<MediaItemEntity> = when (sort) {
        LibraryFilters.SORT_TITLE -> items.sortedBy { it.title.lowercase(Locale.US) }
        LibraryFilters.SORT_RELEASE -> items.sortedByDescending { it.releaseDate ?: "" }
        LibraryFilters.SORT_WATCHED -> items.sortedByDescending { it.lastStateChangeDate ?: it.lastInteractionDate ?: "" }
        else -> items.sortedByDescending { it.lastInteractionDate ?: it.updatedAt ?: it.id }
    }

    /**
     * Groups the (already filtered + sorted) items for display. The empty-string key
     * means "no grouping" — the caller renders a flat grid.
     */
    fun group(items: List<MediaItemEntity>, groupBy: String): List<Pair<String, List<MediaItemEntity>>> {
        if (groupBy == LibraryFilters.GROUP_NONE) return listOf("" to items)
        val grouped = when (groupBy) {
            LibraryFilters.GROUP_STATUS -> items.groupBy { stateGroupLabel(it.state) }
            LibraryFilters.GROUP_GENRE -> items.groupBy { firstCsv(it.genres) ?: "Unknown genre" }
            LibraryFilters.GROUP_DECADE -> items.groupBy { decadeOf(it.releaseDate) }
            LibraryFilters.GROUP_NETWORK -> items.groupBy { it.network ?: "Unknown network" }
            LibraryFilters.GROUP_YEAR -> items.groupBy { yearOf(it.releaseDate)?.toString() ?: "Unknown year" }
            LibraryFilters.GROUP_LANGUAGE -> items.groupBy {
                it.language?.let { code -> languageLabel(code) } ?: "Unknown language"
            }
            else -> return listOf("" to items)
        }
        return grouped.entries
            .sortedWith(compareByDescending<Map.Entry<String, List<MediaItemEntity>>> { it.value.size }.thenBy { it.key })
            .map { it.key to it.value }
    }

    /** Distinct values for a facet with their counts, most common first. */
    fun facetCounts(items: List<MediaItemEntity>, facet: LibraryFacet): List<Pair<String, Int>> {
        val values = when (facet) {
            LibraryFacet.GENRE -> items.flatMap { csv(it.genres) }
            LibraryFacet.LANGUAGE -> items.mapNotNull { it.language?.takeIf { it.isNotBlank() } }
            LibraryFacet.NETWORK -> items.mapNotNull { it.network?.takeIf { n -> n.isNotBlank() } }
            LibraryFacet.YEAR -> items.mapNotNull { yearOf(it.releaseDate)?.toString() }
            LibraryFacet.PROVIDER -> items.flatMap { csv(it.providers) }
        }
        return values.groupingBy { it }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase(Locale.US) })
            .map { it.key to it.value }
    }

    /** Distinct values for a facet, most common first, for the filter sheet's chips. */
    fun facetValues(items: List<MediaItemEntity>, facet: LibraryFacet): List<String> =
        facetCounts(items, facet).map { it.first }

    fun languageLabel(code: String): String =
        runCatching { Locale.forLanguageTag(code).displayLanguage.ifBlank { code.uppercase(Locale.US) } }
            .getOrDefault(code.uppercase(Locale.US))

    // ---- helpers ----

    private fun matchesType(item: MediaItemEntity, type: String): Boolean = when (type) {
        "Movies" -> item.type.contains("Movie", ignoreCase = true)
        "TV Shows" -> item.type.contains("TV", ignoreCase = true)
        else -> true
    }

    private fun matchesState(item: MediaItemEntity, state: String): Boolean = when (state) {
        "Watching" -> item.state.equals("Watching", true) || item.state.equals("Active", true)
        "Wishlist" -> item.state.equals("Wishlist", true)
        "Completed" -> item.state.equals("Completed", true)
        "On Hold" -> item.state.equals("On Hold", true)
        "Dropped" -> item.state.equals("Dropped", true)
        "Re-watching" -> item.state.equals("Re-watching", true)
        "Loved" -> Taste.isLove(item.taste)
        else -> true
    }

    /** The state a title reads as in a Status group or status chip. */
    fun stateGroupLabel(state: String?): String = when {
        state.equals("Active", true) || state.equals("Watching", true) -> "Watching"
        state.equals("On Hold", true) -> "On hold"
        state.equals("Completed", true) -> "Completed"
        state.equals("Wishlist", true) -> "Wishlist"
        state.equals("Dropped", true) -> "Dropped"
        state.equals("Re-watching", true) -> "Re-watching"
        state.isNullOrBlank() -> "Other"
        else -> state
    }

    private fun csvContains(csv: String?, value: String): Boolean =
        csv?.split(',')?.any { it.trim().equals(value, ignoreCase = true) } == true

    private fun csv(csv: String?): List<String> =
        csv?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()

    private fun firstCsv(csv: String?): String? = this.csv(csv).firstOrNull()

    private fun yearOf(releaseDate: String?): Int? = releaseDate?.take(4)?.toIntOrNull()

    private fun decadeOf(releaseDate: String?): String {
        val year = yearOf(releaseDate) ?: return "Unknown"
        return "${(year / 10) * 10}s"
    }
}
