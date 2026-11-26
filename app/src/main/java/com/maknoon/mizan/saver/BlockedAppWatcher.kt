package com.maknoon.mizan.saver

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.maknoon.mizan.core.domain.saver.ForegroundEvent
import com.maknoon.mizan.core.domain.saver.SMART_WINDOW_POLL_MILLIS
import com.maknoon.mizan.core.domain.saver.nextForeground
import com.maknoon.mizan.core.domain.saver.smartWindowOffer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Watches which app is in front and asks the controller about it (docs/16 §2, 8.1).
 *
 * Three constraints shape the whole class:
 *
 * - **No `AccessibilityService`.** `UsageStatsManager.queryEvents` is the only permitted source,
 *   and it needs the Usage access the app already holds for per-app accounting.
 * - **Only while the screen is on.** Polling a dark screen would cost battery for a question
 *   nobody can see, so the loop is created by `ACTION_SCREEN_ON` and destroyed by
 *   `ACTION_SCREEN_OFF` rather than running and skipping.
 * - **Only while a tunnel exists.** The service starts this after a successful establish and stops
 *   it when the tunnel closes, because an app that is not being blocked has nothing to be asked
 *   about.
 *
 * The policy — who is allowed and who is managed — is handed over by the service after every
 * rebuild instead of being re-read here: enumerating 270 packages every two seconds would be the
 * most expensive thing the guard does.
 */
class BlockedAppWatcher(
    private val context: Context,
    private val scope: CoroutineScope,
    private val controller: SmartWindowController,
) {

    private val usageStats: UsageStatsManager? =
        context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager

    private val powerManager: PowerManager? =
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    @Volatile
    private var allowedPackages: Set<String> = emptySet()

    @Volatile
    private var managedPackages: Set<String> = emptySet()

    /** Home-screen packages: managed apps that must never be asked about (see the domain function). */
    @Volatile
    private var systemPackages: Set<String> = emptySet()

    /** The app last seen in front; kept across empty polling windows. */
    private var foreground: String? = null

    private var loopJob: Job? = null
    private var registered = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(receiverContext: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON -> startLoop(freshScreen = true)
                Intent.ACTION_SCREEN_OFF -> {
                    stopLoop()
                    // The app is no longer visible, so a session admission has nothing left to
                    // be about. Ending it here is what makes "this session" mean the screen.
                    controller.onScreenOff()
                }
            }
        }
    }

    /** What the tunnel currently admits and what the operator can act on, straight from the service. */
    fun updatePolicy(
        allowed: Set<String>,
        managed: Collection<String>,
        system: Set<String> = emptySet(),
    ) {
        allowedPackages = allowed
        managedPackages = managed.toSet()
        systemPackages = system
    }

    fun start() {
        // A rebuild means the card on screen describes a firewall that no longer exists. Leaving it
        // there stranded it over whatever app came next — seen on the device when a grant rebuilt
        // the tunnel while the card was up and the operator moved on to another app.
        controller.dismissPrompt()
        if (registered) return
        registered = true
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(
            context,
            screenReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        // A tunnel is usually established while the phone is in use, so the first poll should not
        // wait for the next screen-on event.
        if (powerManager?.isInteractive == true) startLoop(freshScreen = true)
    }

    fun stop() {
        if (registered) {
            registered = false
            runCatching { context.unregisterReceiver(screenReceiver) }
        }
        stopLoop()
        foreground = null
    }

    private fun startLoop(freshScreen: Boolean) {
        loopJob?.cancel()
        loopJob = scope.launch {
            // A fresh screen means the operator may already be inside a blocked app, so the first
            // window looks back far enough to see the resume that brought them there.
            var lastQuery = System.currentTimeMillis() -
                if (freshScreen) SCREEN_ON_LOOKBACK_MILLIS else 0L
            var ticks = 0
            while (isActive) {
                val now = System.currentTimeMillis()
                val events = query(lastQuery, now)
                lastQuery = now
                handle(events, now)
                ticks++
                // The first few windows are short: the acceptance criterion is a card within a
                // second and a half, and a two second cadence can miss that by itself.
                delay(if (ticks <= BURST_TICKS) BURST_INTERVAL_MILLIS else SMART_WINDOW_POLL_MILLIS)
            }
        }
    }

    private fun stopLoop() {
        loopJob?.cancel()
        loopJob = null
    }

    private fun handle(events: List<ForegroundEvent>, nowMillis: Long) {
        val previous = foreground
        val next = nextForeground(previous, events)
        if (next != previous) {
            foreground = next
            previous?.let { controller.onForegroundLeft(it) }
        }
        val current = next ?: return

        // Only a session that already exists is renewed: creating one for every app the operator
        // merely opened would fill the Guard screen with admissions nobody asked for.
        if (SmartWindowGrantsHolder.grants.value.sessionDeadlines.containsKey(current)) {
            SmartWindowGrantsHolder.renew(current, nowMillis)
        }
        if (SmartWindowGrantsHolder.prune(nowMillis)) controller.onGrantsExpired()

        // The live admissions are unioned in because the tunnel rebuild they triggered may not
        // have reached `updatePolicy` yet; without this the same app would be asked about twice.
        val offer = smartWindowOffer(
            foreground = current,
            managedPackages = managedPackages,
            allowedPackages = allowedPackages + SmartWindowGrantsHolder.grants.value.activeAt(nowMillis),
            mutedPackages = SmartWindowGrantsHolder.muted.value,
            selfPackage = context.packageName,
            systemPackages = systemPackages,
        )
        if (offer != null) controller.offer(offer.packageName)
    }

    /**
     * The resume events in one window.
     *
     * `ACTIVITY_RESUMED` is the API 29 name for the event that has always been reported as type 1,
     * so the constant is safe on the API 26 floor. A revoked Usage access throws or returns
     * nothing depending on the OEM; both mean "no foreground information", never a crash.
     */
    private fun query(fromMillis: Long, toMillis: Long): List<ForegroundEvent> {
        val manager = usageStats ?: return emptyList()
        if (toMillis <= fromMillis) return emptyList()
        val events = runCatching { manager.queryEvents(fromMillis, toMillis) }.getOrNull()
            ?: return emptyList()
        val event = UsageEvents.Event()
        return buildList {
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                    add(ForegroundEvent(event.packageName.orEmpty(), event.timeStamp))
                }
            }
        }
    }

    private companion object {
        /** Long enough to catch the launch that happened just before the screen came on. */
        const val SCREEN_ON_LOOKBACK_MILLIS = 10_000L

        const val BURST_INTERVAL_MILLIS = 500L
        const val BURST_TICKS = 6
    }
}
