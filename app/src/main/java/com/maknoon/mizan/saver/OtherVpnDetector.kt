package com.maknoon.mizan.saver

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * Answers one question: is some VPN currently carrying the default traffic?
 *
 * The platform exposes no "who owns the VPN" API, and only one VPN can be established at a time.
 * That is enough for the decision this app needs: when our own service is not running, a VPN
 * transport means somebody else owns the slot, and starting ours would revoke theirs.
 *
 * Callers must therefore sample it only while [SaverStateHolder] reports no running service;
 * otherwise the answer describes our own tunnel.
 */
object OtherVpnDetector {

    fun isActive(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }
}
