package com.patronhubdevs.securephone.app

import android.content.Context

/** RELEASE builds: no log sink and no crash reporter. SafeLog calls are no-ops, so nothing reaches logcat. */
object DebugLogging {
    fun install() = Unit
    fun installEarly(base: Context) = Unit
    fun isCrashProcess(): Boolean = false
}
