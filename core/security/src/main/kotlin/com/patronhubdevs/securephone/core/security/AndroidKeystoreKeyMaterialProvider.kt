package com.patronhubdevs.securephone.core.security

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import com.patronhubdevs.securephone.core.crypto.CryptoOperationException
import com.patronhubdevs.securephone.core.crypto.KeyInvalidatedException
import com.patronhubdevs.securephone.core.crypto.KeyMaterialProvider
import com.patronhubdevs.securephone.core.crypto.KeyProtection
import com.patronhubdevs.securephone.core.crypto.UnknownKeyVersionException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory

/**
 * Android Keystore backed, versioned key material.
 *
 * - AES-256-GCM key ("pds.aead.vN") with randomized encryption REQUIRED (the Keystore generates every IV).
 * - HMAC-SHA256 key ("pds.blind.vN") for blind indexes.
 * - Not bound to user authentication: calls must be recordable/screenable while the device is locked. The
 *   app-lock PIN/biometric gates the UI, not these keys (see SECURITY.md "What the PIN protects").
 * - StrongBox is requested first; if the device has none we fall back to the TEE. We never fall back to
 *   software keys: if the Keystore cannot generate a key, creation fails loudly and the actual protection
 *   level is exposed via [protection] for display in Privacy & Security.
 */
class AndroidKeystoreKeyMaterialProvider(private val preferStrongBox: Boolean = true) : KeyMaterialProvider {
    private val lock = Any()
    private val ks: KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }

    override val protection: KeyProtection
        get() = synchronized(lock) {
            try {
                val key = aeadKey(currentVersion())
                val info = SecretKeyFactory.getInstance(key.algorithm, PROVIDER).getKeySpec(key, KeyInfo::class.java) as KeyInfo
                if (Build.VERSION.SDK_INT >= 31) when (info.securityLevel) {
                    KeyProperties.SECURITY_LEVEL_STRONGBOX -> KeyProtection.HARDWARE_STRONGBOX
                    KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT -> KeyProtection.HARDWARE_TEE
                    else -> KeyProtection.SOFTWARE
                } else @Suppress("DEPRECATION") if (info.isInsideSecureHardware) KeyProtection.HARDWARE_TEE else KeyProtection.SOFTWARE
            } catch (e: Exception) {
                KeyProtection.SOFTWARE // pessimistic: report the weakest level when it cannot be determined
            }
        }

    override fun availableVersions(): List<Int> = synchronized(lock) { versions() }

    override fun currentVersion(): Int = synchronized(lock) { versions().lastOrNull() ?: create(1) }

    override fun createNextVersion(): Int = synchronized(lock) { create((versions().lastOrNull() ?: 0) + 1) }

    override fun retireVersion(version: Int) = synchronized(lock) {
        runCatching { ks.deleteEntry(aeadAlias(version)) }
        runCatching { ks.deleteEntry(blindAlias(version)) }
        Unit
    }

    override fun aeadKey(version: Int): SecretKey = fetch(aeadAlias(version), version)

    override fun blindKey(version: Int): SecretKey = fetch(blindAlias(version), version)

    private fun versions(): List<Int> =
        ks.aliases().toList().mapNotNull { a -> a.removePrefix(AEAD_PREFIX).takeIf { a.startsWith(AEAD_PREFIX) }?.toIntOrNull() }.sorted()

    private fun fetch(alias: String, version: Int): SecretKey {
        try {
            if (!ks.containsAlias(alias)) throw UnknownKeyVersionException(version)
            return ks.getKey(alias, null) as? SecretKey ?: throw KeyInvalidatedException()
        } catch (e: UnrecoverableKeyException) {
            throw KeyInvalidatedException(e)
        } catch (e: GeneralSecurityException) {
            throw KeyInvalidatedException(e)
        }
    }

    private fun create(version: Int): Int {
        try {
            generate(KeyProperties.KEY_ALGORITHM_AES, aeadAlias(version)) { strongBox ->
                KeyGenParameterSpec.Builder(aeadAlias(version), KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(256)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .also { if (strongBox && Build.VERSION.SDK_INT >= 28) it.setIsStrongBoxBacked(true) }
                    .build()
            }
            generate(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, blindAlias(version)) { strongBox ->
                KeyGenParameterSpec.Builder(blindAlias(version), KeyProperties.PURPOSE_SIGN)
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .also { if (strongBox && Build.VERSION.SDK_INT >= 28) it.setIsStrongBoxBacked(true) }
                    .build()
            }
            return version
        } catch (e: GeneralSecurityException) {
            throw CryptoOperationException(e)
        } catch (e: ProviderException) {
            throw CryptoOperationException(e)
        }
    }

    private fun generate(algorithm: String, alias: String, spec: (strongBox: Boolean) -> KeyGenParameterSpec) {
        val gen = KeyGenerator.getInstance(algorithm, PROVIDER)
        if (preferStrongBox && Build.VERSION.SDK_INT >= 28) {
            try { gen.init(spec(true)); gen.generateKey(); return }
            catch (e: ProviderException) { /* StrongBoxUnavailableException extends ProviderException: use TEE */ }
        }
        gen.init(spec(false)); gen.generateKey()
    }

    private fun aeadAlias(v: Int) = "$AEAD_PREFIX$v"
    private fun blindAlias(v: Int) = "$BLIND_PREFIX$v"

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val AEAD_PREFIX = "pds.aead.v"
        const val BLIND_PREFIX = "pds.blind.v"
    }
}
