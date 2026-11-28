package com.patronhubdevs.securephone.app.incall

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapCalls
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.patronhubdevs.securephone.core.common.call.CallState
import com.patronhubdevs.securephone.core.design.CallerAvatar
import com.patronhubdevs.securephone.core.design.Formats
import com.patronhubdevs.securephone.core.design.Spacing
import com.patronhubdevs.securephone.core.telecom.AudioRoutes
import com.patronhubdevs.securephone.core.telecom.AudioUi
import com.patronhubdevs.securephone.core.telecom.CallUiModel
import com.patronhubdevs.securephone.core.telecom.InCallController
import com.patronhubdevs.securephone.core.telecom.PhoneFormat
import kotlinx.coroutines.delay

private val AnswerGreen = Color(0xFF2E9D57)

@Composable
fun InCallScreen(controller: InCallController, onNoCalls: () -> Unit) {
    val calls = controller.calls.collectAsStateWithLifecycle().value
    val audio = controller.audio.collectAsStateWithLifecycle().value
    var sawCall by remember { mutableStateOf(false) }

    // Close shortly after the last call ends (grace period lets "Call ended" be seen/announced).
    LaunchedEffect(calls.isEmpty()) {
        if (calls.isEmpty()) { delay(if (sawCall) 1200 else 2500); onNoCalls() } else sawCall = true
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val ringing = calls.firstOrNull { it.state == CallState.RINGING }
        val primary = calls.firstOrNull { it.state != CallState.RINGING && it.state != CallState.DISCONNECTED } ?: calls.firstOrNull { it.state != CallState.RINGING }
        when {
            ringing != null -> Incoming(ringing, onAnswer = { controller.answer(ringing.id) }, onDecline = { controller.decline(ringing.id) }, hasOther = primary != null)
            primary != null -> Active(primary, calls.filter { it.id != primary.id }, audio, controller)
            else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Call ended", style = MaterialTheme.typography.titleLarge) }
        }
    }
}

@Composable
private fun Header(c: CallUiModel, status: String) {
    Column(Modifier.fillMaxWidth().padding(top = Spacing.xl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        CallerAvatar(c.title, c.identity?.photoUri, size = 112.dp)
        Text(c.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        if (c.identity?.displayName != null && c.number.isNotEmpty()) Text(PhoneFormat.format(c.number), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (c.isEmergency) Text("Emergency call", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleSmall)
        Text(status, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Incoming(c: CallUiModel, onAnswer: () -> Unit, onDecline: () -> Unit, hasOther: Boolean) {
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(Spacing.l), horizontalAlignment = Alignment.CenterHorizontally) {
        Header(c, if (c.number.isEmpty()) "Incoming call from an unknown caller" else "Incoming call")
        if (hasOther) Text("Answering puts your current call on hold", Modifier.padding(top = Spacing.m), style = MaterialTheme.typography.bodySmall)
        Box(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().padding(bottom = Spacing.xl), horizontalArrangement = Arrangement.SpaceEvenly) {
            RoundAction(Icons.Default.CallEnd, "Decline call", MaterialTheme.colorScheme.error, Color.White, onDecline)
            RoundAction(Icons.Default.Call, "Answer call", AnswerGreen, Color.White, onAnswer)
        }
    }
}

@Composable
private fun Active(c: CallUiModel, others: List<CallUiModel>, audio: AudioUi, controller: InCallController) {
    var keypad by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    val elapsed by produceState(0L, c.connectedAtMs) {
        while (true) { value = c.connectedAtMs?.let { (System.currentTimeMillis() - it) / 1000 } ?: 0L; delay(1000) }
    }
    val status = when (c.state) {
        CallState.DIALING, CallState.CONNECTING, CallState.NEW -> "Calling…"
        CallState.ACTIVE -> Formats.duration(elapsed)
        CallState.HOLDING -> "On hold · " + Formats.duration(elapsed)
        CallState.DISCONNECTING, CallState.DISCONNECTED -> "Call ended"
        CallState.RINGING -> "Ringing"
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(Spacing.l), horizontalAlignment = Alignment.CenterHorizontally) {
        others.forEach { o ->
            Surface(Modifier.fillMaxWidth().padding(bottom = Spacing.s), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Row(Modifier.padding(horizontal = Spacing.m), verticalAlignment = Alignment.CenterVertically) {
                    Text("${o.title} · ${if (o.state == CallState.HOLDING) "on hold" else o.state.name.lowercase()}", Modifier.weight(1f))
                    TextButton({ controller.swap(c.id) }) { Text("Swap") }
                }
            }
        }
        Header(c, status)
        Box(Modifier.size(Spacing.l))
        if (keypad) {
            Text(typed, style = MaterialTheme.typography.headlineSmall)
            listOf("123", "456", "789", "*0#").forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m), modifier = Modifier.padding(vertical = 4.dp)) {
                    row.forEach { d ->
                        FilledIconButton({ typed = (typed + d).takeLast(24); controller.dtmf(c.id, d) }, Modifier.size(64.dp).semantics { contentDescription = "Send tone $d" },
                            colors = IconButtonDefaults.filledTonalIconButtonColors()) { Text(d.toString(), style = MaterialTheme.typography.headlineSmall) }
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Toggle(if (audio.muted) Icons.Default.MicOff else Icons.Default.Mic, if (audio.muted) "Unmute" else "Mute", audio.muted) { controller.setMuted(!audio.muted) }
                Toggle(Icons.Default.Dialpad, "Keypad", false) { keypad = true }
                if (c.canHold) Toggle(if (c.state == CallState.HOLDING) Icons.Default.PlayArrow else Icons.Default.Pause, if (c.state == CallState.HOLDING) "Resume" else "Hold", c.state == CallState.HOLDING) {
                    if (c.state == CallState.HOLDING) controller.unhold(c.id) else controller.hold(c.id)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = Spacing.m), horizontalArrangement = Arrangement.SpaceEvenly) {
                if (c.canMerge) Toggle(Icons.AutoMirrored.Filled.CallMerge, "Merge", false) { controller.merge(c.id) }
                if (c.canSwap || others.isNotEmpty()) Toggle(Icons.Default.SwapCalls, "Swap", false) { controller.swap(c.id) }
            }
            Row(Modifier.padding(top = Spacing.l), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                if (audio.supports(AudioRoutes.EARPIECE)) RouteChip("Phone", Icons.Default.PhoneInTalk, audio.route == AudioRoutes.EARPIECE) { controller.setAudioRoute(AudioRoutes.EARPIECE) }
                if (audio.supports(AudioRoutes.WIRED_HEADSET)) RouteChip("Headset", Icons.Default.Headset, audio.route == AudioRoutes.WIRED_HEADSET) { controller.setAudioRoute(AudioRoutes.WIRED_HEADSET) }
                if (audio.supports(AudioRoutes.BLUETOOTH)) RouteChip("Bluetooth", Icons.Default.Bluetooth, audio.route == AudioRoutes.BLUETOOTH) { controller.setAudioRoute(AudioRoutes.BLUETOOTH) }
                if (audio.supports(AudioRoutes.SPEAKER)) RouteChip("Speaker", Icons.AutoMirrored.Filled.VolumeUp, audio.route == AudioRoutes.SPEAKER) { controller.setAudioRoute(AudioRoutes.SPEAKER) }
            }
        }
        Box(Modifier.size(Spacing.l))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.l), verticalAlignment = Alignment.CenterVertically) {
            if (keypad) TextButton({ keypad = false }) { Text("Hide keypad") }
            RoundAction(Icons.Default.CallEnd, "End call", MaterialTheme.colorScheme.error, Color.White) { controller.hangUp(c.id) }
        }
    }
}

@Composable
private fun RoundAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, bg: Color, fg: Color, onClick: () -> Unit) {
    FilledIconButton(onClick, Modifier.size(76.dp).semantics { contentDescription = label },
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = bg, contentColor = fg)) { Icon(icon, null, Modifier.size(34.dp)) }
}

@Composable
private fun Toggle(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, checked: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconToggleButton(checked, { onClick() }, Modifier.size(64.dp).semantics { contentDescription = label }) { Icon(icon, null) }
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun RouteChip(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean, onClick: () -> Unit) =
    FilterChip(selected, onClick, { Text(label) }, leadingIcon = { Icon(icon, null, Modifier.size(18.dp)) })
