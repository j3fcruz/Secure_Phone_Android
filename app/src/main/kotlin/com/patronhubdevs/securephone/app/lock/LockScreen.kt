package com.patronhubdevs.securephone.app.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.securephone.core.crypto.AuthResult
import com.patronhubdevs.securephone.core.crypto.PinAuthenticator
import com.patronhubdevs.securephone.core.design.Spacing
import com.patronhubdevs.securephone.core.security.AppLockController
import com.patronhubdevs.securephone.core.security.BiometricUnlockManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class LockUi(val message: String? = null, val busy: Boolean = false, val biometricReady: Boolean = false)

@HiltViewModel
class LockViewModel @Inject constructor(
    private val lock: AppLockController, private val biometric: BiometricUnlockManager, private val pin: PinAuthenticator,
) : ViewModel() {
    private val _ui = MutableStateFlow(LockUi(biometricReady = biometric.isEnabled() && biometric.availability() == BiometricUnlockManager.Availability.AVAILABLE))
    val ui: StateFlow<LockUi> = _ui.asStateFlow()

    fun submit(pinText: String) {
        if (_ui.value.busy || pinText.isEmpty()) return
        _ui.value = _ui.value.copy(busy = true, message = null)
        viewModelScope.launch {
            val r = withContext(Dispatchers.Default) { lock.authenticate(pinText.toCharArray()) }
            _ui.value = _ui.value.copy(busy = false, message = when (r) {
                AuthResult.Success -> null
                is AuthResult.WrongPin -> if (r.lockoutMs > 0) "Wrong PIN. Try again in ${fmt(r.lockoutMs)}." else "Wrong PIN. ${r.remainingFreeAttempts} attempts left before a delay."
                is AuthResult.LockedOut -> "Too many attempts. Try again in ${fmt(r.remainingMs)}."
                AuthResult.NotConfigured -> null
                AuthResult.RecordUnreadable -> "The PIN data can't be read (keys changed or data damaged). Clearing this app's storage in Android settings is the only recovery and deletes all private data."
            })
        }
    }

    fun biometric(activity: FragmentActivity) {
        if (!_ui.value.biometricReady) return
        biometric.authenticate(activity, "Unlock Secure Phone", "Use PIN") { o ->
            when (o) {
                BiometricUnlockManager.Outcome.Success -> lock.unlockViaBiometric()
                BiometricUnlockManager.Outcome.Invalidated -> _ui.value = _ui.value.copy(biometricReady = false, message = "Biometrics changed, so biometric unlock was turned off. Use your PIN, then re-enable it in Privacy & Security.")
                BiometricUnlockManager.Outcome.LockedOut -> _ui.value = _ui.value.copy(message = "Biometrics are temporarily locked. Use your PIN.")
                else -> {}
            }
        }
    }

    private fun fmt(ms: Long) = if (ms >= 60_000) "${(ms + 59_999) / 60_000} min" else "${(ms + 999) / 1000} s"
}

@Composable
fun LockScreen(vm: LockViewModel = hiltViewModel()) {
    val ui = vm.ui.collectAsStateWithLifecycle().value
    val activity = LocalContext.current as FragmentActivity
    var pin by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (ui.biometricReady) vm.biometric(activity) else runCatching { focus.requestFocus() } }

    Column(Modifier.fillMaxSize().padding(Spacing.l), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.Lock, null, Modifier.padding(bottom = Spacing.m), tint = MaterialTheme.colorScheme.primary)
        Text("Secure Phone is locked", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            pin, { pin = it.filter(Char::isDigit).take(12) }, Modifier.padding(top = Spacing.l).focusRequester(focus),
            label = { Text("PIN") }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { vm.submit(pin); pin = "" }),
            isError = ui.message != null, supportingText = { ui.message?.let { Text(it) } },
        )
        Button({ vm.submit(pin); pin = "" }, Modifier.padding(top = Spacing.m), enabled = pin.length >= 6 && !ui.busy) { Text(if (ui.busy) "Checking…" else "Unlock") }
        if (ui.biometricReady) OutlinedButton({ vm.biometric(activity) }, Modifier.padding(top = Spacing.s)) {
            Icon(Icons.Default.Fingerprint, null, Modifier.padding(end = Spacing.s)); Text("Use biometrics")
        }
        Text("Incoming calls can still be answered while locked.", Modifier.padding(top = Spacing.l), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
