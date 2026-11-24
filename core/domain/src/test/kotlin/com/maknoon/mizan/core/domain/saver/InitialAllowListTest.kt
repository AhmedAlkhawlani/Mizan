package com.maknoon.mizan.core.domain.saver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InitialAllowListTest {

    private val managed = listOf("com.browser", "com.chat", "com.game", "com.maps")
    private val essentials = listOf("com.browser", "com.dialer", "com.sms")

    /** The 1.x list was a block list; the upgrade must invert it, not copy it. */
    @Test
    fun `an upgrade allows everything the old list did not block`() {
        val allowed = initialAllowList(setOf("com.game", "com.maps"), managed, essentials)
        assertEquals(setOf("com.browser", "com.chat"), allowed)
    }

    @Test
    fun `an upgrade that blocked nothing allows everything`() {
        val allowed = initialAllowList(setOf("com.gone"), managed, essentials)
        assertEquals(managed.toSet(), allowed)
    }

    @Test
    fun `an upgrade that blocked everything allows nothing`() {
        val allowed = initialAllowList(managed.toSet(), managed, essentials)
        assertTrue(allowed.isEmpty())
    }

    @Test
    fun `a fresh install allows the essentials it can actually enforce`() {
        val allowed = initialAllowList(emptySet(), managed, essentials)
        // The dialer and the SMS app have no internet permission here, so they are not managed.
        assertEquals(setOf("com.browser"), allowed)
    }

    @Test
    fun `an essential that is not installed is not stored`() {
        val allowed = initialAllowList(emptySet(), listOf("com.chat"), essentials)
        assertTrue(allowed.isEmpty())
    }
}
