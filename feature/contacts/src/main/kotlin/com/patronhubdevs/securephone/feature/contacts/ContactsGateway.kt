package com.patronhubdevs.securephone.feature.contacts

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.PhoneLookup
import com.patronhubdevs.securephone.core.common.phone.PhoneNumbers
import com.patronhubdevs.securephone.core.common.t9.T9
import com.patronhubdevs.securephone.core.permissions.AppPermission
import com.patronhubdevs.securephone.core.permissions.Permissions
import com.patronhubdevs.securephone.core.telecom.CallerIdentity
import com.patronhubdevs.securephone.core.telecom.CallerIdentityResolver
import com.patronhubdevs.securephone.core.telecom.ContactDirectory
import com.patronhubdevs.securephone.core.telecom.ContactMatch
import com.patronhubdevs.securephone.core.telecom.ContactSearch
import com.patronhubdevs.securephone.core.telecom.ContactSummary
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class ContactRow(val lookupKey: String, val name: String, val photoUri: String?, val starred: Boolean)
data class ContactNumber(val number: String, val label: String)

/**
 * The ONLY code that touches the Contacts Provider. Everything is read on demand; the single cache is an
 * in-memory T9 index (names + numbers) that is dropped on lock, on provider change and on memory pressure,
 * and is never written to disk. This satisfies "do not copy the address book into app storage".
 */
@Singleton
class ContactsGateway @Inject constructor(@ApplicationContext private val ctx: Context) : CallerIdentityResolver, ContactSearch, ContactDirectory {
    private val cr: ContentResolver get() = ctx.contentResolver
    private fun allowed() = Permissions.isGranted(ctx, AppPermission.READ_CONTACTS)

    private class Entry(val lookupKey: String, val name: String, val tokens: List<String>, val number: String, val digits: String, val photo: String?)
    @Volatile private var index: List<Entry>? = null
    @Volatile private var observing = false
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) { override fun onChange(selfChange: Boolean) { index = null } }

    suspend fun page(query: String?, offset: Int, limit: Int): List<ContactRow> = withContext(Dispatchers.IO) {
        if (!allowed()) return@withContext emptyList()
        val q = query?.trim().orEmpty()
        val args = Bundle().apply {
            putInt(ContentResolver.QUERY_ARG_LIMIT, limit); putInt(ContentResolver.QUERY_ARG_OFFSET, offset)
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${Contacts.HAS_PHONE_NUMBER} = 1" + if (q.isEmpty()) "" else " AND ${Contacts.DISPLAY_NAME_PRIMARY} LIKE ? ESCAPE '\\'")
            if (q.isNotEmpty()) putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf("%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"))
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${Contacts.SORT_KEY_PRIMARY} COLLATE LOCALIZED ASC")
        }
        val out = ArrayList<ContactRow>()
        runCatching {
            cr.query(Contacts.CONTENT_URI, arrayOf(Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.PHOTO_THUMBNAIL_URI, Contacts.STARRED), args, null)?.use { c ->
                while (c.moveToNext()) out += ContactRow(c.getString(0) ?: continue, c.getString(1).orEmpty(), c.getString(2), c.getInt(3) == 1)
            }
        }
        out
    }

    suspend fun numbersFor(lookupKey: String): List<ContactNumber> = withContext(Dispatchers.IO) {
        if (!allowed()) return@withContext emptyList()
        val out = ArrayList<ContactNumber>()
        runCatching {
            cr.query(Phone.CONTENT_URI, arrayOf(Phone.NUMBER, Phone.TYPE, Phone.LABEL), "${Phone.LOOKUP_KEY} = ?", arrayOf(lookupKey), null)?.use { c ->
                while (c.moveToNext()) {
                    val n = c.getString(0) ?: continue
                    out += ContactNumber(n, Phone.getTypeLabel(ctx.resources, c.getInt(1), c.getString(2)).toString())
                }
            }
        }
        out.distinctBy { PhoneNumbers.matchKey(it.number) }
    }

    override suspend fun contact(lookupKey: String): ContactSummary? = withContext(Dispatchers.IO) {
        if (!allowed()) return@withContext null
        runCatching {
            cr.query(Uri.withAppendedPath(Contacts.CONTENT_LOOKUP_URI, Uri.encode(lookupKey)), arrayOf(Contacts.DISPLAY_NAME_PRIMARY, Contacts.PHOTO_THUMBNAIL_URI), null, null, null)?.use { c ->
                if (!c.moveToFirst()) return@use null
                ContactSummary(lookupKey, c.getString(0).orEmpty(), c.getString(1), numbersFor(lookupKey).firstOrNull()?.number)
            }
        }.getOrNull()
    }

    override suspend fun resolve(number: String): CallerIdentity? = withContext(Dispatchers.IO) {
        if (!allowed() || number.isEmpty()) return@withContext null
        runCatching {
            cr.query(Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
                arrayOf(PhoneLookup.LOOKUP_KEY, PhoneLookup.DISPLAY_NAME, PhoneLookup.PHOTO_THUMBNAIL_URI), null, null, null)?.use { c ->
                if (c.moveToFirst()) CallerIdentity(c.getString(1), c.getString(2), c.getString(0)) else null
            }
        }.getOrNull()
    }

    override suspend fun t9(digits: String, limit: Int): List<ContactMatch> {
        if (!allowed()) return emptyList()
        val d = digits.filter { it in '0'..'9' }
        if (d.isEmpty()) return emptyList()
        val idx = index ?: withContext(Dispatchers.IO) { buildIndex() }.also { index = it }
        return idx.asSequence()
            .filter { T9.matchesEncoded(it.tokens, d) || (d.length >= 3 && it.digits.contains(d)) }
            .distinctBy { it.lookupKey + it.digits.takeLast(10) }
            .take(limit).map { ContactMatch(it.lookupKey, it.name, it.number, it.photo) }.toList()
    }

    override fun dropCache() { index = null }

    private fun buildIndex(): List<Entry> {
        if (!observing) { cr.registerContentObserver(Phone.CONTENT_URI, true, observer); observing = true }
        val args = Bundle().apply { putInt(ContentResolver.QUERY_ARG_LIMIT, MAX_INDEXED) }
        val out = ArrayList<Entry>()
        runCatching {
            cr.query(Phone.CONTENT_URI, arrayOf(Phone.LOOKUP_KEY, Phone.DISPLAY_NAME_PRIMARY, Phone.NUMBER, Phone.PHOTO_THUMBNAIL_URI), args, null)?.use { c ->
                while (c.moveToNext()) {
                    val key = c.getString(0) ?: continue; val name = c.getString(1).orEmpty(); val num = c.getString(2) ?: continue
                    out += Entry(key, name, T9.encodeTokens(name), num, PhoneNumbers.digitsOnly(num), c.getString(3))
                }
            }
        }
        return out
    }

    private companion object { const val MAX_INDEXED = 20_000 }
}
