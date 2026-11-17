// Pure Kotlin/JVM module: no Android or third-party dependencies, so its logic is unit-testable on any JVM.
plugins { alias(libs.plugins.kotlin.jvm) }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
dependencies { testImplementation(libs.junit) }
