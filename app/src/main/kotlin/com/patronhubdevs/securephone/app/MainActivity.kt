package com.patronhubdevs.securephone.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.patronhubdevs.securephone.app.nav.AppRoot
import com.patronhubdevs.securephone.core.design.AppSettings
import com.patronhubdevs.securephone.core.design.PatronTheme
import com.patronhubdevs.securephone.core.security.AppLockController
import com.patronhubdevs.securephone.core.security.SecureWindow
import com.patronhubdevs.securephone.core.security.SecuritySettings
import androidx.compose.runtime.collectAsState
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * FragmentActivity (not just ComponentActivity) because BiometricPrompt requires it.
 * FLAG_SECURE follows the user's "hide app content" setting and is applied before any content is drawn.
 */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    @Inject lateinit var lock: AppLockController
    @Inject lateinit var appSettings: AppSettings
    @Inject lateinit var securitySettings: SecuritySettings

    private var dialPrefill by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        SecureWindowEarly.apply(this)          // before super/inflation: never show a frame without FLAG_SECURE
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) { securitySettings.secureScreensFlow.collect { SecureWindow.apply(this@MainActivity, it) } }
        }
        setContent {
            val ui by appSettings.ui.collectAsState()
            PatronTheme(ui) {
                AppRoot(lock = lock, settings = appSettings, prefill = dialPrefill, onPrefillConsumed = { dialPrefill = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handleIntent(intent) }

    override fun onUserInteraction() { super.onUserInteraction(); lock.onUserInteraction() }

    /** tel:/ACTION_DIAL/ACTION_VIEW pre-fill the dial pad; nothing is dialed automatically. */
    private fun handleIntent(i: Intent?) {
        if (i?.action == Intent.ACTION_DIAL || i?.action == Intent.ACTION_VIEW) {
            val n = i.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart
            if (!n.isNullOrEmpty()) dialPrefill = n
        }
    }
}

/** Applies FLAG_SECURE from the persisted setting synchronously during onCreate. */
private object SecureWindowEarly {
    fun apply(a: FragmentActivity) { if (SecuritySettings(a).secureScreens) SecureWindow.apply(a, true) }
}
