package com.maknoon.mizan.core.domain.network

/**
 * How the device is connected, reduced to what a profile can be bound to.
 *
 * The SSID is deliberately absent: reading it needs location permission on Android 10+, which
 * Mizan does not request. A profile therefore binds to the kind of connection, and the system's
 * own metered flag separates a home Wi-Fi (unmetered) from a phone hotspot (metered).
 */
enum class NetworkTransport { CELLULAR, WIFI, ETHERNET, VPN, OTHER }

/**
 * What the platform reports about the active connection, with no profile applied yet.
 *
 * [temporarilyUnmetered] is the user's short-lived "treat as unmetered" choice in the system's
 * data-warning dialog (API 30+), [roaming] is kept for display only: roaming is not
 * automatically metered because plans differ.
 */
data class NetworkSnapshot(
    val connected: Boolean,
    val transport: NetworkTransport,
    val systemMetered: Boolean,
    val temporarilyUnmetered: Boolean = false,
    val roaming: Boolean = false,
)

/**
 * The connection, ready for display and for the guard.
 *
 * There is no profile and no metered flag any more: a list applies on every network, so the only
 * things the app still needs are whether anything is connected, over what, and whether the
 * operator is roaming. The platform's metered flag stays in [NetworkSnapshot] because the
 * platform reports it, not because a decision depends on it.
 */
data class ResolvedNetwork(
    val connected: Boolean,
    val transport: NetworkTransport,
    val roaming: Boolean,
)

/** The one mapping left: a snapshot becomes a resolved network with nothing applied to it. */
fun NetworkSnapshot.toResolvedNetwork(): ResolvedNetwork = ResolvedNetwork(
    connected = connected,
    transport = transport,
    roaming = connected && roaming,
)
