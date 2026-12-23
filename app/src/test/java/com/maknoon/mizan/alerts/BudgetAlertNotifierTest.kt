package com.maknoon.mizan.alerts

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.maknoon.mizan.app.AppLanguage
import com.maknoon.mizan.app.LanguagePreference
import com.maknoon.mizan.core.domain.budget.BudgetAlert
import com.maknoon.mizan.core.domain.budget.BudgetLevel
import com.maknoon.mizan.core.domain.budget.BudgetPeriod
import com.maknoon.mizan.core.domain.budget.BudgetScope
import com.maknoon.mizan.core.domain.budget.DEVICE_TARGET_ID
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [31])
class BudgetAlertNotifierTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        LanguagePreference.set(context, AppLanguage.ARABIC)
    }

    private fun alert(level: BudgetLevel) = BudgetAlert(
        scope = BudgetScope.DEVICE,
        targetId = DEVICE_TARGET_ID,
        period = BudgetPeriod.DAILY,
        periodStartEpochDay = 20_766L,
        level = level,
        reachedLevels = setOf(level),
        usedBytes = 800_000_000L,
        limitBytes = 1_000_000_000L,
        ratio = 0.8,
    )

    @Test
    fun `warning alert is ongoing with an OK action and is cancelled by the receiver`() {
        val notifier = BudgetAlertNotifier(context)
        assertThat(notifier.post(alert(BudgetLevel.WARNING))).isTrue()

        val manager = context.getSystemService(NotificationManager::class.java)
        val posted = Shadows.shadowOf(manager).allNotifications
        assertThat(posted).hasSize(1)
        val notification = posted.single()
        assertThat(notification.flags and Notification.FLAG_ONGOING_EVENT).isNotEqualTo(0)
        assertThat(notification.flags and Notification.FLAG_AUTO_CANCEL).isEqualTo(0)
        assertThat(notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            .contains("ميزانية")
        assertThat(notification.actions).hasLength(1)
        assertThat(notification.actions[0].title.toString()).isEqualTo("حسناً")

        val action = notification.actions[0]
        val shadowPending = Shadows.shadowOf(action.actionIntent)
        val intent = shadowPending.savedIntent
        assertThat(intent.component?.className).isEqualTo(BudgetAlertActionReceiver::class.java.name)

        BudgetAlertActionReceiver().onReceive(context, intent)
        assertThat(Shadows.shadowOf(manager).allNotifications).isEmpty()
    }

    @Test
    fun `exceeded alert title names the budget level`() {
        val notifier = BudgetAlertNotifier(context)
        notifier.post(alert(BudgetLevel.EXCEEDED))
        val manager = context.getSystemService(NotificationManager::class.java)
        val notification = Shadows.shadowOf(manager).allNotifications.single()
        assertThat(notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            .contains("تجاوز")
    }

    @Test
    fun `a malformed acknowledge intent is ignored without crashing`() {
        BudgetAlertActionReceiver().onReceive(
            context,
            Intent(BudgetAlertActionReceiver.ACTION_ACKNOWLEDGE),
        )
    }
}
