package com.maknoon.mizan.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.maknoon.mizan.R
import com.maknoon.mizan.app.AppLanguage
import com.maknoon.mizan.app.LanguagePreference
import com.maknoon.mizan.testing.TestApp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [31], qualifiers = "w411dp-h891dp-xxhdpi")
class WidgetConfigTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `speed config screen toggles options and reports save and cancel`() {
        var toggled: Pair<String, Boolean>? = null
        var saved = false
        var cancelled = false
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                WidgetConfigScreen(
                    title = "Speed widget",
                    subtitle = "What this widget shows",
                    options = listOf(
                        WidgetConfigOption("today", "Show today", "Today's total beside the speed", true),
                        WidgetConfigOption("upload", "Show upload", "Upload rate under download", true),
                    ),
                    onToggle = { key, checked -> toggled = key to checked },
                    onCancel = { cancelled = true },
                    onSave = { saved = true },
                )
            }
        }
        compose.onNodeWithText("Speed widget").assertIsDisplayed()
        compose.onNodeWithText("Show today").performClick()
        assertThat(toggled).isEqualTo("today" to false)
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertThat(saved).isTrue()
        assertThat(cancelled).isTrue()
    }

    @Test
    fun `config activity launches with a widget id and cancels cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        LanguagePreference.set(context, AppLanguage.ARABIC)
        val intent = Intent(context, SpeedWidgetConfigActivity::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 42)
        val controller = Robolectric.buildActivity(SpeedWidgetConfigActivity::class.java, intent).setup()
        val activity = controller.get()
        assertThat(activity.isFinishing).isFalse()
        // The window chrome is the app's dark background even on a light system theme.
        assertThat(activity.getColor(R.color.window_background)).isEqualTo(0xFF07090D.toInt())
        controller.pause().stop().destroy()
    }

    @Test
    fun `config activity without a widget id finishes immediately`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val controller = Robolectric.buildActivity(SpeedWidgetConfigActivity::class.java).setup()
        assertThat(controller.get().isFinishing).isTrue()
    }

    @Test
    fun `both widget receivers expose a glance widget`() {
        assertThat(SpeedWidgetReceiver().glanceAppWidget).isInstanceOf(SpeedWidget::class.java)
        assertThat(BudgetWidgetReceiver().glanceAppWidget).isInstanceOf(BudgetWidget::class.java)
    }
}
