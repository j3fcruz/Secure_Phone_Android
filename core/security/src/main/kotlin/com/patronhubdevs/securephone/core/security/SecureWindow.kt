package com.patronhubdevs.securephone.core.security

import android.app.Activity
import android.os.Build
import android.view.WindowManager

object SecureWindow {
    /** Applies/clears FLAG_SECURE and disables the recents screenshot (API 33+). */
    fun apply(activity: Activity, secure: Boolean) {
        if (secure) activity.window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= 33) activity.setRecentsScreenshotEnabled(!secure)
    }
}
