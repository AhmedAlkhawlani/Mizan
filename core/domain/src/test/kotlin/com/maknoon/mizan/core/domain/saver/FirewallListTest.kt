package com.maknoon.mizan.core.domain.saver

import com.maknoon.mizan.core.domain.network.NetworkTransport
import com.maknoon.mizan.core.domain.network.ResolvedNetwork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every list is an allow list: what the operator adds is allowed, everything else is blocked.
 * The tunnel still receives a block list, which is what keeps framework services out of it.
 */
class FirewallListTest {

    private val managed = listOf("com.a", "com.b", "com.c", "com.maknoon.mizan")
    private val self = "com.maknoon.mizan"

    @Test
    fun `an empty allow list blocks every managed app`() {
        assertEquals(setOf("com.a", "com.b", "com.c"), managedBlockedPackages(allow(), managed, self))
    }

    @Test
    fun `the allowed apps are the only ones admitted`() {
        assertEquals(setOf("com.b", "com.c"), managedBlockedPackages(allow("com.a"), managed, self))
    }

    @Test
    fun `allowing every app leaves nothing to block`() {
        val blocked = managedBlockedPackages(allow("com.a", "com.b", "com.c"), managed, self)
        assertTrue(blocked.isEmpty())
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
    fun `the default list starts empty and is the only one marked default`() {
        val default = FirewallList.default()
        assertTrue(default.packages.isEmpty())
        assertTrue(default.isDefault)
        assertFalse(default.copy(id = "list-1").isDefault)
    }

    /** A list applies on every network; only having no connection stops it. */
    @Test
    fun `a tunnel is only skipped when nothing is connected`() {
        assertTrue(shouldBlockTraffic(network(connected = true)))
        assertFalse(shouldBlockTraffic(network(connected = false)))
    }

    private fun allow(vararg packages: String) = FirewallList(
        id = "l",
        name = "n",
        packages = packages.toSet(),
    )

    private fun network(connected: Boolean) = ResolvedNetwork(
        connected = connected,
        transport = NetworkTransport.WIFI,
        metered = false,
        roaming = false,
        profile = null,
    )
}
