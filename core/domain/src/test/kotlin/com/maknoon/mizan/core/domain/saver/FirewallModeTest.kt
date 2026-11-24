package com.maknoon.mizan.core.domain.saver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FirewallModeTest {

    private val managed = listOf("com.a", "com.b", "com.c", "com.maknoon.mizan")
    private val self = "com.maknoon.mizan"

    @Test
    fun `a block list admits exactly the listed apps`() {
        val blocked = managedBlockedPackages(blockMode("com.a", "com.c"), managed, self)
        assertEquals(setOf("com.a", "com.c"), blocked)
    }

    @Test
    fun `a block list drops apps that are no longer installed`() {
        val blocked = managedBlockedPackages(blockMode("com.a", "com.gone"), managed, self)
        assertEquals(setOf("com.a"), blocked)
    }

    /** The whole point of the mode: the tunnel still gets an allow list, never a deny list. */
    @Test
    fun `an allow list admits everything except the allowed apps`() {
        val blocked = managedBlockedPackages(allowMode("com.a"), managed, self)
        assertEquals(setOf("com.b", "com.c"), blocked)
    }

    @Test
    fun `an empty allow list blocks every managed app but Mizan`() {
        val blocked = managedBlockedPackages(allowMode(), managed, self)
        assertEquals(setOf("com.a", "com.b", "com.c"), blocked)
        assertFalse(self in blocked)
    }

    /** Naming Mizan in its own allow list must not tunnel it: the sync would lose the network. */
    @Test
    fun `Mizan is never admitted to its own tunnel`() {
        val blocked = managedBlockedPackages(allowMode(self), managed, self)
        assertFalse(self in blocked)
        assertEquals(setOf("com.a", "com.b", "com.c"), blocked)
    }

    @Test
    fun `an allowed app that is not installed changes nothing`() {
        val blocked = managedBlockedPackages(allowMode("com.gone"), managed, self)
        assertEquals(setOf("com.a", "com.b", "com.c"), blocked)
    }

    @Test
    fun `the presets carry the scope their name promises`() {
        val presets = FirewallMode.presets().associateBy { it.id }
        assertEquals(BlockScope.ALL, presets.getValue(FirewallMode.GENERAL).scope)
        assertEquals(BlockScope.CELLULAR, presets.getValue(FirewallMode.SAVER).scope)
        assertEquals(FirewallPolicy.ALLOW_LISTED, presets.getValue(FirewallMode.PAYMENT).policy)
        assertEquals(BlockScope.ALL, presets.getValue(FirewallMode.PAYMENT).scope)
    }

    private fun blockMode(vararg packages: String) = FirewallMode(
        id = "test",
        name = null,
        scope = BlockScope.ALL,
        policy = FirewallPolicy.BLOCK_LISTED,
        packages = packages.toSet(),
    )

    private fun allowMode(vararg packages: String) = FirewallMode(
        id = "test",
        name = null,
        scope = BlockScope.ALL,
        policy = FirewallPolicy.ALLOW_LISTED,
        packages = packages.toSet(),
    )
}
