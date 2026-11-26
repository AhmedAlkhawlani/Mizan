package com.maknoon.mizan.saver

/**
 * The action names the smart window's notifications carry.
 *
 * They live in their own object rather than on the receiver so the notifications, the receiver and
 * the overlay can all name the same string without importing each other's implementation.
 */
object SmartWindowControl {

    const val ACTION_SESSION = "com.maknoon.mizan.action.SMART_WINDOW_SESSION"
    const val ACTION_TEMPORARY = "com.maknoon.mizan.action.SMART_WINDOW_TEMPORARY"
    const val ACTION_PERMANENT = "com.maknoon.mizan.action.SMART_WINDOW_PERMANENT"
    const val ACTION_KEEP_BLOCKED = "com.maknoon.mizan.action.SMART_WINDOW_KEEP_BLOCKED"
    const val ACTION_END_TEMPORARY = "com.maknoon.mizan.action.SMART_WINDOW_END_TEMPORARY"
    const val ACTION_DISMISS_NEW_APP = "com.maknoon.mizan.action.SMART_WINDOW_DISMISS_NEW_APP"

    const val EXTRA_PACKAGE = "com.maknoon.mizan.extra.SMART_WINDOW_PACKAGE"
}
