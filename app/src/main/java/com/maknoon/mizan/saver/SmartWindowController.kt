package com.maknoon.mizan.saver

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import com.maknoon.mizan.R
import com.maknoon.mizan.app.AppLanguage
import com.maknoon.mizan.core.data.settings.MizanSettings
import com.maknoon.mizan.core.domain.saver.normalizedTemporaryMinutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The one place a smart-window decision becomes an effect.
 *
 * The watcher decides *when* to ask, the domain decides *whether*, and this decides *what happens*:
 * write an admission, write the active list, mute, or end. Keeping that in a single object is what
 * stops the overlay and the notification from drifting apart — both call the same methods, so the
 * four actions mean the same thing whichever surface the operator used.
 *
 * Everything here runs on the main thread except the two reads that touch the package manager and
 * DataStore. The overlay's window and the recomposer are main-thread objects, and a rebuild request
 * is cheap enough not to need a worker.
 */
class SmartWindowController private constructor(context: Context) {

    private val appContext: Context = context.applicationContext
    private val settings = MizanSettings(appContext)
    private val notifications: NotificationManager? =
        appContext.getSystemService(NotificationManager::class.java)
    private val overlay = SmartWindowOverlay(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** The app the current card is about, so a poll every two seconds cannot ask twice. */
    private var promptedFor: String? = null

    /**
     * One countdown notification per admitted app, each with its own id.
     *
     * A single shared id would make two simultaneous grants overwrite each other, and ending one
     * would take the other's timer off screen while its grant was still running.
     */
    private val temporaryIds = mutableMapOf<String, Int>()
    private var nextTemporaryId = FIRST_TEMPORARY_ID

    private val expiryJobs = mutableMapOf<String, Job>()

    fun canDrawOverlays(): Boolean = overlay.canDraw()

    fun isOverlayShowing(): Boolean = overlay.isShowing()

    /**
     * Asks about [packageName].
     *
     * The floating card is tried first and the notification is the answer to "no": a refused
     * window, a revoked permission or an OEM that will not host the view all end here, and none of
     * them is allowed to stop the question from being asked at all (docs/16 §2).
     */
    fun offer(packageName: String) {
        scope.launch {
            if (promptedFor == packageName) return@launch
            val label = withContext(Dispatchers.IO) { labelOf(packageName) } ?: return@launch
            val listName = withContext(Dispatchers.IO) { activeListLabel() }
            val minutes = withContext(Dispatchers.IO) { settings.smartWindowTemporaryMinutes.first() }
            promptedFor = packageName
            val shown = overlay.show(packageName, label) { choice ->
                onChoice(packageName, choice)
            }
            if (!shown) {
                post(
                    SmartWindowNotifications.PROMPT_NOTIFICATION_ID,
                    SmartWindowNotifications.promptNotification(
                        base = appContext,
                        packageName = packageName,
                        label = label,
                        listName = listName,
                        temporaryMinutes = minutes,
                    ),
                )
            }
        }
    }

    /** The single question a freshly installed app earns (docs/16 §2). */
    fun offerNewApp(packageName: String) {
        scope.launch {
            val label = withContext(Dispatchers.IO) { labelOf(packageName) } ?: return@launch
            val listName = withContext(Dispatchers.IO) { activeListLabel() }
            post(
                SmartWindowNotifications.NEW_APP_NOTIFICATION_ID,
                SmartWindowNotifications.newAppNotification(
                    base = appContext,
                    packageName = packageName,
                    label = label,
                    listName = listName,
                ),
            )
        }
    }

    fun dismissNewAppNotification(packageName: String) {
        notifications?.cancel(SmartWindowNotifications.NEW_APP_NOTIFICATION_ID)
    }

    /** Admits the app until it stops being in front, plus the fifteen second grace. */
    fun allowSession(packageName: String) {
        scope.launch {
            SmartWindowGrantsHolder.renew(packageName, System.currentTimeMillis())
            dismissPromptNow()
            applyGrants()
        }
    }

    fun allowTemporary(packageName: String, minutes: Int) {
        scope.launch {
            val now = System.currentTimeMillis()
            val until = now + normalizedTemporaryMinutes(minutes) * MINUTE_MILLIS
            SmartWindowGrantsHolder.grantTemporary(packageName, until)
            dismissPromptNow()
            applyGrants()
            postTemporary(packageName, until)
            scheduleExpiry(packageName, until)
        }
    }

    /** The notification's single temporary action: whatever duration the operator last chose. */
    fun allowTemporaryDefault(packageName: String) {
        scope.launch {
            val minutes = withContext(Dispatchers.IO) { settings.smartWindowTemporaryMinutes.first() }
            allowTemporary(packageName, minutes)
        }
    }

    /**
     * Writes the app into the active list.
     *
     * This is the only action that survives a reboot, and it goes through the same store the Guard
     * screen writes, so the app appears there as if the operator had flipped its switch — which is
     * exactly what happened.
     */
    fun allowPermanent(packageName: String) {
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    val current = settings.blockedPackages.first()
                    if (packageName !in current) {
                        settings.setBlockedPackages(current + packageName)
                    }
                }
            }
            // The list now carries it, so the in-memory admission would be a second copy that
            // outlives its reason and keeps a stale row on the Guard screen.
            SmartWindowGrantsHolder.end(packageName)
            dismissPromptNow()
            cancelTemporary(packageName)
            dismissNewAppNotification(packageName)
            applyGrants()
        }
    }

    fun keepBlocked(packageName: String) {
        scope.launch {
            SmartWindowGrantsHolder.mute(packageName)
            dismissPromptNow()
        }
    }

    /**
     * Ends an admission of either kind, now.
     *
     * Named for the admission rather than for the timer because the Guard screen ends sessions the
     * same way, and one method for both is what keeps the card and the countdown honest about the
     * same state.
     */
    fun endAdmission(packageName: String) {
        scope.launch {
            SmartWindowGrantsHolder.end(packageName)
            cancelTemporary(packageName)
            applyGrants()
        }
    }

    /**
     * The app is no longer in front.
     *
     * Muting is a per-visit promise: coming back to an app the operator silenced deserves a fresh
     * question, otherwise one "keep blocked" would quietly answer for the rest of the session.
     */
    fun onForegroundLeft(packageName: String) {
        SmartWindowGrantsHolder.unmute(packageName)
        scope.launch {
            if (promptedFor == packageName) dismissPromptNow()
        }
    }

    /**
     * The screen went dark.
     *
     * A session admission is a promise made about something on screen, so it ends with the screen
     * rather than waiting for the fifteen second grace. Locking the phone is covered by the same
     * event, which is the closest signal the platform offers without a keyguard listener.
     */
    fun onScreenOff() {
        scope.launch {
            val ended = SmartWindowGrantsHolder.clearSessions()
            dismissPromptNow()
            if (ended) applyGrants()
        }
    }

    /** A deadline passed while polling; the tunnel has to stop admitting the app. */
    fun onGrantsExpired() {
        scope.launch { applyGrants() }
    }

    /** Called when the tunnel goes away: no admission may outlive the guard that honoured it. */
    fun onServiceStopped() {
        scope.launch {
            overlay.dismiss()
            notifications?.cancel(SmartWindowNotifications.PROMPT_NOTIFICATION_ID)
            temporaryIds.keys.toList().forEach { cancelTemporary(it) }
            expiryJobs.values.forEach { it.cancel() }
            expiryJobs.clear()
            promptedFor = null
            SmartWindowGrantsHolder.reset()
        }
    }

    private fun onChoice(packageName: String, choice: SmartWindowChoice) {
        when (choice) {
            SmartWindowChoice.Session -> allowSession(packageName)
            is SmartWindowChoice.Temporary -> allowTemporary(packageName, choice.minutes)
            SmartWindowChoice.Permanent -> allowPermanent(packageName)
            SmartWindowChoice.KeepBlocked -> keepBlocked(packageName)
        }
    }

    /**
     * Takes the card and its notification away.
     *
     * Public because the watcher calls it when the tunnel is rebuilt: a card that outlived the
     * firewall it described stayed on screen over the next app the operator opened. It hops to the
     * main thread because the window manager refuses to remove a view from anywhere else, and the
     * watcher runs on the service's IO scope.
     */
    fun dismissPrompt() {
        scope.launch { dismissPromptNow() }
    }

    private fun dismissPromptNow() {
        overlay.dismiss()
        promptedFor = null
        notifications?.cancel(SmartWindowNotifications.PROMPT_NOTIFICATION_ID)
    }

    /**
     * The tunnel is told to rebuild, because an allow list cannot be edited in place.
     *
     * [SaverControl.refresh] only reaches a service that is already running: an admission made
     * while the guard is off would be a promise nobody is keeping, and starting the tunnel from a
     * notification action would be the silent takeover 1.0.6 removed.
     */
    private fun applyGrants() {
        SaverControl.refresh(appContext)
        reconcileTemporary()
    }

    private fun reconcileTemporary() {
        val now = System.currentTimeMillis()
        val live = SmartWindowGrantsHolder.grants.value.temporaryUntil
            .filterValues { it > now }
            .keys
        (temporaryIds.keys - live).toList().forEach { cancelTemporary(it) }
    }

    private fun postTemporary(packageName: String, untilMillis: Long) {
        val label = labelOf(packageName) ?: packageName
        val id = temporaryIds.getOrPut(packageName) { nextTemporaryId++ }
        notifications?.notify(
            id,
            SmartWindowNotifications.temporaryNotification(
                base = appContext,
                packageName = packageName,
                label = label,
                untilMillis = untilMillis,
            ),
        )
    }

    private fun cancelTemporary(packageName: String) {
        expiryJobs.remove(packageName)?.cancel()
        val id = temporaryIds.remove(packageName) ?: return
        notifications?.cancel(id)
    }

    /**
     * Ends the grant at its deadline even with the screen off.
     *
     * The polling loop only runs while the display is on (docs/16 §2), so a thirty minute admission
     * granted at 09:00 would otherwise keep admitting the app until the operator next woke the
     * phone. One delayed job per grant is cheaper than a timer that never sleeps.
     */
    private fun scheduleExpiry(packageName: String, untilMillis: Long) {
        expiryJobs.remove(packageName)?.cancel()
        expiryJobs[packageName] = scope.launch {
            delay((untilMillis - System.currentTimeMillis()).coerceAtLeast(0L) + EXPIRY_SLACK_MILLIS)
            val until = SmartWindowGrantsHolder.grants.value.temporaryUntil[packageName]
            if (until != null && until <= System.currentTimeMillis()) {
                SmartWindowGrantsHolder.end(packageName)
                cancelTemporary(packageName)
                applyGrants()
            }
            expiryJobs.remove(packageName)
        }
    }

    private fun post(id: Int, notification: Notification) {
        // Without POST_NOTIFICATIONS the platform drops this silently, which is the honest
        // outcome: the operator refused the surface, and the firewall keeps working without it.
        notifications?.notify(id, notification)
    }

    private fun labelOf(packageName: String): String? = runCatching {
        val manager = appContext.packageManager
        manager.getApplicationLabel(manager.getApplicationInfo(packageName, 0))
            .toString()
            .ifBlank { packageName }
    }.getOrNull()

    private suspend fun activeListLabel(): String {
        val list = settings.activeFirewallList.first()
        if (!list.isDefault) return list.name
        return AppLanguage.localized(appContext).getString(R.string.list_default_name)
    }

    companion object {
        private const val MINUTE_MILLIS = 60_000L

        /** A few milliseconds past the deadline, so a rounding error cannot leave a grant alive. */
        private const val EXPIRY_SLACK_MILLIS = 250L

        /** Countdown ids start clear of the fixed ones (1002–1005) the other notifications use. */
        private const val FIRST_TEMPORARY_ID = 1100

        @Volatile
        private var instance: SmartWindowController? = null

        fun get(context: Context): SmartWindowController =
            instance ?: synchronized(this) {
                instance ?: SmartWindowController(context).also { instance = it }
            }
    }
}
