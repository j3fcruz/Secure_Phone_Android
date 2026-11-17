package com.patronhubdevs.securephone.core.telecom

import com.patronhubdevs.securephone.core.common.call.CallState

data class CallerIdentity(val displayName: String?, val photoUri: String?, val lookupKey: String?)

/** Implemented by :feature:contacts (ContactsProvider PhoneLookup). Returns null when unknown or permission denied. */
interface CallerIdentityResolver { suspend fun resolve(number: String): CallerIdentity? }

data class CallUiModel(
    val id: String,
    val state: CallState,
    val number: String,
    val identity: CallerIdentity?,
    val isIncoming: Boolean,
    val connectedAtMs: Long?,
    val canHold: Boolean,
    val canMerge: Boolean,
    val canSwap: Boolean,
    val isConference: Boolean,
    val isEmergency: Boolean,
) {
    val title: String get() = identity?.displayName ?: number.ifEmpty { "Unknown" }
}

data class AudioUi(val muted: Boolean, val route: Int, val supportedRoutes: Int) {
    fun supports(route: Int) = supportedRoutes and route != 0
}

object AudioRoutes {
    const val EARPIECE = 1; const val BLUETOOTH = 2; const val WIRED_HEADSET = 4; const val SPEAKER = 8
}
