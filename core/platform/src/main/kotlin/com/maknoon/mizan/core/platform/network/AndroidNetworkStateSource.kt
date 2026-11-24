package com.maknoon.mizan.core.platform.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.maknoon.mizan.core.domain.network.NetworkSnapshot

/**
 * Reads the active connection's transport and metered flag (docs/02 §3).
 *
 * The SSID is never read: it would require location permission on Android 10+. Profiles are
 * bound to the transport plus the system's metered flag instead.
 */
class AndroidNetworkStateSource(private val context: Context) {

    fun snapshot(): NetworkSnapshot {
        val manager = context.getSystemService(ConnectivityManager::class.java)
            ?: return NetworkStates.disconnected()
        val active = manager.activeNetwork ?: return NetworkStates.disconnected()
        var capabilities = manager.getNetworkCapabilities(active)
            ?: return NetworkStates.disconnected()

        /*
         * The guard's own tunnel becomes the active network, and the platform describes it as the
         * transports it inherited plus VALIDATED. With every radio off it therefore still answered
         * "connected over Wi-Fi" — which kept the tunnel up over a connection that did not exist,
         * every blocked app retrying into it, and the screen claiming an unmetered network. The
         * network underneath is the one worth asking about; when there is none, there is no
         * connection.
         */
        val metered: Boolean
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
            val underlying = manager.allNetworks.firstOrNull { candidate ->
                val candidateCapabilities = manager.getNetworkCapabilities(candidate)
                    ?: return@firstOrNull false
                !candidateCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                    candidateCapabilities.hasCapability(
                        NetworkCapabilities.NET_CAPABILITY_INTERNET,
                    ) &&
                    (
                        candidateCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                            candidateCapabilities.hasTransport(
                                NetworkCapabilities.TRANSPORT_CELLULAR,
                            ) ||
                            candidateCapabilities.hasTransport(
                                NetworkCapabilities.TRANSPORT_ETHERNET,
                            )
                        )
            } ?: return NetworkStates.disconnected()
            capabilities = manager.getNetworkCapabilities(underlying)
                ?: return NetworkStates.disconnected()
            // isActiveNetworkMetered describes the tunnel, so read the flag off the real network.
            metered = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        } else {
            metered = manager.isActiveNetworkMetered
        }

        return NetworkStates.of(
            hasWifi = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI),
            hasCellular = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR),
            hasEthernet = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET),
            hasVpn = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN),
            systemMetered = metered,
            temporarilyUnmetered = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_TEMPORARILY_NOT_METERED),
            roaming = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING),
        )
    }
}
