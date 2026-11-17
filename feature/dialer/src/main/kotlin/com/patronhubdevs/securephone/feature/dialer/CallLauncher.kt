package com.patronhubdevs.securephone.feature.dialer

import android.Manifest
import android.telecom.PhoneAccountHandle
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.patronhubdevs.securephone.core.design.AppSettings
import com.patronhubdevs.securephone.core.telecom.OutgoingCallPlacer
import com.patronhubdevs.securephone.core.telecom.PlaceResult
import com.patronhubdevs.securephone.core.telecom.SimAccount
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class CallLauncherViewModel @Inject constructor(val placer: OutgoingCallPlacer, val settings: AppSettings) : ViewModel()

private fun key(h: PhoneAccountHandle) = "${h.componentName.flattenToString()}|${h.id}"

/**
 * Returns a function that starts a call: requests Phone permissions on demand, bypasses SIM selection for
 * emergency numbers, honours a remembered SIM, otherwise asks (dual-SIM). Used by every screen that can call.
 */
@Composable
fun rememberCallLauncher(): (String) -> Unit {
    val vm: CallLauncherViewModel = hiltViewModel()
    val ctx = LocalContext.current
    var pending by remember { mutableStateOf<String?>(null) }
    var choice by remember { mutableStateOf<Pair<String, List<SimAccount>>?>(null) }

    fun report(r: PlaceResult) {
        val msg = when (r) {
            PlaceResult.Placed -> null
            PlaceResult.NeedsCallPermission -> "Calling needs the Phone permission"
            PlaceResult.InvalidNumber -> "Enter a valid number"
            PlaceResult.Failed -> "The call could not be started"
        }
        if (msg != null) Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
    }

    fun start(number: String) {
        if (vm.placer.isEmergency(number)) { report(vm.placer.place(number)); return }       // never touch emergency calls
        val sims = vm.placer.simChoices()
        val remembered = sims.firstOrNull { key(it.handle) == vm.settings.preferredSim }
        when {
            sims.isEmpty() -> report(vm.placer.place(number))
            remembered != null -> report(vm.placer.place(number, remembered.handle))
            else -> choice = number to sims
        }
    }

    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val n = pending; pending = null
        if (grants[Manifest.permission.CALL_PHONE] == true && n != null) start(n)
        else Toast.makeText(ctx, "Calling needs the Phone permission", Toast.LENGTH_SHORT).show()
    }

    choice?.let { (number, sims) ->
        var rememberChoice by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { choice = null },
            title = { Text("Call with") },
            text = {
                androidx.compose.foundation.layout.Column {
                    sims.forEach { sim ->
                        TextButton(onClick = {
                            if (rememberChoice) vm.settings.preferredSim = key(sim.handle)
                            choice = null; report(vm.placer.place(number, sim.handle))
                        }, modifier = Modifier.fillMaxWidth()) { Text(sim.label) }
                    }
                    Row(Modifier.fillMaxWidth().clickable { rememberChoice = !rememberChoice }.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(rememberChoice, { rememberChoice = it }); Text("Remember my choice")
                    }
                }
            },
            confirmButton = {}, dismissButton = { TextButton(onClick = { choice = null }) { Text("Cancel") } },
        )
    }

    return { number ->
        if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, Manifest.permission.CALL_PHONE) == android.content.pm.PackageManager.PERMISSION_GRANTED) start(number)
        else { pending = number; perms.launch(arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE)) }
    }
}

/** Voicemail variant used by long-press on "1". */
@Composable
fun rememberVoicemailLauncher(): () -> Unit {
    val vm: CallLauncherViewModel = hiltViewModel()
    val ctx = LocalContext.current
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { g ->
        if (g[Manifest.permission.CALL_PHONE] == true) vm.placer.placeVoicemail() else Toast.makeText(ctx, "Calling needs the Phone permission", Toast.LENGTH_SHORT).show()
    }
    return {
        if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, Manifest.permission.CALL_PHONE) == android.content.pm.PackageManager.PERMISSION_GRANTED) vm.placer.placeVoicemail()
        else perms.launch(arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE))
    }
}
