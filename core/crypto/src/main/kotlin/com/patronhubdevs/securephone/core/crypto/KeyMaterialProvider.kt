package com.patronhubdevs.securephone.core.crypto

import javax.crypto.SecretKey

enum class KeyProtection { HARDWARE_STRONGBOX, HARDWARE_TEE, SOFTWARE }

/**
 * Source of versioned key material. Production implementation: Android Keystore (:core:security).
 * Keys never leave the provider as raw bytes when the provider is hardware-backed; callers only receive
 * [SecretKey] handles to pass to javax.crypto.
 */
interface KeyMaterialProvider {
    val protection: KeyProtection
    /** Ascending list of usable key versions. */
    fun availableVersions(): List<Int>
    /** Highest available version; creates version 1 if none exists. */
    fun currentVersion(): Int
    /** Generates version (max+1) and returns it. Older versions remain until [retireVersion]. */
    fun createNextVersion(): Int
    /** Irrevocably deletes a version. Callers must have migrated all data first. */
    fun retireVersion(version: Int)
    /** AES-256 key for AES-GCM. @throws UnknownKeyVersionException @throws KeyInvalidatedException */
    fun aeadKey(version: Int): SecretKey
    /** HMAC-SHA256 key for blind indexes. */
    fun blindKey(version: Int): SecretKey
}
