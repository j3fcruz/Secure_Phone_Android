package com.patronhubdevs.securephone.core.crypto

/** Time sources for lockout logic. Monotonic time resists wall-clock tampering within a boot session. */
interface TrustedClock {
    fun elapsedRealtimeMs(): Long
    fun wallClockMs(): Long
    /** Changes whenever the device reboots (monotonic time resets across boots). */
    fun bootId(): String
}

class JvmClock : TrustedClock {
    override fun elapsedRealtimeMs() = System.nanoTime() / 1_000_000
    override fun wallClockMs() = System.currentTimeMillis()
    override fun bootId() = "jvm"
}
