package com.patronhubdevs.securephone.core.database.repo

import com.patronhubdevs.securephone.core.common.codec.CodecException
import com.patronhubdevs.securephone.core.crypto.CryptoException

/** AEAD "context" strings: bind each ciphertext to its table, row identity and purpose (anti row-swap). */
object Contexts {
    fun call(externalId: String) = "pds:db:call_records:$externalId:payload:v1".toByteArray(Charsets.UTF_8)
    fun blocked(externalId: String) = "pds:db:blocked_numbers:$externalId:payload:v1".toByteArray(Charsets.UTF_8)
    fun favorite(externalId: String) = "pds:db:favorites:$externalId:payload:v1".toByteArray(Charsets.UTF_8)
}

/** Blind-index domains (domain separation between tables). */
object IndexDomains {
    const val CALL_NUMBER = "call.number.v1"
    const val BLOCKED_NUMBER = "blocked.number.v1"
    const val FAVORITE_LOOKUP = "favorite.lookup.v1"
}

/** Result of reading many rows: rows that cannot be decrypted are counted, never crash the UI. */
data class Loaded<T>(val items: List<T>, val unreadable: Int)

internal inline fun <T> decodeOrNull(block: () -> T): T? =
    try { block() } catch (e: CryptoException) { null } catch (e: CodecException) { null }
