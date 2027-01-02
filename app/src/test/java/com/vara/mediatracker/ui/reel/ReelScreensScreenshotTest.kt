package com.vara.mediatracker.ui.reel

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.vara.mediatracker.data.model.EpisodeEntity
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.ui.common.LibraryCore
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

class ReelScreensScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    private lateinit var previousLocale: Locale
    private lateinit var previousZone: TimeZone

    @Before
    fun pinFormatting() {
        previousLocale = Locale.getDefault()
        previousZone = TimeZone.getDefault()
        Locale.setDefault(Locale.US)
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    @After
    fun restoreFormatting() {
        Locale.setDefault(previousLocale)
        TimeZone.setDefault(previousZone)
    }

    private val tv = MediaItemEntity(
        id = "tv_1",
        title = "Severance",
        type = "TV",
        network = "Apple TV+",
        timezone = "UTC",
        releaseDate = "2022-02-18",
    )
    private val film = MediaItemEntity(
        id = "movie_1",
        title = "Dune",
        type = "Movie",
        releaseDate = "2021-10-22",
    )
    private val episodeOne = EpisodeEntity(
        uniqueId = "tv_1_s2_e1",
        showId = "tv_1",
        seasonNumber = 2,
        episodeNumber = 1,
        name = "Hello, Ms. Cobel",
        runtime = 48,
        airDate = "2026-03-01",
        airstamp = "2026-03-01T12:00:00Z",
    )
    private val episodeTwo = episodeOne.copy(
        uniqueId = "tv_1_s2_e2",
        episodeNumber = 2,
        name = "Good News About Hell",
        runtime = 52,
    )
    private val core = LibraryCore(
        loaded = true,
        items = listOf(tv, film),
        episodesByShow = mapOf("tv_1" to listOf(episodeOne, episodeTwo)),
    )

    @Test
    fun comingSoonScreen() {
        paparazzi.snapshot {
            ReelTheme(themeMode = 1, directionIndex = ULTRAVIOLET_DIRECTION) {
                ReelComingSoon(
                    items = listOf(tv, film),
                    core = core,
                    onBack = {},
                    onOpen = {},
                )
            }
        }
    }

    @Test
    fun floatingNavBar() {
        paparazzi.snapshot {
            ReelTheme(themeMode = 2, directionIndex = ULTRAVIOLET_DIRECTION) {
                Box(Modifier.reelScreen()) {
                    ReelNavBar(
                        selected = REEL_TAB_HOME,
                        onSelect = {},
                        onSearch = {},
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
    }

    @Test
    fun detailEpisodeRows() {
        paparazzi.snapshot {
            ReelTheme(themeMode = 2, directionIndex = PEONY_DIRECTION) {
                Column(Modifier.reelScreen().padding(16.dp)) {
                    EpisodeCardItem(item = tv, ep = episodeOne, isNext = true, onToggle = {})
                    EpisodeCardItem(
                        item = tv,
                        ep = episodeTwo,
                        isNext = false,
                        onToggle = {},
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
        }
    }
}
