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
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.util.size
import androidx.core.net.toUri
import com.maknoon.mizan.MainActivity
import com.maknoon.mizan.R
import com.maknoon.mizan.app.AppLanguage
import com.maknoon.mizan.core.data.db.MizanDatabaseProvider
import com.maknoon.mizan.core.data.settings.MizanSettings
import com.maknoon.mizan.core.domain.saver.initialAllowList
import com.maknoon.mizan.core.platform.usage.AndroidDefaultApps
import com.maknoon.mizan.core.domain.network.ResolvedNetwork
import com.maknoon.mizan.core.domain.network.toResolvedNetwork
import com.maknoon.mizan.core.domain.saver.FirewallList
import com.maknoon.mizan.core.domain.saver.managedBlockedPackages
import com.maknoon.mizan.core.domain.saver.planVpnTunnel
import com.maknoon.mizan.core.domain.saver.shouldBlockTraffic
import com.maknoon.mizan.core.domain.saver.shouldAskAboutNewApp
import com.maknoon.mizan.core.domain.saver.withGrants
import com.maknoon.mizan.core.domain.usage.InstalledApp
import com.maknoon.mizan.core.platform.network.AndroidNetworkStateSource
import com.maknoon.mizan.core.platform.usage.AndroidInstalledAppsSource
import java.io.FileInputStream
import java.io.IOException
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

    /** The smart window's effects; one instance for the process, shared with its receiver. */
    private val smartWindow by lazy { SmartWindowController.get(this) }

    /**
     * Watches the foreground app (8.1). Created here rather than lazily so the tunnel's teardown
     * can stop it unconditionally.
     */
    private lateinit var watcher: BlockedAppWatcher

    /** Read once into a field so the package watcher never waits on DataStore. */
    @Volatile
    private var smartWindowEnabled = false

    /** The allow list the tunnel was last built from, for the new-app question. */
    @Volatile
    private var allowedSnapshot: Set<String> = emptySet()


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

    /** The last metered decision, so a network callback rebuilds only when it flips. */
    @Volatile
    private var blocking = false

    override fun onCreate() {
        super.onCreate()
        SaverNotifications.createChannel(this, notificationManager)
        // Created up front so a grant made from a notification is never posted into a missing
        // channel, which the platform drops without a word.
        SmartWindowNotifications.createChannels(this, notificationManager)
        watcher = BlockedAppWatcher(this, scope, smartWindow)
        SaverStateHolder.publish(SaverState(serviceRunning = true))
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
        scope.launch {
            settings.smartWindowEnabled.collect { enabled ->
                smartWindowEnabled = enabled
                // Switching the feature on while a tunnel is up starts the watcher without a
                // rebuild; switching it off stops it, and any admission dies with the rebuild the
                // next grant change would have caused anyway.
                if (!enabled) {
                    watcher.stop()
                } else if (SaverStateHolder.state.value.active) {
                    watcher.start()
                }
            }
        }
    }

    /**
     * A freshly installed app is blocked like every other app the operator did not name — every
     * list is an allow list — so the tunnel has to be rebuilt to include it. Without this, each
     * install would be the one hole in the firewall.
     *
     * The same broadcast is the only moment docs/16 allows a question about a new app: one
     * notification, never for an update, and never for an app the operator already allowed.
     */
    private val packageWatcher = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_PACKAGE_ADDED) return
            // Only when this tunnel is the one actually carrying traffic. If another VPN holds
            // the slot, rebuilding here would ask for it back — the silent takeover 1.0.6
            // removed — so a new install waits until the operator brings protection back.
            if (!SaverStateHolder.state.value.active) return
            val added = intent.data?.schemeSpecificPart
            // An update re-fires this broadcast with the extra set; asking then would be a
            // question per update, which is the flood the spec forbids.
            val replacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
            if (smartWindowEnabled &&
                shouldAskAboutNewApp(added, replacing, packageName, allowedSnapshot)
            ) {
                added?.let { smartWindow.offerNewApp(it) }
            }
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
        // No admission may outlive the guard that honoured it.
        smartWindow.onServiceStopped()
        SaverControl.rememberDisabled(this)
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        generation++
        establishJob?.cancel()
        closeTunnel()
        runCatching { connectivityManager.unregisterNetworkCallback(networkCallback) }
        runCatching { unregisterReceiver(packageWatcher) }
        smartWindow.onServiceStopped()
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
        smartWindow.onServiceStopped()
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
        val list = withGrants(
            settings.activeFirewallList.first(),
            SmartWindowGrantsHolder.grants.value,
            System.currentTimeMillis(),
        )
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
        startReading(established)
        startSmartWindow(list, installed)
    }

    /**
     * Hands the watcher the policy the tunnel was just built from, and starts it if the operator
     * asked for the feature.
     *
     * The allowed set is passed as [list] carries it — grants included — so the watcher's question
     * and the tunnel's decision are the same decision. The managed set comes from the scan that
     * just ran, which is why the watcher never enumerates packages itself.
     */
    private fun startSmartWindow(list: FirewallList, installed: List<InstalledApp>) {
        allowedSnapshot = list.packages
        // The policy is handed over even when the feature is off: switching it on later must find
        // a watcher that already knows what the tunnel admits, not one that silently offers
        // nothing until the next rebuild.
        watcher.updatePolicy(
            allowed = list.packages,
            managed = installed.map { it.packageName },
            // The home screen holds INTERNET on Samsung and was asked about every time the
            // operator pressed home; keyboards and SystemUI do too, and a card over the keyboard
            // or the notification shade is noise. The platform resolvers are the authority.
            system = AndroidInstalledAppsSource(this).systemSurfaces(),
        )
        if (smartWindowEnabled) watcher.start() else watcher.stop()
    }

    private suspend fun resolveNetwork(): ResolvedNetwork =
        AndroidNetworkStateSource(this).snapshot().toResolvedNetwork()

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
     * Drains the tunnel and throws the packets away.
     *
     * Reading is what makes the interface drop traffic: the tunnel has no route out, so a packet
     * that is read and discarded is a packet the app never gets an answer to. Nothing here looks
     * inside the packet — no header parsing, no `getConnectionOwnerUid`, no per-app counters.
     * Those were built for a screen nobody asked for, and they were the most expensive thing the
     * service did: every blocked app retrying while the phone was offline opened a new source
     * port, so each packet was a cache miss and each miss a binder round-trip to system_server.
     */
    private fun startReading(established: ParcelFileDescriptor) {
        readJob?.cancel()
        readJob = scope.launch(Dispatchers.IO) {
            val buffer = ByteArray(READ_BUFFER_SIZE)
            val input = FileInputStream(established.fileDescriptor)
            try {
                while (isActive) {
                    if (input.read(buffer) < 0) break
                }
            } catch (e: IOException) {
                // Closing the descriptor is how a stop or reload unblocks this read.
            }
        }
    }

    private fun closeTunnel() {
        readJob?.cancel()
        readJob = null
        // No tunnel means nothing is being blocked, so there is nothing to ask about.
        if (::watcher.isInitialized) watcher.stop()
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
        /** One MTU plus room for a jumbo frame; the buffer is reused for the whole session. */
        const val READ_BUFFER_SIZE = 65_535
        const val OPEN_REQUEST_CODE = 20
        const val STOP_REQUEST_CODE = 21
        const val TAG = "MizanVpn"
    }
}
