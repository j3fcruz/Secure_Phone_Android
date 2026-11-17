package com.patronhubdevs.securephone.core.telecom

import android.telecom.Call
import android.telecom.DisconnectCause
import com.patronhubdevs.securephone.core.common.call.CallState
import com.patronhubdevs.securephone.core.common.call.DisconnectReason

/** Maps android.telecom constants to the platform-independent model (the model itself is unit-tested on the JVM). */
object CallStateMapper {
    @Suppress("DEPRECATION")
    fun map(telecomState: Int): CallState = when (telecomState) {
        Call.STATE_NEW -> CallState.NEW
        Call.STATE_DIALING, Call.STATE_PULLING_CALL, Call.STATE_SELECT_PHONE_ACCOUNT -> CallState.DIALING
        Call.STATE_CONNECTING -> CallState.CONNECTING
        Call.STATE_RINGING -> CallState.RINGING
        Call.STATE_ACTIVE -> CallState.ACTIVE
        Call.STATE_HOLDING -> CallState.HOLDING
        Call.STATE_DISCONNECTING -> CallState.DISCONNECTING
        Call.STATE_DISCONNECTED -> CallState.DISCONNECTED
        else -> CallState.NEW
    }

    fun reason(code: Int?): DisconnectReason = when (code) {
        DisconnectCause.LOCAL -> DisconnectReason.LOCAL
        DisconnectCause.REMOTE -> DisconnectReason.REMOTE
        DisconnectCause.MISSED -> DisconnectReason.MISSED
        DisconnectCause.REJECTED -> DisconnectReason.REJECTED
        DisconnectCause.BUSY -> DisconnectReason.BUSY
        DisconnectCause.CANCELED -> DisconnectReason.CANCELED
        DisconnectCause.ERROR -> DisconnectReason.ERROR
        else -> DisconnectReason.UNKNOWN
    }
}
