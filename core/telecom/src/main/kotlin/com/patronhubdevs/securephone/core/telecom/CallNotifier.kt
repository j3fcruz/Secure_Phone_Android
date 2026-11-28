package com.patronhubdevs.securephone.core.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import com.patronhubdevs.securephone.core.common.call.CallState
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

object CallUiIntents {
    /** Implicit-but-package-scoped action handled by InCallActivity in :app (keeps :core:telecom UI-agnostic). */
    const val ACTION_SHOW_IN_CALL = "com.patronhubdevs.securephone.action.SHOW_IN_CALL"
    const val ACTION_ANSWER = "com.patronhubdevs.securephone.action.ANSWER"
    const val ACTION_DECLINE = "com.patronhubdevs.securephone.action.DECLINE"
    const val ACTION_HANGUP = "com.patronhubdevs.securephone.action.HANGUP"
    const val EXTRA_CALL_ID = "call_id"

    fun showInCall(context: Context): Intent = Intent(ACTION_SHOW_IN_CALL).setPackage(context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
}

/** Incoming (full-screen) and ongoing call notifications. Lock-screen content is redacted to a generic title. */
@Singleton
class CallNotifier @Inject constructor(@ApplicationContext private val context: Context) {
    private val nm = NotificationManagerCompat.from(context)

    init {
        val sys = context.getSystemService(NotificationManager::class.java)
        sys.createNotificationChannel(NotificationChannel(CH_INCOMING, "Incoming calls", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null); enableVibration(false); setShowBadge(false)   // the system ringer rings
        })
        sys.createNotificationChannel(NotificationChannel(CH_ONGOING, "Ongoing calls", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
    }

    fun render(calls: List<CallUiModel>) {
        val ringing = calls.firstOrNull { it.state == CallState.RINGING }
        val live = calls.firstOrNull { it.state != CallState.DISCONNECTED && it.state != CallState.DISCONNECTING }
        when {
            ringing != null -> post(incoming(ringing))
            live != null -> post(ongoing(live))
            else -> nm.cancel(ID)
        }
    }

    fun cancelAll() = nm.cancel(ID)

    /**
     * POST_NOTIFICATIONS is declared in :app's manifest (runtime permission on API 33+), which lint cannot see when it
     * analyses this module alone. We check it explicitly; if denied we skip posting (the system call UI still works).
     */
    @SuppressLint("MissingPermission")
    private fun post(n: android.app.Notification) {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!granted) return
        try { nm.notify(ID, n) } catch (e: SecurityException) { /* permission revoked between check and notify */ }
    }

    private fun openUi(): PendingIntent =
        PendingIntent.getActivity(context, 0, CallUiIntents.showInCall(context), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun action(action: String, id: String, req: Int): PendingIntent =
        PendingIntent.getBroadcast(context, req, Intent(context, CallActionReceiver::class.java).setAction(action)
            .putExtra(CallUiIntents.EXTRA_CALL_ID, id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun publicVersion(text: String) = NotificationCompat.Builder(context, CH_INCOMING)
        .setSmallIcon(android.R.drawable.sym_action_call).setContentTitle(text).build()

    private fun incoming(c: CallUiModel) = NotificationCompat.Builder(context, CH_INCOMING)
        .setSmallIcon(android.R.drawable.sym_call_incoming)
        .setContentTitle(c.title).setContentText("Incoming call")
        .setCategory(NotificationCompat.CATEGORY_CALL).setPriority(NotificationCompat.PRIORITY_HIGH)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(publicVersion("Incoming call"))
        .setOngoing(true).setOnlyAlertOnce(true)
        .setContentIntent(openUi()).setFullScreenIntent(openUi(), true)
        .setStyle(NotificationCompat.CallStyle.forIncomingCall(
            Person.Builder().setName(c.title).build(), action(CallUiIntents.ACTION_DECLINE, c.id, 1), action(CallUiIntents.ACTION_ANSWER, c.id, 2)))
        .build()

    private fun ongoing(c: CallUiModel) = NotificationCompat.Builder(context, CH_ONGOING)
        .setSmallIcon(android.R.drawable.sym_action_call)
        .setContentTitle(c.title).setContentText(if (c.state == CallState.HOLDING) "On hold" else "Ongoing call")
        .setCategory(NotificationCompat.CATEGORY_CALL).setOngoing(true).setOnlyAlertOnce(true)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(publicVersion("Ongoing call"))
        .setContentIntent(openUi())
        .setStyle(NotificationCompat.CallStyle.forOngoingCall(Person.Builder().setName(c.title).build(), action(CallUiIntents.ACTION_HANGUP, c.id, 3)))
        .build()

    private companion object { const val CH_INCOMING = "incoming_calls"; const val CH_ONGOING = "ongoing_calls"; const val ID = 1001 }
}
