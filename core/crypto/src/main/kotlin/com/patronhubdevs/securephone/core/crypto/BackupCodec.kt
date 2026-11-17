package com.patronhubdevs.securephone.core.crypto

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

sealed class BackupException(message: String) : Exception(message) {
    class NotABackup : BackupException("This file is not a PatronHubDevs Secure Phone backup")
    class UnsupportedVersion(val version: Int) : BackupException("Backup was created by an unsupported version")
    class InvalidParameters : BackupException("Backup header contains invalid parameters")
    /** Wrong password OR a damaged header; they are cryptographically indistinguishable. */
    class WrongPassword : BackupException("Wrong password, or the backup header is damaged")
    /** Header/password check passed but the encrypted body failed authentication. */
    class Corrupted : BackupException("Backup is corrupted or has been modified")
    class TooLarge : BackupException("Backup is too large")
    class WeakPassword : BackupException("Backup password is too short")
}

enum class BackupStage { DERIVING_KEY, ENCRYPTING, VERIFYING_PASSWORD, DECRYPTING, DONE }

data class BackupKdfParams(
    val algorithm: KdfAlgorithm = KdfAlgorithm.PBKDF2_HMAC_SHA512,
    val iterations: Int = 600_000,
    val saltLength: Int = 32,
)

object BackupPasswordPolicy {
    const val MIN_CODE_POINTS = 12
    fun isAcceptable(password: CharArray): Boolean = String(password).codePointCount(0, password.size) >= MIN_CODE_POINTS
}

/**
 * Encrypted, authenticated backup container (format version 1).
 *
 *   "PSPB" | ver(1) | kdfId(1) | iterations(4) | saltLen(1) | salt | ivLen(1) | iv(12)
 *          | keyCheck(32) | ciphertextLen(4) | ciphertext||tag(16)
 *
 * KDF (PBKDF2-HMAC-SHA512 by default, 600k iterations) yields 64 bytes: first 32 = AES-256-GCM key, last 32 =
 * HMAC-SHA256 "key check" key. keyCheck = HMAC(checkKey, everything before it). It lets us report
 * "wrong password" separately from "corrupted body". The GCM AAD is the entire header including keyCheck, so
 * any header modification is detected. A fresh random salt per backup means a fresh AES key per backup, so a
 * random IV can never collide under one key.
 */
class BackupCodec(private val random: SecureRandom = SecureRandom()) {

    fun seal(
        plaintext: ByteArray,
        password: CharArray,
        params: BackupKdfParams = BackupKdfParams(),
        progress: (BackupStage) -> Unit = {},
    ): ByteArray {
        try {
            if (!BackupPasswordPolicy.isAcceptable(password)) throw BackupException.WeakPassword()
            if (plaintext.size > MAX_PLAINTEXT) throw BackupException.TooLarge()
            val kdf = try { KdfParams(params.algorithm, params.iterations, params.saltLength) }
                      catch (e: IllegalArgumentException) { throw BackupException.InvalidParameters() }
            progress(BackupStage.DERIVING_KEY)
            val salt = ByteArray(kdf.saltLength).also(random::nextBytes)
            val iv = ByteArray(Envelope.IV_LEN).also(random::nextBytes)
            val derived = Kdf.derive(password, salt, kdf.algorithm, kdf.iterations, 64)
            val encKey = derived.copyOfRange(0, 32); val checkKey = derived.copyOfRange(32, 64); derived.wipe()
            try {
                progress(BackupStage.ENCRYPTING)
                val header = ByteBuffer.allocate(4 + 1 + 1 + 4 + 1 + salt.size + 1 + iv.size)
                    .put(MAGIC).put(VERSION.toByte()).put(kdf.algorithm.id.toByte()).putInt(kdf.iterations)
                    .put(salt.size.toByte()).put(salt).put(iv.size.toByte()).put(iv).array()
                val keyCheck = hmac(checkKey, header)
                val aad = header + keyCheck
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(encKey, "AES"), GCMParameterSpec(128, iv))
                cipher.updateAAD(aad)
                val ct = cipher.doFinal(plaintext)
                progress(BackupStage.DONE)
                return ByteBuffer.allocate(aad.size + 4 + ct.size).put(aad).putInt(ct.size).put(ct).array()
            } finally { encKey.wipe(); checkKey.wipe() }
        } finally { password.wipe() }
    }

    fun open(file: ByteArray, password: CharArray, progress: (BackupStage) -> Unit = {}): ByteArray {
        try {
            if (file.size > MAX_FILE) throw BackupException.TooLarge()
            val bb = ByteBuffer.wrap(file)
            val header: ByteArray; val iv: ByteArray; val salt: ByteArray; val alg: KdfAlgorithm; val iters: Int
            val keyCheck = ByteArray(32)
            try {
                val magic = ByteArray(4).also { bb.get(it) }
                if (!MessageDigest.isEqual(magic, MAGIC)) throw BackupException.NotABackup()
                val ver = bb.get().toInt() and 0xFF
                if (ver != VERSION) throw BackupException.UnsupportedVersion(ver)
                alg = KdfAlgorithm.fromId(bb.get().toInt() and 0xFF) ?: throw BackupException.InvalidParameters()
                iters = bb.int
                if (iters !in Kdf.MIN_ITERATIONS..MAX_RESTORE_ITERATIONS) throw BackupException.InvalidParameters()
                val saltLen = bb.get().toInt() and 0xFF
                if (saltLen !in 16..64) throw BackupException.InvalidParameters()
                salt = ByteArray(saltLen).also { bb.get(it) }
                val ivLen = bb.get().toInt() and 0xFF
                if (ivLen != Envelope.IV_LEN) throw BackupException.InvalidParameters()
                iv = ByteArray(ivLen).also { bb.get(it) }
                header = file.copyOfRange(0, bb.position())
                bb.get(keyCheck)
                val ctLen = bb.int
                if (ctLen < Envelope.TAG_LEN || ctLen != bb.remaining()) throw BackupException.Corrupted()
            } catch (e: java.nio.BufferUnderflowException) {
                throw BackupException.NotABackup()
            }

            progress(BackupStage.DERIVING_KEY)
            val derived = Kdf.derive(password, salt, alg, iters, 64)
            val encKey = derived.copyOfRange(0, 32); val checkKey = derived.copyOfRange(32, 64); derived.wipe()
            try {
                progress(BackupStage.VERIFYING_PASSWORD)
                if (!MessageDigest.isEqual(hmac(checkKey, header), keyCheck)) throw BackupException.WrongPassword()
                progress(BackupStage.DECRYPTING)
                val ct = ByteArray(bb.remaining()).also { bb.get(it) }
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(encKey, "AES"), GCMParameterSpec(128, iv))
                cipher.updateAAD(header + keyCheck)
                val plain = try { cipher.doFinal(ct) } catch (e: AEADBadTagException) { throw BackupException.Corrupted() }
                progress(BackupStage.DONE)
                return plain
            } finally { encKey.wipe(); checkKey.wipe() }
        } finally { password.wipe() }
    }

    private fun hmac(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(data)

    companion object {
        val MAGIC = byteArrayOf('P'.code.toByte(), 'S'.code.toByte(), 'P'.code.toByte(), 'B'.code.toByte())
        const val VERSION = 1
        const val MAX_PLAINTEXT = 100 * 1024 * 1024
        const val MAX_FILE = MAX_PLAINTEXT + 4096
        const val MAX_RESTORE_ITERATIONS = 5_000_000
    }
}
