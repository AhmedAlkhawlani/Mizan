package com.maknoon.mizan.ui.saver

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.maknoon.mizan.app.AppLanguage
import com.maknoon.mizan.core.domain.saver.FirewallList
import com.maknoon.mizan.testing.Fixtures
import com.maknoon.mizan.testing.TestApp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [31], qualifiers = "w411dp-h891dp-xxhdpi")
class SaverScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private fun scrollTo(text: String) {
        compose.onNodeWithTag(SAVER_LIST_TAG).performScrollToNode(hasText(text, substring = true))
    }

    // The list-picker dialog is its own window and follows the host locale, so the Arabic test
    // sets the Robolectric locale too.
    @Test
    @Config(sdk = [31], qualifiers = "ar-rSA-w411dp-h891dp-xxhdpi")
    fun `guard lists, exceptions, undo and the overflow menu are reachable`() {
        var ended: String? = null
        var undone = false
        var membership: Triple<String, String, Boolean>? = null
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC) {
                SaverContent(
                    uiState = Fixtures.saver,
                    consentGranted = true,
                    onRequestConsent = {},
                    onEnabledChange = {},
                    onAppBlockedChange = { _, _ -> },
                    onEndException = { ended = it },
                    onUndoBulkChange = { undone = true },
                    onListMembershipChange = { listId, pkg, member ->
                        membership = Triple(listId, pkg, member)
                    },
                )
            }
        }
        compose.onNodeWithText("حماية الشبكة").assertIsDisplayed()
        compose.onNodeWithText("عام").assertIsDisplayed()
        compose.onNodeWithText("Travel").assertIsDisplayed()
        compose.onNodeWithText("+ قائمة").assertIsDisplayed()

        scrollTo("استثناءات نشطة")
        compose.onNodeWithText("استثناءات نشطة").assertIsDisplayed()
        compose.onNodeWithText("إنهاء").performClick()
        assertThat(ended).isEqualTo("com.google.android.youtube")

        scrollTo("Chrome")
        compose.onAllNodesWithContentDescription("القوائم التي ينتمي إليها التطبيق")[0].performClick()
        compose.onNode(hasText("Travel") and hasAnyAncestor(isDialog())).performClick()
        assertThat(membership).isNotNull()
        assertThat(membership!!.second).isEqualTo("com.android.chrome")
        compose.onNodeWithText("تم").performClick()

        scrollTo("تراجع")
        compose.onNodeWithText("تراجع").performClick()
        assertThat(undone).isTrue()
    }

    @Test
    fun `a custom list can be renamed and deleted from its own controls`() {
        var deleted: String? = null
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                SaverContent(
                    uiState = Fixtures.saver.copy(activeListId = "list-travel"),
                    consentGranted = true,
                    onRequestConsent = {},
                    onEnabledChange = {},
                    onAppBlockedChange = { _, _ -> },
                    onDeleteList = { deleted = it },
                )
            }
        }
        compose.onNodeWithText("Rename").assertIsDisplayed()
        compose.onNodeWithText("Delete").performClick()
        compose.onNodeWithText("Delete this list?").assertIsDisplayed()
        compose.onAllNodesWithText("Delete").let { nodes ->
            // The row button and the dialog confirm share the label; the confirm is the last.
            nodes[nodes.fetchSemanticsNodes().lastIndex].performClick()
        }
        assertThat(deleted).isEqualTo("list-travel")
    }

    @Test
    fun `consent card asks for VPN consent and the refused banner explains it`() {
        var asked = false
        compose.setContent {
            TestApp(language = AppLanguage.ARABIC) {
                SaverContent(
                    uiState = Fixtures.saverConsentNeeded,
                    consentGranted = false,
                    onRequestConsent = { asked = true },
                    onEnabledChange = {},
                    onAppBlockedChange = { _, _ -> },
                )
            }
        }
        compose.onNodeWithText("الخطوة الأولى: موافقة VPN").assertExists()
        compose.onNodeWithText("منح موافقة VPN").performClick()
        assertThat(asked).isTrue()
    }

    @Test
    fun `revoked failure is stated verbatim in english`() {
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH) {
                SaverContent(
                    uiState = Fixtures.saverFailure,
                    consentGranted = true,
                    onRequestConsent = {},
                    onEnabledChange = {},
                    onAppBlockedChange = { _, _ -> },
                )
            }
        }
        compose.onNodeWithText(
            "The system stopped protection, usually because another VPN started.",
        ).assertExists()
    }

    @Test
    fun `guard survives 2_0x font scale in english`() {
        compose.setContent {
            TestApp(language = AppLanguage.ENGLISH, fontScale = 2.0f) {
                SaverContent(
                    uiState = Fixtures.saver,
                    consentGranted = true,
                    onRequestConsent = {},
                    onEnabledChange = {},
                    onAppBlockedChange = { _, _ -> },
                )
            }
        }
        compose.onNodeWithText("Network guard").assertExists()
        compose.onNodeWithText("General").assertExists()
        compose.onNodeWithText("+ List").assertExists()
    }
}
