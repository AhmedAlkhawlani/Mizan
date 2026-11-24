package com.maknoon.mizan.core.domain.saver

/**
 * What a mode does with its list.
 *
 * [BLOCK_LISTED] is the everyday reading: the apps on the list are the ones cut off.
 * [ALLOW_LISTED] is "payment mode": everything is cut off except the list.
 */
enum class FirewallPolicy {
    BLOCK_LISTED,
    ALLOW_LISTED,
}

/**
 * One firewall mode: a name, the transports it covers, the list it carries, and what that list
 * means (docs/16 §5).
 *
 * The scope belongs to the mode, not to each app and not to a control on the screen: "saver" is
 * the cellular-only mode, "general" is every network, and the operator picks between them instead
 * of answering a scope question every time they open the screen.
 *
 * [name] is null for the three presets, whose labels come from string resources so they follow
 * the app language; a mode the operator names later carries its own text.
 */
data class FirewallMode(
    val id: String,
    val name: String?,
    val scope: BlockScope,
    val policy: FirewallPolicy,
    val packages: Set<String>,
) {
    companion object {
        const val GENERAL = "general"
        const val SAVER = "saver"
        const val PAYMENT = "payment"

        /** The modes a fresh install starts with; the list is empty until the operator fills it. */
        fun presets(): List<FirewallMode> = listOf(
            FirewallMode(GENERAL, null, BlockScope.ALL, FirewallPolicy.BLOCK_LISTED, emptySet()),
            FirewallMode(SAVER, null, BlockScope.CELLULAR, FirewallPolicy.BLOCK_LISTED, emptySet()),
            FirewallMode(PAYMENT, null, BlockScope.ALL, FirewallPolicy.ALLOW_LISTED, emptySet()),
        )

        fun defaultMode(): FirewallMode = presets().first()
    }
}

/**
 * The packages the tunnel must admit for [mode].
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
    mode: FirewallMode,
    managedPackages: Collection<String>,
    selfPackage: String,
): Set<String> = when (mode.policy) {
    FirewallPolicy.BLOCK_LISTED ->
        mode.packages.filterTo(LinkedHashSet()) { it in managedPackages && it != selfPackage }

    FirewallPolicy.ALLOW_LISTED ->
        managedPackages.filterTo(LinkedHashSet()) { it != selfPackage && it !in mode.packages }
}
