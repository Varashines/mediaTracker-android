package com.vara.mediatracker.data.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.vara.mediatracker.MediaTrackerApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * WorkManager persists its schedule across reboots on modern Android, but the
 * manifest receiver keeps the app correct on OEMs that clear scheduled work
 * aggressively, and on installs where the user revoked battery optimisations.
 *
 * Reminders and the digest are rebuilt here too: they are derived from Room and preferences, not
 * WorkManager's own persisted queue, so a reboot that kept the sync jobs could still leave the
 * release plan stale or the digest unscheduled.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return

        val app = context.applicationContext as? MediaTrackerApp ?: return
        val pending = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (SyncScheduler.isEnabled(context)) {
                    SyncScheduler.schedulePeriodic(context)
                    SyncScheduler.scheduleBadgeRefresh(context)
                    SyncScheduler.scheduleEpisodeEnrichment(context)
                    SyncScheduler.scheduleMetadataEnrichment(context)
                }

                NotificationScheduler.syncAll(
                    context,
                    ReleaseReminderPlanner.plan(app.container)
                )

                val prefs = app.container.preferences
                if (prefs.digestEnabled) {
                    DigestScheduler.schedule(context, prefs.digestWeekday, prefs.digestTime)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
