package com.maknoon.mizan.monitoring

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.maknoon.mizan.core.data.settings.MizanSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [31])
class MonitoringActionReceiverTest {

    @Test
    fun `the pause action stops monitoring and persists the switch as off`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = MizanSettings(context)
        runBlocking { settings.setMonitoringEnabled(true) }

        MonitoringActionReceiver().onReceive(
            context,
            Intent(context, MonitoringActionReceiver::class.java)
                .setAction(MonitoringService.ACTION_STOP),
        )

        val disabled = runBlocking {
            withTimeout(5_000) { settings.monitoringEnabled.first { !it } }
        }
        assertThat(disabled).isFalse()
    }

    @Test
    fun `an unrelated action is ignored`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = MizanSettings(context)
        runBlocking { settings.setMonitoringEnabled(true) }

        MonitoringActionReceiver().onReceive(context, Intent("com.example.SOMETHING_ELSE"))

        val stillEnabled = runBlocking { settings.monitoringEnabled.first() }
        assertThat(stillEnabled).isTrue()
    }
}
