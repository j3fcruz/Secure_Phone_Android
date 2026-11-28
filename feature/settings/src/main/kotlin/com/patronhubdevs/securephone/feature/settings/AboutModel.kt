package com.patronhubdevs.securephone.feature.settings

/** PatronHubDevs official About standard v1.1: mandatory publisher identity. */
object PublisherIdentity {
    const val NAME = "PatronHubDevs IT Services"
    const val WEBSITE_LABEL = "Official Website"
    const val WEBSITE_URL = "https://patronhubdevs.com"
}

/**
 * Product website. No Secure Phone site has been assigned or verified, so this is null and the
 * "Official Product Website" entry is omitted (standard §3.6-3.7). Never guess a URL here: set it only
 * when PatronHubDevs assigns one, and it must be HTTPS.
 */
object ProductIdentity {
    const val WEBSITE_LABEL = "Official Product Website"
    val WEBSITE_URL: String? = null
}

object SafeLinks {
    /** True only for well-formed absolute https:// URLs with a host and no whitespace or userinfo. */
    fun isSafeHttps(url: String?): Boolean {
        if (url == null || !url.startsWith("https://")) return false
        val rest = url.removePrefix("https://")
        if (rest.isEmpty() || rest.any { it.isWhitespace() }) return false
        val host = rest.substringBefore('/').substringBefore('?').substringBefore('#')
        return host.isNotEmpty() && '@' !in host
    }
}

enum class ChangeCategory(val title: String) {
    NEW_FEATURES("New features"), IMPROVEMENTS("Improvements"), BUG_FIXES("Bug fixes"),
    PERFORMANCE("Performance"), SECURITY("Security"),
}

data class ReleaseNotes(val versionName: String, val entries: Map<ChangeCategory, List<String>>)

/** Version-specific changelog. Only the entry for the installed versionName is ever shown. */
object Changelog {
    // Newest first. Every delivered zip bumps versionName/versionCode in app/build.gradle.kts AND adds an entry here.
    val releases: List<ReleaseNotes> = listOf(
        ReleaseNotes("1.0.1", linkedMapOf(
            ChangeCategory.NEW_FEATURES to listOf(
                "About screen under Settings with version, build, publisher and release notes",
            ),
        )),
        ReleaseNotes("1.0.0", linkedMapOf(
            ChangeCategory.NEW_FEATURES to listOf(
                "Phone calls through Android Telecom with in-call controls (mute, speaker, hold, keypad)",
                "Dial pad with T9 contact search and a recent-calls list",
                "Local call blocklist",
                "Encrypted backup and restore to a location you choose",
            ),
            ChangeCategory.SECURITY to listOf(
                "App-private data is encrypted on this device",
                "Optional PIN and biometric app lock with retry throttling",
                "No network permission: nothing leaves your device",
            ),
        )),
    )

    fun forVersion(versionName: String?): ReleaseNotes? = releases.firstOrNull { it.versionName == versionName }
}

data class AboutInfo(
    val appName: String,
    val versionName: String,
    val buildNumber: Long,
    val buildType: String,
    val packageName: String,
    val androidRelease: String,
    val apiLevel: Int,
    val releaseNotes: ReleaseNotes?,
    val copyrightYear: Int,
    val productWebsite: String? = ProductIdentity.WEBSITE_URL,
    val publisherName: String = PublisherIdentity.NAME,
    val publisherWebsite: String = PublisherIdentity.WEBSITE_URL,
) {
    val copyrightLine: String get() = "© $copyrightYear $publisherName. All rights reserved."
    val showProductWebsite: Boolean get() = SafeLinks.isSafeHttps(productWebsite)
}
