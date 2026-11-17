package com.patronhubdevs.securephone.core.telecom

import android.content.Intent
import android.content.pm.PackageManager
import android.telecom.Call
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.patronhubdevs.securephone.core.common.call.CallState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** DEVICE/EMULATOR tests (not run in the authoring sandbox). */
@RunWith(AndroidJUnit4::class)
class TelecomInstrumentedTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun emergencyNumbersAreRecognised() {
        val c = AndroidEmergencyNumberChecker()
        assertTrue(c.isEmergency("112")); assertTrue(c.isEmergency("911")); assertFalse(c.isEmergency("5551234")); assertFalse(c.isEmergency(""))
    }

    @Test fun telecomStatesMapToModel() {
        assertEquals(CallState.RINGING, CallStateMapper.map(Call.STATE_RINGING))
        assertEquals(CallState.ACTIVE, CallStateMapper.map(Call.STATE_ACTIVE))
        assertEquals(CallState.HOLDING, CallStateMapper.map(Call.STATE_HOLDING))
        assertEquals(CallState.DISCONNECTED, CallStateMapper.map(Call.STATE_DISCONNECTED))
    }

    /** Permission denial path: without CALL_PHONE granted, placing a call must report NeedsCallPermission, not crash. */
    @Test fun placingCallWithoutPermissionIsReportedNotThrown() {
        val placer = OutgoingCallPlacer(ctx, AndroidEmergencyNumberChecker())
        if (ctx.checkSelfPermission(android.Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED)
            assertEquals(PlaceResult.NeedsCallPermission, placer.place("5551234567"))
        assertEquals(PlaceResult.InvalidNumber, placer.place("   "))
    }

    /** Manifest wiring required for the default-dialer role is present and protected by the system-only permission. */
    @Test fun inCallServiceIsDeclaredWithBindPermission() {
        val svc = ctx.packageManager.queryIntentServices(Intent("android.telecom.InCallService"), PackageManager.GET_META_DATA)
            .firstOrNull { it.serviceInfo.name.endsWith("SecurePhoneInCallService") }
        assertTrue("InCallService not declared", svc != null)
        assertEquals("android.permission.BIND_INCALL_SERVICE", svc!!.serviceInfo.permission)
        assertTrue(svc.serviceInfo.metaData.getBoolean("android.telecom.IN_CALL_SERVICE_UI"))
    }

    @Test fun callScreeningServiceRequiresSystemPermission() {
        val s = ctx.packageManager.queryIntentServices(Intent("android.telecom.CallScreeningService"), 0)
            .firstOrNull { it.serviceInfo.name.endsWith("SecureCallScreeningService") }
        assertTrue(s != null); assertEquals("android.permission.BIND_SCREENING_SERVICE", s!!.serviceInfo.permission)
    }
}
