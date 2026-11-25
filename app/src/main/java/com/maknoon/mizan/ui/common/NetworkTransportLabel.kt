package com.maknoon.mizan.ui.common

import androidx.annotation.StringRes
import com.maknoon.mizan.R
import com.maknoon.mizan.core.domain.network.NetworkTransport

/**
 * The name of a transport, for any screen that describes the connection.
 *
 * Shared rather than duplicated: the guard and the dashboard used to label the same five values
 * in two places, and only one of them was corrected when the guard stopped caring about metering.
 */
@StringRes
internal fun NetworkTransport.labelRes(): Int = when (this) {
    NetworkTransport.WIFI -> R.string.saver_transport_wifi
    NetworkTransport.CELLULAR -> R.string.saver_transport_cellular
    NetworkTransport.ETHERNET -> R.string.saver_transport_ethernet
    NetworkTransport.VPN -> R.string.saver_transport_vpn
    NetworkTransport.OTHER -> R.string.saver_transport_other
}
