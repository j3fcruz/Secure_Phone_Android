package com.patronhubdevs.securephone.core.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinTest {
    private val keys = InMemoryKeyMaterialProvider()
    private val engine = AeadCryptoEngine(keys)
    private val store = InMemoryBlobStore()
    private val clock = FakeClock()
    private val throttle = AuthThrottle(engine, store, clock)
    private val auth = PinAuthenticator(engine, store, PinHasher(FAST_KDF), throttle)

    private fun setUp(p: String = "482915") = assertEquals(PinSetResult.Ok, auth.setPin(pin(p)))

    // ---- policy
    @Test fun policyAcceptsGoodPin() = assertTrue(PinPolicy.validate(pin("482915")).isEmpty())
    @Test fun policyRejectsShortLongNonDigit() {
        assertTrue(PinViolation.TOO_SHORT in PinPolicy.validate(pin("48291")))
        assertTrue(PinViolation.TOO_LONG in PinPolicy.validate(pin("4829154829154")))
        assertTrue(PinViolation.NON_DIGIT in PinPolicy.validate(pin("48291a")))
    }
    @Test fun policyRejectsRepeatedSequentialCommon() {
        assertTrue(PinViolation.REPEATED_DIGITS in PinPolicy.validate(pin("777777")))
        assertTrue(PinViolation.SEQUENTIAL_DIGITS in PinPolicy.validate(pin("234567")))
        assertTrue(PinViolation.SEQUENTIAL_DIGITS in PinPolicy.validate(pin("987654")))
        assertTrue(PinViolation.COMMON_PIN in PinPolicy.validate(pin("696969")))
    }

    // ---- hasher
    @Test fun hasherVerifiesCorrectAndRejectsWrong() {
        val h = PinHasher(FAST_KDF); val rec = h.hash(pin("482915"))
        assertTrue(h.verify(pin("482915"), rec).matches)
        assertFalse(h.verify(pin("482916"), rec).matches)
    }
    @Test fun hasherUsesFreshSaltEachTime() {
        val h = PinHasher(FAST_KDF)
        assertFalse(h.hash(pin("482915")).contentEquals(h.hash(pin("482915"))))
    }
    @Test fun hasherRejectsMalformedAndTruncatedRecordsWithoutCrashing() {
        val h = PinHasher(FAST_KDF); val rec = h.hash(pin("482915"))
        for (n in 0 until rec.size) assertFalse(h.verify(pin("482915"), rec.copyOf(n)).matches)
        val badIter = rec.copyOf().also { it[2] = 0x7f }   // absurd iteration count must not hang
        assertFalse(h.verify(pin("482915"), badIter).matches)
    }
    @Test fun hasherFlagsStaleParametersForRehash() {
        val weak = PinHasher(KdfParams(KdfAlgorithm.PBKDF2_HMAC_SHA512, 10_000, 16))
        val strong = PinHasher(KdfParams(KdfAlgorithm.PBKDF2_HMAC_SHA512, 20_000, 16))
        val rec = weak.hash(pin("482915"))
        assertTrue(strong.verify(pin("482915"), rec).needsRehash)
        assertFalse(weak.verify(pin("482915"), rec).needsRehash)
    }

    // ---- authenticator
    @Test fun setThenAuthenticateSucceeds() { setUp(); assertEquals(AuthResult.Success, auth.authenticate(pin("482915"))) }
    @Test fun notConfiguredBeforeSet() = assertEquals(AuthResult.NotConfigured, auth.authenticate(pin("482915")))
    @Test fun weakPinRejectedOnSet() {
        val r = auth.setPin(pin("123456"))
        assertTrue(r is PinSetResult.Rejected)
        assertFalse(auth.isPinSet())
    }
    @Test fun cannotOverwriteExistingPinViaSet() { setUp(); assertEquals(PinSetResult.AlreadySet, auth.setPin(pin("951753"))) }
    @Test fun wrongPinIsRejectedAndCountsDown() {
        setUp()
        val r = auth.authenticate(pin("000001")) as AuthResult.WrongPin
        assertEquals(3, r.remainingFreeAttempts)
        assertEquals(0, r.lockoutMs)
    }
    @Test fun pinArraysAreWipedAfterUse() {
        setUp(); val p = pin("482915"); auth.authenticate(p)
        assertTrue(p.all { it == '\u0000' })
    }
    @Test fun pinRecordOnDiskContainsNoPlainHashStructureOrPin() {
        setUp()
        val raw = String(store.raw("pin.record")!!, Charsets.ISO_8859_1)
        assertFalse(raw.contains("482915"))
        assertEquals(0xA7.toByte(), store.raw("pin.record")!![0])   // wrapped in AEAD envelope
    }
    @Test fun tamperedPinRecordFailsClosed() {
        setUp()
        val raw = store.raw("pin.record")!!.also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        store.write("pin.record", raw)
        assertEquals(AuthResult.RecordUnreadable, auth.authenticate(pin("482915")))
    }
    @Test fun changePinRequiresCorrectCurrentPin() {
        setUp()
        val bad = auth.changePin(pin("000001"), pin("951753")) as ChangePinResult.Verified
        assertTrue(bad.result is AuthResult.WrongPin)
        assertEquals(AuthResult.Success, auth.authenticate(pin("482915")))      // unchanged
        val ok = auth.changePin(pin("482915"), pin("951753")) as ChangePinResult.Verified
        assertEquals(AuthResult.Success, ok.result)
        assertEquals(AuthResult.Success, auth.authenticate(pin("951753")))
        assertTrue(auth.authenticate(pin("482915")) is AuthResult.WrongPin)
    }
    @Test fun changePinRejectsWeakNewPinWithoutSpendingAnAttempt() {
        setUp()
        assertTrue(auth.changePin(pin("482915"), pin("111111")) is ChangePinResult.PolicyRejected)
        assertEquals(0, throttle.failedAttempts())
    }
    @Test fun removePinNeedsCorrectPin() {
        setUp()
        assertTrue(auth.removePin(pin("000001")) is AuthResult.WrongPin)
        assertTrue(auth.isPinSet())
        assertEquals(AuthResult.Success, auth.removePin(pin("482915")))
        assertFalse(auth.isPinSet())
    }
    @Test fun successResetsFailureCounter() {
        setUp()
        repeat(3) { auth.authenticate(pin("000001")) }
        assertEquals(3, throttle.failedAttempts())
        auth.authenticate(pin("482915"))
        assertEquals(0, throttle.failedAttempts())
    }

    // ---- throttling
    @Test fun fifthFailureStartsLockoutAndBlocksEvenCorrectPin() {
        setUp()
        repeat(4) { assertTrue(auth.authenticate(pin("000001")) is AuthResult.WrongPin) }
        val fifth = auth.authenticate(pin("000001")) as AuthResult.WrongPin
        assertEquals(0, fifth.remainingFreeAttempts)
        assertEquals(30_000, fifth.lockoutMs)
        val locked = auth.authenticate(pin("482915")) as AuthResult.LockedOut      // correct PIN, still locked
        assertTrue(locked.remainingMs in 1..30_000)
    }
    @Test fun lockoutExpiresWithTimeAndEscalates() {
        setUp()
        repeat(5) { auth.authenticate(pin("000001")) }
        clock.advance(30_001)
        assertTrue(auth.authenticate(pin("000001")) is AuthResult.WrongPin)       // 6th failure
        val r = auth.authenticate(pin("482915")) as AuthResult.LockedOut
        assertTrue(r.remainingMs in 59_000..60_000)                                 // escalated to 60 s
    }
    @Test fun delayScheduleIsMonotonicAndCapped() {
        val p = ThrottlePolicy()
        var prev = 0L
        for (n in 1..30) { val d = p.delayAfter(n); assertTrue(d >= prev); prev = d }
        assertEquals(0, p.delayAfter(4)); assertEquals(30_000, p.delayAfter(5)); assertEquals(3_600_000, p.delayAfter(99))
    }
    @Test fun throttleStatePersistsAcrossInstances() {
        setUp(); repeat(5) { auth.authenticate(pin("000001")) }
        val t2 = AuthThrottle(engine, store, clock)
        val a2 = PinAuthenticator(engine, store, PinHasher(FAST_KDF), t2)
        assertTrue(a2.authenticate(pin("482915")) is AuthResult.LockedOut)           // survives "process death"
    }
    @Test fun wallClockRollbackDoesNotShortenLockoutWithinBoot() {
        setUp(); repeat(5) { auth.authenticate(pin("000001")) }
        clock.wall -= 3_600_000                                                         // attacker sets clock back
        assertTrue(auth.authenticate(pin("482915")) is AuthResult.LockedOut)
    }
    @Test fun wallClockForwardDoesNotShortenLockoutWithinBoot() {
        setUp(); repeat(5) { auth.authenticate(pin("000001")) }
        clock.wall += 3_600_000                                                         // elapsed unchanged
        assertTrue(auth.authenticate(pin("482915")) is AuthResult.LockedOut)
    }
    @Test fun rebootFallsBackToWallClockAndRollbackStaysConservative() {
        setUp(); repeat(5) { auth.authenticate(pin("000001")) }
        clock.boot = "boot-2"; clock.elapsed = 5                                        // rebooted, wall unchanged
        assertTrue(throttle.remainingLockoutMs() in 29_000..30_000)
        clock.wall -= 10_000                                                            // clock set backwards after reboot
        assertEquals(30_000, throttle.remainingLockoutMs())                              // full delay re-applied
        clock.wall += 40_000
        assertEquals(0, throttle.remainingLockoutMs())
    }
    @Test fun tamperedThrottleStateFailsClosedWithMaximumLockout() {
        setUp(); repeat(2) { auth.authenticate(pin("000001")) }
        val raw = store.raw("auth.throttle")!!.also { it[it.size - 2] = (it[it.size - 2].toInt() xor 1).toByte() }
        store.write("auth.throttle", raw)
        val r = auth.authenticate(pin("482915")) as AuthResult.LockedOut
        assertTrue(r.remainingMs > 3_000_000)
    }
    @Test fun attemptIsCountedBeforeVerification() {
        setUp()
        throttle.beginAttempt()                                                        // simulates process killed mid-check
        assertEquals(1, throttle.failedAttempts())
    }

    @Test fun pinAndThrottleSurviveKeyRotationAndOldKeyRetirement() {
        setUp(); repeat(2) { auth.authenticate(pin("000001")) }           // throttle state exists under v1
        keys.createNextVersion()
        assertTrue(auth.migrateToCurrentKey()); assertTrue(throttle.migrateToCurrentKey())
        assertEquals(2, engine.keyVersionOf(store.raw("pin.record")!!))
        assertEquals(2, engine.keyVersionOf(store.raw("auth.throttle")!!))
        keys.retireVersion(1)
        assertEquals(2, throttle.failedAttempts())
        assertEquals(AuthResult.Success, auth.authenticate(pin("482915")))
    }
    @Test fun retiringOldKeyWithoutMigrationMakesPinUnreadableAndFailsClosed() {
        setUp(); keys.createNextVersion(); keys.retireVersion(1)
        assertEquals(AuthResult.RecordUnreadable, auth.authenticate(pin("482915")))
    }

    // ---- KDF
    @Test fun platformPbkdf2MatchesRfc7914KnownAnswer() {
        val expected = "55ac046e56e3089fec1691c22544b605f94185216dde0465e68b9d57c20dacbc49ca9cccf179b645991664b39d77ef317c71b845b1e30bd509112041d3a19783"
        val out = Kdf.deriveRaw("passwd".toCharArray(), "salt".toByteArray(), KdfAlgorithm.PBKDF2_HMAC_SHA256, 1, 64)
        assertEquals(expected, out.joinToString("") { "%02x".format(it) })
    }
    @Test fun kdfIsStableUnderUnicodeNormalisation() {
        val salt = ByteArray(16) { it.toByte() }
        val composed = "p\u00e4ssw\u00f6rd-long-enough".toCharArray()
        val decomposed = "pa\u0308sswo\u0308rd-long-enough".toCharArray()
        val a = Kdf.derive(composed, salt, KdfAlgorithm.PBKDF2_HMAC_SHA512, 10_000, 32)
        val b = Kdf.derive(decomposed, salt, KdfAlgorithm.PBKDF2_HMAC_SHA512, 10_000, 32)
        assertEquals(a.toList(), b.toList())
        assertNotEquals(a.toList(), Kdf.derive("password-long-enough".toCharArray(), salt, KdfAlgorithm.PBKDF2_HMAC_SHA512, 10_000, 32).toList())
    }
    @Test fun productionPinKdfParametersMeetMinimumGuidance() {
        assertTrue(PinHasher.DEFAULT_PARAMS.iterations >= 210_000)
        assertTrue(BackupKdfParams().iterations >= 600_000 / 2)
    }
}
