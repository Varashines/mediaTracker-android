package com.vara.mediatracker.ui.library

import androidx.compose.runtime.saveable.SaverScope
import com.vara.mediatracker.data.model.MediaItemEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryQueryTest {

    private fun item(
        id: String,
        title: String = id,
        type: String = "Movie",
        state: String = "Wishlist",
        taste: String = "None",
        genres: String? = null,
        language: String? = null,
        network: String? = null,
        providers: String? = null,
        releaseDate: String? = null,
        lastInteractionDate: String? = null
    ) = MediaItemEntity(
        id = id,
        title = title,
        type = type,
        state = state,
        taste = taste,
        genres = genres,
        language = language,
        network = network,
        providers = providers,
        releaseDate = releaseDate,
        lastInteractionDate = lastInteractionDate
    )

    private val library = listOf(
        item("movie_1", "Alpha", type = "Movie", state = "Completed", taste = "Loved",
            genres = "Action, Science Fiction", language = "en",
            providers = "Netflix, Prime Video",
            releaseDate = "2019-05-01", lastInteractionDate = "2026-01-03"),
        item("movie_2", "Beta", type = "Movie", state = "Wishlist", taste = "None",
            genres = "Science Fiction", language = "en",
            providers = "Netflix",
            releaseDate = "1983-05-01", lastInteractionDate = "2026-01-02"),
        item("tv_3", "Gamma", type = "TV Show", state = "Watching", taste = "Like",
            genres = "Animation", language = "en", network = "AMC",
            releaseDate = "2021-01-01", lastInteractionDate = "2026-01-01"),
        item("tv_4", "Delta", type = "TV Show", state = "Watching", taste = "Dislike",
            genres = "Drama", language = "hi", network = "HBO",
            releaseDate = "1995-01-01", lastInteractionDate = "2026-01-04")
    )

    private val badges = mapOf("movie_1" to "PREMIERE", "tv_3" to "NEW")

    @Test
    fun `type filter narrows to movies or tv`() {
        val movies = LibraryQuery.apply(library, "", LibraryFilters(type = "Movies"))
        assertEquals(listOf("movie_1", "movie_2"), movies.map { it.id }.sorted())

        val tv = LibraryQuery.apply(library, "", LibraryFilters(type = "TV Shows"))
        assertEquals(listOf("tv_3", "tv_4"), tv.map { it.id }.sorted())
    }

    @Test
    fun `state filter matches`() {
        val watching = LibraryQuery.apply(library, "", LibraryFilters(state = "Watching"))
        assertEquals(listOf("tv_3", "tv_4"), watching.map { it.id }.sorted())

        val loved = LibraryQuery.apply(library, "", LibraryFilters(state = "Loved"))
        assertEquals(listOf("movie_1"), loved.map { it.id })
    }

    @Test
    fun `badge filter matches on the item badge label`() {
        val premieres = LibraryQuery.apply(library, "", LibraryFilters(badges = setOf("PREMIERE")), badges)
        assertEquals(listOf("movie_1"), premieres.map { it.id })

        val newAndPremiere = LibraryQuery.apply(library, "", LibraryFilters(badges = setOf("NEW", "PREMIERE")), badges)
        assertEquals(listOf("movie_1", "tv_3"), newAndPremiere.map { it.id }.sorted())
    }

    @Test
    fun `genre filter matches comma-joined values`() {
        val sciFi = LibraryQuery.apply(library, "", LibraryFilters(genres = setOf("Science Fiction")))
        assertEquals(listOf("movie_1", "movie_2"), sciFi.map { it.id }.sorted())
    }

    @Test
    fun `language filter is exact and case-insensitive`() {
        val hindi = LibraryQuery.apply(library, "", LibraryFilters(languages = setOf("HI")))
        assertEquals(listOf("tv_4"), hindi.map { it.id })
    }

    @Test
    fun `network filter is exact and case-insensitive`() {
        val amc = LibraryQuery.apply(library, "", LibraryFilters(networks = setOf("amc")))
        assertEquals(listOf("tv_3"), amc.map { it.id })
    }

    @Test
    fun `year filter matches the release year`() {
        val y2019 = LibraryQuery.apply(library, "", LibraryFilters(years = setOf(2019)))
        assertEquals(listOf("movie_1"), y2019.map { it.id })
    }

    @Test
    fun `provider filter matches comma-joined values`() {
        val netflix = LibraryQuery.apply(library, "", LibraryFilters(providers = setOf("Netflix")))
        assertEquals(listOf("movie_1", "movie_2"), netflix.map { it.id }.sorted())

        val prime = LibraryQuery.apply(library, "", LibraryFilters(providers = setOf("Prime Video")))
        assertEquals(listOf("movie_1"), prime.map { it.id })
    }

    @Test
    fun `group by network and year`() {
        val byNetwork = LibraryQuery.group(library, LibraryFilters.GROUP_NETWORK).toMap()
        assertEquals(listOf("tv_3"), byNetwork.getValue("AMC").map { it.id })

        val byYear = LibraryQuery.group(library, LibraryFilters.GROUP_YEAR).toMap()
        assertEquals(listOf("movie_1"), byYear.getValue("2019").map { it.id })
    }

    @Test
    fun `facet values include networks years and providers`() {
        assertEquals(listOf("AMC", "HBO"), LibraryQuery.facetValues(library, LibraryFacet.NETWORK).sorted())
        assertEquals(listOf("1983", "1995", "2019", "2021"), LibraryQuery.facetValues(library, LibraryFacet.YEAR).sorted())
        assertEquals("Netflix", LibraryQuery.facetValues(library, LibraryFacet.PROVIDER).first())
    }

    @Test
    fun `the filter set round-trips through its saver`() {
        val original = LibraryFilters(
            type = "Movies",
            state = "Loved",
            badges = setOf("NEW"),
            genres = setOf("Drama", "Action"),
            languages = setOf("en"),
            networks = setOf("AMC"),
            years = setOf(2019, 2021),
            providers = setOf("Netflix"),
            sort = LibraryFilters.SORT_TITLE,
            groupBy = LibraryFilters.GROUP_YEAR
        )
        val saved = with(LibraryFiltersSaver) { SaverScope { true }.save(original) }
        assertEquals(original, LibraryFiltersSaver.restore(checkNotNull(saved)))
    }

    @Test
    fun `search matches title case-insensitively`() {
        val results = LibraryQuery.apply(library, "be", LibraryFilters())
        assertEquals(listOf("movie_2"), results.map { it.id })
    }

    @Test
    fun `sort by release date is newest first`() {
        val sorted = LibraryQuery.sort(library, LibraryFilters.SORT_RELEASE)
        assertEquals(listOf("tv_3", "movie_1", "tv_4", "movie_2"), sorted.map { it.id })
    }

    @Test
    fun `group by genre buckets by the first genre`() {
        val groups = LibraryQuery.group(library, LibraryFilters.GROUP_GENRE).toMap()
        assertEquals(listOf("movie_1"), groups.getValue("Action").map { it.id })
        assertEquals(listOf("tv_4"), groups.getValue("Drama").map { it.id })
    }

    @Test
    fun `group by decade buckets release years`() {
        val groups = LibraryQuery.group(library, LibraryFilters.GROUP_DECADE).toMap()
        assertEquals(listOf("movie_1"), groups.getValue("2010s").map { it.id })
        assertEquals(listOf("tv_4"), groups.getValue("1990s").map { it.id })
    }

    @Test
    fun `facet values are ranked by count`() {
        val genres = LibraryQuery.facetValues(library, LibraryFacet.GENRE)
        assertEquals("Science Fiction", genres.first())
    }

    @Test
    fun `no grouping returns a single flat section`() {
        val groups = LibraryQuery.group(library, LibraryFilters.GROUP_NONE)
        assertEquals(1, groups.size)
        assertEquals("", groups.first().first)
        assertEquals(4, groups.first().second.size)
    }
}
