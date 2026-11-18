package com.maknoon.mizan.core.domain.saver

import com.maknoon.mizan.core.domain.network.NetworkTransport
import com.maknoon.mizan.core.domain.network.ResolvedNetwork
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SaverMeteringTest {

    @Test
    fun `blocks on a connected metered network when the scope is every network`() {
        assertTrue(
            shouldBlockTraffic(
                resolved(connected = true, metered = true, transport = NetworkTransport.CELLULAR),
                scope = BlockScope.ALL,
            ),
        )
    }

    /**
     * The regression this rule exists for: a blocked app opened normally on home Wi-Fi because
     * the tunnel stood down on unmetered connections, and the firewall looked broken.
     */
    @Test
    fun `blocks on an unmetered network when the scope is every network`() {
        assertTrue(
            shouldBlockTraffic(
                resolved(connected = true, metered = false, transport = NetworkTransport.WIFI),
                scope = BlockScope.ALL,
            ),
        )
    }

    @Test
    fun `the cellular scope blocks a cellular connection`() {
        assertTrue(
            shouldBlockTraffic(
                resolved(connected = true, metered = true, transport = NetworkTransport.CELLULAR),
                scope = BlockScope.CELLULAR,
            ),
        )
    }

    @Test
    fun `the cellular scope allows wi-fi`() {
        assertFalse(
            shouldBlockTraffic(
                resolved(connected = true, metered = false, transport = NetworkTransport.WIFI),
                scope = BlockScope.CELLULAR,
            ),
        )
    }

    /**
     * Tethering a phone to Wi-Fi reports a metered Wi-Fi connection. "Block on mobile data" must
     * follow the transport, not that flag, or it would start blocking the wrong network.
     */
    @Test
    fun `the cellular scope allows a metered wi-fi connection`() {
        assertFalse(
            shouldBlockTraffic(
                resolved(connected = true, metered = true, transport = NetworkTransport.WIFI),
                scope = BlockScope.CELLULAR,
            ),
        )
    }

    @Test
    fun `the wi-fi scope blocks wi-fi even when it is unmetered`() {
        assertTrue(
            shouldBlockTraffic(
                resolved(connected = true, metered = false, transport = NetworkTransport.WIFI),
                scope = BlockScope.WIFI,
            ),
        )
    }

    @Test
    fun `the wi-fi scope allows cellular`() {
        assertFalse(
            shouldBlockTraffic(
                resolved(connected = true, metered = true, transport = NetworkTransport.CELLULAR),
                scope = BlockScope.WIFI,
            ),
        )
    }

    @Test
    fun `a scope without a transport of its own allows ethernet`() {
        assertFalse(
            shouldBlockTraffic(
                resolved(connected = true, metered = false, transport = NetworkTransport.ETHERNET),
                scope = BlockScope.CELLULAR,
            ),
        )
    }

    @Test
    fun `allows when disconnected even if the scope covers the transport`() {
        assertFalse(
            shouldBlockTraffic(
                resolved(connected = false, metered = true, transport = NetworkTransport.CELLULAR),
                scope = BlockScope.ALL,
            ),
        )
    }

    private fun resolved(
        connected: Boolean,
        metered: Boolean,
        transport: NetworkTransport,
    ) = ResolvedNetwork(
        connected = connected,
        transport = transport,
        metered = metered,
        roaming = false,
        profile = null,
    )
}
