package com.patronhubdevs.securephone.core.telecom

import android.telephony.PhoneNumberUtils
import java.util.Locale

/** Locale-aware display formatting via the platform (handles international numbers); falls back to raw digits. */
object PhoneFormat {
    fun format(raw: String): String {
        if (raw.isEmpty()) return raw
        return try { PhoneNumberUtils.formatNumber(raw, Locale.getDefault().country) ?: raw } catch (e: Exception) { raw }
    }
}
