package com.maknoon.mizan.core.domain.saver

/**
 * What the app should do with the firewall when it is opened.
 *
 * Android allows exactly one VPN at a time, and establishing ours revokes anybody else's. Resuming
 * the tunnel automatically therefore has to be a decision, not a reflex: a firewall that silently
 * evicts the VPN the operator was using looks like it broke their connection, and that is the kind
 * of behaviour that gets an app uninstalled.
 */
enum class SaverAutoStart {
    /** Protection is not requested; nothing to resume. */
    DISABLED,

    /** The tunnel is already up. */
    RUNNING,

    /** Another VPN owns the only slot. Do not start, and do not pretend we did. */
    ANOTHER_VPN,

    /** No conflict: resume the tunnel. */
    START,
}

/**
 * Pure decision for resuming the firewall, so the rule can be tested without a device.
 *
 * [anotherVpnActive] must only be sampled while our own service is not running; otherwise it would
 * report our own tunnel.
 */
fun saverAutoStart(
    enabled: Boolean,
    serviceRunning: Boolean,
    anotherVpnActive: Boolean,
): SaverAutoStart = when {
    !enabled -> SaverAutoStart.DISABLED
    serviceRunning -> SaverAutoStart.RUNNING
    anotherVpnActive -> SaverAutoStart.ANOTHER_VPN
    else -> SaverAutoStart.START
}
