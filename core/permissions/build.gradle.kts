plugins { alias(libs.plugins.android.library); alias(libs.plugins.kotlin.android) }
android { namespace = "com.patronhubdevs.securephone.core.permissions" }
dependencies { implementation(libs.androidx.core.ktx) }
