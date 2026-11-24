package com.maknoon.mizan.saver

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.util.SparseArray
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.util.size
import androidx.core.net.toUri
import com.maknoon.mizan.MainActivity
import com.maknoon.mizan.R
import com.maknoon.mizan.app.AppLanguage
import com.maknoon.mizan.core.data.db.MizanDatabaseProvider
import com.maknoon.mizan.core.data.network.NetworkProfilesRepository
import com.maknoon.mizan.core.data.settings.MizanSettings
import com.maknoon.mizan.core.domain.saver.initialAllowList
import com.maknoon.mizan.core.platform.usage.AndroidDefaultApps
import com.maknoon.mizan.core.domain.network.ResolvedNetwork
import com.maknoon.mizan.core.domain.saver.BlockedTrafficSnapshot
import com.maknoon.mizan.core.domain.saver.ParsedIpPacket
import com.maknoon.mizan.core.domain.saver.count
import com.maknoon.mizan.core.domain.saver.BlockedTrafficAccumulator
import com.maknoon.mizan.core.domain.saver.FlowOwnerCache
import com.maknoon.mizan.core.domain.saver.IpPacketFields
import com.maknoon.mizan.core.domain.saver.managedBlockedPackages
import com.maknoon.mizan.core.domain.saver.parseIpPacketInto
import com.maknoon.mizan.core.domain.saver.planVpnTunnel
import com.maknoon.mizan.core.domain.saver.shouldBlockTraffic
import com.maknoon.mizan.core.domain.usage.InstalledApp
import com.maknoon.mizan.core.platform.network.AndroidNetworkStateSource
import com.maknoon.mizan.core.platform.usage.AndroidInstalledAppsSource
import java.io.FileInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * A blocking-only VPN (docs/02 §7).
 *
 * Only the selected apps are admitted to this tunnel; every packet they send is read here and
 * dropped. No upstream socket is opened and the app holds no INTERNET permission, so the tunnel
 * cannot forward traffic even by accident. Allowing no app at all would have the opposite
 * meaning — it would route the whole device — hence the two guards before
 * [VpnService.Builder.establish].
 */
class MizanVpnService : VpnService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val settings by lazy { MizanSettings(this) }

    private val notificationManager by lazy { getSystemService(NotificationManager::class.java) }

    private val connectivityManager by lazy { getSystemService(ConnectivityManager::class.java) }

    private val networkProfiles by lazy {
        NetworkProfilesRepository(MizanDatabaseProvider.networkProfileDao(this))
    }

    /**
     * Observes only the physical transports. The VPN network itself is excluded, otherwise its
     * arrival as the default network would re-enter the callback and flap the tunnel.
     */
    private val networkRequest = NetworkRequest.Builder()
        .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
        .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
        .build()

    /**
     * Re-evaluates the firewall when the network changes (6.4): losing the connection, or moving
     * to a transport the mode does not cover, releases the blocked apps; coming back re-blocks
     * them. A rebuild happens only when that decision actually flips, so a capability flutter on
     * the underlying network does not tear the tunnel down for nothing.
     */
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = onNetworkChanged()

        override fun onLost(network: Network) = onNetworkChanged()

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) =
            onNetworkChanged()
    }

    private val openIntent by lazy {
        PendingIntent.getActivity(
            this,
            OPEN_REQUEST_CODE,
            Intent(this, MainActivity::class.java).setData("mizan://saver".toUri()),
            PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private val stopIntent by lazy {
        PendingIntent.getBroadcast(
            this,
            STOP_REQUEST_CODE,
            Intent(this, SaverActionReceiver::class.java).setAction(SaverControl.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
    }

    @Volatile
    private var tunnel: ParcelFileDescriptor? = null

    private var readJob: Job? = null
    private var establishJob: Job? = null

    /** Bumped by every reload and every teardown so a slow establishment cannot win a race. */
    @Volatile
    private var generation = 0

    /** Owner lookups already spent in the current second, and when that second started. */
    @Volatile
    private var lookupWindowStart = 0L

    @Volatile
    private var lookupsLeft = 0

    private fun resetLookupBudget(now: Long) {
        lookupWindowStart = now
        lookupsLeft = OWNER_LOOKUPS_PER_SECOND
    }

    /** The last metered decision, so a network callback rebuilds only when it flips. */
    @Volatile
    private var blocking = false

    /**
     * The blocked attempts counted for this service session. It survives a selection change
     * (reload), which rebuilds the tunnel but not the counter; only a fresh service resets it.
     */
    private val trafficAccumulator = BlockedTrafficAccumulator()

    /** What the screen reads; rebuilt only on the publish tick, never per packet. */
    @Volatile
    private var trafficSnapshot = BlockedTrafficSnapshot()

    override fun onCreate() {
        super.onCreate()
        SaverNotifications.createChannel(this, notificationManager)
        SaverStateHolder.publish(SaverState(serviceRunning = true))
        trafficAccumulator.reset()
        trafficSnapshot = BlockedTrafficSnapshot()
        SaverTrafficHolder.reset()
        startForegroundNotification(
            SaverNotifications.startingNotification(this, openIntent, stopIntent),
        )
        connectivityManager.registerNetworkCallback(networkRequest, networkCallback)
        ContextCompat.registerReceiver(
            this,
            packageWatcher,
            IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply { addDataScheme("package") },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    /**
     * A freshly installed app is blocked like every other app the operator did not name — every
     * list is an allow list — so the tunnel has to be rebuilt to include it. Without this, each
     * install would be the one hole in the firewall.
     */
    private val packageWatcher = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_PACKAGE_ADDED) return
            scope.launch { reload() }
        }
    }

    /**
     * Sticky so a low-memory kill re-establishes the firewall. An explicit stop arrives as
     * [SaverControl.ACTION_STOP] so the tunnel is torn down here rather than being left to
     * [onDestroy], which the system defers while it still binds an active VpnService.
     */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == SaverControl.ACTION_STOP) {
            stopFromCommand()
            return START_NOT_STICKY
        }
        reload()
        return START_STICKY
    }

    override fun onRevoke() {
        // The user or another VPN took the tunnel away. Say so on the Guard screen and make sure
        // the launch check does not immediately try to take it back.
        generation++
        closeTunnel()
        runCatching { connectivityManager.unregisterNetworkCallback(networkCallback) }
        SaverStateHolder.publish(SaverState(failure = SaverFailure.REVOKED))
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { settings.setDataSaverEnabled(false) }
        }
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        generation++
        establishJob?.cancel()
        closeTunnel()
        runCatching { connectivityManager.unregisterNetworkCallback(networkCallback) }
        runCatching { unregisterReceiver(packageWatcher) }
        scope.cancel()
        SaverStateHolder.markServiceDestroyed()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    /**
     * Closing the descriptor ends the VPN; only then does the framework release its bind and
     * let the service be destroyed. Stopping the service alone would leave the tunnel running.
     */
    private fun stopFromCommand() {
        generation++
        establishJob?.cancel()
        closeTunnel()
        runCatching { connectivityManager.unregisterNetworkCallback(networkCallback) }
        runCatching { unregisterReceiver(packageWatcher) }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun reload() {
        val currentGeneration = ++generation
        establishJob?.cancel()
        establishJob = scope.launch {
            try {
                closeTunnel()
                establishTunnel(currentGeneration)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A failed reload must not leave a half-built tunnel behind.
                Log.w(TAG, "vpn reload failed", e)
                fail(currentGeneration, SaverFailure.ESTABLISH_FAILED)
            }
        }
    }

    private suspend fun establishTunnel(currentGeneration: Int) {
        // Seeded here, before the first read, because the boot receiver can start this service
        // without any screen having opened (the same race the badge default taught us in 1.1.0).
        settings.seedFirewallLists(
                    initialAllowList(
                        legacyBlocked = settings.legacyBlockedPackages(),
                        managedPackages = AndroidInstalledAppsSource(this)
                            .appsWithInternetAccess()
                            .map { it.packageName },
                        essentials = AndroidDefaultApps(this).allowList(),
                    ),
                )
        val list = settings.activeFirewallList.first()
        if (currentGeneration != generation) return
        if (VpnService.prepare(this) != null) {
            fail(currentGeneration, SaverFailure.CONSENT_MISSING)
            return
        }

        // The pause decision comes before the package scan: a paused guard must not pay for
        // enumerating 270 packages on every network callback.
        val resolved = resolveNetwork()
        if (currentGeneration != generation) return
        blocking = shouldBlockTraffic(resolved)
        if (!blocking) {
            // Either there is no network at all, or the mode does not cover this transport. Both
            // mean no tunnel: keeping one up over a connection that does not exist leaves every
            // blocked app retrying into a black hole. The switch stays on and the service keeps
            // listening for a network change.
            val pause = SaverPause.NO_CONNECTION
            settings.setDataSaverEnabled(true)
            SaverStateHolder.publish(SaverState(serviceRunning = true, pause = pause))
            refreshPausedNotification(pause)
            return
        }

        val installed = AndroidInstalledAppsSource(this).appsWithInternetAccess()
        // The one place that decides what to admit: a block mode admits its list, an allow mode
        // admits everything except its list and except Mizan. The tunnel is never inverted.
        val blockedPackages = managedBlockedPackages(
            list = list,
            managedPackages = installed.map { it.packageName },
            selfPackage = packageName,
        )
        if (blockedPackages.isEmpty()) {
            fail(currentGeneration, SaverFailure.NO_APPS)
            return
        }
        val plan = planVpnTunnel(blockedPackages, installed, packageName)
        if (currentGeneration != generation) return
        if (plan == null) {
            fail(currentGeneration, SaverFailure.NO_APPS)
            return
        }
        val attribution = buildUidAttribution(installed, plan.packageNames)

        val builder = Builder()
            .setSession(AppLanguage.localized(this).getString(R.string.saver_vpn_session))
            .setMtu(VPN_MTU)
            .addAddress(VPN_IPV4_ADDRESS, 32)
            .addRoute("0.0.0.0", 0)
            .addDnsServer(VPN_IPV4_DNS)
            .addAddress(VPN_IPV6_ADDRESS, 128)
            .addRoute("::", 0)
            .addDnsServer(VPN_IPV6_DNS)
            .setBlocking(true)

        var admitted = 0
        for (app in plan.packageNames) {
            try {
                builder.addAllowedApplication(app)
                admitted++
            } catch (e: PackageManager.NameNotFoundException) {
                // Uninstalled between the package scan and this call; the rest still apply.
                Log.w(TAG, "skipping uninstalled $app", e)
            }
        }
        // Establishing with an empty allowlist would admit every app instead of none.
        if (admitted == 0) {
            fail(currentGeneration, SaverFailure.NO_APPS)
            return
        }

        val established = try {
            builder.establish()
        } catch (e: Exception) {
            Log.w(TAG, "establish failed", e)
            null
        }
        if (established == null) {
            fail(currentGeneration, SaverFailure.ESTABLISH_FAILED)
            return
        }
        if (currentGeneration != generation) {
            runCatching { established.close() }
            return
        }

        tunnel = established
        // An always-on start can reach this service without a UI write; keep the switch honest.
        settings.setDataSaverEnabled(true)
        SaverStateHolder.publish(
            SaverState(serviceRunning = true, active = true, blockedCount = admitted),
        )
        refreshNotification(admitted)
        startReading(established, attribution)
    }

    private suspend fun resolveNetwork(): ResolvedNetwork {
        val snapshot = AndroidNetworkStateSource(this).snapshot()
        return networkProfiles.resolve(snapshot)
    }

    private fun onNetworkChanged() {
        scope.launch {
            if (shouldBlockTraffic(resolveNetwork()) != blocking) {
                reload()
            }
        }
    }

    private suspend fun fail(currentGeneration: Int, failure: SaverFailure) {
        if (currentGeneration != generation) return
        closeTunnel()
        SaverStateHolder.publish(SaverState(failure = failure))
        runCatching { settings.setDataSaverEnabled(false) }
        stopSelf()
    }

    /**
     * Drops every packet the admitted apps send and counts it per app for phase 6.3.
     *
     * Reading (rather than merely leaving the TUN unread) keeps the interface flowing. Each read
     * returns one packet, which is parsed and attributed through [ConnectivityManager
     * .getConnectionOwnerUid]; the snapshot is published at most every [PUBLISH_INTERVAL_MILLIS]
     * so the Guard screen does not get a StateFlow write per packet.
     */
    private fun startReading(
        established: ParcelFileDescriptor,
        attribution: SparseArray<String?>,
    ) {
        readJob?.cancel()
        readJob = scope.launch {
            val packets = ByteArray(MAX_PACKET_SIZE)
            val input = FileInputStream(established.fileDescriptor)
            val fields = IpPacketFields()
            val owners = FlowOwnerCache(FLOW_CACHE_MAX)
            var lastPublish = SystemClock.elapsedRealtime()
            resetLookupBudget(lastPublish)
            try {
                while (isActive) {
                    val length = input.read(packets)
                    if (length < 0) break
                    val now = SystemClock.elapsedRealtime()
                    if (parseIpPacketInto(packets, length, fields)) {
                        val owner = if (fields.sourcePort < 0) {
                            0
                        } else {
                            resolveOwner(packets, fields, owners, now)
                        }
                        trafficAccumulator.add(
                            if (owner > 0) attribution.get(owner) else null,
                            fields.byteCount,
                        )
                    } else {
                        trafficAccumulator.add(null, length)
                    }
                    if (now - lastPublish >= PUBLISH_INTERVAL_MILLIS) {
                        trafficSnapshot = trafficAccumulator.snapshot()
                        SaverTrafficHolder.publish(trafficSnapshot)
                        lastPublish = now
                    }
                }
            } catch (e: IOException) {
                // Closing the descriptor is how a stop or reload unblocks this read.
            } finally {
                trafficSnapshot = trafficAccumulator.snapshot()
                SaverTrafficHolder.publish(trafficSnapshot)
                Log.i(TAG, "blocked: packets=${trafficSnapshot.totalPackets} " +
                    "bytes=${trafficSnapshot.totalBytes} " +
                    "perApp=${trafficSnapshot.perPackage} unknown=${trafficSnapshot.unknown}")
            }
        }
    }

    /**
     * Builds a uid → package map for the admitted apps. A uid shared by more than one
     * internet-capable app maps to null: the tunnel operates per uid, so those packets cannot be
     * attributed to a single package and are counted as unknown instead of being guessed.
     */
    private fun buildUidAttribution(
        installed: List<InstalledApp>,
        admitted: List<String>,
    ): SparseArray<String?> {
        val admittedSet = admitted.toHashSet()
        val uidToPackage = SparseArray<String>()
        val uidCount = HashMap<Int, Int>()
        for (app in installed) {
            uidCount[app.uid] = (uidCount[app.uid] ?: 0) + 1
            if (app.packageName in admittedSet) uidToPackage.put(app.uid, app.packageName)
        }
        // SparseArray rather than Map: the read loop looks this up once per packet, and a Map<Int, …>
        // would box a fresh Integer every time.
        return SparseArray<String?>(uidToPackage.size).apply {
            for (i in 0 until uidToPackage.size) {
                val uid = uidToPackage.keyAt(i)
                put(uid, if (uidCount[uid] == 1) uidToPackage.valueAt(i) else null)
            }
        }
    }

    /**
     * The owning uid for this packet, or 0 when it is unknown.
     *
     * [allowed] is the per-second budget for the platform call: every blocked app retrying while
     * the phone is offline opens a new source port, so each packet is a cache miss and each miss
     * is a binder round-trip to system_server. Attribution is a display detail; a phone that
     * answers is not. Past the budget the packet is counted as unknown instead of guessed.
     */
    private fun resolveOwner(
        bytes: ByteArray,
        fields: IpPacketFields,
        owners: FlowOwnerCache,
        now: Long,
    ): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 0
        val key = flowKey(bytes, fields)
        val cached = owners.get(key)
        if (cached != 0) return cached
        if (now - lookupWindowStart >= 1_000L) resetLookupBudget(now)
        if (lookupsLeft <= 0) return 0
        lookupsLeft--
        val uid = runCatching {
            connectivityManager.getConnectionOwnerUid(
                fields.protocol,
                InetSocketAddress(
                    InetAddress.getByAddress(
                        bytes.copyOfRange(
                            fields.sourceOffset,
                            fields.sourceOffset + fields.addressLength,
                        ),
                    ),
                    fields.sourcePort,
                ),
                InetSocketAddress(
                    InetAddress.getByAddress(
                        bytes.copyOfRange(
                            fields.destinationOffset,
                            fields.destinationOffset + fields.addressLength,
                        ),
                    ),
                    fields.destinationPort,
                ),
            )
        }.getOrDefault(Process.INVALID_UID)
        if (uid == Process.INVALID_UID || uid == 0) return 0
        owners.put(key, uid)
        return uid
    }

    /**
     * A 64-bit fingerprint of the five-tuple, built without allocating an address or a string:
     * the loop that calls this runs thousands of times a second.
     */
    private fun flowKey(bytes: ByteArray, fields: IpPacketFields): Long {
        var hash = FNV_OFFSET
        hash = (hash xor fields.protocol.toLong()) * FNV_PRIME
        for (i in 0 until fields.addressLength) {
            hash = (hash xor bytes[fields.sourceOffset + i].toLong()) * FNV_PRIME
        }
        hash = (hash xor fields.sourcePort.toLong()) * FNV_PRIME
        for (i in 0 until fields.addressLength) {
            hash = (hash xor bytes[fields.destinationOffset + i].toLong()) * FNV_PRIME
        }
        return (hash xor fields.destinationPort.toLong()) * FNV_PRIME
    }

    private fun flowKey(packet: ParsedIpPacket): String {
        val source = InetAddress.getByAddress(packet.sourceAddress).hostAddress
        val destination = InetAddress.getByAddress(packet.destinationAddress).hostAddress
        return "${packet.protocol}|$source|${packet.sourcePort}|$destination|${packet.destinationPort}"
    }

    private fun closeTunnel() {
        readJob?.cancel()
        readJob = null
        val current = tunnel
        tunnel = null
        runCatching { current?.close() }
    }

    private fun startForegroundNotification(notification: Notification) {
        ServiceCompat.startForeground(
            this,
            SaverNotifications.NOTIFICATION_ID,
            notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            },
        )
    }

    private fun refreshNotification(blockedCount: Int) {
        if (!canPostNotifications()) return
        notificationManager.notify(
            SaverNotifications.NOTIFICATION_ID,
            SaverNotifications.activeNotification(this, blockedCount, openIntent, stopIntent),
        )
    }

    private fun refreshPausedNotification(pause: SaverPause) {
        if (!canPostNotifications()) return
        notificationManager.notify(
            SaverNotifications.NOTIFICATION_ID,
            SaverNotifications.pausedNotification(this, pause, openIntent, stopIntent),
        )
    }

    private fun canPostNotifications(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val VPN_MTU = 1_500
        const val VPN_IPV4_ADDRESS = "10.111.222.1"
        const val VPN_IPV4_DNS = "10.111.222.2"
        const val VPN_IPV6_ADDRESS = "fd00:6d69:7a61:6e::1"
        const val VPN_IPV6_DNS = "fd00:6d69:7a61:6e::2"
        const val MAX_PACKET_SIZE = 65_535
        const val PUBLISH_INTERVAL_MILLIS = 500L
        const val FLOW_CACHE_MAX = 4_096

        /** Owner lookups allowed per second; beyond this a packet counts as unknown. */
        const val OWNER_LOOKUPS_PER_SECOND = 400
        const val FNV_OFFSET = -0x340d631b7bdddcdbL
        const val FNV_PRIME = 0x100000001b3L
        const val OPEN_REQUEST_CODE = 20
        const val STOP_REQUEST_CODE = 21
        const val TAG = "MizanVpn"
    }
}
