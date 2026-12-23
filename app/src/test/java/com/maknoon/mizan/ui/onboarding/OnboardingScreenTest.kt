package com.maknoon.mizan.ui.onboarding

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.maknoon.mizan.app.AppLanguage
import com.maknoon.mizan.testing.TestApp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [31], qualifiers = "w411dp-h891dp-xxhdpi")
class OnboardingScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `arabic onboarding offers both actions and reflects permission state`() {
        var finished = 0
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC) {
                OnboardingContent(
                    usageGranted = false,
                    notificationsAllowed = false,
                    monitoringRunning = false,
                    onOpenUsageSettings = {},
                    onManageNotifications = {},
                    onStartMonitoring = {},
                    onFinished = { finished++ },
                )
            }
        }
        compose.onNodeWithText("مرحباً في ميزان").assertIsDisplayed()
        compose.onNodeWithText("غير ممنوح").assertExists()
        compose.onNodeWithText("ابدأ الاستخدام").performClick()
        compose.onNodeWithText("تخطّي الآن").performClick()
        assertThat(finished).isEqualTo(2)
    }

    @Test
    fun `english onboarding shows granted status and hides the usage button`() {
        var usageOpened = false
        var started = false
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                OnboardingContent(
                    usageGranted = true,
                    notificationsAllowed = true,
                    monitoringRunning = false,
                    onOpenUsageSettings = { usageOpened = true },
                    onManageNotifications = {},
                    onStartMonitoring = { started = true },
                    onFinished = {},
                )
            }
        }
        compose.onNodeWithText("Welcome to Mizan").assertIsDisplayed()
        compose.onNodeWithText("Granted").assertExists()
        compose.onNodeWithText("Open access settings").assertDoesNotExist()
        compose.onAllNodesWithText("Start measuring")[1].performClick()
        assertThat(started).isTrue()
        assertThat(usageOpened).isFalse()
    }

    @Test
    fun `onboarding survives 2_0x font scale`() {
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC, fontScale = 2.0f) {
                OnboardingContent(
                    usageGranted = false,
                    notificationsAllowed = false,
                    monitoringRunning = true,
                    onOpenUsageSettings = {},
                    onManageNotifications = {},
                    onStartMonitoring = {},
                    onFinished = {},
                )
            }
        }
        compose.onNodeWithText("مرحباً في ميزان").assertExists()
        compose.onNodeWithText("ابدأ الاستخدام").assertExists()
    }
}
