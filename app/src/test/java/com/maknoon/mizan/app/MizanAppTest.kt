package com.maknoon.mizan.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.maknoon.mizan.testing.TestApp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [31], qualifiers = "w411dp-h891dp-xxhdpi")
class MizanAppTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `a first run shows the walkthrough and no bottom bar`() {
        var finished = false
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC) {
                MizanApp(
                    onboardingCompleted = false,
                    onOnboardingCompleted = { finished = true },
                )
            }
        }
        compose.onNodeWithText("مرحباً في ميزان").assertIsDisplayed()
        compose.onNodeWithText("الرئيسية").assertDoesNotExist()
        compose.onNodeWithText("ابدأ الاستخدام").performClick()
        assertThat(finished).isTrue()
    }

    @Test
    fun `while the preference is unknown nothing is drawn`() {
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC) {
                MizanApp(onboardingCompleted = null)
            }
        }
        compose.onNodeWithText("مرحباً في ميزان").assertDoesNotExist()
        compose.onNodeWithText("الرئيسية").assertDoesNotExist()
    }

    @Test
    fun `the shell shows the five tabs and switches to settings`() {
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC) {
                MizanApp(onboardingCompleted = true)
            }
        }
        listOf("الرئيسية", "التطبيقات", "الحماية", "السجل", "الإعدادات").forEach { tab ->
            compose.onNodeWithText(tab).assertExists()
        }
        compose.onNodeWithText("الإعدادات").performClick()
        compose.onNodeWithText("كل ما يضبط ميزان، في مكان واحد").assertIsDisplayed()
        compose.onNodeWithText("قادم قريباً").assertDoesNotExist()
    }

    @Test
    fun `a shortcut destination opens its tab once the shell exists`() {
        var handled = false
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                MizanApp(
                    onboardingCompleted = true,
                    shortcutDestination = MizanDestination.Settings.route,
                    onShortcutDestinationHandled = { handled = true },
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Everything that configures Mizan, in one place").assertIsDisplayed()
        assertThat(handled).isTrue()
    }
}
