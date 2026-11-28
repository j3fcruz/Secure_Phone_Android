package com.patronhubdevs.securephone.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.patronhubdevs.securephone.core.design.AppSettings
import com.patronhubdevs.securephone.core.design.SectionHeader
import com.patronhubdevs.securephone.core.design.Spacing
import com.patronhubdevs.securephone.core.design.ThemeMode
import com.patronhubdevs.securephone.core.permissions.DefaultDialerRole
import com.patronhubdevs.securephone.core.permissions.LimitedMode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(val settings: AppSettings) : ViewModel()

@Composable
fun SettingsScreen(buildType: String, vm: SettingsViewModel = hiltViewModel()) {
    var showAbout by rememberSaveable { mutableStateOf(false) }
    if (showAbout) AboutScreen(buildType) { showAbout = false } else SettingsMain(vm) { showAbout = true }
}

@Composable
private fun SettingsMain(vm: SettingsViewModel, onOpenAbout: () -> Unit) {
    val ui = vm.settings.ui.collectAsStateWithLifecycle().value
    val ctx = LocalContext.current
    val role = remember { DefaultDialerRole(ctx) }
    var isDefault by remember { mutableStateOf(role.isDefaultDialer()) }
    var simPref by remember { mutableStateOf(vm.settings.preferredSim) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { isDefault = role.isDefaultDialer() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Spacing.xl)) {
        SectionHeader("Phone app")
        Card(Modifier.fillMaxWidth().padding(horizontal = Spacing.m)) {
            Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Text(if (isDefault) "This is your default phone app" else "Limited mode: not the default phone app", style = MaterialTheme.typography.titleSmall)
                if (!isDefault) {
                    Text("Works now:", style = MaterialTheme.typography.labelLarge); LimitedMode.availableWithoutRole.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    Text("Needs the default phone app role:", style = MaterialTheme.typography.labelLarge); LimitedMode.requiresRole.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    val intent = role.dialerRequestIntent()
                    if (intent != null) Button({ launcher.launch(intent) }) { Text("Make default phone app") }
                    else Text("Android does not offer the role on this device.", style = MaterialTheme.typography.bodySmall)
                } else Text("You can change this any time in Android Settings → Apps → Default apps.", style = MaterialTheme.typography.bodySmall)
            }
        }

        SectionHeader("Appearance")
        Column(Modifier.selectableGroup()) {
            ThemeMode.entries.forEach { m ->
                ListItem(headlineContent = { Text(when (m) { ThemeMode.SYSTEM -> "Follow system"; ThemeMode.LIGHT -> "Light"; ThemeMode.DARK -> "Dark"; ThemeMode.AMOLED -> "AMOLED black" }) },
                    leadingContent = { RadioButton(ui.themeMode == m, null) },
                    modifier = Modifier.selectable(ui.themeMode == m, role = Role.RadioButton, onClick = { vm.settings.setThemeMode(m) }))
            }
        }
        ListItem(headlineContent = { Text("Dynamic color") }, supportingContent = { Text("Use your wallpaper colors (Android 12+)") },
            trailingContent = { Switch(ui.dynamicColor, vm.settings::setDynamicColor) })

        SectionHeader("Dial pad")
        ListItem(headlineContent = { Text("Key tones") }, trailingContent = { Switch(ui.dialpadTones, vm.settings::setDialpadTones) })
        ListItem(headlineContent = { Text("SIM for outgoing calls") },
            supportingContent = { Text(if (simPref.isEmpty()) "Always ask (dual-SIM devices)" else "A SIM is remembered") },
            trailingContent = { if (simPref.isNotEmpty()) TextButton({ vm.settings.preferredSim = ""; simPref = "" }) { Text("Always ask") } })

        SectionHeader("About")
        ListItem(headlineContent = { Text("About Secure Phone") }, supportingContent = { Text("Version, build, publisher and release notes") },
            modifier = Modifier.clickable(onClickLabel = "Open About", role = Role.Button) { onOpenAbout() })
        Text("PatronHubDevs Secure Phone by PatronHubDevs IT Services.\nOffline by design: no network permission, no accounts, no analytics, no ads. Your data stays on this device.",
            Modifier.padding(horizontal = Spacing.m), style = MaterialTheme.typography.bodyMedium)
    }
}
