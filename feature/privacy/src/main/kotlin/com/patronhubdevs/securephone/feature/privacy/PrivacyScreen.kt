package com.patronhubdevs.securephone.feature.privacy

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.patronhubdevs.securephone.core.crypto.AutoLockTimeout
import com.patronhubdevs.securephone.core.crypto.BackupStage
import com.patronhubdevs.securephone.core.crypto.KeyProtection
import com.patronhubdevs.securephone.core.design.SectionHeader
import com.patronhubdevs.securephone.core.design.Spacing
import com.patronhubdevs.securephone.core.security.BiometricUnlockManager.Availability

private enum class Dialog { SET_PIN, CHANGE_PIN, REMOVE_PIN, BACKUP_PASSWORD, RESTORE_PASSWORD, ROTATE }

@Composable
fun PrivacyScreen(vm: PrivacyViewModel = hiltViewModel()) {
    val s = vm.state.collectAsStateWithLifecycle().value
    val ctx = LocalContext.current
    var dialog by remember { mutableStateOf<Dialog?>(null) }
    var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var timeoutMenu by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.refresh() }
    LaunchedEffect(s.message, s.error) { (s.message ?: s.error)?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show(); vm.consumeMessages() } }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) vm.exportTo(uri) else vm.cancelPendingBackup()
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) { restoreUri = uri; dialog = Dialog.RESTORE_PASSWORD } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Spacing.xl)) {
        SectionHeader("Status")
        Card(Modifier.fillMaxWidth().padding(horizontal = Spacing.m), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                StatusLine("Network", if (s.hasNetworkPermission) "This build requests network access (unexpected!)" else "No network permission. This app cannot go online.", ok = !s.hasNetworkPermission)
                StatusLine("Encryption keys", when (s.keyProtection) {
                    KeyProtection.HARDWARE_STRONGBOX -> "Hardware-backed (StrongBox)"
                    KeyProtection.HARDWARE_TEE -> "Hardware-backed (secure environment)"
                    KeyProtection.SOFTWARE -> "Software-only keystore: weaker protection on this device"
                    null -> "Checking…"
                }, ok = s.keyProtection != KeyProtection.SOFTWARE)
                StatusLine("Key versions in use", s.keyVersions.joinToString().ifEmpty { "-" }, ok = true)
            }
        }

        SectionHeader("App lock")
        if (!s.pinSet) ListItem(headlineContent = { Text("Set a PIN") }, supportingContent = { Text("Locks the app's screens. 6–12 digits.") },
            trailingContent = { Button({ dialog = Dialog.SET_PIN }) { Text("Set") } })
        else {
            ListItem(headlineContent = { Text("PIN") }, supportingContent = { Text("Wrong attempts are throttled with growing delays") },
                trailingContent = { Column { TextButton({ dialog = Dialog.CHANGE_PIN }) { Text("Change") }; TextButton({ dialog = Dialog.REMOVE_PIN }) { Text("Remove") } } })
            val bioText = when (s.biometric) {
                Availability.AVAILABLE -> "Unlock with a strong biometric (fingerprint/face class 3)"
                Availability.NOT_ENROLLED -> "No biometrics enrolled in Android settings"
                Availability.NO_HARDWARE -> "No biometric hardware"
                else -> "Biometrics unavailable right now"
            }
            ListItem(headlineContent = { Text("Biometric unlock") }, supportingContent = { Text(bioText) }, trailingContent = {
                Switch(s.biometricEnabled, { on -> if (on) (ctx as? FragmentActivity)?.let(vm::enableBiometric) else vm.disableBiometric() }, enabled = s.biometric == Availability.AVAILABLE || s.biometricEnabled)
            })
            ListItem(headlineContent = { Text("Lock after") }, supportingContent = { Text(label(s.autoLock)) }, trailingContent = {
                TextButton({ timeoutMenu = true }) { Text("Change") }
                DropdownMenu(timeoutMenu, { timeoutMenu = false }) {
                    AutoLockTimeout.entries.forEach { t -> DropdownMenuItem({ Text(label(t)) }, { vm.setAutoLock(t); timeoutMenu = false }) }
                }
            })
            ListItem(headlineContent = { Text("Lock now") }, trailingContent = { OutlinedButton(vm::lockNow) { Text("Lock") } })
        }
        ListItem(headlineContent = { Text("Hide app content in screenshots and recents") }, supportingContent = { Text("Blocks screenshots, screen recording and the task-switcher preview") },
            trailingContent = { Switch(s.secureScreens, vm::setSecureScreens) })

        SectionHeader("Encrypted backup")
        Column(Modifier.padding(horizontal = Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Text("Backups are encrypted with a password you choose (AES-256-GCM, PBKDF2-SHA512). There is no password recovery: lose the password and the backup is unreadable. Restoring only adds missing entries; it never overwrites or deletes.", style = MaterialTheme.typography.bodySmall)
            Button({ dialog = Dialog.BACKUP_PASSWORD }, Modifier.fillMaxWidth(), enabled = !s.working) { Text("Create backup…") }
            OutlinedButton({ open.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = !s.working) { Text("Restore from backup…") }
            if (s.working) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(when (s.stage) {
                    BackupStage.DERIVING_KEY -> "Deriving key from password…"; BackupStage.ENCRYPTING -> "Encrypting…"
                    BackupStage.VERIFYING_PASSWORD -> "Checking password…"; BackupStage.DECRYPTING -> "Decrypting and validating…"
                    BackupStage.DONE, null -> "Working…"
                }, style = MaterialTheme.typography.bodySmall)
            }
        }

        SectionHeader("Key management")
        ListItem(headlineContent = { Text("Rotate encryption key") }, supportingContent = { Text("Creates a new key and re-encrypts everything. Old keys are deleted only after every record migrated.") },
            trailingContent = { OutlinedButton({ dialog = Dialog.ROTATE }, enabled = !s.working) { Text("Rotate") } })

        SectionHeader("What is and isn't protected")
        Text(
            "Protected: this app's own call history, blocklist and favorites are stored encrypted with keys held by Android Keystore.\n\n" +
            "Not controlled by this app: Android keeps its own system call log, which this app neither reads nor encrypts. Entries there may remain even after you clear the history here (you can optionally delete them when clearing). Contacts stay in Android's Contacts storage.\n\n" +
            "The PIN and biometrics lock this app's screens; they are not the encryption key. A rooted or compromised device, or an attacker with your unlocked phone, is outside what any app can defend against.",
            Modifier.padding(horizontal = Spacing.m), style = MaterialTheme.typography.bodySmall,
        )
    }

    when (dialog) {
        Dialog.SET_PIN -> PinDialog("Set PIN", listOf("PIN", "Confirm PIN"), { dialog = null }) { v, done -> vm.setPin(v[0], v[1]) { e -> if (e == null) dialog = null; done(e) } }
        Dialog.CHANGE_PIN -> PinDialog("Change PIN", listOf("Current PIN", "New PIN", "Confirm new PIN"), { dialog = null }) { v, done -> vm.changePin(v[0], v[1], v[2]) { e -> if (e == null) dialog = null; done(e) } }
        Dialog.REMOVE_PIN -> PinDialog("Remove PIN", listOf("Current PIN"), { dialog = null }) { v, done -> vm.removePin(v[0]) { e -> if (e == null) dialog = null; done(e) } }
        Dialog.BACKUP_PASSWORD -> PinDialog("Backup password", listOf("Password (12+ characters)", "Confirm password"), { dialog = null }, numeric = false) { v, done ->
            val e = vm.stageBackupPassword(v[0], v[1]); if (e == null) { dialog = null; create.launch("securephone-backup.pspb") }; done(e)
        }
        Dialog.RESTORE_PASSWORD -> PinDialog("Backup password", listOf("Password"), { dialog = null; restoreUri = null }, numeric = false) { v, done ->
            restoreUri?.let { vm.restoreFrom(it, v[0]) }; dialog = null; restoreUri = null; done(null)
        }
        Dialog.ROTATE -> AlertDialog({ dialog = null }, title = { Text("Rotate encryption key?") },
            text = { Text("All private records are re-encrypted under a new key. This can take a moment.") },
            confirmButton = { TextButton({ dialog = null; vm.rotateKey() }) { Text("Rotate") } }, dismissButton = { TextButton({ dialog = null }) { Text("Cancel") } })
        null -> {}
    }
}

private fun label(t: AutoLockTimeout) = when (t) {
    AutoLockTimeout.IMMEDIATELY -> "Immediately"; AutoLockTimeout.SECONDS_30 -> "30 seconds"; AutoLockTimeout.MINUTE_1 -> "1 minute"
    AutoLockTimeout.MINUTES_5 -> "5 minutes"; AutoLockTimeout.MINUTES_15 -> "15 minutes"
}

@Composable
private fun StatusLine(title: String, value: String, ok: Boolean) {
    Column {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = if (ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error)
    }
}

/** Generic masked-input dialog. Field values are cleared when the dialog leaves composition. */
@Composable
private fun PinDialog(title: String, fields: List<String>, onDismiss: () -> Unit, numeric: Boolean = true, onSubmit: (List<String>, (String?) -> Unit) -> Unit) {
    var values by remember { mutableStateOf(List(fields.size) { "" }) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            fields.forEachIndexed { i, f ->
                OutlinedTextField(values[i], { nv -> values = values.toMutableList().also { it[i] = if (numeric) nv.filter(Char::isDigit).take(12) else nv }; error = null },
                    label = { Text(f) }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.NumberPassword else KeyboardType.Password))
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        } },
        confirmButton = { TextButton({ onSubmit(values) { e -> error = e; if (e != null) values = List(fields.size) { "" } } }) { Text("OK") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
