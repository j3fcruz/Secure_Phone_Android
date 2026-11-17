// Pure Kotlin/JVM: only java.security / javax.crypto. No Android, no third-party crypto.
plugins { alias(libs.plugins.kotlin.jvm) }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
dependencies {
    api(project(":core:common"))
    testImplementation(libs.junit)
}

// SourcePolicyTest scans the whole repository (manifests, gradle files, sources).
tasks.withType<Test>().configureEach { systemProperty("repo.root", rootProject.projectDir.absolutePath) }
