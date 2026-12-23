package com.maknoon.mizan.ui.apps

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithContentDescription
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
class AppsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `without usage access the screen explains the permission and opens settings`() {
        var opened = false
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC) {
                AppsContent(
                    uiState = AppsUiState(),
                    granted = false,
                    onPeriodChange = {},
                    onOpenSettings = { opened = true },
                    onAppClick = {},
                    onBudgetClick = {},
                )
            }
        }
        compose.onNodeWithText("التطبيقات").assertIsDisplayed()
        compose.onNodeWithText("الوصول إلى بيانات الاستخدام").assertExists()
        compose.onNodeWithText("فتح إعدادات الوصول").performClick()
        assertThat(opened).isTrue()
    }

    @Test
    fun `granted apps list shows rows, period chips and the budget menu`() {
        var period: AppsPeriod? = null
        var openedPackage: String? = null
        var budgetPackage: String? = null
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                AppsContent(
                    uiState = Fixtures.apps,
                    granted = true,
                    onPeriodChange = { period = it },
                    onOpenSettings = {},
                    onAppClick = { openedPackage = it },
                    onBudgetClick = { budgetPackage = it.packageName },
                )
            }
        }
        compose.onNodeWithText("Total for listed apps").assertIsDisplayed()
        compose.onNodeWithText("Chrome", substring = true).assertIsDisplayed()
        compose.onNodeWithText("YouTube", substring = true).assertExists()
        compose.onNodeWithText("7 days").performClick()
        assertThat(period).isEqualTo(AppsPeriod.WEEK)
        compose.onNodeWithText("Cycle").performClick()
        assertThat(period).isEqualTo(AppsPeriod.CYCLE)

        compose.onAllNodesWithContentDescription("App options")[0].performClick()
        compose.onNodeWithText("Set a budget").performClick()
        assertThat(budgetPackage).isEqualTo("com.android.chrome")

        compose.onNodeWithText("Chrome", substring = true).performClick()
        assertThat(openedPackage).isEqualTo("com.android.chrome")
    }

    @Test
    fun `per-app budget dialog content shows both caps in arabic`() {
        var closed = false
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC) {
                androidx.compose.foundation.layout.Column {
                    AppBudgetDialogHeader(
                        AppBudgetUiState(
                            packageName = "com.android.chrome",
                            label = "Chrome",
                        ),
                    )
                    AppBudgetDialogFields(
                        uiState = AppBudgetUiState(
                            packageName = "com.android.chrome",
                            label = "Chrome",
                            daily = AppBudgetFieldUi("100", enabled = true),
                            monthly = AppBudgetFieldUi("5", enabled = true),
                        ),
                        onDailyLimitChange = {},
                        onDailyEnabledChange = {},
                        onDailyUnitChange = {},
                        onMonthlyLimitChange = {},
                        onMonthlyEnabledChange = {},
                        onMonthlyUnitChange = {},
                    )
                }
            }
        }
        compose.onNodeWithText("ميزانية Chrome").assertIsDisplayed()
        compose.onNodeWithText("com.android.chrome").assertExists()
        compose.onNodeWithText("ميزانية يومية").assertExists()
        compose.onNodeWithText("ميزانية شهرية").assertExists()
        assertThat(closed).isFalse()
    }

    @Test
    fun `per-app budget dialog content renders in english`() {
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                androidx.compose.foundation.layout.Column {
                    AppBudgetDialogHeader(
                        AppBudgetUiState(packageName = "com.android.chrome", label = "Chrome"),
                    )
                    AppBudgetDialogFields(
                        uiState = AppBudgetUiState(
                            packageName = "com.android.chrome",
                            label = "Chrome",
                            daily = AppBudgetFieldUi("100", enabled = true),
                            monthly = AppBudgetFieldUi("5", enabled = true),
                        ),
                        onDailyLimitChange = {},
                        onDailyEnabledChange = {},
                        onDailyUnitChange = {},
                        onMonthlyLimitChange = {},
                        onMonthlyEnabledChange = {},
                        onMonthlyUnitChange = {},
                    )
                }
            }
        }
        compose.onNodeWithText("Budget for Chrome").assertIsDisplayed()
        compose.onNodeWithText("Daily budget").assertExists()
        compose.onNodeWithText("Monthly budget").assertExists()
    }

    @Test
    fun `empty apps list says there is no data yet`() {
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                AppsContent(
                    uiState = AppsUiState(),
                    granted = true,
                    onPeriodChange = {},
                    onOpenSettings = {},
                    onAppClick = {},
                    onBudgetClick = {},
                )
            }
        }
        compose.onNodeWithText("No data yet").assertExists()
    }
}
