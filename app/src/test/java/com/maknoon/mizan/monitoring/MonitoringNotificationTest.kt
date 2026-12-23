package com.maknoon.mizan.monitoring

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.maknoon.mizan.app.AppLanguage
import com.maknoon.mizan.app.LanguagePreference
import com.maknoon.mizan.core.domain.accounting.DailyUsage
import com.maknoon.mizan.saver.SaverNotifications
import com.maknoon.mizan.saver.SaverPause
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [31])
class MonitoringNotificationTest {

    private lateinit var context: Context
    private lateinit var pending: PendingIntent

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        LanguagePreference.set(context, AppLanguage.ARABIC)
        pending = PendingIntent.getActivity(context, 0, Intent(), PendingIntent.FLAG_IMMUTABLE)
    }

    @Test
    fun `monitoring notification without a reading says dash and stays ongoing`() {
        val notification = MonitoringNotifications.monitoringNotification(
            base = context,
            state = MonitoringState(running = true, usage = null),
            openIntent = pending,
            stopIntent = pending,
        )
        assertThat(notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            .isEqualTo("ميزان")
        assertThat(notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
            .isEqualTo("↓ — · ↑ —")
        assertThat(notification.flags and Notification.FLAG_ONGOING_EVENT).isNotEqualTo(0)
        assertThat(notification.actions).hasLength(1)
        assertThat(notification.actions[0].title.toString()).isEqualTo("إيقاف مؤقت")
    }

    @Test
    fun `monitoring notification shows the live rate and today total`() {
        val usage = DailyUsage(
            epochDay = 20_766L,
            rxBytes = 1_240_000_000L,
            txBytes = 40_000_000L,
            downBytesPerSecond = 12_400_000.0,
            upBytesPerSecond = 1_200_000.0,
            partial = false,
        )
        val notification = MonitoringNotifications.monitoringNotification(
            base = context,
            state = MonitoringState(running = true, usage = usage),
            openIntent = pending,
            stopIntent = pending,
        )
        val text = notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        assertThat(text).contains("12.4 MB/s")
        assertThat(text).contains("1.2 MB/s")
        val subText = notification.extras.getCharSequence(Notification.EXTRA_SUB_TEXT).toString()
        assertThat(subText).contains("1.28 GB")
    }

    @Test
    fun `saver notification states active count and no-connection pause`() {
        LanguagePreference.set(context, AppLanguage.ENGLISH)
        val active = SaverNotifications.activeNotification(
            base = context,
            blockedCount = 3,
            openIntent = pending,
            stopIntent = pending,
        )
        assertThat(active.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            .isEqualTo("Network guard")
        assertThat(active.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
            .isEqualTo("Blocking 3 apps")
        assertThat(active.actions[0].title.toString()).isEqualTo("Stop protection")

        val paused = SaverNotifications.pausedNotification(
            base = context,
            pause = SaverPause.NO_CONNECTION,
            openIntent = pending,
            stopIntent = pending,
        )
        assertThat(paused.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
            .isEqualTo("No connection — nothing is blocked.")
    }
}
