package com.maknoon.mizan.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maknoon.mizan.app.AppLanguage
import com.maknoon.mizan.testing.TestApp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [31], qualifiers = "w411dp-h891dp-xxhdpi")
class SettingsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private fun scrollTo(text: String) {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(text))
    }

    @Test
    fun `arabic settings shows every row and no coming-soon group`() {
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC) {
                SettingsScreen()
            }
        }
        compose.onNodeWithText("الإعدادات").assertIsDisplayed()
        compose.onNodeWithText("النافذة الذكية").assertIsDisplayed()
        listOf(
            "الميزانية والدورة",
            "شارة شريط الحالة",
            "اللغة",
            "عن ميزان",
            "دليل الاستخدام",
        ).forEach { label ->
            scrollTo(label)
            compose.onNodeWithText(label).assertIsDisplayed()
        }
        listOf("قادم قريباً", "أوقات الهدوء", "نسخ احتياطي واستيراد", "قريباً").forEach { gone ->
            compose.onNodeWithText(gone).assertDoesNotExist()
        }
    }

    @Test
    fun `english settings shows every row and no coming-soon group`() {
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                SettingsScreen()
            }
        }
        compose.onNodeWithText("Settings").assertIsDisplayed()
        compose.onNodeWithText("Smart window").assertIsDisplayed()
        listOf(
            "Budget and cycle",
            "Status bar badge",
            "Language",
            "About Mizan",
            "User guide",
        ).forEach { label ->
            scrollTo(label)
            compose.onNodeWithText(label).assertIsDisplayed()
        }
        listOf("Coming soon", "Quiet hours", "Backup and restore", "Soon").forEach { gone ->
            compose.onNodeWithText(gone).assertDoesNotExist()
        }
    }

    @Test
    fun `every row opens its destination`() {
        var opened = ""
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                SettingsScreen(
                    onOpenSmartWindow = { opened = "smart" },
                    onOpenBudget = { opened = "budget" },
                    onOpenBadge = { opened = "badge" },
                    onOpenLanguage = { opened = "language" },
                    onOpenAbout = { opened = "about" },
                    onOpenHelp = { opened = "help" },
                )
            }
        }
        val rows = listOf(
            "Smart window" to "smart",
            "Budget and cycle" to "budget",
            "Status bar badge" to "badge",
            "Language" to "language",
            "About Mizan" to "about",
            "User guide" to "help",
        )
        rows.forEach { (label, expected) ->
            opened = ""
            scrollTo(label)
            compose.onNodeWithText(label).performClick()
            assert(opened == expected) { "$label opened $opened instead of $expected" }
        }
    }

    @Test
    fun `settings keeps its rows at 1_3x font scale`() {
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC, fontScale = 1.3f) {
                SettingsScreen()
            }
        }
        compose.onNodeWithText("الإعدادات").assertExists()
        scrollTo("دليل الاستخدام")
        compose.onNodeWithText("دليل الاستخدام").assertExists()
        compose.onNodeWithText("قريباً").assertDoesNotExist()
    }

    @Test
    fun `settings keeps its rows at 2_0x font scale`() {
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC, fontScale = 2.0f) {
                SettingsScreen()
            }
        }
        compose.onNodeWithText("الإعدادات").assertExists()
        scrollTo("دليل الاستخدام")
        compose.onNodeWithText("دليل الاستخدام").assertExists()
        compose.onNodeWithText("قريباً").assertDoesNotExist()
    }
}
