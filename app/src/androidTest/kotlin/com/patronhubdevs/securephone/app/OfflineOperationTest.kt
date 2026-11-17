package com.patronhubdevs.securephone.app

import android.Manifest
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetSocketAddress
import java.net.Socket

/** DEVICE/EMULATOR tests (not run in the authoring sandbox). Proves the INSTALLED app really cannot use the network. */
@RunWith(AndroidJUnit4::class)
class OfflineOperationTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun installedPackageRequestsNoNetworkPermissions() {
        val requested = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toList()
        val banned = listOf("android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE", "android.permission.ACCESS_WIFI_STATE",
            "android.permission.CHANGE_NETWORK_STATE", "com.google.android.gms.permission.AD_ID", "android.permission.BLUETOOTH_CONNECT")
        assertEquals("Network-related permissions present: ${requested.filter { it in banned }}", emptyList<String>(), requested.filter { it in banned })
    }

    @Test fun permissionCheckReportsInternetDenied() =
        assertEquals(PackageManager.PERMISSION_DENIED, ctx.checkSelfPermission(Manifest.permission.INTERNET))

    /** Without INTERNET, the OS refuses to open any socket for this UID. */
    @Test fun socketConnectionsAreRefusedByTheOs() {
        try { Socket().use { it.connect(InetSocketAddress("93.184.216.34", 80), 1_500) }; fail("A network connection succeeded") }
        catch (e: SecurityException) { /* expected: permission denied */ }
        catch (e: java.io.IOException) { /* also acceptable: no route / blocked; never a successful connection */ }
    }

    @Test fun backupIsDisabledForTheApplication() {
        val info = ctx.packageManager.getApplicationInfo(ctx.packageName, 0)
        assertFalse("allowBackup must be false", info.flags and android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP != 0)
    }

    @Test fun onlyExpectedRuntimePermissionsAreDeclared() {
        val requested = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toSet()
        val allowed = setOf(Manifest.permission.READ_CONTACTS, Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE, Manifest.permission.WRITE_CALL_LOG, Manifest.permission.USE_FULL_SCREEN_INTENT,
            "android.permission.USE_BIOMETRIC", "android.permission.USE_FINGERPRINT", "android.permission.VIBRATE")
        val extra = requested.filter { it !in allowed && !it.endsWith("DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION") }
        assertTrue("Unexpected permissions: $extra", extra.isEmpty())
    }
}
