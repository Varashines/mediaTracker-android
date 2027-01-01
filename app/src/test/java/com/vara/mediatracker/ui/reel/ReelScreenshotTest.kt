package com.vara.mediatracker.ui.reel

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test

/**
 * JVM screenshot tests for the Reel design system. They render through layoutlib, so
 * they run without a device and never touch an installed app's data.
 *
 * Update the golden images with `./gradlew :app:recordPaparazziDebug`; verify with
 * `./gradlew :app:verifyPaparazziDebug`.
 */
class ReelScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    @Test
    fun componentBoardLight() {
        paparazzi.snapshot {
            ReelTheme(themeMode = 2, directionIndex = ULTRAVIOLET_DIRECTION) {
                ComponentBoard()
            }
        }
    }

    @Test
    fun componentBoardDark() {
        paparazzi.snapshot {
            ReelTheme(themeMode = 1, directionIndex = PEONY_DIRECTION) {
                ComponentBoard()
            }
        }
    }
}

@androidx.compose.runtime.Composable
internal fun ComponentBoard() {
    val c = Reel.colors
    Column(
        modifier = Modifier.fillMaxSize().background(c.bg).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ReelPageHeader(kicker = "Screenshot test", title = "Reel components")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReelButton("Mark watched", onClick = {}, icon = Icons.Outlined.Check)
            ReelButton("Details", onClick = {}, style = ReelButtonStyle.Soft, small = true)
            ReelIconBtn(Icons.Outlined.Search, {}, style = IconBtnStyle.Soft, contentDescription = "Search")
            ReelIconBtn(Icons.Outlined.Notifications, {}, style = IconBtnStyle.Tonal, contentDescription = "Reminders")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ReelChip("Watching", small = true, selected = true, onClick = {})
            ReelChip("Wishlist", small = true, onClick = {})
            ReelChip("Finished", small = true, onClick = {})
        }
        ReelSegmented(options = listOf("All", "Films", "TV"), selected = 0, onSelect = {}, modifier = Modifier.fillMaxWidth())
        ReelMeter(progress = 0.62f, modifier = Modifier.fillMaxWidth(), track = c.s2, fill = c.pri)
        ReelGroup(title = "Preview") {
            ReelRow(title = "Row title", subtitle = "Supporting copy", leading = Icons.Outlined.Search, chevron = true, onClick = {})
            ReelDivider()
            ReelRow(title = "Switch row", trailing = { ReelSwitch(checked = true, onCheckedChange = {}) })
        }
        Text("Body copy on the active theme", style = ReelType.body(13f), color = c.ink2)
    }
}
