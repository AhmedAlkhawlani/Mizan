package com.maknoon.mizan.core.domain.saver

/**
 * What a list means.
 *
 * [BLOCK_LISTED] is the everyday reading: the apps on the list are the ones cut off.
 * [ALLOW_LISTED] is the inverse: everything is cut off except the list.
 *
 * There is no third dimension. A list applies on every network — Wi-Fi and mobile data alike —
 * because that is what "block this app" means to the operator; the connection only decides
 * whether there is anything to block at all.
 */
enum class ListRule {
    BLOCK_LISTED,
    ALLOW_LISTED,
}

/**
 * One list the operator created: a name, a rule, and the apps that rule applies to.
 *
 * The operator starts with a single list called "general" and adds others as they need them —
 * "payment", "travel", "work" — naming each one and choosing its rule. Nothing here is a fixed
 * template: a list is data, and the active one is the only list being enforced.
 *
 * [name] is empty for the built-in default, whose label comes from a string resource so it
 * follows the app language.
 */
data class FirewallList(
    val id: String,
    val name: String,
    val rule: ListRule,
    val packages: Set<String>,
) {
    val isDefault: Boolean get() = id == DEFAULT_LIST_ID

    companion object {
        const val DEFAULT_LIST_ID = "general"
        const val DEFAULT_LIST_NAME = ""

        fun default(): FirewallList = FirewallList(
            id = DEFAULT_LIST_ID,
            name = DEFAULT_LIST_NAME,
            rule = ListRule.BLOCK_LISTED,
            packages = emptySet(),
        )
    }
}

/**
 * The packages the tunnel must admit for [list].
 *
 * This is the only place that decides it, and it always answers with a **block list**, never with
 * "everything except". The tunnel keeps using `addAllowedApplication`: inverting it with
 * `addDisallowedApplication` would drag framework services (`uid < 10000`) into a tunnel that
 * drops their packets, and the phone would lose its network to a firewall that was asked to
 * block a browser. Subtracting here means the kernel, telephony and the rest never enter the
 * tunnel at all.
 *
 * [managedPackages] is what the operator can act on — installed apps with internet access, as the
 * package manager reports them — so an uninstalled entry in the list is dropped rather than
 * carried. Mizan itself is always excluded: it needs the network for the sync, and it can never
 * be its own client.
 */
fun managedBlockedPackages(
    list: FirewallList,
    managedPackages: Collection<String>,
    selfPackage: String,
): Set<String> = when (list.rule) {
    ListRule.BLOCK_LISTED ->
        list.packages.filterTo(LinkedHashSet()) { it in managedPackages && it != selfPackage }

    ListRule.ALLOW_LISTED ->
        managedPackages.filterTo(LinkedHashSet()) { it != selfPackage && it !in list.packages }
}
