package com.maknoon.mizan.saver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * The buttons on the smart window's notifications.
 *
 * A receiver rather than a direct call because the notification outlives the process that posted
 * it: the tunnel can be rebuilt, or the whole service restarted by the system, between the moment
 * the card appears and the moment the operator taps it.
 *
 * Exported false and reachable only through the notification's own `PendingIntent` (docs/13).
 */
class SmartWindowActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val packageName = intent.getStringExtra(SmartWindowControl.EXTRA_PACKAGE) ?: return
        val controller = SmartWindowController.get(context)
        when (intent.action) {
            SmartWindowControl.ACTION_SESSION -> controller.allowSession(packageName)
            SmartWindowControl.ACTION_TEMPORARY -> controller.allowTemporaryDefault(packageName)
            SmartWindowControl.ACTION_PERMANENT -> controller.allowPermanent(packageName)
            SmartWindowControl.ACTION_KEEP_BLOCKED -> controller.keepBlocked(packageName)
            SmartWindowControl.ACTION_END_TEMPORARY -> controller.endAdmission(packageName)
            SmartWindowControl.ACTION_DISMISS_NEW_APP ->
                controller.dismissNewAppNotification(packageName)
        }
    }
}
