package com.maknoon.mizan.ui.apps

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
class AppDetailScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `detail shows the label, chart description and network split`() {
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC) {
                AppDetailContent(uiState = Fixtures.appDetail, onBack = {})
            }
        }
        compose.onNodeWithText("Chrome", substring = true).assertIsDisplayed()
        compose.onNodeWithText("حسب الشبكة").assertExists()
        compose.onNodeWithContentDescription("مخطط استهلاك التطبيق في آخر 7 أيام", substring = true)
            .assertExists()
    }

    @Test
    fun `empty detail explains that no traffic was recorded`() {
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                AppDetailContent(uiState = Fixtures.appDetailEmpty, onBack = {})
            }
        }
        compose.onNodeWithText("Empty", substring = true).assertIsDisplayed()
        compose.onNodeWithText("This app has no recorded traffic in the last 7 days", substring = true)
            .assertExists()
    }

    @Test
    fun `back button calls onBack in english`() {
        var back = false
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                AppDetailContent(uiState = Fixtures.appDetail, onBack = { back = true })
            }
        }
        compose.onNodeWithContentDescription("Back").performClick()
        assertThat(back).isTrue()
    }
}
