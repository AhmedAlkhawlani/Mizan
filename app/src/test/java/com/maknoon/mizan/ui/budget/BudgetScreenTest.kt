package com.maknoon.mizan.ui.budget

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
class BudgetScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private fun content(onCycle: (Int) -> Unit = {}, onBack: () -> Unit = {}) {
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC) {
                BudgetContent(
                    uiState = Fixtures.budget,
                    onDailyLimitChange = {},
                    onDailyEnabledChange = {},
                    onDailyUnitChange = {},
                    onMonthlyLimitChange = {},
                    onMonthlyEnabledChange = {},
                    onMonthlyUnitChange = {},
                    onCycleStartDayChange = onCycle,
                    onBack = onBack,
                )
            }
        }
    }

    @Test
    fun `arabic budget shows daily and monthly caps and steps the cycle day`() {
        var cycleDay = -1
        content(onCycle = { cycleDay = it })
        compose.onNodeWithText("الميزانية والدورة").assertIsDisplayed()
        compose.onNodeWithText("ميزانية اليوم").assertIsDisplayed()
        compose.onNodeWithText("ميزانية الشهر").assertIsDisplayed()
        compose.onNodeWithText("2.5").assertExists()
        compose.onNodeWithText("60").assertExists()
        compose.onNodeWithText("15").assertExists()
        compose.onNodeWithContentDescription("تأخير بداية الدورة يوماً واحداً").performClick()
        assertThat(cycleDay).isEqualTo(16)
        compose.onNodeWithContentDescription("تقديم بداية الدورة يوماً واحداً").performClick()
        assertThat(cycleDay).isEqualTo(14)
    }

    @Test
    fun `english budget renders ltr and the back button works`() {
        var back = false
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                BudgetContent(
                    uiState = Fixtures.budget,
                    onDailyLimitChange = {},
                    onDailyEnabledChange = {},
                    onDailyUnitChange = {},
                    onMonthlyLimitChange = {},
                    onMonthlyEnabledChange = {},
                    onMonthlyUnitChange = {},
                    onCycleStartDayChange = {},
                    onBack = { back = true },
                )
            }
        }
        compose.onNodeWithText("Budget and cycle").assertIsDisplayed()
        compose.onNodeWithText("Daily budget").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        assertThat(back).isTrue()
    }
}
