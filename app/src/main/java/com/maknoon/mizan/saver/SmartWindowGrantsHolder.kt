package com.maknoon.mizan.saver

import com.maknoon.mizan.core.domain.saver.SmartGrants
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * The live admissions, in memory only.
 *
 * Nothing here is written to disk, and that is the design rather than an omission: "this session"
 * and "fifteen minutes" are promises about the running guard, and a promise that survives a reboot
 * is a permanent rule the operator never agreed to. A permanent admission is a different thing
 * entirely and goes through `MizanSettings.setBlockedPackages`, where the operator can see it and
 * take it back.
 *
 * The tunnel reads [grants] while it builds its allow list, so the two can never disagree about who
 * is admitted. The Guard screen reads the same flow, which is why an admission made from a
 * notification appears on the screen without any extra plumbing.
 */
object SmartWindowGrantsHolder {

    private val currentGrants = MutableStateFlow(SmartGrants())
    private val currentMuted = MutableStateFlow<Set<String>>(emptySet())

    val grants: StateFlow<SmartGrants> = currentGrants.asStateFlow()

    /**
     * The admissions as a screen should show them: package to deadline, or to null for a session.
     *
     * A separate projection because [grants] changes every two seconds while a session is being
     * renewed, and a screen that re-ranked 270 apps on that cadence would be the most expensive
     * thing in the app. Dropping the session deadline makes a renewal a no-op here, so the Guard
     * screen recomposes when an admission starts or ends and never in between.
     */
    val visibleAdmissions: Flow<Map<String, Long?>> = currentGrants
        .map { grants ->
            buildMap {
                grants.sessionDeadlines.keys.forEach { packageName -> put(packageName, null) }
                grants.temporaryUntil.forEach { (packageName, until) -> put(packageName, until) }
            }
        }
        .distinctUntilChanged()

    /** Apps the operator asked to keep blocked for this visit; cleared when they leave the app. */
    val muted: StateFlow<Set<String>> = currentMuted.asStateFlow()

    /**
     * Pushes a session deadline forward.
     *
     * Called on every poll for an app that already holds a session, which is what turns the fifteen
     * second grace into "until the operator leaves": the deadline only stops moving once the app
     * stops being in front.
     */
    fun renew(packageName: String, nowMillis: Long) {
        currentGrants.update { it.renewed(packageName, nowMillis) }
    }

    fun grantTemporary(packageName: String, untilMillis: Long) {
        currentGrants.update { it.withTemporary(packageName, untilMillis) }
    }

    fun end(packageName: String) {
        currentGrants.update { it.without(packageName) }
    }

    /** Drops expired deadlines; returns true when something actually went away. */
    fun prune(nowMillis: Long): Boolean {
        val before = currentGrants.value
        val after = before.pruned(nowMillis)
        if (after == before) return false
        currentGrants.value = after
        return true
    }

    fun clearSessions(): Boolean {
        val before = currentGrants.value
        if (before.sessionDeadlines.isEmpty()) return false
        currentGrants.value = before.copy(sessionDeadlines = emptyMap())
        return true
    }

    fun mute(packageName: String) {
        currentMuted.update { it + packageName }
    }

    fun unmute(packageName: String) {
        currentMuted.update { it - packageName }
    }

    /** A stopped or revoked guard leaves no admissions behind. */
    fun reset() {
        currentGrants.value = SmartGrants()
        currentMuted.value = emptySet()
    }
}
