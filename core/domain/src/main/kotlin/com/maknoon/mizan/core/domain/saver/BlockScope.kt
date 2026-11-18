package com.maknoon.mizan.core.domain.saver

import com.maknoon.mizan.core.domain.network.NetworkTransport

/**
 * Which connections a blocklist applies to.
 *
 * One scope belongs to the whole list, not to each app (docs/16 §5): the operator builds a list
 * of apps and says where that list is blocked. Two switches per app were considered and dropped —
 * 270 apps times two decisions is 540 decisions, and the question they answer is the same one.
 *
 * [CELLULAR] is the transport, not the platform's metered flag: tethering a phone to a Wi-Fi
 * network reports a metered Wi-Fi, and "block on mobile data" must not silently start blocking
 * there.
 */
enum class BlockScope {
    ALL,
    CELLULAR,
    WIFI,
    ;

    /** Whether a connection over [transport] falls inside this scope. */
    fun covers(transport: NetworkTransport): Boolean = when (this) {
        ALL -> true
        CELLULAR -> transport == NetworkTransport.CELLULAR
        WIFI -> transport == NetworkTransport.WIFI
    }
}
