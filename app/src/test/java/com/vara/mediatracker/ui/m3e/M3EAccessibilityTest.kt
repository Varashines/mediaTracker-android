package com.vara.mediatracker.ui.m3e

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class M3EAccessibilityTest {
    @Test
    fun `contrast ratio matches WCAG endpoints`() {
        assertEquals(21f, contrastRatio(Color.Black, Color.White), 0.01f)
        assertEquals(1f, contrastRatio(Color.White, Color.White), 0.01f)
    }

    @Test
    fun `accent text is darkened only as needed on a light background`() {
        val accent = Color(0xFF0A84FF)
        val readable = readableTextColor(accent, Color.White)

        assertTrue(contrastRatio(accent, Color.White) < 4.5f)
        assertNotEquals(accent, readable)
        assertTrue(contrastRatio(readable, Color.White) >= 4.5f)
        assertEquals(Color.Black, readableTextColor(Color.Black, Color.White))
    }

    @Test
    fun `accent text is lightened when the background is dark`() {
        val background = Color(0xFF0F1014)
        val readable = readableTextColor(Color(0xFF223344), background)

        assertTrue(contrastRatio(readable, background) >= 4.5f)
    }

    @Test
    fun `fill content colour composites translucent paint before choosing contrast`() {
        val readable = contentColorForFill(
            fill = Color.Black.copy(alpha = 0.5f),
            backdrop = Color.White
        )

        // Looking at the raw black fill would incorrectly choose white; the painted grey needs black.
        assertEquals(Color.Black, readable)
    }

    @Test
    fun `heatmap content clears AA across light and dark fills`() {
        val fills = listOf(Color(0xFF0A84FF), Color(0xFFFF2D55), Color(0xFF808080))
        val alphas = listOf(0f, 0.16f, 0.4f, 0.7f, 0.86f, 1f)
        for (backdrop in listOf(Color.White, Color.Black)) {
            for (fill in fills) {
                for (alpha in alphas) {
                    val content = contentColorForFill(fill.copy(alpha = alpha), backdrop)
                    val composited = compositeColorOver(fill.copy(alpha = alpha), backdrop)
                    assertTrue(
                        "Expected AA for $fill at alpha $alpha on $backdrop",
                        contrastRatio(content, composited) >= 4.5f
                    )
                }
            }
        }
    }

    @Test
    fun `calendar description includes full date release count and today`() {
        assertEquals(
            "Sunday, November 29, 2026, today, 3 releases",
            calendarDayContentDescription("Sunday, November 29, 2026", 3, isToday = true)
        )
        assertEquals(
            "Monday, November 30, 2026, No releases",
            calendarDayContentDescription("Monday, November 30, 2026", 0, isToday = false)
        )
        assertEquals(
            "Monday, November 30, 2026, 1 release",
            calendarDayContentDescription("Monday, November 30, 2026", 1, isToday = false)
        )
    }

    @Test
    fun `episode checkbox has an unambiguous label even without an episode name`() {
        assertEquals(
            "Season 2, Episode 4, Episode 4",
            episodeCheckboxContentDescription(2, 4, "")
        )
        assertEquals(
            "Season 1, Episode 3, The Heist",
            episodeCheckboxContentDescription(1, 3, "The Heist")
        )
    }
}
