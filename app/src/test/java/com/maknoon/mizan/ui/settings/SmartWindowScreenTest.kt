package com.maknoon.mizan.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import android.app.AppOpsManager
import android.content.Context
import android.os.Process
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maknoon.mizan.R
import com.maknoon.mizan.app.LanguagePreference
import com.maknoon.mizan.app.AppLanguage
import com.maknoon.mizan.testing.TestApp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Before
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [31], qualifiers = "w411dp-h891dp-xxhdpi")
class SmartWindowScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun denyUsageAccess() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Shadows.shadowOf(context.getSystemService(AppOpsManager::class.java)).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
            AppOpsManager.MODE_IGNORED,
        )
    }

    private fun scrollTo(text: String) {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(text))
    }

    private fun minuteLabel(language: String, minutes: Int): String {
        val base = ApplicationProvider.getApplicationContext<Context>()
        LanguagePreference.set(base, language)
        return AppLanguage.localized(base).getString(R.string.smart_window_minutes, minutes)
    }

    @Test
    fun `arabic smart window screen shows toggle, both permissions, durations and privacy`() {
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC) {
                SmartWindowScreen()
            }
        }
        compose.onNodeWithText("النافذة الذكية").assertIsDisplayed()
        compose.onNodeWithText("اسألني عند فتح تطبيق محجوب").assertIsDisplayed()
        compose.onNodeWithText("النافذة تحتاج صلاحية العرض فوق التطبيقات").assertExists()
        compose.onNodeWithText("صلاحية «وصول الاستخدام» ناقصة").assertExists()
        scrollTo("مدة السماح المؤقت")
        compose.onNodeWithText("مدة السماح المؤقت").assertIsDisplayed()
        compose.onNodeWithText(minuteLabel(AppLanguage.ARABIC, 5)).assertExists()
        compose.onNodeWithText(minuteLabel(AppLanguage.ARABIC, 15)).assertExists()
        compose.onNodeWithText(minuteLabel(AppLanguage.ARABIC, 30)).assertExists()
        scrollTo("ما لا تفعله")
        compose.onNodeWithText("ما لا تفعله").assertExists()
    }

    @Test
    fun `english smart window screen renders ltr`() {
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                SmartWindowScreen()
            }
        }
        compose.onNodeWithText("Smart window").assertIsDisplayed()
        compose.onNodeWithText("Ask me when a blocked app opens").assertIsDisplayed()
        compose.onNodeWithText("The window needs the draw-over-apps permission").assertExists()
        scrollTo("Temporary duration")
        compose.onNodeWithText("Temporary duration").assertExists()
        compose.onNodeWithText(minuteLabel(AppLanguage.ENGLISH, 5)).assertExists()
    }
}
