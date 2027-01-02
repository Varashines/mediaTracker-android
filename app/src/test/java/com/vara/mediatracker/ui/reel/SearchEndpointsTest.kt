package com.vara.mediatracker.ui.reel

import com.vara.mediatracker.data.api.TMDBSearchItem
import com.vara.mediatracker.data.api.TMDBSearchResponse
import com.vara.mediatracker.data.api.normalizeTypedResults
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchEndpointsTest {
    private fun item(id: Int, type: String? = null) =
        TMDBSearchItem(id = id, title = "Title $id", media_type = type)

    @Test
    fun `filter maps to the matching tmdb trending kind`() {
        assertEquals("all", trendingKind(0))
        assertEquals("movie", trendingKind(1))
        assertEquals("tv", trendingKind(2))
    }

    @Test
    fun `movie endpoint results get a movie media type`() {
        val response = TMDBSearchResponse(results = listOf(item(1), item(2, "tv")))
        val typed = normalizeTypedResults(response, "movie")
        assertEquals(listOf("movie", "tv"), typed.results.map { it.media_type })
    }

    @Test
    fun `tv endpoint results get a tv media type`() {
        val typed = normalizeTypedResults(TMDBSearchResponse(results = listOf(item(3))), "tv")
        assertEquals("tv", typed.results.single().media_type)
    }

    @Test
    fun `mixed results are left untouched`() {
        val response = TMDBSearchResponse(results = listOf(item(4, "movie"), item(5, "tv")))
        assertEquals(response, normalizeTypedResults(response, "all"))
    }
}
