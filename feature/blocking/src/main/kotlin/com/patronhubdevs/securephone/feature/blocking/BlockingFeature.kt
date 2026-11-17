package com.patronhubdevs.securephone.feature.blocking

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.securephone.core.common.model.BlockedNumber
import com.patronhubdevs.securephone.core.database.repo.BlockResult
import com.patronhubdevs.securephone.core.database.repo.BlocklistRepository
import com.patronhubdevs.securephone.core.design.EmptyState
import com.patronhubdevs.securephone.core.design.PermissionCard
import com.patronhubdevs.securephone.core.design.SectionHeader
import com.patronhubdevs.securephone.core.design.Spacing
import com.patronhubdevs.securephone.core.permissions.AppPermission
import com.patronhubdevs.securephone.core.permissions.DefaultDialerRole
import com.patronhubdevs.securephone.core.security.AppLockController
import com.patronhubdevs.securephone.core.security.LockAwareViewModel
import com.patronhubdevs.securephone.core.telecom.BlockingSettings
import com.patronhubdevs.securephone.core.telecom.PhoneFormat
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BlockingUiState(val items: List<BlockedNumber> = emptyList(), val blockPrivate: Boolean = false, val blockUnknown: Boolean = false, val error: String? = null, val unreadable: Int = 0)

@HiltViewModel
class BlockingViewModel @Inject constructor(
    private val repo: BlocklistRepository, private val rules: BlockingSettings, lock: AppLockController,
) : LockAwareViewModel(lock) {
    private val _state = MutableStateFlow(BlockingUiState(blockPrivate = rules.blockPrivateNumbers, blockUnknown = rules.blockUnknownNumbers))
    val state: StateFlow<BlockingUiState> = _state.asStateFlow()

    init { viewModelScope.launch { repo.changes().collect { reload() } } }

    fun reload() = viewModelScope.launch {
        val l = repo.list()
        _state.update { it.copy(items = l.items, unreadable = l.unreadable, blockPrivate = rules.blockPrivateNumbers, blockUnknown = rules.blockUnknownNumbers) }
    }

    /** @return true if added (dialog may close). */
    fun add(number: String, label: String, onDone: (Boolean) -> Unit) = viewModelScope.launch {
        val r = repo.add(number, label)
        _state.update { it.copy(error = when (r) {
            BlockResult.Added -> null
            BlockResult.Duplicate -> "This number is already blocked"
            BlockResult.Invalid -> "Enter a valid phone number"
            BlockResult.Emergency -> "Emergency numbers can never be blocked"
        }) }
        onDone(r == BlockResult.Added)
    }

    fun clearError() = _state.update { it.copy(error = null) }
    fun unblock(id: Long) = viewModelScope.launch { repo.remove(id) }
    fun setBlockPrivate(v: Boolean) { rules.blockPrivateNumbers = v; reload() }
    fun setBlockUnknown(v: Boolean) { rules.blockUnknownNumbers = v; reload() }
    override fun onLocked() { _state.value = BlockingUiState() }
}

@Composable
fun BlockingScreen(vm: BlockingViewModel = hiltViewModel()) {
    val s = vm.state.collectAsStateWithLifecycle().value
    val ctx = LocalContext.current
    val role = remember { DefaultDialerRole(ctx) }
    var holds by remember { mutableStateOf(role.isCallScreeningHeld()) }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { holds = role.isCallScreeningHeld() }
    var adding by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.reload() }

    Scaffold(floatingActionButton = { FloatingActionButton({ vm.clearError(); adding = true }) { Icon(Icons.Default.Add, "Block a number") } }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            if (!holds) item {
                Card(Modifier.fillMaxWidth().padding(Spacing.m)) {
                    Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        Text("Blocking is not active yet", style = MaterialTheme.typography.titleSmall)
                        Text("Android only lets one app screen calls. Make this app your call-screening app so the blocklist can reject calls. Everything is decided on your device; no spam database or cloud service is used.", style = MaterialTheme.typography.bodyMedium)
                        val intent: Intent? = role.callScreeningRequestIntent()
                        if (intent != null) Button({ roleLauncher.launch(intent) }) { Text("Set as call-screening app") }
                        else Text("On this Android version blocking works when this app is the default phone app.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item { SectionHeader("Rules") }
            item { RuleRow("Block private numbers", "Calls with a hidden caller ID", s.blockPrivate, vm::setBlockPrivate) }
            item {
                RuleRow("Block numbers not in contacts", "Needs access to contacts. Without it this rule does nothing.", s.blockUnknown, vm::setBlockUnknown)
                PermissionCard(AppPermission.READ_CONTACTS)
            }
            item { SectionHeader("Blocked numbers") }
            if (s.unreadable > 0) item { Text("${s.unreadable} entries could not be decrypted.", Modifier.padding(Spacing.m), color = MaterialTheme.colorScheme.error) }
            if (s.items.isEmpty()) item { EmptyState("Nothing blocked", "Tap + to block a number. Emergency numbers can never be blocked.") }
            items(s.items, key = { it.id }) { b ->
                ListItem(
                    headlineContent = { Text(PhoneFormat.format(b.number)) },
                    supportingContent = { b.label?.let { Text(it) } },
                    trailingContent = { IconButton({ vm.unblock(b.id) }) { Icon(Icons.Default.LockOpen, "Unblock ${PhoneFormat.format(b.number)}") } },
                )
            }
        }
    }

    if (adding) {
        var number by remember { mutableStateOf("") }; var label by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Block a number") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                OutlinedTextField(number, { number = it; vm.clearError() }, label = { Text("Phone number") }, singleLine = true, isError = s.error != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), supportingText = { s.error?.let { Text(it) } })
                OutlinedTextField(label, { label = it }, label = { Text("Label (optional)") }, singleLine = true)
            } },
            confirmButton = { TextButton({ vm.add(number, label) { ok -> if (ok) adding = false } }) { Text("Block") } },
            dismissButton = { TextButton({ adding = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun RuleRow(title: String, body: String, checked: Boolean, onChange: (Boolean) -> Unit) =
    ListItem(headlineContent = { Text(title) }, supportingContent = { Text(body) },
        trailingContent = { Switch(checked, onChange) })
