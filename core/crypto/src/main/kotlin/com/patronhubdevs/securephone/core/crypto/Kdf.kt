package com.patronhubdevs.securephone.core.crypto

import java.text.Normalizer
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Password-based KDFs available from the platform on API 26+. Argon2/scrypt are not in the Android platform;
 * adding them would require a third-party native dependency (see DECISION_LOG D-006). The algorithm id and
 * iteration count are stored with every verifier/backup, so the KDF can be upgraded without breaking old data.
 */
enum class KdfAlgorithm(val id: Int, val jcaName: String) {
    PBKDF2_HMAC_SHA256(1, "PBKDF2WithHmacSHA256"),
    PBKDF2_HMAC_SHA512(2, "PBKDF2WithHmacSHA512");

    companion object { fun fromId(id: Int): KdfAlgorithm? = entries.firstOrNull { it.id == id } }
}

data class KdfParams(
    val algorithm: KdfAlgorithm = KdfAlgorithm.PBKDF2_HMAC_SHA512,
    val iterations: Int,
    val saltLength: Int = 16,
) {
    init {
        require(iterations in Kdf.MIN_ITERATIONS..Kdf.MAX_ITERATIONS) { "iterations out of range" }
        require(saltLength in 16..64) { "salt length out of range" }
    }
}

object Kdf {
    const val MIN_ITERATIONS = 10_000          // lower bound accepted from stored data (tests use less via deriveRaw)
    const val MAX_ITERATIONS = 5_000_000       // upper bound: stops crafted files from causing multi-minute hangs

    /**
     * Derives [outBytes] from a secret. The secret is first normalised (NFKC) and encoded as UTF-8, then
     * hex-encoded into ASCII before it reaches the provider. Providers differ in how they convert char[] to
     * bytes for non-ASCII input (UTF-8 vs 8-bit); the ASCII pre-encoding makes derivation identical on every
     * Android version/provider, so a backup made on one device restores on another.
     */
    fun derive(secret: CharArray, salt: ByteArray, algorithm: KdfAlgorithm, iterations: Int, outBytes: Int): ByteArray {
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "iterations out of range" }
        return deriveChecked(secret, salt, algorithm, iterations, outBytes)
    }

    internal fun deriveChecked(secret: CharArray, salt: ByteArray, algorithm: KdfAlgorithm, iterations: Int, outBytes: Int): ByteArray {
        val ascii = asciiEncode(secret)
        try { return deriveRaw(ascii, salt, algorithm, iterations, outBytes) } finally { ascii.wipe() }
    }

    /** Raw platform PBKDF2 over an already-ASCII password (exposed for known-answer tests). */
    internal fun deriveRaw(asciiPassword: CharArray, salt: ByteArray, algorithm: KdfAlgorithm, iterations: Int, outBytes: Int): ByteArray {
        val spec = PBEKeySpec(asciiPassword, salt, iterations, outBytes * 8)
        try { return SecretKeyFactory.getInstance(algorithm.jcaName).generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }

    internal fun asciiEncode(secret: CharArray): CharArray {
        val normalized = Normalizer.normalize(String(secret), Normalizer.Form.NFKC)
        val bytes = normalized.toByteArray(Charsets.UTF_8)
        val hex = "0123456789abcdef"
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[2 * i] = hex[v ushr 4]; out[2 * i + 1] = hex[v and 0x0F]
        }
        bytes.wipe()
        return out
    }
}
