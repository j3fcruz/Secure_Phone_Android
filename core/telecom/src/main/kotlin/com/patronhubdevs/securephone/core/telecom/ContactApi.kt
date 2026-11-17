package com.patronhubdevs.securephone.core.telecom

data class ContactSummary(val lookupKey: String, val displayName: String, val photoUri: String?, val primaryNumber: String?)
data class ContactMatch(val lookupKey: String, val displayName: String, val number: String, val photoUri: String?)

/** Live, on-demand contact search (in-memory index only; never persisted). Implemented by :feature:contacts. */
interface ContactSearch {
    /** Contacts whose name matches the T9 digit sequence or whose number contains it. Empty without READ_CONTACTS. */
    suspend fun t9(digits: String, limit: Int = 8): List<ContactMatch>
    fun dropCache()
}

/** Lookup of a contact referenced by a stored lookup key (favorites). */
interface ContactDirectory { suspend fun contact(lookupKey: String): ContactSummary? }
