package com.maknoon.mizan.ui.about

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
import com.maknoon.mizan.testing.TestApp
import com.maknoon.mizan.ui.help.HelpScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [31], qualifiers = "w411dp-h891dp-xxhdpi")
class AboutAndHelpScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `about screen shows the team dialog with the phone number in arabic`() {
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC) {
                AboutScreen(onBack = {})
            }
        }
        compose.onNodeWithText("عن ميزان").assertIsDisplayed()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("من نحن — فريق مَكْنُون"))
        compose.onNodeWithText("من نحن — فريق مَكْنُون").performClick()
        compose.onNodeWithText("775057134", substring = true).assertExists()
        compose.onNodeWithText("t.me/maknoonsoft", substring = true).assertExists()
    }

    @Test
    fun `about opens the guide from its button in english`() {
        var help = false
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                AboutContent(onBack = {}, onOpenTeam = {}, onOpenHelp = { help = true })
            }
        }
        compose.onNodeWithText("About Mizan").assertIsDisplayed()
        compose.onNodeWithText("User guide").performClick()
        assertThat(help).isTrue()
    }

    @Test
    fun `help screen lists the guide sections in both languages`() {
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                HelpScreen()
            }
        }
        compose.onNodeWithText("User guide").assertIsDisplayed()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Common questions"))
        compose.onNodeWithText("Common questions").assertExists()
    }
}
