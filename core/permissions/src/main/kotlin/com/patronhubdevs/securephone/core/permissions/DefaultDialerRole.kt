package com.patronhubdevs.securephone.core.permissions

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telecom.TelecomManager

/** What works without the default-dialer role (shown to the user in "limited mode"). */
object LimitedMode {
    val availableWithoutRole = listOf(
        "Dial pad, T9 search, contacts and favorites",
        "Placing calls (Android shows its own call screen)",
        "Managing your blocklist",
        "Encrypted backup and restore, app lock",
    )
    val requiresRole = listOf(
        "This app's incoming, outgoing and in-call screens",
        "Recording calls in the encrypted private history",
        "Hold, merge, swap, mute and audio-route controls inside this app",
        "Blocking incoming calls from your blocklist (also needs the call-screening role on Android 10+)",
    )
}

/** Default dialer and call-screening roles via [RoleManager] (API 29+) with the legacy dialer intent below that. */
class DefaultDialerRole(private val context: Context) {
    private val roles: RoleManager? = if (Build.VERSION.SDK_INT >= 29) context.getSystemService(RoleManager::class.java) else null

    fun isDefaultDialer(): Boolean =
        if (Build.VERSION.SDK_INT >= 29) roles?.isRoleHeld(RoleManager.ROLE_DIALER) == true
        else context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage == context.packageName

    /** Null when the system offers no way to request the role. Launch with StartActivityForResult. */
    fun dialerRequestIntent(): Intent? =
        if (Build.VERSION.SDK_INT >= 29) roles?.takeIf { it.isRoleAvailable(RoleManager.ROLE_DIALER) }?.createRequestRoleIntent(RoleManager.ROLE_DIALER)
        else Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)

    fun isCallScreeningHeld(): Boolean =
        if (Build.VERSION.SDK_INT >= 29) roles?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true else isDefaultDialer()

    fun callScreeningRequestIntent(): Intent? =
        if (Build.VERSION.SDK_INT >= 29) roles?.takeIf { it.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) }?.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING) else null
}
