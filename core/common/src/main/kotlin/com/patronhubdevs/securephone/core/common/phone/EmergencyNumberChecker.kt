package com.patronhubdevs.securephone.core.common.phone

/**
 * Decides whether a number is an emergency number. Backed by the platform (TelephonyManager/PhoneNumberUtils)
 * in :core:telecom so that the SIM/region-specific list is always the OS's own. Emergency numbers are never
 * blockable, never routed through a SIM picker and never passed through custom call logic.
 */
fun interface EmergencyNumberChecker { fun isEmergency(number: String): Boolean }
