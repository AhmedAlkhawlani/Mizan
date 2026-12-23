package com.maknoon.mizan.saver

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowVpnService

@RunWith(AndroidJUnit4::class)
@Config(sdk = [31])
class MizanVpnServiceTest {

    @Before
    fun setUp() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        // androidx.core registers its internal receivers with this signature permission; on a
        // device it is granted at install, while Robolectric starts with it denied.
        org.robolectric.Shadows.shadowOf(context as android.app.Application)
            .grantPermissions("com.maknoon.mizan.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
        SaverStateHolder.markStopped()
        ShadowVpnService.reset()
        SmartWindowGrantsHolder.reset()
    }

    @Test
    fun `service starts in foreground and a stop command stops it cleanly`() {
        val controller = Robolectric.buildService(MizanVpnService::class.java).create()
        val service = controller.get()

        assertThat(SaverStateHolder.state.value.serviceRunning).isTrue()
        val shadow = org.robolectric.Shadows.shadowOf(service)
        assertThat(shadow.lastForegroundNotification).isNotNull()
        assertThat(shadow.lastForegroundNotificationId).isEqualTo(SaverNotifications.NOTIFICATION_ID)

        val result = service.onStartCommand(
            Intent(service, MizanVpnService::class.java).setAction(SaverControl.ACTION_STOP),
            0,
            1,
        )
        assertThat(result).isEqualTo(android.app.Service.START_NOT_STICKY)
        assertThat(shadow.isStoppedBySelf).isTrue()
        controller.destroy()
        assertThat(SaverStateHolder.state.value.serviceRunning).isFalse()
    }

    @Test
    fun `revoking the tunnel records REVOKED and stops the service`() {
        val controller = Robolectric.buildService(MizanVpnService::class.java).create()
        val service = controller.get()

        service.onRevoke()

        assertThat(SaverStateHolder.state.value.failure).isEqualTo(SaverFailure.REVOKED)
        assertThat(SaverStateHolder.state.value.serviceRunning).isFalse()
        assertThat(org.robolectric.Shadows.shadowOf(service).isStoppedBySelf).isTrue()
        controller.destroy()
    }
}
