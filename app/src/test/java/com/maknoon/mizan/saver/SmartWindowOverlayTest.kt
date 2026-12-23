package com.maknoon.mizan.saver

import android.content.Context
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.findViewTreeViewModelStoreOwner
import androidx.savedstate.findViewTreeSavedStateRegistryOwner
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.maknoon.mizan.app.AppLanguage
import com.maknoon.mizan.app.LanguagePreference
import com.maknoon.mizan.testing.TestApp
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowWindowManagerImpl

@RunWith(AndroidJUnit4::class)
@Config(sdk = [31], qualifiers = "w411dp-h891dp-xxhdpi")
class SmartWindowOverlayTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ShadowSettings.setCanDrawOverlays(true)
    }

    @After
    fun tearDown() {
        ShadowSettings.setCanDrawOverlays(false)
    }

    private fun windowViews(): List<android.view.View> {
        val manager = context.getSystemService(WindowManager::class.java)
        val shadow = Shadows.shadowOf(manager) as ShadowWindowManagerImpl
        // The compose test rule's own activity window also lives here; only overlay views count.
        return shadow.views.filterIsInstance<ComposeView>()
    }

    @Test
    fun `overlay attaches a compose view with all three tree owners and the chosen language`() {
        LanguagePreference.set(context, AppLanguage.ENGLISH)
        val overlay = SmartWindowOverlay(context)
        var choice: SmartWindowChoice? = null

        val shown = overlay.show("com.example.blocked", "Blocked App") { choice = it }

        assertThat(shown).isTrue()
        assertThat(overlay.isShowing()).isTrue()
        val views = windowViews()
        assertThat(views).hasSize(1)
        val view = views.single() as ComposeView
        assertThat(view.findViewTreeLifecycleOwner()).isNotNull()
        assertThat(view.findViewTreeViewModelStoreOwner()).isNotNull()
        assertThat(view.findViewTreeSavedStateRegistryOwner()).isNotNull()
        // The overlay is drawn from a service; its context must carry the in-app language.
        assertThat(view.context.resources.configuration.locales[0].language).isEqualTo("en")
        assertThat(choice).isNull()

        overlay.dismiss()
        assertThat(overlay.isShowing()).isFalse()
        assertThat(windowViews()).isEmpty()
    }

    @Test
    fun `overlay falls back when the permission was revoked`() {
        ShadowSettings.setCanDrawOverlays(false)
        val overlay = SmartWindowOverlay(context)
        val shown = overlay.show("com.example.blocked", "Blocked App") {}
        assertThat(shown).isFalse()
        assertThat(overlay.isShowing()).isFalse()
    }

    private fun minuteLabel(language: String, minutes: Int): String {
        val base = ApplicationProvider.getApplicationContext<Context>()
        LanguagePreference.set(base, language)
        return AppLanguage.localized(base).getString(com.maknoon.mizan.R.string.smart_window_minutes, minutes)
    }

    @Test
    fun `arabic card shows the four actions`() {
        var picked: SmartWindowChoice? = null
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC) {
                SmartWindowCard(
                    packageName = "com.example.blocked",
                    label = "Blocked App",
                    onChoice = { picked = it },
                )
            }
        }
        compose.onNodeWithText("محجوب الآن").assertIsDisplayed()
        compose.onNodeWithText("هذه الجلسة").assertIsDisplayed()
        compose.onNodeWithText(minuteLabel(AppLanguage.ARABIC, 5)).assertExists()
        compose.onNodeWithText(minuteLabel(AppLanguage.ARABIC, 15)).assertExists()
        compose.onNodeWithText(minuteLabel(AppLanguage.ARABIC, 30)).assertExists()
        compose.onNodeWithText("إضافة دائمة").assertExists()
        compose.onNodeWithText("إبقاء محجوباً").assertExists()

        compose.onNodeWithText("هذه الجلسة").performClick()
        assertThat(picked).isEqualTo(SmartWindowChoice.Session)
    }

    @Test
    fun `english card shows the four actions and reports the choice`() {
        var picked: SmartWindowChoice? = null
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                SmartWindowCard(
                    packageName = "com.example.blocked",
                    label = "Blocked App",
                    onChoice = { picked = it },
                )
            }
        }
        compose.onNodeWithText("Blocked now").assertIsDisplayed()
        compose.onNodeWithText("This session").assertIsDisplayed()
        compose.onNodeWithText("Allow for").assertIsDisplayed()
        compose.onNodeWithText("Add permanently").assertIsDisplayed()
        compose.onNodeWithText("Keep it blocked").assertIsDisplayed()
        compose.onNodeWithText("15 min").assertExists()

        compose.onNodeWithText("Add permanently").performClick()
        assertThat(picked).isEqualTo(SmartWindowChoice.Permanent)
        compose.onNodeWithText("Keep it blocked").performClick()
        assertThat(picked).isEqualTo(SmartWindowChoice.KeepBlocked)
        compose.onNodeWithText("15 min").performClick()
        assertThat(picked).isEqualTo(SmartWindowChoice.Temporary(15))
    }
}
