package com.maknoon.mizan.saver

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Why the firewall could not stay on; every case is shown verbatim on the Guard screen. */
enum class SaverFailure {
    CONSENT_MISSING,
    NO_APPS,
    ESTABLISH_FAILED,
    REVOKED,
}

/**
 * Why the service is on but has no tunnel.
 *
 * Metering no longer decides anything (the list is blocked on the transports its mode covers), so
 * the old "unmetered" flag had two meanings and produced a message that was simply wrong: with
 * every radio off it announced an unmetered network. The two reasons are separate states now.
 */
enum class SaverPause {
    NONE,

    /** No network at all: nothing to block, and no tunnel to keep alive. */
    NO_CONNECTION,

    /** Connected, but the active mode does not cover this transport (a cellular-only mode on Wi-Fi). */
    OUT_OF_SCOPE,
}

/**
 * What the VPN service currently knows.
 *
 * [serviceRunning] says the foreground service exists; [active] says a tunnel is established.
 * They differ while the settings are being read and [blockedCount] is the number of apps the
 * tunnel actually admits, which can be smaller than the stored list after an uninstall.
 * [pause] says the service is on but deliberately has no tunnel, and why.
 */
data class SaverState(
    val serviceRunning: Boolean = false,
    val active: Boolean = false,
    val blockedCount: Int = 0,
    val failure: SaverFailure? = null,
    val pause: SaverPause = SaverPause.NONE,
)

/**
 * The single in-process source of truth for the firewall, observed by the Guard screen and by
 * the launch resume check, so the switch and the notification cannot disagree.
 */
object SaverStateHolder {

    private val currentState = MutableStateFlow(SaverState())

    val state: StateFlow<SaverState> = currentState.asStateFlow()

    fun publish(state: SaverState) {
        currentState.value = state
    }

    /** Keeps a failure visible after the service stops itself; clears the running flags. */
    fun markServiceDestroyed() {
        currentState.update {
            it.copy(serviceRunning = false, active = false, blockedCount = 0, pause = SaverPause.NONE)
        }
    }

    /** An explicit stop starts from a clean slate, including any old failure. */
    fun markStopped() {
        currentState.value = SaverState()
    }
}
