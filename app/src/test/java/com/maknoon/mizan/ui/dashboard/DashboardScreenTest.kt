package com.maknoon.mizan.ui.dashboard

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.maknoon.mizan.app.AppLanguage
import com.maknoon.mizan.testing.Fixtures
import com.maknoon.mizan.testing.TestApp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(AndroidJUnit4::class)
@Config(sdk = [31], qualifiers = "w411dp-h891dp-xxhdpi")
class DashboardScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `arabic running dashboard shows live figures, guard chip and budget bar`() {
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC) {
                DashboardContent(
                    uiState = Fixtures.dashboardRunning,
                    onStart = {},
                    onStop = {},
                )
            }
        }
        compose.onNodeWithText("ميزان").assertIsDisplayed()
        compose.onNodeWithText("Wi‑Fi", substring = true).assertExists()
        compose.onNodeWithText("محمي").assertIsDisplayed()
        compose.onNodeWithText("12.4").assertIsDisplayed()
        compose.onAllNodesWithText("استهلاك اليوم")[0].assertIsDisplayed()
        compose.onAllNodesWithText("1.24 GB", substring = true)[0].assertExists()
        compose.onNodeWithText("2.00 GB", substring = true).assertExists()
        compose.onNodeWithText("إيقاف القياس").assertIsDisplayed()
        compose.onNodeWithText("المراقبة تعمل").assertIsDisplayed()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Chrome", substring = true))
        compose.onNodeWithText("Chrome", substring = true).assertExists()
    }

    @Test
    fun `english dashboard uses english labels and ltr`() {
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                DashboardContent(
                    uiState = Fixtures.dashboardRunning,
                    onStart = {},
                    onStop = {},
                )
            }
        }
        compose.onNodeWithText("Mizan").assertIsDisplayed()
        compose.onNodeWithText("Wi-Fi", substring = true).assertExists()
        compose.onNodeWithText("Protected").assertIsDisplayed()
        compose.onAllNodesWithText("Today usage")[0].assertIsDisplayed()
        compose.onNodeWithText("Stop measuring").assertIsDisplayed()
        compose.onNodeWithText("Monitoring is running").assertIsDisplayed()
        compose.onNodeWithText("محمي").assertDoesNotExist()
    }

    @Test
    fun `stopped dashboard shows the stopped status and start button`() {
        var started = false
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                DashboardContent(
                    uiState = Fixtures.dashboardStopped,
                    onStart = { started = true },
                    onStop = {},
                )
            }
        }
        compose.onNodeWithText("Monitoring is stopped — tap start.").assertIsDisplayed()
        compose.onNodeWithText("Start measuring").performClick()
        assertThat(started).isTrue()
        compose.onNodeWithText("Unprotected").assertIsDisplayed()
        compose.onNodeWithText("No daily budget").assertDoesNotExist()
    }

    @Test
    fun `running without a daily cap offers the budget prompt`() {
        var opened = false
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                DashboardContent(
                    uiState = Fixtures.dashboardRunning.copy(dailyBudgetLimit = null, topApps = emptyList()),
                    onStart = {},
                    onStop = {},
                    onOpenBudget = { opened = true },
                )
            }
        }
        compose.onNodeWithText("No daily budget").assertExists()
        compose.onNodeWithText("Set").performClick()
        assertThat(opened).isTrue()
    }

    @Test
    fun `support card copies the raw number and shows the wallets`() {
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC) {
                DashboardContent(
                    uiState = Fixtures.dashboardRunning,
                    onStart = {},
                    onStop = {},
                )
            }
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("نسخ الرقم"))
        compose.onNodeWithText("محفظة جيب").assertExists()
        compose.onNodeWithText("محفظة جوالي").assertExists()
        compose.onNodeWithText("775057134", substring = true).assertExists()
        compose.onNodeWithText("نسخ الرقم").performClick()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        assertThat(clipboard.primaryClip?.getItemAt(0)?.text.toString()).isEqualTo("775057134")
        assertThat(ShadowToast.getTextOfLatestToast()).isEqualTo("نُسخ الرقم، استخدمه في محفظتك.")
    }

    @Test
    fun `dashboard survives 2_0x font scale`() {
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC, fontScale = 2.0f) {
                DashboardContent(
                    uiState = Fixtures.dashboardRunning,
                    onStart = {},
                    onStop = {},
                )
            }
        }
        compose.onNodeWithText("ميزان").assertExists()
        compose.onNodeWithText("إيقاف القياس").assertExists()
    }
}
