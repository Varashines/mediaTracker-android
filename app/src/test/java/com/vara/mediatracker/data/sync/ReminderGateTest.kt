package com.vara.mediatracker.data.sync

import com.vara.mediatracker.data.model.ReminderOverrideEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReminderGateTest {

    private val now = 1_000_000L
    private val key = "tv_1399@2026-11-20"

    @Test
    fun `no override never suppresses a release`() {
        assertFalse(ReminderGate.isSuppressed(null, key, now))
    }

    @Test
    fun `a paused title suppresses every release`() {
        val override = ReminderOverrideEntity(mediaId = "tv_1399", paused = true)
        assertTrue(ReminderGate.isSuppressed(override, key, now))
    }

    @Test
    fun `a future snooze suppresses the release and an expired one does not`() {
        val snoozed = ReminderOverrideEntity(mediaId = "tv_1399", snoozedUntilMillis = now + 1)
        assertTrue(ReminderGate.isSuppressed(snoozed, key, now))

        val expired = ReminderOverrideEntity(mediaId = "tv_1399", snoozedUntilMillis = now - 1)
        assertFalse(ReminderGate.isSuppressed(expired, key, now))
    }

    @Test
    fun `only the explicitly skipped release is suppressed`() {
        val override = ReminderOverrideEntity(
            mediaId = "tv_1399",
            skippedReleaseKeys = listOf(key)
        )
        assertTrue(ReminderGate.isSuppressed(override, key, now))
        assertFalse(ReminderGate.isSuppressed(override, "tv_1399@2026-11-27", now))
    }

    @Test
    fun `pruning drops past dates and keeps future or unparseable keys`() {
        val today = LocalDate.of(2026, 11, 10)
        val keys = listOf(
            "tv_1399@2026-11-09",
            "tv_1399@2026-11-10",
            "tv_1399@2026-11-20",
            "not-a-date"
        )
        assertEquals(
            listOf("tv_1399@2026-11-10", "tv_1399@2026-11-20", "not-a-date"),
            ReminderGate.pruneSkipped(keys, today)
        )
    }
}
