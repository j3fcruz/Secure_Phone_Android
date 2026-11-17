package com.patronhubdevs.securephone.core.crypto

/** Fast KDF parameters for tests only (production defaults are exercised in a dedicated test). */
internal val FAST_KDF = KdfParams(KdfAlgorithm.PBKDF2_HMAC_SHA512, iterations = 10_000, saltLength = 16)
internal val FAST_BACKUP = BackupKdfParams(KdfAlgorithm.PBKDF2_HMAC_SHA512, iterations = 10_000, saltLength = 32)

internal class FakeClock(var elapsed: Long = 1_000_000, var wall: Long = 1_700_000_000_000, var boot: String = "boot-1") : TrustedClock {
    override fun elapsedRealtimeMs() = elapsed
    override fun wallClockMs() = wall
    override fun bootId() = boot
    fun advance(ms: Long) { elapsed += ms; wall += ms }
}

internal fun ctx(s: String) = s.toByteArray(Charsets.UTF_8)
internal fun pin(s: String) = s.toCharArray()
