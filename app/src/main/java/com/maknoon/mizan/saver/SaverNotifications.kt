package com.maknoon.mizan.saver

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import com.maknoon.mizan.R
import com.maknoon.mizan.app.AppLanguage

/** The ongoing notification for the blocking-only tunnel, with an instant stop action. */
object SaverNotifications {

    const val NOTIFICATION_ID = 1002

    private const val CHANNEL_ID = "saver"

    fun createChannel(base: Context, manager: NotificationManager) {
        val context = AppLanguage.localized(base)
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.saver_notification_channel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.saver_notification_channel_description)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun startingNotification(
        base: Context,
        openIntent: PendingIntent,
        stopIntent: PendingIntent,
    ): Notification {
        val context = AppLanguage.localized(base)
        return build(
            context = context,
            text = context.getString(R.string.saver_notification_starting),
            openIntent = openIntent,
            stopIntent = stopIntent,
        )
    }

    fun activeNotification(
        base: Context,
        blockedCount: Int,
        openIntent: PendingIntent,
        stopIntent: PendingIntent,
    ): Notification {
        val context = AppLanguage.localized(base)
        return build(
            context = context,
            text = context.resources.getQuantityString(
                R.plurals.saver_notification_active,
                blockedCount,
                blockedCount,
            ),
            openIntent = openIntent,
            stopIntent = stopIntent,
        )
    }

    /**
     * The service is on but has no tunnel. The two reasons read differently on purpose: one is
     * "there is no network", the other is "this mode does not cover this network", and only the
     * second one is something the operator can act on.
     */
    fun pausedNotification(
        base: Context,
        pause: SaverPause,
        openIntent: PendingIntent,
        stopIntent: PendingIntent,
    ): Notification {
        val context = AppLanguage.localized(base)
        val text = when (pause) {
            SaverPause.NO_CONNECTION -> R.string.saver_notification_no_connection
            SaverPause.OUT_OF_SCOPE -> R.string.saver_notification_out_of_scope
            SaverPause.NONE -> R.string.saver_notification_no_connection
        }
        return build(
            context = context,
            text = context.getString(text),
            openIntent = openIntent,
            stopIntent = stopIntent,
        )
    }

    private fun build(
        context: Context,
        text: String,
        openIntent: PendingIntent,
        stopIntent: PendingIntent,
    ): Notification = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_shield)
        .setContentTitle(context.getString(R.string.saver_title))
        .setContentText(text)
        .setContentIntent(openIntent)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setOngoing(true)
        .setAutoCancel(false)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .addAction(0, context.getString(R.string.saver_notification_action_stop), stopIntent)
        .build()
}
