package com.patronhubdevs.securephone.core.telecom

import android.telephony.PhoneNumberUtils
import com.patronhubdevs.securephone.core.common.phone.EmergencyNumberChecker

/**
 * Emergency detection = the platform's own list (SIM/region aware) OR a small conservative static set.
 * Over-inclusion only means a number cannot be blocked and skips the SIM picker; it never blocks a call.
 */
class AndroidEmergencyNumberChecker : EmergencyNumberChecker {
    @Suppress("DEPRECATION")
    override fun isEmergency(number: String): Boolean {
        val n = number.filter { it.isDigit() || it == '+' }
        if (n.isEmpty()) return false
        if (n in STATIC) return true
        return try { PhoneNumberUtils.isEmergencyNumber(n) } catch (e: Exception) { false }
    }
    private companion object { val STATIC = setOf("112", "911", "999", "000", "110", "118", "119") }
}
