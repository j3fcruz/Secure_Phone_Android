package com.patronhubdevs.securephone.core.security

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.patronhubdevs.securephone.core.crypto.AuthResult
import com.patronhubdevs.securephone.core.crypto.AutoLockTimeout
import com.patronhubdevs.securephone.core.crypto.LockStateMachine
import com.patronhubdevs.securephone.core.crypto.PinAuthenticator
import com.patronhubdevs.securephone.core.crypto.TrustedClock
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class LockUiState(val isLocked: Boolean, val pinConfigured: Boolean)

/**
 * Bridges Android lifecycle/screen events to the pure [LockStateMachine] and exposes [state].
 * The lock gates the app UI. Incoming-call UI and call handling intentionally do NOT depend on it.
 */
@Singleton
class AppLockController @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val pinAuth: PinAuthenticator,
    private val clock: TrustedClock,
    private val settings: SecuritySettings,
) : DefaultLifecycleObserver {

    private val machine = LockStateMachine(settings.autoLockTimeout, startLocked = true)
    private val handler = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(LockUiState(isLocked = pinAuth.isPinSet(), pinConfigured = pinAuth.isPinSet()))
    val state: StateFlow<LockUiState> = _state.asStateFlow()

    private val ticker = object : Runnable {
        override fun run() { machine.tick(clock.elapsedRealtimeMs()); publish(); handler.postDelayed(this, TICK_MS) }
    }
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { machine.onScreenOff(); publish() }
    }

    /** Call once from Application.onCreate (main thread). */
    fun start() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        ContextCompat.registerReceiver(context, screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_EXPORTED)
        // EXPORTED is deliberate and safe: ACTION_SCREEN_OFF is a protected broadcast only the system can send.
        // (RECEIVER_NOT_EXPORTED on API < 33 requires a permission the system sender lacks, so it never arrived.)
    }

    override fun onStart(owner: LifecycleOwner) {
        machine.onForeground(clock.elapsedRealtimeMs()); publish()
        handler.removeCallbacks(ticker); handler.postDelayed(ticker, TICK_MS)
    }

    override fun onStop(owner: LifecycleOwner) {
        handler.removeCallbacks(ticker)
        machine.onBackground(clock.elapsedRealtimeMs()); publish()
    }

    fun onUserInteraction() = machine.onInteraction(clock.elapsedRealtimeMs())

    /** Blocking (runs PBKDF2): call off the main thread. */
    fun authenticate(pin: CharArray): AuthResult {
        val r = pinAuth.authenticate(pin)
        if (r == AuthResult.Success) { machine.unlock(clock.elapsedRealtimeMs()); publish() }
        return r
    }

    /** Call after a successful BiometricUnlockManager.authenticate(). */
    fun unlockViaBiometric() { machine.unlock(clock.elapsedRealtimeMs()); publish() }

    /** Call after the user has just set a PIN (they are authenticated now). */
    fun onPinConfigured() { machine.unlock(clock.elapsedRealtimeMs()); publish() }

    fun onPinRemoved() = publish()

    fun lockNow() { machine.lock(); publish() }

    var autoLockTimeout: AutoLockTimeout
        get() = settings.autoLockTimeout
        set(v) { settings.autoLockTimeout = v; machine.timeout = v }

    private fun publish() {
        val set = pinAuth.isPinSet()
        val next = LockUiState(isLocked = machine.isLocked && set, pinConfigured = set)
        if (_state.value != next) _state.value = next
    }

    private companion object { const val TICK_MS = 5_000L }
}
