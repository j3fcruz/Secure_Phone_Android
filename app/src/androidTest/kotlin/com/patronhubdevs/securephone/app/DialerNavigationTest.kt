package com.patronhubdevs.securephone.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * UI tests on a device/emulator with NO PIN configured (fresh install). Not run in the authoring sandbox.
 * Uses the real Application (Hilt graph) - no mocks of the security stack.
 */
@RunWith(AndroidJUnit4::class)
class DialerNavigationTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun openKeypad() { rule.onNodeWithText("Keypad").performClick(); rule.waitForIdle() }

    @Test fun startsOnRecentsAndShowsAllPrimaryDestinations() {
        listOf("Recents", "Favorites", "Contacts", "Keypad", "More").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
    }

    @Test fun keypadBuildsAndEditsANumber() {
        openKeypad()
        listOf("5", "5", "5", "0", "1", "2", "3").forEach { rule.onNodeWithContentDescription(it, substring = true, useUnmergedTree = true).performClick() }
        rule.onNode(hasContentDescription("Number: 555-0123", substring = true).or(hasContentDescription("Number: 5550123", substring = true))).assertIsDisplayed()
        rule.onNodeWithContentDescription("Delete digit. Long press to clear").performClick()
        rule.onNode(hasContentDescription("Number: 555012", substring = true).or(hasContentDescription("Number: 555-012", substring = true))).assertIsDisplayed()
    }

    @Test fun callButtonIsDisabledUntilANumberIsEntered() {
        openKeypad()
        rule.onNodeWithContentDescription("Call").assertIsNotEnabledCompat()
    }

    @Test fun moreMenuReachesBlockedPrivacyAndSettings() {
        rule.onNodeWithText("More").performClick()
        rule.onNodeWithText("Blocked numbers").performClick(); rule.onNodeWithText("Blocked numbers").assertIsDisplayed()
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithText("Privacy & security").performClick(); rule.onNodeWithText("Encrypted backup").assertIsDisplayed()
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithText("Settings").performClick(); rule.onNodeWithText("Appearance").assertIsDisplayed()
    }

    /** Default-dialer role denial: on a fresh install the role is not held, the app must run in a clear limited mode. */
    @Test fun limitedModeIsExplainedWhenNotDefaultDialer() {
        rule.onNodeWithText("More").performClick(); rule.onNodeWithText("Settings").performClick()
        rule.onNodeWithText("Limited mode: not the default phone app").assertIsDisplayed()
        rule.onNodeWithText("Needs the default phone app role:").assertIsDisplayed()
    }

    @Test fun privacyScreenStatesThatThereIsNoNetworkPermission() {
        rule.onNodeWithText("More").performClick(); rule.onNodeWithText("Privacy & security").performClick()
        rule.onNodeWithText("No network permission. This app cannot go online.").assertIsDisplayed()
    }
}

private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertIsNotEnabledCompat() =
    this.assert(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(SemanticsProperties.Disabled))
