package com.patronhubdevs.securephone.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.patronhubdevs.securephone.core.security.AppLockController
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@EntryPoint @InstallIn(SingletonComponent::class)
interface LockEntryPoint { fun lock(): AppLockController }

/** Set a PIN through the real UI, lock, verify wrong/right PIN behaviour. Needs a clean install. Not run in the sandbox. */
@RunWith(AndroidJUnit4::class)
class LockFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun setPinLockWrongPinThenCorrectPin() {
        rule.onNodeWithText("More").performClick(); rule.onNodeWithText("Privacy & security").performClick()
        rule.onNodeWithText("Set").performClick()
        rule.onNodeWithText("PIN").performTextInput("482915"); rule.onNodeWithText("Confirm PIN").performTextInput("482915")
        rule.onNodeWithText("OK").performClick(); rule.waitUntil(5_000) { rule.onAllNodesWithTextCompat("Lock now") }
        val lock = EntryPointAccessors.fromApplication(ApplicationProvider.getApplicationContext(), LockEntryPoint::class.java).lock()
        rule.runOnUiThread { lock.lockNow() }
        rule.onNodeWithText("Secure Phone is locked").assertIsDisplayed()
        rule.onNodeWithText("PIN").performTextInput("000001"); rule.onNodeWithText("Unlock").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTextCompat("Wrong PIN") }
        rule.onNodeWithText("PIN").performTextInput("482915"); rule.onNodeWithText("Unlock").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTextCompat("Recents") }
    }
}

private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithTextCompat(t: String): Boolean =
    onAllNodes(androidx.compose.ui.test.hasText(t, substring = true)).fetchSemanticsNodes().isNotEmpty()
