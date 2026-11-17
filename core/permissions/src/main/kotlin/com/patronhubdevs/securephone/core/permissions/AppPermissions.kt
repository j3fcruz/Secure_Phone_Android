package com.patronhubdevs.securephone.core.permissions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/** Every runtime permission the app can ask for, with the reason shown to the user (mirrors PERMISSIONS.md). */
enum class AppPermission(val manifestName: String, val title: String, val reason: String, val minSdk: Int = 1) {
    CALL_PHONE(Manifest.permission.CALL_PHONE, "Place calls",
        "Needed to start calls from the dial pad and contacts."),
    READ_PHONE_STATE(Manifest.permission.READ_PHONE_STATE, "SIM selection",
        "Needed only to list your SIMs so you can choose which one to call with."),
    READ_CONTACTS(Manifest.permission.READ_CONTACTS, "Contacts",
        "Needed to show caller names/photos and search contacts. Contacts are read on demand and never copied to app storage."),
    WRITE_CALL_LOG(Manifest.permission.WRITE_CALL_LOG, "Clear system call log (optional)",
        "Needed only if you choose to also delete entries from Android's own call log. The app never reads that log."),
    POST_NOTIFICATIONS(Manifest.permission.POST_NOTIFICATIONS, "Call notifications",
        "Needed to show incoming/ongoing call notifications.", minSdk = 33);

    val isApplicable: Boolean get() = Build.VERSION.SDK_INT >= minSdk
}

object Permissions {
    fun isGranted(context: Context, p: AppPermission): Boolean =
        !p.isApplicable || ContextCompat.checkSelfPermission(context, p.manifestName) == PackageManager.PERMISSION_GRANTED
}
