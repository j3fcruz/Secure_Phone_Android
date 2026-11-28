import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Release signing: read from an untracked keystore.properties (see BUILD.md). If absent, the release APK is
// left UNSIGNED on purpose; we never silently sign release builds with the debug key.
val keystoreProps = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) }
}

android {
    namespace = "com.patronhubdevs.securephone"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.patronhubdevs.securephone"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    signingConfigs {
        if (keystoreProps.isNotEmpty()) create("release") {
            storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
            storePassword = keystoreProps.getProperty("storePassword")
            keyAlias = keystoreProps.getProperty("keyAlias")
            keyPassword = keystoreProps.getProperty("keyPassword")
        }
    }
    buildTypes {
        debug { isMinifyEnabled = false }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true; buildConfig = true }
    packaging { resources { excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/versions/**") } }
    lint { abortOnError = true; checkReleaseBuilds = true }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:crypto"))
    implementation(project(":core:security"))
    implementation(project(":core:database"))
    implementation(project(":core:permissions"))
    implementation(project(":core:telecom"))
    implementation(project(":core:design"))
    implementation(project(":feature:dialer"))
    implementation(project(":feature:calls"))
    implementation(project(":feature:contacts"))
    implementation(project(":feature:favorites"))
    implementation(project(":feature:blocking"))
    implementation(project(":feature:privacy"))
    implementation(project(":feature:settings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.rules)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// ---------------------------------------------------------------------------------------------------------
// Offline-only enforcement. These tasks inspect the MERGED manifest (which includes every transitive
// library manifest) and the resolved runtime classpath, and FAIL the build on any network permission or
// known networking/analytics/ads library. They never pass vacuously: no merged manifest => failure.
// ---------------------------------------------------------------------------------------------------------
// BEGIN-DENYLIST (SourcePolicyTest ignores this block: it names the things we forbid)
val bannedPermissions = setOf(
    "android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE", "android.permission.ACCESS_WIFI_STATE",
    "android.permission.CHANGE_NETWORK_STATE", "android.permission.CHANGE_WIFI_STATE", "android.permission.ACCESS_ADSERVICES_AD_ID",
    "com.google.android.gms.permission.AD_ID", "android.permission.BLUETOOTH_CONNECT",
)
val bannedGroups = listOf(
    "com.google.firebase", "com.google.android.gms", "com.google.android.play", "com.squareup.okhttp", "com.squareup.okhttp3",
    "com.squareup.retrofit2", "io.ktor", "com.android.volley", "com.github.bumptech.glide", "io.coil-kt", "com.squareup.picasso",
    "io.sentry", "com.microsoft.appcenter", "com.mixpanel", "com.amplitude", "com.facebook", "com.flurry", "io.branch",
    "com.adjust", "com.appsflyer", "com.onesignal", "com.datadoghq", "com.newrelic", "com.bugsnag", "com.google.android.ads",
)
// END-DENYLIST

listOf("debug", "release").forEach { variant ->
    val cap = variant.replaceFirstChar { it.uppercase() }
    val verifyManifest = tasks.register("verifyOfflineManifest$cap") {
        group = "verification"
        description = "Fails if the merged $variant manifest (incl. transitive libraries) requests any network permission."
        dependsOn("process${cap}MainManifest")
        val dir = layout.buildDirectory.dir("intermediates/merged_manifests/$variant")
        doLast {
            val manifests = dir.get().asFile.walkTopDown().filter { it.name == "AndroidManifest.xml" }.toList()
            check(manifests.isNotEmpty()) { "No merged $variant manifest found under ${dir.get().asFile}; cannot verify offline policy" }
            val found = manifests.flatMap { f ->
                Regex("""<uses-permission(?:-sdk-23)?[^>]*android:name="([^"]+)"""").findAll(f.readText()).map { it.groupValues[1] }.toList()
            }.filter { it in bannedPermissions }.distinct()
            check(found.isEmpty()) { "OFFLINE POLICY VIOLATION in merged $variant manifest: $found" }
            println("verifyOfflineManifest$cap: ${manifests.size} merged manifest(s) checked, no network permissions")
        }
    }
    val verifyLibs = tasks.register("verifyNoNetworkLibraries$cap") {
        group = "verification"
        description = "Fails if the $variant runtime classpath contains a networking, analytics, ads or crash-reporting library."
        val cfg = configurations.getByName("${variant}RuntimeClasspath")
        doLast {
            val modules = cfg.incoming.resolutionResult.allComponents.mapNotNull { it.moduleVersion }
            val bad = modules.filter { m -> bannedGroups.any { m.group == it || m.group.startsWith("$it.") } }.map { "${it.group}:${it.name}" }
            check(bad.isEmpty()) { "OFFLINE POLICY VIOLATION: forbidden libraries on $variant classpath: $bad" }
            println("verifyNoNetworkLibraries$cap: ${modules.size} resolved modules checked, none forbidden")
        }
    }
    tasks.matching { it.name == "assemble$cap" }.configureEach { dependsOn(verifyManifest, verifyLibs) }
}
tasks.matching { it.name == "check" }.configureEach { dependsOn("verifyOfflineManifestDebug", "verifyNoNetworkLibrariesDebug") }
