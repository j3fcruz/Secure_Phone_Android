package com.patronhubdevs.securephone.feature.settings

import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.compose.material3.MaterialTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AboutScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun info(product: String? = null, notes: ReleaseNotes? = Changelog.forVersion("1.0.0")) = AboutInfo(
        "Secure Phone", "1.0.0", 1, "Release", "com.patronhubdevs.securephone", "14", 34, notes, 2026, product)

    private fun show(i: AboutInfo, opened: MutableList<String> = mutableListOf()) =
        rule.setContent { MaterialTheme { AboutContent(i) { opened += it } } }

    @Test fun showsPublisherAndCopyrightAndOmitsUnassignedProductSite() {
        show(info())
        rule.onNodeWithText("PatronHubDevs IT Services", substring = true).assertExists()
        rule.onNodeWithTag("about_publisher_link").assertIsDisplayed()
        rule.onNodeWithTag("about_product_link").assertDoesNotExist()
        rule.onNodeWithText("© 2026 PatronHubDevs IT Services. All rights reserved.").assertExists()
    }

    @Test fun publisherLinkOpensOnlyTheOfficialHttpsUrl() {
        val opened = mutableListOf<String>()
        show(info(), opened)
        rule.onNodeWithTag("about_publisher_link").performClick()
        assertEquals(listOf("https://patronhubdevs.com"), opened)
    }

    @Test fun productLinkShownOnlyWhenAssignedAndHttps() {
        show(info(product = "https://secure-phone.example.test"))
        rule.onNodeWithTag("about_product_link").assertIsDisplayed()
    }

    @Test fun missingChangelogShowsHonestMessage() {
        show(info(notes = null))
        rule.onNodeWithTag("about_no_notes").assertIsDisplayed()
    }

    @Test fun providerReadsRealRuntimeValues() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val i = AboutInfoProvider.load(ctx, "debug")
        assertEquals(ctx.packageName, i.packageName)
        assertEquals(Build.VERSION.RELEASE, i.androidRelease)
        assertEquals(Build.VERSION.SDK_INT, i.apiLevel)
        assertEquals("Debug", i.buildType)
        assertTrue(i.buildNumber >= 0 && i.versionName.isNotBlank())
    }
}
