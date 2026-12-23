package com.vara.mediatracker

import com.vara.mediatracker.data.badge.SmartBadge
import com.vara.mediatracker.data.model.MediaIds
import com.vara.mediatracker.data.model.Taste
import com.vara.mediatracker.ui.detail.TrackingStatuses
import com.vara.mediatracker.ui.theme.ThemePresets
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Asserts the Android half of the Mac ↔ Android contract.
 *
 * The fixture in `src/test/resources` is a copy of the canonical one in the Mac
 * repo (`Tests/MediaTrackerTests/Fixtures/cross-platform-contract.json`), synced
 * by `Scripts/sync-cross-platform-contract.sh`. See `CROSS-PLATFORM.md` in the
 * Mac repo: the Mac is the source of truth for shared behaviour.
 */
class CrossPlatformContractTest {

    /** Bump together with the fixture and the Mac's copy (see CROSS-PLATFORM.md). */
    private val expectedContractVersion = 1

    private fun loadContract(): JsonObject {
        val stream = checkNotNull(javaClass.classLoader?.getResourceAsStream("cross-platform-contract.json")) {
            "cross-platform-contract.json missing from test resources"
        }
        return Json.parseToJsonElement(stream.bufferedReader().use { it.readText() }).jsonObject
    }

    private fun JsonObject.strings(key: String): List<String> =
        getValue(key).jsonArray.map { it.jsonPrimitive.content }

    @Test
    fun contractVersionIsPinned() {
        assertEquals(
            expectedContractVersion,
            loadContract().getValue("contractVersion").jsonPrimitive.int
        )
    }

    @Test
    fun trackingStatesMatch() {
        assertEquals(loadContract().strings("mediaStates").toSet(), TrackingStatuses.toSet())
    }

    @Test
    fun tasteSpellingsMatch() {
        val taste = loadContract().getValue("taste").jsonObject
        assertEquals(
            taste.strings("canonical").toSet(),
            setOf(Taste.NONE, Taste.LIKE, Taste.LOVE, Taste.DISLIKE)
        )
        // Legacy spellings are readable, never written.
        assertEquals(Taste.LIKE, Taste.normalize("Liked"))
        assertEquals(Taste.LOVE, Taste.normalize("Loved"))
        assertEquals(Taste.DISLIKE, Taste.normalize("Disliked"))
        assertEquals(setOf("Liked", "Loved", "Disliked"), taste.strings("legacy").toSet())
    }

    @Test
    fun mediaTypeAliasesMatch() {
        val types = loadContract().getValue("mediaTypes").jsonObject
        assertEquals("Movie", types.getValue("movie").jsonPrimitive.content)
        assertEquals("TV Show", types.getValue("tvWire").jsonPrimitive.content)

        for (alias in types.strings("tvAliases")) {
            assertEquals(
                "alias $alias should read as TV",
                "TV",
                MediaIds.canonicalMediaType(alias, "tv_1399")
            )
        }
        assertEquals("Movie", MediaIds.canonicalMediaType("Movie", "movie_550"))
        // The id prefix wins over the row's spelling.
        assertEquals("TV", MediaIds.canonicalMediaType("Movie", "tv_1399"))
    }

    @Test
    fun mediaIdShapesMatch() {
        val ids = loadContract().getValue("mediaIds").jsonObject
        assertEquals("movie_550", ids.getValue("movie").jsonPrimitive.content)
        assertEquals("tv_1399", MediaIds.tvShowKey("1399"))
        assertEquals("tv_1399_s2_e5", MediaIds.buildEpisodeUniqueId("tv_1399", 2, 5))
        assertEquals("1399_2_5", MediaIds.buildCloudEpisodeId("tv_1399", 2, 5))
    }

    @Test
    fun smartBadgeLabelsMatch() {
        val contract = loadContract()
        assertEquals(
            contract.strings("smartBadges").toSet(),
            SmartBadge.values().map { it.label }.toSet()
        )
        assertEquals(
            contract.strings("radarBadges").toSet(),
            SmartBadge.radarBadges.map { it.label }.toSet()
        )
    }

    @Test
    fun themePresetsMatch() {
        val presets = loadContract().getValue("themePresets").jsonArray.map { it.jsonObject }
        // Ordered: the preset index is persisted.
        assertEquals(
            presets.map { it.getValue("name").jsonPrimitive.content },
            ThemePresets.presets.map { it.name }
        )
        assertEquals(
            presets.map { it.getValue("accent").jsonPrimitive.content },
            ThemePresets.presets.map { it.accentHex }
        )
    }
}
