package com.maknoon.mizan.core.domain.saver

/**
 * One list the operator created: a name and the apps allowed under it.
 *
 * Every list is an **allow list**. The operator starts with a single list called "general" and
 * adds others as they need them — "payment", "travel", "work" — and switching lists switches
 * which set of apps may reach the network. That is the whole model: no per-app scope, no
 * per-app rule, and no list that behaves the opposite way to the others.
 *
 * [name] is empty for the built-in default, whose label comes from a string resource so it
 * follows the app language.
 */
data class FirewallList(
    val id: String,
    val name: String,
    val packages: Set<String>,
) {
    val isDefault: Boolean get() = id == DEFAULT_LIST_ID

    companion object {
        const val DEFAULT_LIST_ID = "general"
        const val DEFAULT_LIST_NAME = ""

        fun default(): FirewallList = FirewallList(
            id = DEFAULT_LIST_ID,
            name = DEFAULT_LIST_NAME,
            packages = emptySet(),
        )
    }
}

/**
 * The packages the tunnel must admit for [list]: everything except what the list allows.
 *
 * This is the only place that decides it, and it always answers with a **block list**, never with
 * "everything except". The tunnel keeps using `addAllowedApplication`: inverting it with
 * `addDisallowedApplication` would drag framework services (`uid < 10000`) into a tunnel that
 * drops their packets, and the phone would lose its network to a firewall that was asked to
 * block a browser. Subtracting here means the kernel, telephony and the rest never enter the
 * tunnel at all.
 *
 * [managedPackages] is what the operator can act on — installed apps with internet access, as the
 * package manager reports them — so an allowed app that was uninstalled simply stops mattering.
 * Mizan itself is always excluded: it needs the network for the sync, and it can never be its own
 * client.
 */
fun managedBlockedPackages(
    list: FirewallList,
    managedPackages: Collection<String>,
    selfPackage: String,
): Set<String> =
    managedPackages.filterTo(LinkedHashSet()) { it != selfPackage && it !in list.packages }

/**
 * What the default list starts with, on an upgrade and on a fresh install.
 *
 * The two cases are opposites, which is why this cannot be a constant:
 *
 * - **Upgrade from 1.x**: the stored list was a *block* list. Carrying it across as-is would turn
 *   "block these 270 apps" into "allow these 270 apps" — the exact opposite firewall. The old
 *   intent is preserved by allowing everything it used to leave alone: managed − blocked.
 * - **Fresh install**: there is no intent to preserve, so the phone's own messaging app, dialer
 *   and browser are allowed. Only the ones that actually hold internet permission are kept: a
 *   dialer without it never enters the tunnel, so listing it would inflate the count with an app
 *   the firewall can never act on.
 */
fun initialAllowList(
    legacyBlocked: Set<String>,
    managedPackages: Collection<String>,
    essentials: Collection<String>,
): Set<String> = if (legacyBlocked.isNotEmpty()) {
    managedPackages.filterTo(LinkedHashSet()) { it !in legacyBlocked }
} else {
    essentials.filterTo(LinkedHashSet()) { it in managedPackages }
}
