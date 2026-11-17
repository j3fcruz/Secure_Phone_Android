package com.patronhubdevs.securephone.core.crypto

import com.patronhubdevs.securephone.core.common.log.SafeLog
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets

/** Progressive delay schedule. Failures 1..[freeAttempts] are free; afterwards delays escalate to a cap. */
data class ThrottlePolicy(
    val freeAttempts: Int = 4,
    val delaysMs: List<Long> = listOf(30_000, 60_000, 300_000, 900_000, 1_800_000, 3_600_000),
) {
    init { require(freeAttempts >= 0 && delaysMs.isNotEmpty()) }
    fun delayAfter(failures: Int): Long =
        if (failures <= freeAttempts) 0 else delaysMs[minOf(failures - freeAttempts - 1, delaysMs.lastIndex)]
    val maxDelayMs: Long get() = delaysMs.last()
}

sealed interface AttemptGate {
    data object Proceed : AttemptGate
    data class LockedOut(val remainingMs: Long) : AttemptGate
}

/**
 * Persistent brute-force throttle.
 *
 * Properties:
 *  - The attempt is counted and persisted BEFORE the PIN is checked, so killing the process mid-check
 *    cannot yield free guesses.
 *  - State is AES-GCM protected with the Keystore-backed engine. If it exists but fails authentication
 *    (tampered / key lost) we FAIL CLOSED: maximum lockout is applied.
 *  - Uses monotonic time within a boot; after a reboot falls back to wall clock; if the wall clock moved
 *    backwards the full delay is conservatively re-applied.
 *
 * Limitation (documented in THREAT_MODEL): an attacker who can delete app files (root) can reset the counter.
 * Not thread-safe by itself; [PinAuthenticator] serialises access.
 */
class AuthThrottle(
    private val engine: AeadCryptoEngine,
    private val store: SecureBlobStore,
    private val clock: TrustedClock,
    val policy: ThrottlePolicy = ThrottlePolicy(),
) {
    private data class State(val failures: Int, val delayMs: Long, val startElapsed: Long, val startWall: Long, val bootId: String)

    fun failedAttempts(): Int = load().failures

    fun remainingLockoutMs(): Long = remaining(load())

    fun beginAttempt(): AttemptGate {
        val s = load()
        val rem = remaining(s)
        if (rem > 0) return AttemptGate.LockedOut(rem)
        val failures = s.failures + 1
        save(State(failures, policy.delayAfter(failures), clock.elapsedRealtimeMs(), clock.wallClockMs(), clock.bootId()))
        return AttemptGate.Proceed
    }

    fun recordSuccess() = store.delete(BLOB)

    /** Re-wraps persisted state under the current key version. True if not needed or done; false if unreadable. */
    fun migrateToCurrentKey(): Boolean {
        val raw = store.read(BLOB) ?: return true
        return try { engine.reencryptToCurrent(raw, CONTEXT)?.let { store.write(BLOB, it) }; true } catch (e: CryptoException) { false }
    }

    private fun remaining(s: State): Long {
        if (s.delayMs <= 0) return 0
        val now = clock.elapsedRealtimeMs()
        val since = if (s.bootId == clock.bootId() && now >= s.startElapsed) {
            now - s.startElapsed
        } else {
            val w = clock.wallClockMs() - s.startWall
            if (w < 0) 0 else w
        }
        return (s.delayMs - since).coerceAtLeast(0)
    }

    private fun load(): State {
        val raw = store.read(BLOB) ?: return FRESH
        return try {
            engine.decryptUse(raw, CONTEXT) { b ->
                val bb = ByteBuffer.wrap(b)
                val f = bb.int; val d = bb.long; val se = bb.long; val sw = bb.long
                val idLen = bb.get().toInt() and 0xFF
                val id = ByteArray(idLen).also { bb.get(it) }
                if (f < 0 || d < 0 || d > policy.maxDelayMs) throw IllegalStateException()
                State(f, d, se, sw, String(id, StandardCharsets.UTF_8))
            }
        } catch (e: Exception) {
            // CryptoException, malformed buffer, or out-of-range values: fail closed.
            SafeLog.w(TAG, "Throttle state unreadable; applying maximum lockout")
            val locked = State(policy.freeAttempts + policy.delaysMs.size, policy.maxDelayMs,
                clock.elapsedRealtimeMs(), clock.wallClockMs(), clock.bootId())
            runCatching { save(locked) }
            locked
        }
    }

    private fun save(s: State) {
        val id = s.bootId.toByteArray(StandardCharsets.UTF_8)
        val bb = ByteBuffer.allocate(4 + 8 + 8 + 8 + 1 + id.size)
            .putInt(s.failures).putLong(s.delayMs).putLong(s.startElapsed).putLong(s.startWall)
            .put(id.size.toByte()).put(id)
        store.write(BLOB, engine.encrypt(bb.array(), CONTEXT))
    }

    private val FRESH = State(0, 0, 0, 0, "")

    private companion object {
        const val BLOB = "auth.throttle"
        const val TAG = "AuthThrottle"
        val CONTEXT = "pds:auth-throttle:v1".toByteArray(StandardCharsets.UTF_8)
    }
}
