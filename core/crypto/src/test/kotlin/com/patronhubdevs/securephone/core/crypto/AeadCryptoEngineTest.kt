package com.patronhubdevs.securephone.core.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AeadCryptoEngineTest {
    private val keys = InMemoryKeyMaterialProvider()
    private val engine = AeadCryptoEngine(keys)
    private val plain = "+14155550123|Alice".toByteArray()

    @Test fun roundTrip() {
        val env = engine.encrypt(plain, ctx("call:1"))
        assertArrayEquals(plain, engine.decrypt(env, ctx("call:1")))
    }
    @Test fun emptyPlaintextRoundTrips() {
        val env = engine.encrypt(ByteArray(0), ctx("x"))
        assertEquals(0, engine.decrypt(env, ctx("x")).size)
    }
    @Test fun ciphertextDoesNotContainPlaintext() {
        val env = engine.encrypt(plain, ctx("c"))
        val s = String(env, Charsets.ISO_8859_1)
        assertFalse(s.contains("4155550123"))
        assertFalse(s.contains("Alice"))
    }
    @Test fun envelopeHeaderIsWellFormed() {
        val env = engine.encrypt(plain, ctx("c"))
        assertEquals(0xA7.toByte(), env[0])
        assertEquals(1, env[1].toInt())
        assertEquals(1, engine.keyVersionOf(env))
        assertEquals(12, env[4].toInt())
        assertEquals(5 + 12 + plain.size + 16, env.size)
    }
    @Test fun nonceIsUniqueAcrossManyEncryptions() {
        val seen = HashSet<String>()
        repeat(50_000) {
            val env = engine.encrypt(plain, ctx("c"))
            val iv = env.copyOfRange(5, 17)
            assertTrue("IV collision at iteration $it", seen.add(iv.joinToString(",")))
        }
    }
    @Test fun sameInputYieldsDifferentCiphertext() {
        assertFalse(engine.encrypt(plain, ctx("c")).contentEquals(engine.encrypt(plain, ctx("c"))))
    }
    @Test fun everySingleBitFlipIsRejected() {
        val env = engine.encrypt(plain, ctx("c"))
        for (i in env.indices) for (bit in 0..7) {
            val t = env.copyOf(); t[i] = (t[i].toInt() xor (1 shl bit)).toByte()
            val ex = runCatching { engine.decrypt(t, ctx("c")) }.exceptionOrNull()
            assertTrue("byte $i bit $bit accepted or wrong error: $ex", ex is CryptoException)
        }
    }
    @Test fun tamperedBodyReportsAuthenticationFailure() {
        val env = engine.encrypt(plain, ctx("c"))
        env[env.size - 1] = (env[env.size - 1].toInt() xor 1).toByte()
        assertThrows(AuthenticationFailedException::class.java) { engine.decrypt(env, ctx("c")) }
    }
    @Test fun truncatedAndExtendedCiphertextRejected() {
        val env = engine.encrypt(plain, ctx("c"))
        for (n in 0 until env.size) {
            assertThrows(CryptoException::class.java) { engine.decrypt(env.copyOf(n), ctx("c")) }
        }
        assertThrows(CryptoException::class.java) { engine.decrypt(env + byteArrayOf(0), ctx("c")) }
    }
    @Test fun wrongContextRejectedSoCiphertextCannotBeMovedBetweenRows() {
        val env = engine.encrypt(plain, ctx("call:1"))
        assertThrows(AuthenticationFailedException::class.java) { engine.decrypt(env, ctx("call:2")) }
    }
    @Test fun rewritingKeyVersionInHeaderIsDetected() {
        keys.currentVersion(); keys.createNextVersion()   // v1 and v2 exist
        val env = engine.encrypt(plain, ctx("c"))         // encrypted under v2
        env[3] = 1                                      // claim v1
        assertThrows(AuthenticationFailedException::class.java) { engine.decrypt(env, ctx("c")) }
    }
    @Test fun badMagicAndUnknownFormatRejected() {
        val env = engine.encrypt(plain, ctx("c"))
        val badMagic = env.copyOf().also { it[0] = 0 }
        assertThrows(MalformedEnvelopeException::class.java) { engine.decrypt(badMagic, ctx("c")) }
        val badFmt = env.copyOf().also { it[1] = 9 }
        val ex = assertThrows(UnsupportedFormatException::class.java) { engine.decrypt(badFmt, ctx("c")) }
        assertEquals(9, ex.version)
    }
    @Test fun unknownKeyVersionReported() {
        val env = engine.encrypt(plain, ctx("c"))
        // A provider that only has v2 (v1 retired) cannot read data written under v1.
        val p = InMemoryKeyMaterialProvider().apply { createNextVersion(); createNextVersion(); retireVersion(1) }
        assertThrows(UnknownKeyVersionException::class.java) { AeadCryptoEngine(p).decrypt(env, ctx("c")) }
    }
    @Test fun wrongKeySameVersionFailsAuthentication() {
        val env = engine.encrypt(plain, ctx("c"))
        val fresh = AeadCryptoEngine(InMemoryKeyMaterialProvider().also { it.currentVersion() })
        assertThrows(AuthenticationFailedException::class.java) { fresh.decrypt(env, ctx("c")) }
    }
    @Test fun invalidatedKeyBlocksEncryptAndDecrypt() {
        val env = engine.encrypt(plain, ctx("c"))
        keys.invalidate(1)
        assertThrows(KeyInvalidatedException::class.java) { engine.decrypt(env, ctx("c")) }
        assertThrows(KeyInvalidatedException::class.java) { engine.encrypt(plain, ctx("c")) }
    }
    @Test fun rotationKeepsOldDataReadableAndNewDataUsesNewKey() {
        val old = engine.encrypt(plain, ctx("c"))
        assertEquals(2, keys.createNextVersion())
        val fresh = engine.encrypt(plain, ctx("c"))
        assertEquals(1, engine.keyVersionOf(old))
        assertEquals(2, engine.keyVersionOf(fresh))
        assertArrayEquals(plain, engine.decrypt(old, ctx("c")))
        assertArrayEquals(plain, engine.decrypt(fresh, ctx("c")))
    }
    @Test fun reencryptMigratesToCurrentThenRetireOldKeySucceeds() {
        val old = engine.encrypt(plain, ctx("c"))
        keys.createNextVersion()
        val migrated = engine.reencryptToCurrent(old, ctx("c"))!!
        assertEquals(2, engine.keyVersionOf(migrated))
        assertEquals(null, engine.reencryptToCurrent(migrated, ctx("c")))
        keys.retireVersion(1)
        assertArrayEquals(plain, engine.decrypt(migrated, ctx("c")))
        assertThrows(UnknownKeyVersionException::class.java) { engine.decrypt(old, ctx("c")) }
    }
    @Test fun decryptUseWipesPlaintextBuffer() {
        val env = engine.encrypt(plain, ctx("c"))
        var captured: ByteArray? = null
        engine.decryptUse(env, ctx("c")) { captured = it }
        assertTrue(captured!!.all { it == 0.toByte() })
    }
    @Test fun errorMessagesLeakNothing() {
        val env = engine.encrypt(plain, ctx("secret-context"))
        val ex = runCatching { engine.decrypt(env, ctx("other")) }.exceptionOrNull()!!
        val text = ex.toString()
        assertFalse(text.contains("4155550123") || text.contains("secret-context") || text.contains("Alice"))
    }
    @Test fun blindIndexIsDeterministicDomainSeparatedAndKeyed() {
        keys.currentVersion()
        val bi = BlindIndexer(keys)
        val a = bi.index(1, "blocked", "4155550123")
        assertArrayEquals(a, bi.index(1, "blocked", "4155550123"))
        assertFalse(a.contentEquals(bi.index(1, "favorite", "4155550123")))
        assertFalse(a.contentEquals(bi.index(1, "blocked", "4155550124")))
        val other = BlindIndexer(InMemoryKeyMaterialProvider().also { it.currentVersion() })
        assertFalse(a.contentEquals(other.index(1, "blocked", "4155550123")))
        assertEquals(32, a.size)
    }
    @Test fun blindIndexSpansAllVersionsDuringRotation() {
        keys.currentVersion()
        val bi = BlindIndexer(keys)
        val v1 = bi.index(1, "blocked", "5551234567")
        keys.createNextVersion()
        val all = bi.allIndexes("blocked", "5551234567")
        assertEquals(2, all.size)
        assertTrue(all.any { it.contentEquals(v1) })
    }
}
