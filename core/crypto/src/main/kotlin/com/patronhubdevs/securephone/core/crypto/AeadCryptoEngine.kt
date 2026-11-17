package com.patronhubdevs.securephone.core.crypto

import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import javax.crypto.AEADBadTagException
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.IllegalBlockSizeException
import javax.crypto.spec.GCMParameterSpec

/**
 * AES-256-GCM using only the platform JCA provider (Android Keystore in production).
 *
 * Nonce policy: on encryption we NEVER supply an IV. The provider generates a fresh random 96-bit IV
 * (Android Keystore enforces this via setRandomizedEncryptionRequired(true)); we read it back with
 * Cipher.getIV() and store it in the envelope. Random 96-bit nonces are safe up to ~2^32 messages per key
 * (NIST SP 800-38D); key rotation bounds this far below that for this app's data volumes.
 */
class AeadCryptoEngine(private val keys: KeyMaterialProvider) {

    /** @param context purpose/row binding, e.g. "call:{externalId}". Must be identical at decrypt time. */
    fun encrypt(plaintext: ByteArray, context: ByteArray): ByteArray {
        val version = keys.currentVersion()
        require(version in 1..Envelope.MAX_KEY_VERSION)
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, keys.aeadKey(version))
            val iv = cipher.iv ?: throw CryptoOperationException()
            if (iv.size != Envelope.IV_LEN) throw CryptoOperationException()
            cipher.updateAAD(buildAad(Envelope.header(Envelope.FORMAT_V1, version, iv), context))
            val body = cipher.doFinal(plaintext)
            return Envelope(Envelope.FORMAT_V1, version, iv, body).serialize()
        } catch (e: CryptoException) {
            throw e
        } catch (e: InvalidKeyException) {
            throw KeyInvalidatedException(e)
        } catch (e: GeneralSecurityException) {
            throw CryptoOperationException(e)
        }
    }

    fun decrypt(envelope: ByteArray, context: ByteArray): ByteArray {
        val env = Envelope.parse(envelope)
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, keys.aeadKey(env.keyVersion), GCMParameterSpec(Envelope.TAG_LEN * 8, env.iv))
            cipher.updateAAD(buildAad(env.headerBytes(), context))
            return cipher.doFinal(env.body)
        } catch (e: CryptoException) {
            throw e
        } catch (e: AEADBadTagException) {
            throw AuthenticationFailedException()
        } catch (e: BadPaddingException) {
            throw AuthenticationFailedException()
        } catch (e: IllegalBlockSizeException) {
            throw AuthenticationFailedException()
        } catch (e: InvalidKeyException) {
            throw KeyInvalidatedException(e)
        } catch (e: GeneralSecurityException) {
            throw CryptoOperationException(e)
        }
    }

    /** Decrypts, hands plaintext to [block], and wipes it afterwards (minimises plaintext lifetime). */
    inline fun <T> decryptUse(envelope: ByteArray, context: ByteArray, block: (ByteArray) -> T): T {
        val plain = decrypt(envelope, context)
        try { return block(plain) } finally { plain.wipe() }
    }

    fun keyVersionOf(envelope: ByteArray): Int = Envelope.parse(envelope).keyVersion

    fun isCurrent(envelope: ByteArray): Boolean = keyVersionOf(envelope) == keys.currentVersion()

    /** Re-encrypts under the current key version; returns null if already current. Used by key migration. */
    fun reencryptToCurrent(envelope: ByteArray, context: ByteArray): ByteArray? {
        if (isCurrent(envelope)) return null
        return decryptUse(envelope, context) { encrypt(it, context) }
    }

    companion object { private const val TRANSFORMATION = "AES/GCM/NoPadding" }
}
