package com.vara.mediatracker.ui.reel

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.ScreenOrientation
import com.vara.mediatracker.data.model.MediaItemEntity
import org.junit.Rule
import org.junit.Test

/** Expanded/tablet shell: rounded navigation rail beside content. */
class ReelTabletScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_TABLET.copy(
            screenWidth = 1280,
            screenHeight = 800,
            orientation = ScreenOrientation.LANDSCAPE,
        ),
    )

    @Test
    fun expandedRailShell() {
        val item = MediaItemEntity(id = "movie_1", title = "Dune: Part Two", type = "Movie", releaseDate = "2024-03-01")
        paparazzi.snapshot {
            ReelTheme(themeMode = 2, directionIndex = DAYLIGHT_DIRECTION) {
                Row(Modifier.reelScreen()) {
                    ReelNavRail(
                        selected = REEL_TAB_CALENDAR,
                        onSelect = {},
                        onSearch = {},
                        modifier = Modifier.fillMaxHeight(),
                    )
                    androidx.compose.foundation.layout.Column(
                        Modifier.weight(1f).fillMaxHeight().padding(24.dp),
                    ) {
                        ReelPageHeader(kicker = "Release radar", title = "Calendar") {
                            ReelChip("Today", small = true, selected = true, onClick = {})
                        }
                        ReelSectionHead(
                            title = "Coming soon",
                            onAction = {},
                            modifier = Modifier.padding(top = 20.dp),
                        )
                        Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                            ReelPosterCard(item = item, width = 150.dp, subtitle = "FILM · 2024", onClick = {})
                        }
                    }
                }
            }
        }
    }
}
