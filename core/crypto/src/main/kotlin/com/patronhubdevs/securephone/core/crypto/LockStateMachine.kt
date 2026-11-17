package com.patronhubdevs.securephone.core.crypto

/** Auto-lock timeouts offered in Settings. IMMEDIATELY locks as soon as the app leaves the foreground. */
enum class AutoLockTimeout(val ms: Long) {
    IMMEDIATELY(0), SECONDS_30(30_000), MINUTE_1(60_000), MINUTES_5(300_000), MINUTES_15(900_000);
    companion object { fun fromName(n: String?) = entries.firstOrNull { it.name == n } ?: MINUTE_1 }
}

/**
 * Pure lock-state logic (no Android, no coroutines). The Android layer feeds it lifecycle events and mirrors
 * [isLocked] into a StateFlow. All times are monotonic milliseconds.
 */
class LockStateMachine(var timeout: AutoLockTimeout, startLocked: Boolean) {
    var isLocked: Boolean = startLocked
        private set
    private var lastInteractionMs = 0L
    private var backgroundedAtMs: Long? = null

    fun unlock(nowMs: Long) { isLocked = false; lastInteractionMs = nowMs; backgroundedAtMs = null }

    fun lock() { isLocked = true }

    fun onInteraction(nowMs: Long) { if (!isLocked) lastInteractionMs = nowMs }

    fun onBackground(nowMs: Long) {
        if (isLocked) return
        backgroundedAtMs = nowMs
        if (timeout == AutoLockTimeout.IMMEDIATELY) lock()
    }

    /** Returns true if the app is locked after applying the background-duration rule. */
    fun onForeground(nowMs: Long): Boolean {
        val bg = backgroundedAtMs
        backgroundedAtMs = null
        if (!isLocked && bg != null && nowMs - bg >= timeout.ms) lock()
        if (!isLocked) lastInteractionMs = nowMs
        return isLocked
    }

    /** Screen off always locks, regardless of timeout. */
    fun onScreenOff() = lock()

    /** Periodic check while in the foreground: locks after [timeout] without interaction (not for IMMEDIATELY). */
    fun tick(nowMs: Long): Boolean {
        if (!isLocked && timeout != AutoLockTimeout.IMMEDIATELY && nowMs - lastInteractionMs >= timeout.ms) lock()
        return isLocked
    }
}
