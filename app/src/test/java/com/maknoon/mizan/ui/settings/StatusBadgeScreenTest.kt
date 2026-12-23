package com.maknoon.mizan.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.maknoon.mizan.app.AppLanguage
import com.maknoon.mizan.core.data.settings.SpeedBadgeStyle
import com.maknoon.mizan.core.data.settings.StatusBarSpeedMode
import com.maknoon.mizan.testing.Fixtures
import com.maknoon.mizan.testing.TestApp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [31], qualifiers = "w411dp-h891dp-xxhdpi")
class StatusBadgeScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private fun scrollTo(text: String) {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(text))
    }

    @Test
    fun `arabic badge screen offers three templates, weight, bytes and the samsung note`() {
        var style: SpeedBadgeStyle? = null
        var mode: StatusBarSpeedMode? = null
        var bold: Boolean? = null
        var bytes: Boolean? = null
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC) {
                StatusBadgeContent(
                    state = Fixtures.badge,
                    onBack = {},
                    onModeChange = { mode = it },
                    onShowBytesChange = { bytes = it },
                    onStyleChange = { style = it },
                    onBoldChange = { bold = it },
                )
            }
        }
        compose.onNodeWithText("شارة شريط الحالة").assertIsDisplayed()
        compose.onNodeWithText("سرعة التنزيل").performClick()
        assertThat(mode).isEqualTo(StatusBarSpeedMode.DOWNLOAD)

        scrollTo("الوحدة مرفوعة بجانب الرقم")
        compose.onNodeWithText("الوحدة مرفوعة بجانب الرقم").performClick()
        assertThat(style).isEqualTo(SpeedBadgeStyle.RAISED)
        compose.onNodeWithText("الرقم والوحدة بحجم واحد").performClick()
        assertThat(style).isEqualTo(SpeedBadgeStyle.UNIFORM)
        compose.onNodeWithText("الوحدة تحت الرقم").performClick()
        assertThat(style).isEqualTo(SpeedBadgeStyle.UNDER)

        scrollTo("خط غامق")
        compose.onNodeWithText("خط غامق").performClick()
        assertThat(bold).isNotNull()
        compose.onNodeWithText("إظهار السرعة بالبايت").performClick()
        assertThat(bytes).isNotNull()

        scrollTo("لا تظهر الشارة على سامسونج؟")
        compose.onNodeWithText("لا تظهر الشارة على سامسونج؟").assertExists()
    }

    @Test
    fun `english badge screen renders ltr`() {
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                StatusBadgeContent(
                    state = Fixtures.badge.copy(style = SpeedBadgeStyle.RAISED, bold = false),
                    onBack = {},
                    onModeChange = {},
                    onShowBytesChange = {},
                    onStyleChange = {},
                    onBoldChange = {},
                )
            }
        }
        compose.onNodeWithText("Status bar badge").assertIsDisplayed()
        compose.onNodeWithText("Download speed").assertIsDisplayed()
        compose.onNodeWithText("Counter shape").assertExists()
    }
}
