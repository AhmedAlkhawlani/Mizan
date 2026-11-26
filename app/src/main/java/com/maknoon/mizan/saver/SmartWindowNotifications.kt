package com.maknoon.mizan.saver

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import com.maknoon.mizan.MainActivity
import com.maknoon.mizan.R
import com.maknoon.mizan.app.AppLanguage

/**
 * The three notifications the smart window can post (docs/16 §2, 8.1).
 *
 * They are three channels, not one, because they are three different promises: a question that
 * interrupts, a timer that must not make a sound, and an offer that can wait. Folding them into a
 * single channel would mean the operator cannot silence the timer without also silencing the
 * question.
 *
 * The question is the fallback surface: it carries the same four actions as the floating card, so
 * refusing `SYSTEM_ALERT_WINDOW` costs the operator a nicer card and nothing else.
 */
object SmartWindowNotifications {

    const val PROMPT_NOTIFICATION_ID = 1003
    const val NEW_APP_NOTIFICATION_ID = 1005

    private const val PROMPT_CHANNEL = "smart_window_prompt"
    private const val TEMPORARY_CHANNEL = "smart_window_temporary"
    private const val NEW_APP_CHANNEL = "smart_window_new_app"

    fun createChannels(base: Context, manager: NotificationManager) {
        val context = AppLanguage.localized(base)
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(
                    PROMPT_CHANNEL,
                    context.getString(R.string.smart_window_channel_prompt),
                    // Heads-up is the point: the operator is looking at an app that stopped working.
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.smart_window_channel_prompt_description)
                    setShowBadge(true)
                },
                NotificationChannel(
                    TEMPORARY_CHANNEL,
                    context.getString(R.string.smart_window_channel_temporary),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description =
                        context.getString(R.string.smart_window_channel_temporary_description)
                    setShowBadge(false)
                },
                NotificationChannel(
                    NEW_APP_CHANNEL,
                    context.getString(R.string.smart_window_channel_new_app),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = context.getString(R.string.smart_window_channel_new_app_description)
                    setShowBadge(true)
                },
            ),
        )
    }

    /** The blocked app's question, with the four actions of the floating card. */
    fun promptNotification(
        base: Context,
        packageName: String,
        label: String,
        listName: String,
        temporaryMinutes: Int,
    ): Notification {
        val context = AppLanguage.localized(base)
        val open = openGuardIntent(base)
        val body = context.getString(R.string.smart_window_notification_body, listName)
        return NotificationCompat.Builder(context, PROMPT_CHANNEL)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(context.getString(R.string.smart_window_notification_title, label))
            .setContentText(body)
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    // One UI shows three actions, so the fourth has to be reachable some other
                    // way: dismissing the notification is the same promise as "keep it blocked",
                    // and saying so is the difference between a missing button and a hidden one.
                    body + "\n" + context.getString(R.string.smart_window_notification_hint),
                ),
            )
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .addAction(
                0,
                context.getString(R.string.smart_window_action_session),
                action(base, SmartWindowControl.ACTION_SESSION, packageName),
            )
            .addAction(
                0,
                context.getString(R.string.smart_window_minutes, temporaryMinutes),
                action(base, SmartWindowControl.ACTION_TEMPORARY, packageName),
            )
            .addAction(
                0,
                context.getString(R.string.smart_window_action_permanent),
                action(base, SmartWindowControl.ACTION_PERMANENT, packageName),
            )
            .addAction(
                0,
                context.getString(R.string.smart_window_action_keep_blocked),
                action(base, SmartWindowControl.ACTION_KEEP_BLOCKED, packageName),
            )
            .build()
    }

    /**
     * The countdown for a temporary admission.
     *
     * A chronometer counting down, not a text refreshed every second: the platform ticks it for
     * free, so a thirty-minute grant costs one notification instead of eighteen hundred.
     */
    fun temporaryNotification(
        base: Context,
        packageName: String,
        label: String,
        untilMillis: Long,
    ): Notification {
        val context = AppLanguage.localized(base)
        return NotificationCompat.Builder(context, TEMPORARY_CHANNEL)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(context.getString(R.string.smart_window_temporary_title, label))
            .setContentText(context.getString(R.string.smart_window_temporary_body))
            .setContentIntent(openGuardIntent(base))
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setWhen(untilMillis)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .addAction(
                0,
                context.getString(R.string.smart_window_temporary_end),
                action(base, SmartWindowControl.ACTION_END_TEMPORARY, packageName),
            )
            .build()
    }

    /** The single question a freshly installed app earns. */
    fun newAppNotification(
        base: Context,
        packageName: String,
        label: String,
        listName: String,
    ): Notification {
        val context = AppLanguage.localized(base)
        return NotificationCompat.Builder(context, NEW_APP_CHANNEL)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(context.getString(R.string.smart_window_new_app_title, label))
            .setContentText(
                context.getString(R.string.smart_window_new_app_body, listName),
            )
            .setContentIntent(openGuardIntent(base))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .addAction(
                0,
                context.getString(R.string.smart_window_new_app_allow),
                action(base, SmartWindowControl.ACTION_PERMANENT, packageName),
            )
            .addAction(
                0,
                context.getString(R.string.smart_window_new_app_deny),
                action(base, SmartWindowControl.ACTION_DISMISS_NEW_APP, packageName),
            )
            .build()
    }

    /** The duration named by the notification's single temporary action. */
    private fun openGuardIntent(base: Context): PendingIntent = PendingIntent.getActivity(
        base,
        OPEN_REQUEST_CODE,
        Intent(base, MainActivity::class.java).setData("mizan://saver".toUri()),
        PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * Each action needs its own request code, otherwise the platform reuses the first
     * `PendingIntent` it built and every button does the same thing.
     */
    private fun action(base: Context, action: String, packageName: String): PendingIntent {
        val intent = Intent(base, SmartWindowActionReceiver::class.java)
            .setAction(action)
            .putExtra(SmartWindowControl.EXTRA_PACKAGE, packageName)
        return PendingIntent.getBroadcast(
            base,
            (action + packageName).hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private const val OPEN_REQUEST_CODE = 30
}
