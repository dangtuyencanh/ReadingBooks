package io.github.dangtuyencanh.readingbooks

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainFlowComposeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun bottomNavigation_opensSettingsAndAiConfig_withAccessibilityLabels() {
        val res = composeRule.activity
        val settingsNav = res.getString(R.string.nav_settings)
        val libraryNav = res.getString(R.string.nav_library)
        val themeLabel = res.getString(R.string.settings_app_theme)
        val aiConfigLabel = res.getString(R.string.settings_ai_config)
        val aiTitle = res.getString(R.string.ai_config_title)
        val toggleKeyDesc = res.getString(R.string.ai_toggle_api_key_visibility)
        val backDesc = res.getString(R.string.btn_back)

        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(hasText(settingsNav)).fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText(settingsNav).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasText(themeLabel)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(themeLabel).assertIsDisplayed()

        composeRule.onNodeWithText(aiConfigLabel).performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasText(aiTitle)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(aiTitle).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(toggleKeyDesc).assertIsDisplayed()

        composeRule.onNodeWithContentDescription(backDesc).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasText(libraryNav)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(libraryNav).performClick()
    }

    @Test
    fun settingsScreen_switchesHaveSwitchRole_andTtsSheetOpens() {
        val res = composeRule.activity
        val settingsNav = res.getString(R.string.nav_settings)
        val biometricTitle = res.getString(R.string.settings_biometric_lock)
        val removedAutoHideTitle = res.getString(R.string.settings_library_auto_hide_bars)
        val ttsRowTitle = res.getString(R.string.settings_tts)
        val ttsTestLabel = res.getString(R.string.tts_test_button)
        val addRuleDesc = res.getString(R.string.tts_add_pronunciation_rule)

        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(hasText(settingsNav)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(settingsNav).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasText(biometricTitle)).fetchSemanticsNodes().isNotEmpty()
        }

        org.junit.Assert.assertTrue(
            composeRule.onAllNodes(hasText(removedAutoHideTitle)).fetchSemanticsNodes().isEmpty()
        )
        composeRule.onNode(
            isToggleable()
                .and(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
                .and(hasText(biometricTitle, substring = true))
        ).performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText(ttsRowTitle).performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasText(ttsTestLabel)).fetchSemanticsNodes().isNotEmpty()
        }
        val pronunciationTitle = res.getString(R.string.tts_pronunciation_title)
        composeRule.waitForIdle()
        composeRule.onNodeWithText(ttsTestLabel).assertIsDisplayed()
        composeRule.onNodeWithText(pronunciationTitle).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription(addRuleDesc).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun emptyLibrary_isScrollableToBottomAction() {
        composeRule.waitUntil(timeoutMillis = 10_000) {
            val emptyTitle = composeRule.activity.getString(R.string.library_empty_title)
            composeRule.onAllNodes(hasText(emptyTitle)).fetchSemanticsNodes().isNotEmpty()
        }
        val exploreOpds = composeRule.activity.getString(R.string.library_explore_opds)
        composeRule.onNodeWithText(exploreOpds).performScrollTo().assertIsDisplayed()
    }
}
