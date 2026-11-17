package com.patronhubdevs.securephone.core.common

import com.patronhubdevs.securephone.core.common.call.CallState
import com.patronhubdevs.securephone.core.common.call.CallTracker
import com.patronhubdevs.securephone.core.common.call.CallTransitions
import com.patronhubdevs.securephone.core.common.call.DisconnectReason
import com.patronhubdevs.securephone.core.common.call.Direction
import com.patronhubdevs.securephone.core.common.call.Transition
import com.patronhubdevs.securephone.core.common.model.CallType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallTrackerTest {
    @Test fun answeredIncomingCallRecordsDuration() {
        val t = CallTracker("c1", 1_000, CallState.RINGING)
        assertEquals(Direction.INCOMING, t.direction)
        assertTrue(t.onState(CallState.ACTIVE, 3_000) is Transition.Accepted)
        t.onState(CallState.DISCONNECTED, 13_500, DisconnectReason.REMOTE)
        val o = t.outcome()!!
        assertEquals(CallType.INCOMING, o.type)
        assertEquals(10, o.durationSec)
    }
    @Test fun unansweredIncomingIsMissed() {
        val t = CallTracker("c2", 0, CallState.RINGING)
        t.onState(CallState.DISCONNECTED, 20_000, DisconnectReason.MISSED)
        assertEquals(CallType.MISSED, t.outcome()!!.type)
    }
    @Test fun declinedIncomingIsRejected() {
        val t = CallTracker("c3", 0, CallState.RINGING)
        t.markUserDeclined()
        t.onState(CallState.DISCONNECTED, 1_000, DisconnectReason.LOCAL)
        assertEquals(CallType.REJECTED, t.outcome()!!.type)
    }
    @Test fun rejectedCauseWithoutUserFlagIsRejected() {
        val t = CallTracker("c4", 0, CallState.RINGING)
        t.onState(CallState.DISCONNECTED, 1_000, DisconnectReason.REJECTED)
        assertEquals(CallType.REJECTED, t.outcome()!!.type)
    }
    @Test fun outgoingNeverConnectedHasZeroDuration() {
        val t = CallTracker("c5", 0, CallState.DIALING)
        t.onState(CallState.DISCONNECTED, 9_000, DisconnectReason.BUSY)
        val o = t.outcome()!!
        assertEquals(CallType.OUTGOING, o.type); assertEquals(0, o.durationSec)
    }
    @Test fun holdResumeKeepsFirstConnectTime() {
        val t = CallTracker("c6", 0, CallState.DIALING)
        t.onState(CallState.ACTIVE, 2_000)
        assertTrue(t.onState(CallState.HOLDING, 4_000) is Transition.Accepted)
        assertTrue(t.onState(CallState.ACTIVE, 6_000) is Transition.Accepted)
        t.onState(CallState.DISCONNECTED, 12_000, DisconnectReason.LOCAL)
        assertEquals(10, t.outcome()!!.durationSec)
    }
    @Test fun outcomeIsNullUntilDisconnected() {
        val t = CallTracker("c7", 0, CallState.DIALING)
        assertNull(t.outcome())
    }
    @Test fun illegalTransitionIsFlaggedButAdopted() {
        val t = CallTracker("c8", 0, CallState.DIALING)
        t.onState(CallState.DISCONNECTED, 1)
        assertTrue(t.onState(CallState.ACTIVE, 2) is Transition.Anomalous)
        assertEquals(CallState.ACTIVE, t.state)
    }
    @Test fun sameStateIsUnchanged() {
        val t = CallTracker("c9", 0, CallState.ACTIVE)
        assertEquals(Transition.Unchanged, t.onState(CallState.ACTIVE, 5))
    }
    @Test fun transitionTableBasics() {
        assertTrue(CallTransitions.isLegal(CallState.RINGING, CallState.ACTIVE))
        assertFalse(CallTransitions.isLegal(CallState.DISCONNECTED, CallState.ACTIVE))
        assertFalse(CallTransitions.isLegal(CallState.RINGING, CallState.HOLDING))
    }
    @Test fun userDeclineOnlyCountsWhileRinging() {
        val t = CallTracker("c10", 0, CallState.DIALING)
        t.markUserDeclined()
        assertFalse(t.userDeclined)
    }
}
