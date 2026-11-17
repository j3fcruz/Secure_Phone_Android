package com.patronhubdevs.securephone.core.telecom

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import com.patronhubdevs.securephone.core.common.log.SafeLog
import com.patronhubdevs.securephone.core.common.model.CallRecord
import com.patronhubdevs.securephone.core.common.model.CallType
import com.patronhubdevs.securephone.core.common.phone.EmergencyNumberChecker
import com.patronhubdevs.securephone.core.database.repo.BlocklistRepository
import com.patronhubdevs.securephone.core.database.repo.CallHistoryRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import javax.inject.Inject

/**
 * Local-only call screening: explicit blocklist + optional private/unknown rules. Entirely on-device.
 * Safety properties: emergency numbers are never blocked; any error, timeout or missing permission ALLOWS the
 * call (fail open); outgoing calls are never touched.
 */
@AndroidEntryPoint
class SecureCallScreeningService : CallScreeningService() {
    @Inject lateinit var blocklist: BlocklistRepository
    @Inject lateinit var history: CallHistoryRepository
    @Inject lateinit var emergency: EmergencyNumberChecker
    @Inject lateinit var settings: BlockingSettings
    @Inject lateinit var identity: CallerIdentityResolver

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    override fun onScreenCall(callDetails: Call.Details) {
        val incoming = Build.VERSION.SDK_INT < 29 || callDetails.callDirection == Call.Details.DIRECTION_INCOMING
        val number = callDetails.handle?.schemeSpecificPart.orEmpty()
        scope.launch {
            var block = false
            try {
                if (incoming && !emergency.isEmergency(number)) {
                    block = withTimeoutOrNull(SCREEN_TIMEOUT_MS) { shouldBlock(number) } == true
                }
            } catch (e: Exception) {
                SafeLog.e(TAG, "Screening failed; allowing call", e)
            } finally {
                respondToCall(callDetails, CallResponse.Builder().apply {
                    if (block) { setDisallowCall(true); setRejectCall(true); setSkipNotification(true); setSkipCallLog(false) }
                }.build())
            }
            if (block) runCatching {
                history.add(CallRecord(0, UUID.randomUUID().toString(), System.currentTimeMillis(), 0, CallType.BLOCKED, number))
            }
        }
    }

    private suspend fun shouldBlock(number: String): Boolean {
        if (number.isEmpty()) return settings.blockPrivateNumbers
        if (blocklist.isBlocked(number)) return true
        return settings.blockUnknownNumbers && identity.resolve(number) == null && contactsReadable()
    }

    /** Unknown-number rule only applies when we could actually have looked contacts up (else fail open). */
    private fun contactsReadable() = checkSelfPermission(android.Manifest.permission.READ_CONTACTS) == android.content.pm.PackageManager.PERMISSION_GRANTED

    private companion object { const val TAG = "Screening"; const val SCREEN_TIMEOUT_MS = 3_000L }
}
