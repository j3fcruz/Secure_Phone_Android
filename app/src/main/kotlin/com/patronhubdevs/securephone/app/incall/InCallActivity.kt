package com.patronhubdevs.securephone.app.incall

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.patronhubdevs.securephone.core.design.AppSettings
import com.patronhubdevs.securephone.core.design.PatronTheme
import com.patronhubdevs.securephone.core.security.SecureWindow
import com.patronhubdevs.securephone.core.security.SecuritySettings
import com.patronhubdevs.securephone.core.telecom.InCallController
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Incoming / outgoing / active call screen. Shown over the lock screen (calls never require unlocking the app)
 * and independent of the app-lock state: it displays only the live call, never history or contacts lists.
 */
@AndroidEntryPoint
class InCallActivity : ComponentActivity() {
    @Inject lateinit var controller: InCallController
    @Inject lateinit var appSettings: AppSettings
    @Inject lateinit var securitySettings: SecuritySettings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        SecureWindow.apply(this, securitySettings.secureScreens)
        enableEdgeToEdge()
        setContent {
            val ui by appSettings.ui.collectAsState()
            PatronTheme(ui) { InCallScreen(controller) { finishAndRemoveTask() } }
        }
    }
}
