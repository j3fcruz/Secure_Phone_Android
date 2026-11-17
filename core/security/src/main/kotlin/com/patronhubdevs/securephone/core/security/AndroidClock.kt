package com.patronhubdevs.securephone.core.security

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.patronhubdevs.securephone.core.crypto.TrustedClock

/** elapsedRealtime is monotonic and includes deep sleep; BOOT_COUNT identifies the boot session (API 24+). */
class AndroidClock(private val context: Context) : TrustedClock {
    override fun elapsedRealtimeMs(): Long = SystemClock.elapsedRealtime()
    override fun wallClockMs(): Long = System.currentTimeMillis()
    override fun bootId(): String =
        try { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT).toString() } catch (e: Settings.SettingNotFoundException) { "unknown" }
}
