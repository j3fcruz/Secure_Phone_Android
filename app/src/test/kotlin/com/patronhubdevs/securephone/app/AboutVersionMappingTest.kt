package com.patronhubdevs.securephone.app

import com.patronhubdevs.securephone.BuildConfig
import com.patronhubdevs.securephone.feature.settings.Changelog
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertEquals
import org.junit.Test

class AboutVersionMappingTest {
    /** Fails the build if versionName is bumped without adding a matching changelog entry. */
    @Test fun installedVersionHasItsOwnChangelogEntry() {
        val notes = Changelog.forVersion(BuildConfig.VERSION_NAME)
        assertNotNull("No changelog for ${BuildConfig.VERSION_NAME}", notes)
        assertEquals(BuildConfig.VERSION_NAME, notes!!.versionName)
    }
}
