package com.patronhubdevs.securephone.core.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface CallControllerEntryPoint { fun controller(): InCallController }

/** Handles notification buttons. Uses an EntryPoint (not @AndroidEntryPoint) to avoid Kotlin's abstract-super restriction. */
class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(CallUiIntents.EXTRA_CALL_ID) ?: return
        val c = EntryPointAccessors.fromApplication(context.applicationContext, CallControllerEntryPoint::class.java).controller()
        when (intent.action) {
            CallUiIntents.ACTION_ANSWER -> c.answerFromNotification(id)
            CallUiIntents.ACTION_DECLINE -> c.decline(id)
            CallUiIntents.ACTION_HANGUP -> c.hangUp(id)
        }
    }
}
