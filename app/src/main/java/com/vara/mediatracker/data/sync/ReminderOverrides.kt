package com.vara.mediatracker.data.sync

import com.vara.mediatracker.data.TrackingLogic
import com.vara.mediatracker.data.model.ReminderOverrideEntity
import com.vara.mediatracker.di.AppContainer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Pure suppression rules for release reminders.
 *
 * Kept separate from the planner and the DAO so pause/snooze/skip can be unit-tested without a
 * database. A release is suppressed when its title is paused, the snooze has not expired, or the
 * user explicitly skipped that release key.
 */
object ReminderGate {

    fun isSuppressed(override: ReminderOverrideEntity?, releaseKey: String, nowMillis: Long): Boolean {
        if (override == null) return false
        if (override.paused) return true
        if ((override.snoozedUntilMillis ?: 0L) > nowMillis) return true
        return releaseKey in override.skippedReleaseKeys
    }

    /**
     * Drops skipped keys whose release date has passed. The key shape is `mediaId@YYYY-MM-DD`;
     * unparseable keys are kept rather than silently discarded.
     */
    fun pruneSkipped(keys: List<String>, today: LocalDate): List<String> =
        keys.filter { key ->
            val date = key.substringAfterLast('@', "")
            runCatching { LocalDate.parse(date) }.getOrNull()
                ?.let { !it.isBefore(today) }
                ?: true
        }
}

/** Read/write helpers for the local reminder overrides table. */
object ReminderOverrides {

    suspend fun get(container: AppContainer, mediaId: String): ReminderOverrideEntity? =
        container.database.reminderOverrideDao().getFor(mediaId)

    suspend fun save(container: AppContainer, override: ReminderOverrideEntity) {
        val today = Instant.ofEpochMilli(System.currentTimeMillis())
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
        container.database.reminderOverrideDao().upsert(
            override.copy(
                skippedReleaseKeys = ReminderGate.pruneSkipped(override.skippedReleaseKeys, today),
                updatedAt = TrackingLogic.isoNow()
            )
        )
    }

    suspend fun setPaused(container: AppContainer, mediaId: String, paused: Boolean) {
        val existing = get(container, mediaId) ?: ReminderOverrideEntity(mediaId)
        save(container, existing.copy(paused = paused))
    }

    suspend fun snooze(container: AppContainer, mediaId: String, days: Int) {
        val existing = get(container, mediaId) ?: ReminderOverrideEntity(mediaId)
        val until = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(days.toLong())
        save(container, existing.copy(snoozedUntilMillis = until))
    }

    suspend fun skipRelease(container: AppContainer, mediaId: String, releaseKey: String) {
        val existing = get(container, mediaId) ?: ReminderOverrideEntity(mediaId)
        val today = Instant.ofEpochMilli(System.currentTimeMillis())
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
        val keys = ReminderGate.pruneSkipped(existing.skippedReleaseKeys, today) + releaseKey
        save(container, existing.copy(skippedReleaseKeys = keys.distinct()))
    }

    suspend fun reset(container: AppContainer, mediaId: String) {
        val existing = get(container, mediaId) ?: ReminderOverrideEntity(mediaId)
        save(
            container,
            existing.copy(
                paused = false,
                snoozedUntilMillis = null,
                skippedReleaseKeys = emptyList()
            )
        )
    }
}
