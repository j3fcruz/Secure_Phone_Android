package com.patronhubdevs.securephone.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AboutModelTest {
    private fun info(product: String? = null, year: Int = 2026) = AboutInfo(
        appName = "App", versionName = "1.0.0", buildNumber = 7, buildType = "Debug", packageName = "p.q",
        androidRelease = "14", apiLevel = 34, releaseNotes = Changelog.forVersion("1.0.0"), copyrightYear = year, productWebsite = product,
    )

    @Test fun publisherIdentityIsTheMandatedOne() {
        assertEquals("PatronHubDevs IT Services", PublisherIdentity.NAME)
        assertEquals("https://patronhubdevs.com", PublisherIdentity.WEBSITE_URL)
        assertEquals("Official Website", PublisherIdentity.WEBSITE_LABEL)
        assertTrue(SafeLinks.isSafeHttps(PublisherIdentity.WEBSITE_URL))
    }

    @Test fun copyrightUsesGivenYearAndPublisher() {
        assertEquals("© 2031 PatronHubDevs IT Services. All rights reserved.", info(year = 2031).copyrightLine)
    }

    @Test fun unassignedProductWebsiteIsOmitted() {
        assertNull(ProductIdentity.WEBSITE_URL)
        assertFalse(info().showProductWebsite)
        assertFalse(info(product = "").showProductWebsite)
    }

    @Test fun onlyHttpsProductWebsiteIsShown() {
        assertTrue(info("https://example.patronhubdevs.com").showProductWebsite)
        assertFalse(info("http://example.patronhubdevs.com").showProductWebsite)
    }

    @Test fun safeLinksRejectUnsafeUrls() {
        listOf(null, "", "http://x.com", "ftp://x.com", "javascript:alert(1)", "https://", "https:///path", "https://a b.com",
            "https://user@evil.com", "intent://x#Intent;end", "file:///sdcard/x").forEach { assertFalse("$it", SafeLinks.isSafeHttps(it)) }
        assertTrue(SafeLinks.isSafeHttps("https://patronhubdevs.com/path?q=1#f"))
    }

    @Test fun changelogReturnsOnlyTheExactInstalledVersion() {
        assertNotNull(Changelog.forVersion("1.0.0"))
        assertNull(Changelog.forVersion("9.9.9"))
        assertNull(Changelog.forVersion(null))
        assertNull(Changelog.forVersion("1.0.0-debug"))
    }

    @Test fun changelogHasNoDuplicateVersionsOrEmptyEntries() {
        assertEquals(Changelog.releases.size, Changelog.releases.map { it.versionName }.toSet().size)
        Changelog.releases.forEach { r -> assertTrue(r.entries.isNotEmpty()); r.entries.values.forEach { assertTrue(it.isNotEmpty() && it.all(String::isNotBlank)) } }
    }
}
