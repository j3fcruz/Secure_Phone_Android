package com.patronhubdevs.securephone.core.telecom

import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Bound by Telecom when this app holds the default-dialer role. Pure adapter around [InCallController]. */
@AndroidEntryPoint
class SecurePhoneInCallService : InCallService() {
    @Inject lateinit var controller: InCallController

    override fun onCreate() { super.onCreate(); controller.attach(this) }
    override fun onDestroy() { controller.detach(this); super.onDestroy() }

    override fun onCallAdded(call: Call) { super.onCallAdded(call); controller.onCallAdded(call) }
    override fun onCallRemoved(call: Call) { controller.onCallRemoved(call); super.onCallRemoved(call) }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState) { controller.onAudio(audioState) }
}
