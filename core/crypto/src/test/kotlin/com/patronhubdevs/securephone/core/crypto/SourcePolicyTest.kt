package com.patronhubdevs.securephone.core.crypto

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Repository-wide static policy checks. Run on the JVM from any module's unit tests ("repo.root" system
 * property; Gradle sets it, tools/jvm-verify/run.sh sets it too). They fail the build when someone adds
 * network permissions/libraries or logs sensitive data.
 */
class SourcePolicyTest {
    private val root: File = File(System.getProperty("repo.root") ?: ".").canonicalFile

    /** Path with '/' separators on every OS (Windows uses '\\'), so "/src/test/" checks work everywhere. */
    private val File.unixPath: String get() = path.replace('\\', '/')

    private fun files(ext: String) = root.walkTopDown()
        .onEnter { it.name !in setOf("build", ".gradle", ".git", "node_modules", "tools") }
        .filter { it.isFile && it.extension == ext }.toList()

    @Test fun repoRootIsResolvable() = assertTrue("repo.root wrong: $root", File(root, "settings.gradle.kts").isFile)

    @Test fun noManifestDeclaresNetworkPermissionsExceptRemovalMarkers() {
        val bad = files("xml").filter { it.name == "AndroidManifest.xml" }.flatMap { f ->
            f.readLines().filter { l ->
                (l.contains("android.permission.INTERNET") || l.contains("ACCESS_NETWORK_STATE") || l.contains("ACCESS_WIFI_STATE") ||
                 l.contains("CHANGE_NETWORK_STATE")) && !l.contains("tools:node=\"remove\"")
            }.map { "${f.relativeTo(root)}: ${it.trim()}" }
        }
        assertTrue("Network permission declared: $bad", bad.isEmpty())
    }

    @Test fun appManifestExplicitlyRemovesInternetFromTransitiveManifests() {
        val app = File(root, "app/src/main/AndroidManifest.xml").readText()
        assertTrue(app.contains("android.permission.INTERNET") && app.contains("tools:node=\"remove\""))
    }

    @Test fun noNetworkOrTrackingDependenciesDeclared() {
        val deny = listOf("firebase", "crashlytics", "play-services", "com.google.android.gms", "okhttp", "retrofit", "ktor",
            "volley", "glide", "coil", "picasso", "sentry", "appcenter", "mixpanel", "amplitude", "segment", "admob", "facebook",
            "flurry", "branch.io", "adjust", "appsflyer", "onesignal", "datadog", "newrelic", "bugsnag")
        val hits = (files("kts") + files("toml")).filter { it.name.endsWith("gradle.kts") || it.name.endsWith(".toml") }.flatMap { f ->
            var inDenylist = false
            f.readLines().filter { l ->
                when {
                    l.contains("BEGIN-DENYLIST") -> { inDenylist = true; false }
                    l.contains("END-DENYLIST") -> { inDenylist = false; false }
                    else -> !inDenylist && !l.trim().startsWith("//") && !l.trim().startsWith("#")
                }
            }.filter { l -> deny.any { l.lowercase().contains(it) } }.map { "${f.relativeTo(root)}: ${it.trim()}" }
        }
        assertTrue("Forbidden dependency: $hits", hits.isEmpty())
    }

    @Test fun noSourceUsesNetworkApis() {
        val patterns = listOf("java.net.URL(", "HttpURLConnection", "java.net.Socket", "javax.net.ssl", "okhttp3", "WebView(", "InetAddress.getBy")
        val hits = files("kt").filter { !it.unixPath.contains("/src/test/") && !it.unixPath.contains("/src/androidTest/") }.flatMap { f ->
            f.readLines().filter { l -> patterns.any { l.contains(it) } && !l.trim().startsWith("//") && !l.trim().startsWith("*") }
                .map { "${f.relativeTo(root)}: ${it.trim()}" }
        }
        assertTrue("Network API used: $hits", hits.isEmpty())
    }

    @Test fun noDirectLoggingOutsideSafeLogAndAppSink() {
        val allowed = setOf("SafeLog.kt", "AndroidLogSink.kt")
        // Word-boundary regexes so that "SafeLog.w(" is not mistaken for "Log.w(".
        val patterns = listOf(
            Regex("(?<![A-Za-z0-9_])Log\\.[dviwe]\\("), Regex("android\\.util\\.Log"), Regex("(?<![A-Za-z0-9_.])println\\("),
            Regex("printStackTrace"), Regex("Timber\\."), Regex("System\\.(out|err)"),
        )
        val hits = files("kt").filter { !it.unixPath.contains("/src/test/") && !it.unixPath.contains("/src/androidTest/") && it.name !in allowed }
            .flatMap { f -> f.readLines().filter { l -> patterns.any { it.containsMatchIn(l) } && !l.trim().startsWith("//") && !l.trim().startsWith("*") }
                .map { "${f.relativeTo(root)}: ${it.trim()}" } }
        assertTrue("Direct logging found (use SafeLog): $hits", hits.isEmpty())
    }

    @Test fun safeLogCallSitesPassOnlyStaticStrings() {
        // A call like SafeLog.d(TAG, "x $number") interpolates data into a log. Forbid '$' in SafeLog messages.
        val hits = files("kt").filter { !it.unixPath.contains("/src/test/") && !it.unixPath.contains("/src/androidTest/") }
            .flatMap { f -> f.readLines().filter { it.contains("SafeLog.") && Regex("SafeLog\\.[dwe]\\([^,]+,[^)]*\\$").containsMatchIn(it) }
                .map { "${f.relativeTo(root)}: ${it.trim()}" } }
        assertTrue("Interpolated SafeLog message: $hits", hits.isEmpty())
    }

    @Test fun noHardcodedKeyMaterialOrHomemadeCipherPrimitives() {
        val patterns = listOf("SecretKeySpec(\"", "\"AES/ECB", "\"DES", "\"RC4", "MessageDigest.getInstance(\"MD5\"", "MessageDigest.getInstance(\"SHA-1\"", "java.util.Random(", "kotlin.random.Random")
        val hits = files("kt").filter { !it.unixPath.contains("/src/test/") && !it.unixPath.contains("/src/androidTest/") }
            .flatMap { f -> f.readLines().filter { l -> patterns.any { l.contains(it) } }.map { "${f.relativeTo(root)}: ${it.trim()}" } }
        assertTrue("Weak/hardcoded crypto: $hits", hits.isEmpty())
    }

    @Test fun backupAndAutoBackupAreDisabledForAppData() {
        val m = File(root, "app/src/main/AndroidManifest.xml").readText()
        assertTrue(m.contains("android:allowBackup=\"false\""))
        assertTrue(m.contains("dataExtractionRules"))
    }

    @Test fun noDestructiveDatabaseMigrationFallback() {
        val hits = files("kt").filter { !it.unixPath.contains("/src/test/") && !it.unixPath.contains("/src/androidTest/") }
            .filter { f -> f.readLines().any { it.contains("fallbackToDestructiveMigration") && !it.trim().startsWith("//") && !it.trim().startsWith("*") } }
        assertTrue("fallbackToDestructiveMigration would silently delete user data: $hits", hits.isEmpty())
    }

    @Test fun softwareKeyProviderIsNeverWiredIntoProductionCode() {
        val hits = files("kt").filter { !it.unixPath.contains("/src/test/") && !it.unixPath.contains("/src/androidTest/") && it.name != "InMemoryKeyMaterialProvider.kt" }
            .filter { f -> f.readLines().any { it.contains("InMemoryKeyMaterialProvider") && !it.trim().startsWith("//") && !it.trim().startsWith("*") } }
        assertTrue("InMemoryKeyMaterialProvider referenced from production code: $hits", hits.isEmpty())
    }

    @Test fun noPlainSharedPreferencesHoldPinsOrKeys() {
        val hits = files("kt").filter { !it.unixPath.contains("/src/test/") && !it.unixPath.contains("/src/androidTest/") }
            .filter { f -> f.readLines().any { l -> l.contains("putString(") && Regex("(?i)pin|password|secret|key\\b").containsMatchIn(l.substringAfter("putString(").substringBefore(",")) } }
        assertTrue("Possible secret stored in SharedPreferences: $hits", hits.isEmpty())
    }

    /**
     * Every <application>/<activity>/<service>/<receiver>/<provider> in every manifest must name a class that really
     * exists. Relative names (".Foo") resolve against the module's `namespace`, NOT against the source package; a mismatch
     * compiles fine and then crashes at process start with ClassNotFoundException (this exact bug shipped once).
     */
    @Test fun everyManifestComponentResolvesToARealClass() {
        val manifests = files("xml").filter { it.name == "AndroidManifest.xml" && it.unixPath.contains("/src/") }
        assertTrue("no manifests found", manifests.isNotEmpty())
        val tag = Regex("<(application|activity|service|receiver|provider)\\b[^>]*?android:name=\"([^\"]+)\"")
        val sources = files("kt").filter { !it.unixPath.contains("/src/test/") && !it.unixPath.contains("/src/androidTest/") }
        val problems = mutableListOf<String>()
        for (m in manifests) {
            val module = m.unixPath.substringBefore("/src/")
            val gradle = File(module, "build.gradle.kts").takeIf { it.isFile } ?: continue
            val ns = Regex("namespace\\s*=\\s*\"([^\"]+)\"").find(gradle.readText())?.groupValues?.get(1) ?: continue
            for (match in tag.findAll(m.readText())) {
                val raw = match.groupValues[2]
                val fqcn = when { raw.startsWith(".") -> ns + raw; !raw.contains('.') -> "$ns.$raw"; else -> raw }
                if (fqcn.startsWith("android.") || fqcn.startsWith("androidx.") || fqcn.startsWith("com.google.")) continue
                val pkg = fqcn.substringBeforeLast('.'); val cls = fqcn.substringAfterLast('.')
                val ok = sources.any { f -> f.name == "$cls.kt" && f.readLines().any { it.trim() == "package $pkg" } } ||
                         sources.any { f -> f.readLines().any { it.trim() == "package $pkg" } && f.readText().contains(Regex("(class|object)\\s+$cls\\b")) }
                if (!ok) problems += "${m.relativeTo(root)}: '$raw' resolves to $fqcn, which does not exist"
            }
        }
        assertTrue("Manifest names unresolvable classes:\n" + problems.joinToString("\n"), problems.isEmpty())
    }
}
