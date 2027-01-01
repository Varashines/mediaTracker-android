package com.vara.mediatracker.ui.reel

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test

/** Guards against clipping/crowding on Android's larger font-size settings. */
class ReelLargeFontScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(fontScale = 1.3f),
    )

    @Test
    fun componentBoardLargeFont() {
        paparazzi.snapshot {
            ReelTheme(themeMode = 2, directionIndex = ULTRAVIOLET_DIRECTION) {
                ComponentBoard()
            }
        }
    }
}
