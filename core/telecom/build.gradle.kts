plugins {
    alias(libs.plugins.android.library); alias(libs.plugins.kotlin.android); alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)   // required because this module contains @AndroidEntryPoint services
}
android { namespace = "com.patronhubdevs.securephone.core.telecom" }
dependencies {
    api(project(":core:common"))
    implementation(project(":core:database"))
    implementation(project(":core:permissions"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    androidTestImplementation(libs.junit); androidTestImplementation(libs.androidx.test.runner); androidTestImplementation(libs.androidx.test.ext.junit)
}
