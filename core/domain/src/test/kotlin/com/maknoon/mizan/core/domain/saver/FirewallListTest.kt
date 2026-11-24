package com.maknoon.mizan.core.domain.saver

import com.maknoon.mizan.core.domain.network.NetworkTransport
import com.maknoon.mizan.core.domain.network.ResolvedNetwork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirewallListTest {

    private val managed = listOf("com.a", "com.b", "com.c", "com.maknoon.mizan")
    private val self = "com.maknoon.mizan"

    @Test
    fun `a block list admits exactly the listed apps`() {
        assertEquals(setOf("com.a", "com.c"), managedBlockedPackages(block("com.a", "com.c"), managed, self))
    }

    @Test
    fun `a block list drops apps that are no longer installed`() {
        assertEquals(setOf("com.a"), managedBlockedPackages(block("com.a", "com.gone"), managed, self))
    }

    /** The whole point of the rule: the tunnel still gets an allow list, never a deny list. */
    @Test
    fun `an allow list admits everything except the allowed apps`() {
        assertEquals(setOf("com.b", "com.c"), managedBlockedPackages(allow("com.a"), managed, self))
    }

    @Test
    fun `an empty allow list blocks every managed app but Mizan`() {
        val blocked = managedBlockedPackages(allow(), managed, self)
        assertEquals(setOf("com.a", "com.b", "com.c"), blocked)
        assertFalse(self in blocked)
    }

    /** Naming Mizan in its own allow list must not tunnel it: the sync would lose the network. */
    @Test
    fun `Mizan is never admitted to its own tunnel`() {
        val blocked = managedBlockedPackages(allow(self), managed, self)
        assertFalse(self in blocked)
        assertEquals(setOf("com.a", "com.b", "com.c"), blocked)
    }

    @Test
    fun `an allowed app that is not installed changes nothing`() {
        assertEquals(setOf("com.a", "com.b", "com.c"), managedBlockedPackages(allow("com.gone"), managed, self))
    }

    @Test
    fun `the default list blocks what it is given and is the only one marked default`() {
        val default = FirewallList.default()
        assertEquals(ListRule.BLOCK_LISTED, default.rule)
        assertTrue(default.isDefault)
        assertFalse(default.copy(id = "list-1").isDefault)
    }

    /** A list applies on every network; only having no connection stops it. */
    @Test
    fun `a tunnel is only skipped when nothing is connected`() {
        assertTrue(shouldBlockTraffic(network(connected = true)))
        assertFalse(shouldBlockTraffic(network(connected = false)))
    }

    private fun block(vararg packages: String) = FirewallList(
        id = "l", name = "n", rule = ListRule.BLOCK_LISTED, packages = packages.toSet(),
    )

    private fun allow(vararg packages: String) = FirewallList(
        id = "l", name = "n", rule = ListRule.ALLOW_LISTED, packages = packages.toSet(),
    )

    private fun network(connected: Boolean) = ResolvedNetwork(
        connected = connected,
        transport = NetworkTransport.WIFI,
        metered = false,
        roaming = false,
        profile = null,
    )
}
