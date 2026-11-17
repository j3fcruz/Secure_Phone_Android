package com.patronhubdevs.securephone.core.telecom

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Local, user-defined blocking rules (in addition to the explicit blocklist). Default: everything off. */
@Singleton
class BlockingSettings @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("blocking_settings", Context.MODE_PRIVATE)
    var blockPrivateNumbers: Boolean
        get() = prefs.getBoolean("block_private", false)
        set(v) { prefs.edit().putBoolean("block_private", v).apply() }
    /** Blocks numbers not found in the device contacts. Needs READ_CONTACTS; without it this rule fails OPEN. */
    var blockUnknownNumbers: Boolean
        get() = prefs.getBoolean("block_unknown", false)
        set(v) { prefs.edit().putBoolean("block_unknown", v).apply() }
}
