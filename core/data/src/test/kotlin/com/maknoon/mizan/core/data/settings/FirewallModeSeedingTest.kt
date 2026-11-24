package com.maknoon.mizan.core.data.settings

import com.maknoon.mizan.core.domain.saver.BlockScope
import com.maknoon.mizan.core.domain.saver.FirewallMode
import com.maknoon.mizan.core.domain.saver.FirewallPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.2.0 replaced the flat list and its scope with modes. The seeding step is the only thing
 * standing between an operator who has been blocking five apps since 1.0 and an empty list.
 */
class FirewallModeSeedingTest {

    @Test
    fun `the flat list becomes the general mode`() {
        val modes = seedModes(setOf("com.a", "com.b"), BlockScope.CELLULAR)
            .associateBy { it.id }
        val general = modes.getValue(FirewallMode.GENERAL)
        assertEquals(setOf("com.a", "com.b"), general.packages)
        assertEquals(BlockScope.CELLULAR, general.scope)
        assertEquals(FirewallPolicy.BLOCK_LISTED, general.policy)
    }

    @Test
    fun `the other presets start empty`() {
        val modes = seedModes(setOf("com.a"), BlockScope.ALL).associateBy { it.id }
        assertTrue(modes.getValue(FirewallMode.SAVER).packages.isEmpty())
        assertTrue(modes.getValue(FirewallMode.PAYMENT).packages.isEmpty())
    }

    /** An allow list that arrives pre-filled would be a firewall nobody asked for. */
    @Test
    fun `the payment preset stays an empty allow list`() {
        val payment = seedModes(emptySet(), BlockScope.ALL)
            .first { it.id == FirewallMode.PAYMENT }
        assertEquals(FirewallPolicy.ALLOW_LISTED, payment.policy)
        assertTrue(payment.packages.isEmpty())
    }

    @Test
    fun `seeding is deterministic`() {
        assertEquals(
            seedModes(setOf("com.a"), BlockScope.WIFI),
            seedModes(setOf("com.a"), BlockScope.WIFI),
        )
    }
}
