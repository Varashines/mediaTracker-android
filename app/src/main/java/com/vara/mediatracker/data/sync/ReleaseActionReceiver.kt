package com.vara.mediatracker.data.sync

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.vara.mediatracker.MediaTrackerApp
import com.vara.mediatracker.data.TrackingLogic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The buttons on a release reminder.
 *
 * Reminders are the one notification that asks for something actionable — a thing you already
 * watch is out — so the answer belongs on the notification rather than three taps into the app.
 *
 * The work happens in [goAsync] with an IO coroutine: a broadcast receiver has about ten seconds
 * before the process may be killed, and a CoroutineScope tied to `onReceive` returning would be
 * cancelled before the database write finished.
 */
class ReleaseActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val app = context.applicationContext as? MediaTrackerApp ?: return
        val pending = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_MARK_WATCHED -> markWatched(app, intent)
                    ACTION_SNOOZE -> snooze(app, intent)
                    ACTION_SKIP -> skipRelease(app, intent)
                }
            } finally {
                withContext(Dispatchers.Main) {
                    // The reminder has been answered; leaving it in the shade would invite a
                    // second tap for something already done.
                    val id = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0)
                    if (id != 0) {
                        runCatching {
                            androidx.core.app.NotificationManagerCompat.from(context).cancel(id)
                        }
                    }
                    pending.finish()
                }
            }
        }
    }

    private suspend fun markWatched(app: MediaTrackerApp, intent: Intent) {
        val mediaId = intent.getStringExtra(EXTRA_MEDIA_ID) ?: return
        // The same path as the detail screen: episode projection, ledger and cloud push. The old
        // receiver wrote the episode/state directly and skipped all three.
        TrackingLogic.markWatched(app.container, mediaId)
        replan(app)
    }

    private suspend fun snooze(app: MediaTrackerApp, intent: Intent) {
        val mediaId = intent.getStringExtra(EXTRA_MEDIA_ID) ?: return
        val title = intent.getStringExtra(ReleaseAlertWorker.KEY_TITLE) ?: return
        val subtitle = intent.getStringExtra(ReleaseAlertWorker.KEY_SUBTITLE).orEmpty()
        val releaseKey = intent.getStringExtra(EXTRA_RELEASE_KEY)

        // The override suppresses the original trigger while the snooze is pending; the
        // one-shot work is what actually re-posts the reminder after the release date has passed.
        ReminderOverrides.snooze(app.container, mediaId, days = 1)
        NotificationScheduler.snooze(
            context = app,
            title = title,
            subtitle = subtitle,
            mediaId = mediaId,
            releaseKey = releaseKey,
            days = 1
        )
        replan(app)
    }

    private suspend fun skipRelease(app: MediaTrackerApp, intent: Intent) {
        val mediaId = intent.getStringExtra(EXTRA_MEDIA_ID) ?: return
        val releaseKey = intent.getStringExtra(EXTRA_RELEASE_KEY) ?: return
        ReminderOverrides.skipRelease(app.container, mediaId, releaseKey)
        replan(app)
    }

    private suspend fun replan(app: MediaTrackerApp) {
        NotificationScheduler.syncAll(
            app,
            ReleaseReminderPlanner.plan(app.container)
        )
    }

    companion object {
        const val ACTION_MARK_WATCHED = "com.vara.mediatracker.action.MARK_WATCHED"
        const val ACTION_SNOOZE = "com.vara.mediatracker.action.SNOOZE"
        const val ACTION_SKIP = "com.vara.mediatracker.action.SKIP_RELEASE"
        const val EXTRA_MEDIA_ID = "media_id"
        const val EXTRA_RELEASE_KEY = "release_key"
        const val EXTRA_NOTIFICATION_ID = "notification_id"

        fun pendingIntent(
            context: Context,
            action: String,
            requestCode: Int,
            mediaId: String?,
            releaseKey: String?,
            notificationId: Int,
            title: String,
            subtitle: String
        ): PendingIntent {
            val intent = Intent(context, ReleaseActionReceiver::class.java).apply {
                this.action = action
                putExtra(EXTRA_MEDIA_ID, mediaId)
                putExtra(EXTRA_RELEASE_KEY, releaseKey)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
                putExtra(ReleaseAlertWorker.KEY_TITLE, title)
                putExtra(ReleaseAlertWorker.KEY_SUBTITLE, subtitle)
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
