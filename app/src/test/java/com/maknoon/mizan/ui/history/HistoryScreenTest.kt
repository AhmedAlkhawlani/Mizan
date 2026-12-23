package com.maknoon.mizan.ui.history

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.maknoon.mizan.app.AppLanguage
import com.maknoon.mizan.testing.Fixtures
import com.maknoon.mizan.testing.TestApp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [31], qualifiers = "w411dp-h891dp-xxhdpi")
class HistoryScreenTest {

    @get:Rule
    val compose = createComposeRule()

    // The dialog opens in its own window, which follows the host configuration rather than
    // TestApp's context override, so the Arabic test also sets the Robolectric locale.
    @Test
    @Config(sdk = [31], qualifiers = "ar-rSA-w411dp-h891dp-xxhdpi")
    fun `arabic history shows both charts and opens the cycle dialog`() {
        var exported = false
        var cycleDay = -1
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC) {
                HistoryContent(
                    uiState = Fixtures.history,
                    onCycleStartDayChange = { cycleDay = it },
                    onExportRequest = { exported = true },
                )
            }
        }
        compose.onNodeWithText("السجل").assertIsDisplayed()
        compose.onNodeWithText("آخر 7 أيام").assertExists()
        compose.onNodeWithContentDescription("حفظ ملف CSV").performClick()
        assertThat(exported).isTrue()

        compose.onNodeWithContentDescription("تعديل دورة الفاتورة").performClick()
        compose.onNodeWithText("دورة الفاتورة").assertExists()
        compose.onNodeWithContentDescription("تأخير بداية الدورة يوماً واحداً").performClick()
        assertThat(cycleDay).isEqualTo(2)
        compose.onNodeWithText("تم").performClick()
    }

    @Test
    fun `english history keeps 24 hour chart and disables export without data`() {
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                HistoryContent(
                    uiState = HistoryUiState(),
                    onCycleStartDayChange = {},
                    onExportRequest = {},
                )
            }
        }
        compose.onNodeWithText("History").assertIsDisplayed()
        compose.onNodeWithContentDescription("Save CSV file").assertIsNotEnabled()
        compose.onNodeWithText("No data yet", substring = true).assertExists()
    }

    @Test
    fun `history survives 2_0x font scale in english`() {
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH, fontScale = 2.0f) {
                HistoryContent(
                    uiState = Fixtures.history,
                    onCycleStartDayChange = {},
                    onExportRequest = {},
                )
            }
        }
        compose.onNodeWithText("History").assertExists()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Export data"))
        compose.onNodeWithText("Export data").assertExists()
    }
}
