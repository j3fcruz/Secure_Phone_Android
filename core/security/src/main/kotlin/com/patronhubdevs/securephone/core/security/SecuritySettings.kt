package com.patronhubdevs.securephone.core.security

import android.content.Context
import com.patronhubdevs.securephone.core.crypto.AutoLockTimeout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Non-secret security preferences (never contains PINs, keys or data). Excluded from backup/transfer. */
class SecuritySettings(context: Context) {
    private val prefs = context.getSharedPreferences("security_settings", Context.MODE_PRIVATE)

    var autoLockTimeout: AutoLockTimeout
        get() = AutoLockTimeout.fromName(prefs.getString("auto_lock", null))
        set(v) { prefs.edit().putString("auto_lock", v.name).apply() }

    /** FLAG_SECURE (blocks screenshots/recents thumbnails/screen recording of app UI). Default ON. */
    private val _secureScreens = MutableStateFlow(prefs.getBoolean("secure_screens", true))
    val secureScreensFlow: StateFlow<Boolean> = _secureScreens.asStateFlow()
    var secureScreens: Boolean
        get() = _secureScreens.value
        set(v) { prefs.edit().putBoolean("secure_screens", v).apply(); _secureScreens.value = v }
}
