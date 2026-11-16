package com.maknoon.mizan.core.domain.saver

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * The firewall must never take the single VPN slot from another app without saying so.
 * See docs/16 §3.
 */
class SaverAutoStartTest {

    @Test
    fun `disabled never starts even when the slot is free`() {
        assertThat(
            saverAutoStart(enabled = false, serviceRunning = false, anotherVpnActive = false),
        ).isEqualTo(SaverAutoStart.DISABLED)
    }

    @Test
    fun `disabled does not claim a vpn conflict`() {
        assertThat(
            saverAutoStart(enabled = false, serviceRunning = false, anotherVpnActive = true),
        ).isEqualTo(SaverAutoStart.DISABLED)
    }

    @Test
    fun `a running tunnel is not restarted`() {
        assertThat(
            saverAutoStart(enabled = true, serviceRunning = true, anotherVpnActive = false),
        ).isEqualTo(SaverAutoStart.RUNNING)
    }

    @Test
    fun `a running tunnel outranks the conflict flag`() {
        // Our own tunnel makes the platform report TRANSPORT_VPN too; that is not a conflict.
        assertThat(
            saverAutoStart(enabled = true, serviceRunning = true, anotherVpnActive = true),
        ).isEqualTo(SaverAutoStart.RUNNING)
    }

    @Test
    fun `another vpn blocks the automatic start`() {
        assertThat(
            saverAutoStart(enabled = true, serviceRunning = false, anotherVpnActive = true),
        ).isEqualTo(SaverAutoStart.ANOTHER_VPN)
    }

    @Test
    fun `a free slot resumes the tunnel`() {
        assertThat(
            saverAutoStart(enabled = true, serviceRunning = false, anotherVpnActive = false),
        ).isEqualTo(SaverAutoStart.START)
    }
}
