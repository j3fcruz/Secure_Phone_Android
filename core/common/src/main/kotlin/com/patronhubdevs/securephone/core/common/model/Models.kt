package com.patronhubdevs.securephone.core.common.model

/** Direction/outcome of a call as stored in the application-private history. */
enum class CallType(val code: Int) {
    INCOMING(1), OUTGOING(2), MISSED(3), REJECTED(4), BLOCKED(5);

    companion object {
        fun fromCode(code: Int): CallType? = entries.firstOrNull { it.code == code }
    }
}

/**
 * One entry of the application-private call history. [number] may be empty for unknown/private callers.
 * Sensitive fields (number, name, lookup key, SIM label, duration) are encrypted at rest by :core:database.
 */
data class CallRecord(
    val id: Long = 0,
    val externalId: String,
    val timestampMs: Long,
    val durationSec: Long,
    val type: CallType,
    val number: String,
    val displayName: String? = null,
    val contactLookupKey: String? = null,
    val simLabel: String? = null,
)

data class BlockedNumber(
    val id: Long = 0,
    val externalId: String,
    val number: String,
    val label: String? = null,
    val createdAtMs: Long,
)

/** A pinned favorite. Only a reference (lookup key) into the system Contacts Provider is stored. */
data class Favorite(
    val id: Long = 0,
    val externalId: String,
    val contactLookupKey: String,
    val position: Int,
    val createdAtMs: Long,
)
