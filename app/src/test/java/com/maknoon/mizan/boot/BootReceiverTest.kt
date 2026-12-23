package com.maknoon.mizan.boot

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.common.truth.Truth.assertThat
import com.maknoon.mizan.core.data.settings.MizanSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [31])
class BootReceiverTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        // Robolectric grants Usage access by default; deny it so the boot-scheduled sync exits
        // before asking for the platform netstats service, which unit tests do not publish.
        Shadows.shadowOf(context.getSystemService(AppOpsManager::class.java)).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
            AppOpsManager.MODE_IGNORED,
        )
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
    }

    @Test
    fun `boot schedules the periodic sync and keeps the monitoring preference`() {
        runBlocking { MizanSettings(context).setMonitoringEnabled(true) }

        BootReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))

        val infos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork("app-usage-sync")
            .get()
        assertThat(infos).isNotEmpty()
        val stillEnabled = runBlocking { MizanSettings(context).monitoringEnabled.first() }
        assertThat(stillEnabled).isTrue()
    }

    @Test
    fun `an unrelated broadcast does not schedule work`() {
        BootReceiver().onReceive(context, Intent("com.example.NOT_BOOT"))

        val infos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork("app-usage-sync")
            .get()
        assertThat(infos).isEmpty()
    }
}
