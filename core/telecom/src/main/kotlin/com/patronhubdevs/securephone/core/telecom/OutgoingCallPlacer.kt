package com.patronhubdevs.securephone.core.telecom

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat
import com.patronhubdevs.securephone.core.common.phone.EmergencyNumberChecker
import com.patronhubdevs.securephone.core.common.phone.PhoneNumbers
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class SimAccount(val handle: PhoneAccountHandle, val label: String)

sealed interface PlaceResult {
    data object Placed : PlaceResult
    data object NeedsCallPermission : PlaceResult
    data object InvalidNumber : PlaceResult
    data object Failed : PlaceResult
}

/**
 * Places calls ONLY through TelecomManager.placeCall (no hidden APIs). Works in limited mode too: Android then
 * shows the default dialer's call screen. Emergency numbers bypass SIM selection entirely.
 */
@Singleton
class OutgoingCallPlacer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val emergency: EmergencyNumberChecker,
) {
    private val telecom get() = context.getSystemService(TelecomManager::class.java)

    fun isEmergency(number: String) = emergency.isEmergency(number)

    /** Empty if READ_PHONE_STATE is not granted or there is no choice to make. */
    fun simChoices(): List<SimAccount> {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return emptyList()
        return try {
            val accounts = telecom.callCapablePhoneAccounts
            if (accounts.size < 2) emptyList()
            else accounts.map { h -> SimAccount(h, telecom.getPhoneAccount(h)?.label?.toString() ?: "SIM") }
        } catch (e: SecurityException) { emptyList() }
    }

    /** Long-press "1": Telecom resolves the voicemail number for the chosen/default account. */
    fun placeVoicemail(): PlaceResult {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) return PlaceResult.NeedsCallPermission
        return try { telecom.placeCall(Uri.fromParts(PhoneAccount.SCHEME_VOICEMAIL, "", null), Bundle()); PlaceResult.Placed }
        catch (e: SecurityException) { PlaceResult.NeedsCallPermission } catch (e: Exception) { PlaceResult.Failed }
    }

    fun place(rawNumber: String, account: PhoneAccountHandle? = null): PlaceResult {
        val number = PhoneNumbers.sanitizeDialable(rawNumber)
        if (number.isEmpty()) return PlaceResult.InvalidNumber
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED)
            return PlaceResult.NeedsCallPermission
        val extras = Bundle()
        if (account != null && !emergency.isEmergency(number)) extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, account)
        return try {
            telecom.placeCall(Uri.fromParts(PhoneAccount.SCHEME_TEL, number, null), extras); PlaceResult.Placed
        } catch (e: SecurityException) { PlaceResult.NeedsCallPermission }
          catch (e: Exception) { PlaceResult.Failed }
    }
}
