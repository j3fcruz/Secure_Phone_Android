package com.patronhubdevs.securephone.core.crypto

import java.security.SecureRandom
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/**
 * Software key provider holding keys in process memory. Used for JVM unit tests and for DB logic tests on
 * devices. NEVER wired into production (the app module binds the Android Keystore provider);
 * `AppWiringTest` asserts this.
 */
class InMemoryKeyMaterialProvider(private val random: SecureRandom = SecureRandom()) : KeyMaterialProvider {
    private class Entry(val aead: SecretKey, val blind: SecretKey, var invalidated: Boolean = false)
    private val entries = java.util.TreeMap<Int, Entry>()

    override val protection = KeyProtection.SOFTWARE

    @Synchronized override fun availableVersions(): List<Int> = entries.keys.toList()

    @Synchronized override fun currentVersion(): Int {
        if (entries.isEmpty()) create(1)
        return entries.lastKey()
    }

    @Synchronized override fun createNextVersion(): Int {
        val next = (if (entries.isEmpty()) 0 else entries.lastKey()) + 1
        create(next); return next
    }

    @Synchronized override fun retireVersion(version: Int) { entries.remove(version) }

    @Synchronized override fun aeadKey(version: Int): SecretKey {
        val e = entries[version] ?: throw UnknownKeyVersionException(version)
        if (e.invalidated) throw KeyInvalidatedException()
        return e.aead
    }

    @Synchronized override fun blindKey(version: Int): SecretKey {
        val e = entries[version] ?: throw UnknownKeyVersionException(version)
        if (e.invalidated) throw KeyInvalidatedException()
        return e.blind
    }

    /** Test hook: simulates Keystore key invalidation (e.g. factory reset of key store, security-state change). */
    @Synchronized fun invalidate(version: Int) { entries[version]?.invalidated = true }

    private fun create(version: Int) {
        entries[version] = Entry(
            SecretKeySpec(ByteArray(32).also(random::nextBytes), "AES"),
            SecretKeySpec(ByteArray(32).also(random::nextBytes), "HmacSHA256"),
        )
    }
}
