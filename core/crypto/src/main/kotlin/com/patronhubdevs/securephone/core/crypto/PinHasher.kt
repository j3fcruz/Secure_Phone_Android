package com.patronhubdevs.securephone.core.crypto

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom

data class PinVerifyResult(val matches: Boolean, val needsRehash: Boolean)

/**
 * Salted, iterated PIN verifier. Record layout (before it is wrapped in an AEAD envelope by
 * [PinAuthenticator]): version(1) | kdfId(1) | iterations(4) | saltLen(1) | salt | hashLen(1) | hash.
 */
class PinHasher(
    private val params: KdfParams = DEFAULT_PARAMS,
    private val random: SecureRandom = SecureRandom(),
) {
    fun hash(pin: CharArray): ByteArray {
        val salt = ByteArray(params.saltLength).also(random::nextBytes)
        val h = Kdf.derive(pin, salt, params.algorithm, params.iterations, HASH_LEN)
        val rec = ByteBuffer.allocate(1 + 1 + 4 + 1 + salt.size + 1 + h.size)
            .put(VERSION.toByte()).put(params.algorithm.id.toByte()).putInt(params.iterations)
            .put(salt.size.toByte()).put(salt).put(h.size.toByte()).put(h).array()
        h.wipe()
        return rec
    }

    /** Constant-time comparison. Malformed records never match. */
    fun verify(pin: CharArray, record: ByteArray): PinVerifyResult {
        val bb = ByteBuffer.wrap(record)
        try {
            if ((bb.get().toInt() and 0xFF) != VERSION) return NO
            val alg = KdfAlgorithm.fromId(bb.get().toInt() and 0xFF) ?: return NO
            val iters = bb.int
            if (iters !in Kdf.MIN_ITERATIONS..Kdf.MAX_ITERATIONS) return NO
            val salt = ByteArray(bb.get().toInt() and 0xFF)
            if (salt.size !in 16..64) return NO
            bb.get(salt)
            val expected = ByteArray(bb.get().toInt() and 0xFF)
            if (expected.size != HASH_LEN || bb.remaining() != expected.size) return NO
            bb.get(expected)
            val actual = Kdf.derive(pin, salt, alg, iters, HASH_LEN)
            val ok = MessageDigest.isEqual(actual, expected)
            actual.wipe(); expected.wipe()
            val stale = alg != params.algorithm || iters < params.iterations
            return PinVerifyResult(ok, ok && stale)
        } catch (e: java.nio.BufferUnderflowException) {
            return NO
        }
    }

    companion object {
        const val VERSION = 1
        const val HASH_LEN = 32
        private val NO = PinVerifyResult(matches = false, needsRehash = false)
        /** ~100-300 ms on mid-range phones; OWASP guidance for PBKDF2-HMAC-SHA512 is >= 210,000. */
        val DEFAULT_PARAMS = KdfParams(KdfAlgorithm.PBKDF2_HMAC_SHA512, iterations = 310_000, saltLength = 16)
    }
}
