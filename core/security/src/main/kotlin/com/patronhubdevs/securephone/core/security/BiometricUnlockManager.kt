package com.patronhubdevs.securephone.core.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.patronhubdevs.securephone.core.common.log.SafeLog
import com.patronhubdevs.securephone.core.crypto.SecureBlobStore
import com.patronhubdevs.securephone.core.crypto.wipe
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Strong-biometric app unlock that is CRYPTOGRAPHICALLY bound to a successful biometric check:
 * a Keystore AES key requires per-use biometric authentication (CryptoObject). Enabling encrypts a random
 * token with that key; unlocking must decrypt it, which Keystore only permits after a real BIOMETRIC_STRONG
 * authentication. The key is invalidated when biometrics are (re-)enrolled, which disables biometric unlock
 * until the user enables it again (PIN stays the fallback). Device-credential fallback is deliberately NOT
 * allowed (it cannot be combined with CryptoObject on API < 30 and weakens the guarantee).
 */
class BiometricUnlockManager(private val context: Context, private val store: SecureBlobStore) {

    enum class Availability { AVAILABLE, NO_HARDWARE, HARDWARE_UNAVAILABLE, NOT_ENROLLED, SECURITY_UPDATE_REQUIRED, UNSUPPORTED }

    sealed interface Outcome {
        data object Success : Outcome
        data object Cancelled : Outcome
        data object LockedOut : Outcome
        /** Biometric set changed; biometric unlock was disabled and must be re-enabled. */
        data object Invalidated : Outcome
        data object Failed : Outcome
    }

    private val ks: KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun availability(): Availability = when (BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG)) {
        BiometricManager.BIOMETRIC_SUCCESS -> Availability.AVAILABLE
        BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> Availability.NO_HARDWARE
        BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> Availability.HARDWARE_UNAVAILABLE
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> Availability.NOT_ENROLLED
        BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED -> Availability.SECURITY_UPDATE_REQUIRED
        else -> Availability.UNSUPPORTED
    }

    fun isEnabled(): Boolean = store.read(TOKEN) != null && runCatching { ks.containsAlias(ALIAS) }.getOrDefault(false)

    fun disable() {
        runCatching { ks.deleteEntry(ALIAS) }
        store.delete(TOKEN)
    }

    fun enable(activity: FragmentActivity, title: String, negative: String, onResult: (Outcome) -> Unit) {
        if (availability() != Availability.AVAILABLE) { onResult(Outcome.Failed); return }
        disable()
        val cipher = try {
            createKey()
            Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        } catch (e: GeneralSecurityException) { disable(); onResult(Outcome.Failed); return }
          catch (e: ProviderException) { disable(); onResult(Outcome.Failed); return }

        prompt(activity, title, negative, cipher, onResult) { c ->
            val token = ByteArray(32).also(SecureRandom()::nextBytes)
            try {
                val ct = c.doFinal(token)
                store.write(TOKEN, c.iv + ct)
                Outcome.Success
            } catch (e: GeneralSecurityException) { disable(); Outcome.Failed } finally { token.wipe() }
        }
    }

    fun authenticate(activity: FragmentActivity, title: String, negative: String, onResult: (Outcome) -> Unit) {
        val blob = store.read(TOKEN)
        if (blob == null || blob.size < IV_LEN + 16 || availability() != Availability.AVAILABLE) { onResult(Outcome.Failed); return }
        val iv = blob.copyOfRange(0, IV_LEN); val ct = blob.copyOfRange(IV_LEN, blob.size)
        val cipher = try {
            Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
        } catch (e: KeyPermanentlyInvalidatedException) {
            disable(); onResult(Outcome.Invalidated); return
        } catch (e: GeneralSecurityException) { onResult(Outcome.Failed); return }

        prompt(activity, title, negative, cipher, onResult) { c ->
            try { c.doFinal(ct).wipe(); Outcome.Success } catch (e: GeneralSecurityException) { Outcome.Failed }
        }
    }

    private fun prompt(activity: FragmentActivity, title: String, negative: String, cipher: Cipher,
                       onResult: (Outcome) -> Unit, onSuccess: (Cipher) -> Outcome) {
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                val c = result.cryptoObject?.cipher
                onResult(if (c == null) Outcome.Failed else onSuccess(c))
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                SafeLog.d(TAG, "Biometric prompt ended with an error")
                onResult(when (errorCode) {
                    BiometricPrompt.ERROR_USER_CANCELED, BiometricPrompt.ERROR_NEGATIVE_BUTTON, BiometricPrompt.ERROR_CANCELED -> Outcome.Cancelled
                    BiometricPrompt.ERROR_LOCKOUT, BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> Outcome.LockedOut
                    else -> Outcome.Failed
                })
            }
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setNegativeButtonText(negative)
            .setAllowedAuthenticators(BIOMETRIC_STRONG)
            .setConfirmationRequired(false)
            .build()
        BiometricPrompt(activity, ContextCompat.getMainExecutor(context), callback)
            .authenticate(info, BiometricPrompt.CryptoObject(cipher))
    }

    private fun key(): SecretKey = ks.getKey(ALIAS, null) as? SecretKey ?: throw java.security.KeyStoreException("missing key")

    private fun createKey() {
        fun spec(strongBox: Boolean) = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
            .also {
                if (Build.VERSION.SDK_INT >= 30) it.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
                else @Suppress("DEPRECATION") it.setUserAuthenticationValidityDurationSeconds(-1)
                if (strongBox && Build.VERSION.SDK_INT >= 28) it.setIsStrongBoxBacked(true)
            }.build()
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        if (Build.VERSION.SDK_INT >= 28) {
            try { gen.init(spec(true)); gen.generateKey(); return } catch (e: ProviderException) { /* no StrongBox: TEE */ }
        }
        gen.init(spec(false)); gen.generateKey()
    }

    private companion object {
        const val ALIAS = "pds.biometric.v1"
        const val TOKEN = "biometric.token"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LEN = 12
        const val TAG = "Biometric"
    }
}
