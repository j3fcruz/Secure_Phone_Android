package com.patronhubdevs.securephone.core.telecom

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import com.patronhubdevs.securephone.core.common.call.CallState
import com.patronhubdevs.securephone.core.common.call.CallTracker
import com.patronhubdevs.securephone.core.common.call.Direction
import com.patronhubdevs.securephone.core.common.log.SafeLog
import com.patronhubdevs.securephone.core.common.model.CallRecord
import com.patronhubdevs.securephone.core.common.phone.EmergencyNumberChecker
import com.patronhubdevs.securephone.core.database.repo.CallHistoryRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single owner of live-call state. Fed by [SecurePhoneInCallService] (Telecom callbacks, main thread) and
 * consumed by the in-call UI + notifications. All Telecom mutations are posted to the main thread.
 *
 * Lifecycle per Android Telecom: onCallAdded -> (Call.Callback state changes) -> onCallRemoved. History is
 * written exactly once, in onCallRemoved, from the [CallTracker] outcome.
 */
@Singleton
class InCallController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val history: CallHistoryRepository,
    private val identity: CallerIdentityResolver,
    private val emergency: EmergencyNumberChecker,
    private val notifier: CallNotifier,
) {
    private class Entry(val id: String, val call: Call, val tracker: CallTracker, val callback: Call.Callback, var identity: CallerIdentity? = null)

    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val entries = LinkedHashMap<String, Entry>()          // main thread only
    private var service: InCallService? = null

    private val _calls = MutableStateFlow<List<CallUiModel>>(emptyList())
    val calls: StateFlow<List<CallUiModel>> = _calls.asStateFlow()
    private val _audio = MutableStateFlow(AudioUi(false, AudioRoutes.EARPIECE, AudioRoutes.EARPIECE))
    val audio: StateFlow<AudioUi> = _audio.asStateFlow()

    // ---- service-facing -------------------------------------------------------------------------------------
    @Suppress("DEPRECATION")
    fun attach(s: InCallService) { service = s; s.callAudioState?.let(::onAudio) }
    fun detach(s: InCallService) { if (service === s) service = null }

    @Suppress("DEPRECATION")
    fun onAudio(a: CallAudioState) { _audio.value = AudioUi(a.isMuted, a.route, a.supportedRouteMask) }

    fun onCallAdded(call: Call) {
        val id = UUID.randomUUID().toString()
        val tracker = CallTracker(id, System.currentTimeMillis(), CallStateMapper.map(call.state), directionOf(call))
        val cb = object : Call.Callback() {
            override fun onStateChanged(c: Call, state: Int) = handleState(id, state)
            override fun onDetailsChanged(c: Call, details: Call.Details) = publish()
            override fun onConferenceableCallsChanged(c: Call, conferenceableCalls: MutableList<Call>) = publish()
            override fun onChildrenChanged(c: Call, children: MutableList<Call>) = publish()
            override fun onParentChanged(c: Call, parent: Call?) = publish()
        }
        call.registerCallback(cb)
        val e = Entry(id, call, tracker, cb)
        entries[id] = e
        publish()
        resolveIdentity(e)
        if (tracker.state != CallState.RINGING) launchUi()      // incoming calls surface via the full-screen notification
        else { launchUi() }                                      // best effort as well; may be blocked in background
    }

    fun onCallRemoved(call: Call) {
        val e = entries.values.firstOrNull { it.call === call } ?: return
        runCatching { call.unregisterCallback(e.callback) }
        val now = System.currentTimeMillis()
        if (e.tracker.state != CallState.DISCONNECTED) e.tracker.onState(CallState.DISCONNECTED, now, CallStateMapper.reason(call.details?.disconnectCause?.code))
        val d = call.details
        val isConferenceParent = d?.hasProperty(Call.Details.PROPERTY_CONFERENCE) == true
        val outcome = e.tracker.outcome()
        entries.remove(e.id)
        if (outcome != null && !isConferenceParent) {
            val number = d?.handle?.schemeSpecificPart.orEmpty()
            val rec = CallRecord(0, UUID.randomUUID().toString(), outcome.startedAtMs, outcome.durationSec, outcome.type, number,
                e.identity?.displayName, e.identity?.lookupKey, null)
            scope.launch { try { history.add(rec) } catch (ex: Exception) { SafeLog.e(TAG, "Could not store call history entry", ex) } }
        }
        publish()
    }

    // ---- UI-facing actions ----------------------------------------------------------------------------------
    fun answer(id: String) = onMain(id) { it.call.answer(VideoProfile.STATE_AUDIO_ONLY) }
    fun decline(id: String) = onMain(id) { it.tracker.markUserDeclined(); it.call.reject(false, null) }
    fun hangUp(id: String) = onMain(id) { it.call.disconnect() }
    fun hold(id: String) = onMain(id) { it.call.hold() }
    fun unhold(id: String) = onMain(id) { it.call.unhold() }

    /** Merges via the conference capability when offered, otherwise by conferencing with another live call. */
    fun merge(id: String) = onMain(id) { e ->
        val d = e.call.details
        if (d?.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) == true) e.call.mergeConference()
        else e.call.conferenceableCalls.firstOrNull()?.let { e.call.conference(it) }
    }

    /** Swaps active/held: native conference swap if offered, else hold this one and resume the other. */
    fun swap(id: String) = onMain(id) { e ->
        if (e.call.details?.can(Call.Details.CAPABILITY_SWAP_CONFERENCE) == true) e.call.swapConference()
        else {
            val other = entries.values.firstOrNull { it !== e && it.call.parent == null && it.tracker.state == CallState.HOLDING }
            if (e.tracker.state == CallState.ACTIVE) { e.call.hold(); other?.call?.unhold() } else { other?.call?.hold(); e.call.unhold() }
        }
    }

    fun setMuted(muted: Boolean) { main.post { service?.setMuted(muted) } }
    fun setAudioRoute(route: Int) { main.post { service?.setAudioRoute(route) } }

    /** Plays a DTMF tone for ~150 ms on the given call. */
    fun dtmf(id: String, digit: Char) = onMain(id) { e ->
        if (digit in "0123456789*#") { e.call.playDtmfTone(digit); main.postDelayed({ runCatching { e.call.stopDtmfTone() } }, 150) }
    }

    fun answerFromNotification(id: String) { answer(id); launchUi() }

    // ---- internals --------------------------------------------------------------------------------------------
    private fun handleState(id: String, state: Int) {
        val e = entries[id] ?: return
        val mapped = CallStateMapper.map(state)
        val reason = if (mapped == CallState.DISCONNECTED) CallStateMapper.reason(e.call.details?.disconnectCause?.code) else com.patronhubdevs.securephone.core.common.call.DisconnectReason.UNKNOWN
        e.tracker.onState(mapped, System.currentTimeMillis(), reason)
        publish()
    }

    private fun directionOf(call: Call): Direction? =
        if (Build.VERSION.SDK_INT >= 29) when (call.details?.callDirection) {
            Call.Details.DIRECTION_INCOMING -> Direction.INCOMING
            Call.Details.DIRECTION_OUTGOING -> Direction.OUTGOING
            else -> null
        } else null

    private fun resolveIdentity(e: Entry) {
        val number = e.call.details?.handle?.schemeSpecificPart.orEmpty()
        if (number.isEmpty()) return
        scope.launch {
            val found = try { identity.resolve(number) } catch (ex: Exception) { null }
            if (found != null) main.post { e.identity = found; publish() }
        }
    }

    private fun publish() {
        val models = entries.values.filter { it.call.parent == null }.map(::toModel)
        _calls.value = models
        notifier.render(models)
    }

    private fun toModel(e: Entry): CallUiModel {
        val d = e.call.details
        val number = d?.handle?.schemeSpecificPart.orEmpty()
        return CallUiModel(
            id = e.id, state = e.tracker.state, number = number, identity = e.identity,
            isIncoming = e.tracker.direction == Direction.INCOMING, connectedAtMs = e.tracker.connectedAtMs,
            canHold = d?.can(Call.Details.CAPABILITY_HOLD) == true || d?.can(Call.Details.CAPABILITY_SUPPORT_HOLD) == true,
            canMerge = d?.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) == true || e.call.conferenceableCalls.isNotEmpty(),
            canSwap = d?.can(Call.Details.CAPABILITY_SWAP_CONFERENCE) == true,
            isConference = d?.hasProperty(Call.Details.PROPERTY_CONFERENCE) == true,
            isEmergency = emergency.isEmergency(number),
        )
    }

    private fun onMain(id: String, block: (Entry) -> Unit) { main.post { entries[id]?.let(block) } }

    private fun launchUi() { try { context.startActivity(CallUiIntents.showInCall(context)) } catch (e: Exception) { /* background start blocked: notification path */ } }

    private companion object { const val TAG = "InCall" }
}
