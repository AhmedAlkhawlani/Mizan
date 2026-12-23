package com.maknoon.mizan.ui.settings

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.maknoon.mizan.app.AppLanguage
import com.maknoon.mizan.app.LanguagePreference
import com.maknoon.mizan.testing.TestApp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [31], qualifiers = "w411dp-h891dp-xxhdpi")
class LanguageScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `language screen lists the three options and stores the english choice`() {
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC) {
                LanguageScreen()
            }
        }
        compose.onNodeWithText("اللغة").assertIsDisplayed()
        compose.onNodeWithText("لغة التطبيق").assertExists()
        compose.onNodeWithText("العربية").assertExists()
        compose.onNodeWithText("English").assertExists()
        compose.onNodeWithText("حسب النظام").assertExists()

        compose.onNodeWithText("English").performClick()
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertThat(LanguagePreference.stored(context)).isEqualTo(AppLanguage.ENGLISH)
    }
}
