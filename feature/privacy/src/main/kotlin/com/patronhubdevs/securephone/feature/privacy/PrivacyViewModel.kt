package com.patronhubdevs.securephone.feature.privacy

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.DocumentsContract
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.securephone.core.crypto.AuthResult
import com.patronhubdevs.securephone.core.crypto.AutoLockTimeout
import com.patronhubdevs.securephone.core.crypto.BackupException
import com.patronhubdevs.securephone.core.crypto.BackupPasswordPolicy
import com.patronhubdevs.securephone.core.crypto.BackupStage
import com.patronhubdevs.securephone.core.crypto.ChangePinResult
import com.patronhubdevs.securephone.core.crypto.CryptoException
import com.patronhubdevs.securephone.core.crypto.KeyMaterialProvider
import com.patronhubdevs.securephone.core.crypto.KeyProtection
import com.patronhubdevs.securephone.core.crypto.PinAuthenticator
import com.patronhubdevs.securephone.core.crypto.PinPolicy
import com.patronhubdevs.securephone.core.crypto.PinSetResult
import com.patronhubdevs.securephone.core.crypto.PinViolation
import com.patronhubdevs.securephone.core.crypto.wipe
import com.patronhubdevs.securephone.core.database.repo.BackupService
import com.patronhubdevs.securephone.core.database.repo.CallHistoryRepository
import com.patronhubdevs.securephone.core.database.repo.KeyMigrationService
import com.patronhubdevs.securephone.core.security.AppLockController
import com.patronhubdevs.securephone.core.security.BiometricUnlockManager
import com.patronhubdevs.securephone.core.security.LockAwareViewModel
import com.patronhubdevs.securephone.core.security.SecuritySettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class PrivacyUiState(
    val pinSet: Boolean = false,
    val biometric: BiometricUnlockManager.Availability = BiometricUnlockManager.Availability.UNSUPPORTED,
    val biometricEnabled: Boolean = false,
    val autoLock: AutoLockTimeout = AutoLockTimeout.MINUTE_1,
    val secureScreens: Boolean = true,
    val keyProtection: KeyProtection? = null,
    val keyVersions: List<Int> = emptyList(),
    val hasNetworkPermission: Boolean = false,
    val working: Boolean = false,
    val stage: BackupStage? = null,
    val message: String? = null,
    val error: String? = null,
)

@HiltViewModel
class PrivacyViewModel @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val pin: PinAuthenticator,
    private val biometric: BiometricUnlockManager,
    private val lockController: AppLockController,
    private val settings: SecuritySettings,
    private val keys: KeyMaterialProvider,
    private val migration: KeyMigrationService,
    private val backup: BackupService,
    private val history: CallHistoryRepository,
) : LockAwareViewModel(lockController) {

    private val _state = MutableStateFlow(PrivacyUiState())
    val state: StateFlow<PrivacyUiState> = _state.asStateFlow()
    private var pendingBackupPassword: CharArray? = null

    fun refresh() = viewModelScope.launch {
        val (prot, versions) = withContext(Dispatchers.IO) { runCatching { keys.protection to keys.availableVersions() }.getOrDefault(null to emptyList()) }
        _state.update {
            it.copy(pinSet = pin.isPinSet(), biometric = biometric.availability(), biometricEnabled = biometric.isEnabled(),
                autoLock = lockController.autoLockTimeout, secureScreens = settings.secureScreens, keyProtection = prot,
                keyVersions = versions, hasNetworkPermission = declaresInternet())
        }
    }

    /** Runtime transparency check: reads the INSTALLED package's permission list. */
    private fun declaresInternet(): Boolean = runCatching {
        ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions?.contains("android.permission.INTERNET") == true
    }.getOrDefault(false)

    // ---- PIN ------------------------------------------------------------------------------------------------
    fun setPin(pinText: String, confirm: String, onResult: (String?) -> Unit) = viewModelScope.launch {
        if (pinText != confirm) { onResult("PINs do not match"); return@launch }
        val result = withContext(Dispatchers.Default) { pin.setPin(pinText.toCharArray()) }
        when (result) {
            PinSetResult.Ok -> { lockController.onPinConfigured(); refresh(); onResult(null) }
            PinSetResult.AlreadySet -> onResult("A PIN is already set")
            is PinSetResult.Rejected -> onResult(describe(result.violations))
        }
    }

    fun changePin(current: String, new: String, confirm: String, onResult: (String?) -> Unit) = viewModelScope.launch {
        if (new != confirm) { onResult("New PINs do not match"); return@launch }
        val r = withContext(Dispatchers.Default) { pin.changePin(current.toCharArray(), new.toCharArray()) }
        when (r) {
            is ChangePinResult.PolicyRejected -> onResult(describe(r.violations))
            is ChangePinResult.Verified -> onResult(if (r.result == AuthResult.Success) null else describe(r.result))
        }
        refresh()
    }

    fun removePin(current: String, onResult: (String?) -> Unit) = viewModelScope.launch {
        val r = withContext(Dispatchers.Default) { pin.removePin(current.toCharArray()) }
        if (r == AuthResult.Success) { biometric.disable(); lockController.onPinRemoved(); onResult(null) } else onResult(describe(r))
        refresh()
    }

    private fun describe(v: List<PinViolation>): String = when {
        PinViolation.NON_DIGIT in v -> "Use digits only"
        PinViolation.TOO_SHORT in v -> "Use at least ${PinPolicy.MIN_LENGTH} digits"
        PinViolation.TOO_LONG in v -> "Use at most ${PinPolicy.MAX_LENGTH} digits"
        PinViolation.REPEATED_DIGITS in v -> "Avoid repeating the same digit"
        PinViolation.SEQUENTIAL_DIGITS in v -> "Avoid sequences like 123456"
        else -> "Choose a less common PIN"
    }

    private fun describe(r: AuthResult): String = when (r) {
        AuthResult.Success -> ""
        is AuthResult.WrongPin -> if (r.lockoutMs > 0) "Wrong PIN. Try again in ${seconds(r.lockoutMs)}" else "Wrong PIN. ${r.remainingFreeAttempts} attempts left before a delay"
        is AuthResult.LockedOut -> "Too many attempts. Try again in ${seconds(r.remainingMs)}"
        AuthResult.NotConfigured -> "No PIN is set"
        AuthResult.RecordUnreadable -> "The PIN data cannot be read. Clearing the app's storage is the only way to reset it, which deletes all private data."
    }

    private fun seconds(ms: Long): String = if (ms >= 60_000) "${(ms + 59_999) / 60_000} min" else "${(ms + 999) / 1000} s"

    // ---- biometrics / lock settings ---------------------------------------------------------------------------
    fun enableBiometric(activity: FragmentActivity) = biometric.enable(activity, "Enable biometric unlock", "Cancel") { o ->
        _state.update { it.copy(message = if (o == BiometricUnlockManager.Outcome.Success) "Biometric unlock enabled" else null,
            error = if (o == BiometricUnlockManager.Outcome.Failed || o == BiometricUnlockManager.Outcome.LockedOut) "Biometric unlock could not be enabled" else null) }
        refresh()
    }
    fun disableBiometric() { biometric.disable(); refresh() }
    fun setAutoLock(t: AutoLockTimeout) { lockController.autoLockTimeout = t; refresh() }
    fun setSecureScreens(v: Boolean) { settings.secureScreens = v; refresh() }
    fun lockNow() = lockController.lockNow()
    fun consumeMessages() = _state.update { it.copy(message = null, error = null) }

    // ---- key rotation -----------------------------------------------------------------------------------------
    fun rotateKey() = viewModelScope.launch {
        _state.update { it.copy(working = true, message = null, error = null) }
        try {
            val r = migration.rotate()
            _state.update { it.copy(working = false, message = if (r.failed == 0) "Encryption key rotated; ${r.migrated} records re-encrypted" else null,
                error = if (r.failed > 0) "${r.failed} items could not be migrated. The previous key was kept so nothing is lost." else null) }
        } catch (e: CryptoException) { _state.update { it.copy(working = false, error = "Key rotation failed: secure key storage is unavailable") } }
        refresh()
    }

    // ---- backup -----------------------------------------------------------------------------------------------
    /** Step 1 of export: validates and parks the password until the user picks a destination file. */
    fun stageBackupPassword(password: String, confirm: String): String? {
        if (password != confirm) return "Passwords do not match"
        if (!BackupPasswordPolicy.isAcceptable(password.toCharArray())) return "Use at least ${BackupPasswordPolicy.MIN_CODE_POINTS} characters"
        pendingBackupPassword?.wipe(); pendingBackupPassword = password.toCharArray(); return null
    }

    fun cancelPendingBackup() { pendingBackupPassword?.wipe(); pendingBackupPassword = null }

    fun exportTo(uri: Uri) = viewModelScope.launch {
        val pw = pendingBackupPassword ?: return@launch; pendingBackupPassword = null
        _state.update { it.copy(working = true, stage = null, message = null, error = null) }
        try {
            val report = ctx.contentResolver.openOutputStream(uri, "wt")?.use { out -> backup.export(pw, out) { st -> _state.update { it.copy(stage = st) } } }
                ?: throw java.io.IOException()
            _state.update { it.copy(working = false, stage = null, message = "Backup saved: ${report.calls} calls, ${report.blocked} blocked, ${report.favorites} favorites" +
                if (report.unreadableSkipped > 0) " (${report.unreadableSkipped} unreadable entries skipped)" else "") }
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(ctx.contentResolver, uri) }          // never leave a partial backup behind
            _state.update { it.copy(working = false, stage = null, error = backupError(e)) }
        }
    }

    fun restoreFrom(uri: Uri, password: String) = viewModelScope.launch {
        _state.update { it.copy(working = true, stage = null, message = null, error = null) }
        try {
            val r = ctx.contentResolver.openInputStream(uri)?.use { input -> backup.restore(input, password.toCharArray()) { st -> _state.update { it.copy(stage = st) } } }
                ?: throw java.io.IOException()
            _state.update { it.copy(working = false, stage = null, message = "Restored: ${r.callsAdded} calls, ${r.blockedAdded} blocked, ${r.favoritesAdded} favorites added; " +
                "${r.callsSkipped + r.blockedSkipped + r.favoritesSkipped} already present were left untouched") }
        } catch (e: Exception) { _state.update { it.copy(working = false, stage = null, error = backupError(e)) } }
    }

    private fun backupError(e: Exception): String = when (e) {
        is BackupException.WrongPassword -> "Wrong password, or the backup header is damaged. Nothing was changed."
        is BackupException.Corrupted -> "This backup is corrupted or has been modified. Nothing was changed."
        is BackupException.NotABackup -> "This file is not a Secure Phone backup."
        is BackupException.UnsupportedVersion -> "This backup was made by a newer, unsupported version of the app."
        is BackupException.InvalidParameters -> "This backup has invalid settings and was rejected."
        is BackupException.TooLarge -> "This file is too large to be a valid backup."
        is BackupException.WeakPassword -> "The backup password is too short."
        is java.io.IOException -> "The file could not be read or written."
        else -> "The backup operation failed. Nothing was changed."
    }

    override fun onLocked() { pendingBackupPassword?.wipe(); pendingBackupPassword = null; _state.update { it.copy(message = null, error = null) } }
    override fun onCleared() { pendingBackupPassword?.wipe() }
}
