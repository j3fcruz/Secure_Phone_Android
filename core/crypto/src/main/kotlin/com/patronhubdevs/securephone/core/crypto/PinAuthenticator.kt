package com.patronhubdevs.securephone.core.crypto

import java.nio.charset.StandardCharsets

sealed interface AuthResult {
    data object Success : AuthResult
    data class WrongPin(val remainingFreeAttempts: Int, val lockoutMs: Long) : AuthResult
    data class LockedOut(val remainingMs: Long) : AuthResult
    data object NotConfigured : AuthResult
    /** Verifier record unreadable (tampered or key lost). Fails closed; recovery requires clearing app data. */
    data object RecordUnreadable : AuthResult
}

sealed interface PinSetResult {
    data object Ok : PinSetResult
    data class Rejected(val violations: List<PinViolation>) : PinSetResult
    data object AlreadySet : PinSetResult
}

sealed interface ChangePinResult {
    data class PolicyRejected(val violations: List<PinViolation>) : ChangePinResult
    /** [result] == Success means the PIN was changed. */
    data class Verified(val result: AuthResult) : ChangePinResult
}

/**
 * PIN lifecycle: set / verify / change / remove. The verifier (salted PBKDF2 hash) is additionally wrapped in
 * an AES-GCM envelope under a Keystore key, so an attacker who copies the app's files off the device cannot
 * even mount an offline guessing attack on the PIN hash without the device-bound key.
 *
 * All methods WIPE the PIN arrays passed in.
 */
class PinAuthenticator(
    private val engine: AeadCryptoEngine,
    private val store: SecureBlobStore,
    private val hasher: PinHasher,
    private val throttle: AuthThrottle,
) {
    private val lock = Any()

    fun isPinSet(): Boolean = store.read(RECORD) != null

    /**
     * Re-wraps the stored verifier under the current key version (needed before an old key is retired).
     * Returns true if nothing was needed or the migration succeeded; false if the record is unreadable.
     */
    fun migrateToCurrentKey(): Boolean = synchronized(lock) {
        val raw = store.read(RECORD) ?: return true
        try { engine.reencryptToCurrent(raw, CONTEXT)?.let { store.write(RECORD, it) }; true }
        catch (e: CryptoException) { false }
    }

    fun setPin(pin: CharArray): PinSetResult = synchronized(lock) {
        try {
            if (isPinSet()) return PinSetResult.AlreadySet
            val violations = PinPolicy.validate(pin)
            if (violations.isNotEmpty()) return PinSetResult.Rejected(violations)
            persist(pin)
            PinSetResult.Ok
        } finally { pin.wipe() }
    }

    fun authenticate(pin: CharArray): AuthResult = synchronized(lock) {
        try { verifyInternal(pin, rehash = true) } finally { pin.wipe() }
    }

    /**
     * Verifies [current] (with throttling) and, if correct, replaces it with [new]. A weak [new] PIN is
     * rejected BEFORE an attempt is spent on verification.
     */
    fun changePin(current: CharArray, new: CharArray): ChangePinResult = synchronized(lock) {
        try {
            val violations = PinPolicy.validate(new)
            if (violations.isNotEmpty()) return ChangePinResult.PolicyRejected(violations)
            val r = verifyInternal(current, rehash = false)
            if (r == AuthResult.Success) persist(new)
            ChangePinResult.Verified(r)
        } finally { current.wipe(); new.wipe() }
    }

    fun removePin(current: CharArray): AuthResult = synchronized(lock) {
        try {
            val r = verifyInternal(current, rehash = false)
            if (r == AuthResult.Success) { store.delete(RECORD); throttle.recordSuccess() }
            r
        } finally { current.wipe() }
    }

    private fun verifyInternal(pin: CharArray, rehash: Boolean): AuthResult {
        val raw = store.read(RECORD) ?: return AuthResult.NotConfigured
        val gate = throttle.beginAttempt()
        if (gate is AttemptGate.LockedOut) return AuthResult.LockedOut(gate.remainingMs)
        val record = try { engine.decrypt(raw, CONTEXT) } catch (e: CryptoException) { return AuthResult.RecordUnreadable }
        try {
            val res = hasher.verify(pin, record)
            if (res.matches) {
                throttle.recordSuccess()
                if (rehash && res.needsRehash) runCatching { persist(pin.copyOf()) }
                return AuthResult.Success
            }
            val free = (throttle.policy.freeAttempts - throttle.failedAttempts()).coerceAtLeast(0)
            return AuthResult.WrongPin(free, throttle.remainingLockoutMs())
        } finally { record.wipe() }
    }

    private fun persist(pin: CharArray) {
        val rec = hasher.hash(pin)
        try { store.write(RECORD, engine.encrypt(rec, CONTEXT)) } finally { rec.wipe(); pin.wipe() }
    }

    private companion object {
        const val RECORD = "pin.record"
        val CONTEXT = "pds:pin-record:v1".toByteArray(StandardCharsets.UTF_8)
    }
}
