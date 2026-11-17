package com.patronhubdevs.securephone.core.telecom

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract

/** Add/edit/view contacts ONLY through the system Contacts app (no WRITE_CONTACTS permission needed). */
object ContactIntents {
    fun insert(number: String?): Intent = Intent(Intent.ACTION_INSERT_OR_EDIT).setType(ContactsContract.Contacts.CONTENT_ITEM_TYPE)
        .apply { if (!number.isNullOrEmpty()) putExtra(ContactsContract.Intents.Insert.PHONE, number) }

    fun view(resolver: ContentResolver, lookupKey: String): Intent? = lookupUri(resolver, lookupKey)?.let { Intent(Intent.ACTION_VIEW, it) }
    fun edit(resolver: ContentResolver, lookupKey: String): Intent? = lookupUri(resolver, lookupKey)?.let { Intent(Intent.ACTION_EDIT, it) }

    private fun lookupUri(resolver: ContentResolver, lookupKey: String): Uri? =
        try { ContactsContract.Contacts.lookupContact(resolver, Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_LOOKUP_URI, Uri.encode(lookupKey))) }
        catch (e: Exception) { null }
}
