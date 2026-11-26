package com.maknoon.mizan.saver

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.maknoon.mizan.core.data.settings.MizanSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Starts and stops the blocking-only tunnel, and keeps the persisted switch consistent. */
object SaverControl {

    const val ACTION_STOP = "com.maknoon.mizan.action.STOP_SAVER"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun start(context: Context) {
        val appContext = context.applicationContext
        // The service promotes itself in onCreate, well inside the platform's five seconds.
        ContextCompat.startForegroundService(
            appContext,
            Intent(appContext, MizanVpnService::class.java),
        )
    }

    fun stop(context: Context) {
        val appContext = context.applicationContext
        // A VpnService stays bound by the system while its tunnel is up, so stopService() alone
        // would not reach onDestroy; the running service has to close the tunnel itself.
        if (SaverStateHolder.state.value.serviceRunning) {
            ContextCompat.startForegroundService(
                appContext,
                Intent(appContext, MizanVpnService::class.java).setAction(ACTION_STOP),
            )
        }
        SaverStateHolder.markStopped()
        // Written here rather than in the service lifecycle: a service killed by the system must
        // not look like a user stop, or the next launch would not resume the firewall.
        scope.launch { MizanSettings(appContext).setDataSaverEnabled(false) }
    }

    /**
     * Rebuilds a tunnel that is already running, and does nothing otherwise.
     *
     * A running tunnel cannot change its allow list, so every smart-window admission has to end in
     * a rebuild. This deliberately does not start a stopped guard: an admission made from a
     * notification while the firewall is off is a promise nobody is keeping, and starting the
     * tunnel there would take the VPN slot without the operator asking — the silent takeover
     * 1.0.6 removed.
     */
    fun refresh(context: Context) {
        if (!SaverStateHolder.state.value.serviceRunning) return
        val appContext = context.applicationContext
        // startService, not startForegroundService: the service is already in the foreground, and
        // this only delivers one more onStartCommand. The guard above closes the window in which
        // the service could have died between the check and the call.
        runCatching {
            appContext.startService(Intent(appContext, MizanVpnService::class.java))
        }
    }
}
