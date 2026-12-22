package com.maknoon.mizan.core.domain.saver

/**
 * The smart window (docs/16 §2, step 8.1): what Mizan says when a blocked app is opened.
 *
 * Until now a blocked app simply lost the network. The operator saw an app that "does not work"
 * with no reason on screen and no way to allow it without walking back to the Guard tab. This file
 * holds the whole decision — who is in front, whether that app deserves a question, and how long an
 * admission lasts — as pure functions, because none of it needs a device to be wrong.
 *
 * Three rules shape the model:
 *
 * - **An admission is time, not a mode.** "This session" is a deadline that is pushed forward for
 *   as long as the app stays in front, so leaving the app and locking the phone both end it through
 *   the same mechanism, and the 15-second grace the spec asks for is the deadline itself.
 * - **Nothing here is persisted.** A session ends when the process does, which is what "session"
 *   means. Only a permanent admission writes to the active list.
 * - **Silence is the default.** An app the operator allowed, an app they asked to keep blocked, and
 *   every surface that is not a managed app produce no question at all.
 */

/** How long an admission survives after the app stops being in front (docs/16 §2). */
const val SESSION_GRACE_MILLIS = 15_000L

/** Polling cadence while the screen is on. Two seconds is the spec's own budget. */
const val SMART_WINDOW_POLL_MILLIS = 2_000L

/** The temporary durations the operator may pick, in minutes. */
val TEMPORARY_DURATIONS_MINUTES: List<Int> = listOf(5, 15, 30)

/** The duration the notification's single "temporary" action uses until the operator says otherwise. */
const val DEFAULT_TEMPORARY_MINUTES: Int = 15

/** An unknown stored duration falls back to the default instead of producing a grant of 0 minutes. */
fun normalizedTemporaryMinutes(minutes: Int): Int =
    if (minutes in TEMPORARY_DURATIONS_MINUTES) minutes else DEFAULT_TEMPORARY_MINUTES

/**
 * One foreground change, reduced to what the guard needs.
 *
 * `UsageStatsManager` reports dozens of event types; the only one that matters here is
 * "an activity of this package came to the front". Keeping the domain type this narrow is what
 * lets the whole foreground rule be tested on a JVM.
 */
data class ForegroundEvent(val packageName: String, val atMillis: Long)

/**
 * The package now in front, given what was known before and the events since.
 *
 * The previous answer is returned when the window held no resume event, and that is the normal
 * case: polling every two seconds means most windows contain nothing, because the app that is in
 * front has been there for minutes. Treating an empty window as "nothing is in front" would make
 * every second poll look like the operator had left.
 */
fun nextForeground(previous: String?, events: List<ForegroundEvent>): String? =
    events.filter { it.packageName.isNotBlank() }
        .maxByOrNull { it.atMillis }
        ?.packageName
        ?: previous

/**
 * The admissions currently in force.
 *
 * Two maps rather than one because the two kinds end differently and the screen has to say which
 * is which: a session deadline is renewed while the app is in front and lapses on its own, while a
 * temporary deadline is fixed the moment the operator picks a duration.
 */
data class SmartGrants(
    val sessionDeadlines: Map<String, Long> = emptyMap(),
    val temporaryUntil: Map<String, Long> = emptyMap(),
) {
    val isEmpty: Boolean get() = sessionDeadlines.isEmpty() && temporaryUntil.isEmpty()

    /** The packages the tunnel must admit right now, in one set. */
    fun activeAt(nowMillis: Long): Set<String> = buildSet {
        sessionDeadlines.forEach { (packageName, until) ->
            if (until > nowMillis) add(packageName)
        }
        temporaryUntil.forEach { (packageName, until) ->
            if (until > nowMillis) add(packageName)
        }
    }

    fun isActive(packageName: String, nowMillis: Long): Boolean =
        (sessionDeadlines[packageName] ?: 0L) > nowMillis ||
            (temporaryUntil[packageName] ?: 0L) > nowMillis

    /** Pushes the session deadline forward: the app is still in front, so the grace restarts. */
    fun renewed(packageName: String, nowMillis: Long): SmartGrants = copy(
        sessionDeadlines = sessionDeadlines + (packageName to nowMillis + SESSION_GRACE_MILLIS),
    )

    fun withTemporary(packageName: String, untilMillis: Long): SmartGrants = copy(
        temporaryUntil = temporaryUntil + (packageName to untilMillis),
    )

    /** Ends an admission of either kind; the app goes back to being blocked at the next rebuild. */
    fun without(packageName: String): SmartGrants = copy(
        sessionDeadlines = sessionDeadlines - packageName,
        temporaryUntil = temporaryUntil - packageName,
    )

    /**
     * Drops what has expired.
     *
     * Called on every poll so the set the tunnel is built from shrinks on its own. Without it an
     * expired deadline would linger as a dead entry and `activeAt` would keep filtering it, which
     * works but leaves the holder claiming an admission the operator no longer has.
     */
    fun pruned(nowMillis: Long): SmartGrants = copy(
        sessionDeadlines = sessionDeadlines.filterValues { it > nowMillis },
        temporaryUntil = temporaryUntil.filterValues { it > nowMillis },
    )
}

/**
 * The list the tunnel should enforce, with the live admissions folded in.
 *
 * The alternative — a second parameter threaded through `managedBlockedPackages` and
 * `planVpnTunnel` — would put the smart window's state into the firewall's arithmetic. Widening the
 * allow set here keeps that arithmetic exactly as 1.2.0 left it.
 */
fun withGrants(list: FirewallList, grants: SmartGrants, nowMillis: Long): FirewallList {
    val admitted = grants.activeAt(nowMillis)
    if (admitted.isEmpty()) return list
    return list.copy(packages = list.packages + admitted)
}

/** The app to ask about, already resolved to a package name. */
data class SmartWindowOffer(val packageName: String)

/**
 * Whether the app now in front deserves a question.
 *
 * [managedPackages] is what the operator can act on — installed apps holding the internet
 * permission, with the framework UIDs already dropped. [systemPackages] carries the surfaces that
 * hold that permission without being apps the operator chose to block: the home screen (One UI
 * Home declares INTERNET on Samsung and was asked about every time the operator pressed home),
 * the enabled keyboards, and SystemUI. None of them is a client of the firewall; they are the
 * surfaces the operator stands on while deciding.
 *
 * Mizan itself is excluded explicitly because it can never be its own client.
 */
fun smartWindowOffer(
    foreground: String?,
    managedPackages: Collection<String>,
    allowedPackages: Set<String>,
    mutedPackages: Set<String>,
    selfPackage: String,
    systemPackages: Set<String> = emptySet(),
): SmartWindowOffer? = when {
    foreground == null -> null
    foreground == selfPackage -> null
    foreground in systemPackages -> null
    foreground in allowedPackages -> null
    foreground in mutedPackages -> null
    foreground !in managedPackages -> null
    else -> SmartWindowOffer(foreground)
}

/**
 * Whether a freshly installed app earns the one question docs/16 allows.
 *
 * Three ways to earn silence, each for a different reason:
 * - **`replacing`** — an update re-fires `PACKAGE_ADDED` with the extra set. Asking every time
 *   Chrome updates would be the flood the spec forbids.
 * - **Mizan itself** — it is installed by definition and is never a managed app.
 * - **Already allowed** — an app the operator reinstalled after allowing it stays allowed, and a
 *   question would read as if the decision had been forgotten.
 */
fun shouldAskAboutNewApp(
    packageName: String?,
    replacing: Boolean,
    selfPackage: String,
    allowedPackages: Set<String>,
): Boolean {
    if (packageName.isNullOrBlank()) return false
    if (replacing) return false
    if (packageName == selfPackage) return false
    return packageName !in allowedPackages
}
