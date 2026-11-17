package com.patronhubdevs.securephone.core.crypto

import java.nio.charset.StandardCharsets
import javax.crypto.Mac

/**
 * Keyed deterministic index (HMAC-SHA256) enabling equality lookups (e.g. "is this caller blocked?") without
 * storing the plaintext number. Domain-separated per use. Deterministic by design: it reveals equality of
 * values within the same table to anyone holding the database but not the key; it does not reveal values
 * (low-entropy phone numbers are NOT brute-forceable without the Keystore-held key).
 */
class BlindIndexer(private val keys: KeyMaterialProvider) {
    fun index(version: Int, domain: String, matchKey: String): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(keys.blindKey(version))
        mac.update(domain.toByteArray(StandardCharsets.UTF_8))
        mac.update(0)
        return mac.doFinal(matchKey.toByteArray(StandardCharsets.UTF_8))
    }

    fun currentIndex(domain: String, matchKey: String): Pair<Int, ByteArray> {
        val v = keys.currentVersion(); return v to index(v, domain, matchKey)
    }

    /** One index per available key version, so lookups keep working while a rotation is in progress. */
    fun allIndexes(domain: String, matchKey: String): List<ByteArray> =
        keys.availableVersions().map { index(it, domain, matchKey) }
}
