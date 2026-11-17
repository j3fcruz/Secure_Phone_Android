package com.patronhubdevs.securephone.core.common.call

import com.patronhubdevs.securephone.core.common.model.CallType

/** Platform-independent call states (mapped from android.telecom.Call states in :core:telecom). */
enum class CallState { NEW, DIALING, CONNECTING, RINGING, ACTIVE, HOLDING, DISCONNECTING, DISCONNECTED }

enum class DisconnectReason { LOCAL, REMOTE, MISSED, REJECTED, BUSY, CANCELED, ERROR, UNKNOWN }

enum class Direction { INCOMING, OUTGOING }

data class CallOutcome(val type: CallType, val durationSec: Long, val startedAtMs: Long)

sealed interface Transition {
    data class Accepted(val from: CallState, val to: CallState) : Transition
    /** The platform reported a state our model considers unusual. State is still adopted (platform is the source of truth). */
    data class Anomalous(val from: CallState, val to: CallState) : Transition
    data object Unchanged : Transition
}

/** Legal-transition table for the call lifecycle. */
object CallTransitions {
    private val allowed: Map<CallState, Set<CallState>> = mapOf(
        CallState.NEW to setOf(CallState.DIALING, CallState.CONNECTING, CallState.RINGING, CallState.ACTIVE, CallState.DISCONNECTING, CallState.DISCONNECTED),
        CallState.DIALING to setOf(CallState.CONNECTING, CallState.ACTIVE, CallState.DISCONNECTING, CallState.DISCONNECTED),
        CallState.CONNECTING to setOf(CallState.DIALING, CallState.ACTIVE, CallState.DISCONNECTING, CallState.DISCONNECTED),
        CallState.RINGING to setOf(CallState.ACTIVE, CallState.DISCONNECTING, CallState.DISCONNECTED),
        CallState.ACTIVE to setOf(CallState.HOLDING, CallState.DISCONNECTING, CallState.DISCONNECTED),
        CallState.HOLDING to setOf(CallState.ACTIVE, CallState.DISCONNECTING, CallState.DISCONNECTED),
        CallState.DISCONNECTING to setOf(CallState.DISCONNECTED),
        CallState.DISCONNECTED to emptySet(),
    )

    fun isLegal(from: CallState, to: CallState): Boolean = to in (allowed[from] ?: emptySet())
}

/**
 * Tracks one call from creation to disconnect and classifies the outcome for history.
 * Not thread-safe: confine to the thread delivering Telecom callbacks.
 */
class CallTracker(
    val callId: String,
    val createdAtMs: Long,
    initialState: CallState,
    directionHint: Direction? = null,
) {
    var state: CallState = initialState
        private set
    val direction: Direction =
        directionHint ?: if (initialState == CallState.RINGING) Direction.INCOMING else Direction.OUTGOING
    var connectedAtMs: Long? = if (initialState == CallState.ACTIVE) createdAtMs else null
        private set
    var endedAtMs: Long? = null
        private set
    var userDeclined: Boolean = false
        private set
    private var reason: DisconnectReason = DisconnectReason.UNKNOWN

    fun markUserDeclined() { if (state == CallState.RINGING) userDeclined = true }

    fun onState(newState: CallState, nowMs: Long, disconnectReason: DisconnectReason = DisconnectReason.UNKNOWN): Transition {
        if (newState == state) return Transition.Unchanged
        val from = state
        val legal = CallTransitions.isLegal(from, newState)
        state = newState
        if (newState == CallState.ACTIVE && connectedAtMs == null) connectedAtMs = nowMs
        if (newState == CallState.DISCONNECTED) { endedAtMs = nowMs; reason = disconnectReason }
        return if (legal) Transition.Accepted(from, newState) else Transition.Anomalous(from, newState)
    }

    /** Non-null once the call is DISCONNECTED. */
    fun outcome(): CallOutcome? {
        val end = endedAtMs ?: return null
        val connected = connectedAtMs
        val duration = if (connected != null) ((end - connected).coerceAtLeast(0) / 1000) else 0L
        val type = when {
            direction == Direction.OUTGOING -> CallType.OUTGOING
            connected != null -> CallType.INCOMING
            userDeclined || reason == DisconnectReason.REJECTED -> CallType.REJECTED
            else -> CallType.MISSED
        }
        return CallOutcome(type, duration, createdAtMs)
    }
}
