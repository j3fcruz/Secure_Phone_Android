package com.patronhubdevs.securephone.feature.contacts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.patronhubdevs.securephone.core.design.CallerAvatar
import com.patronhubdevs.securephone.core.design.EmptyState
import com.patronhubdevs.securephone.core.design.Formats
import com.patronhubdevs.securephone.core.design.PermissionCard
import com.patronhubdevs.securephone.core.design.Spacing
import com.patronhubdevs.securephone.core.permissions.AppPermission
import com.patronhubdevs.securephone.core.telecom.ContactIntents
import com.patronhubdevs.securephone.core.telecom.PhoneFormat
import com.patronhubdevs.securephone.feature.dialer.rememberCallLauncher
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun ContactsScreen(onOpen: (String) -> Unit, vm: ContactsViewModel = hiltViewModel()) {
    val state = vm.state.collectAsStateWithLifecycle().value
    val ctx = LocalContext.current
    val list = rememberLazyListState()
    LaunchedEffect(Unit) { vm.reload() }
    LaunchedEffect(list, state.rows.size) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.distinctUntilChanged()
            .collect { last -> if (last >= state.rows.size - 10) vm.loadMore() }
    }
    Column(Modifier.fillMaxSize()) {
        PermissionCard(AppPermission.READ_CONTACTS, onResult = { if (it) vm.reload() })
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.m), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                state.query, vm::setQuery, Modifier.weight(1f), singleLine = true, shape = RoundedCornerShape(28.dp),
                leadingIcon = { Icon(Icons.Default.Search, null) }, placeholder = { Text("Search contacts") },
            )
            IconButton({ ctx.startActivity(ContactIntents.insert(null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }) { Icon(Icons.Default.PersonAdd, "Add contact") }
        }
        if (state.rows.isEmpty() && !state.loading) EmptyState("No contacts", "Contacts with phone numbers appear here. They are read live from your device and never copied into this app.")
        LazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
            items(state.rows, key = { it.lookupKey }) { row ->
                ListItem(
                    headlineContent = { Text(row.name) },
                    leadingContent = { CallerAvatar(row.name, row.photoUri) },
                    trailingContent = { if (row.starred) Icon(Icons.Default.Star, "Starred in Contacts") },
                    modifier = Modifier.clickable { onOpen(row.lookupKey) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactDetailScreen(onBack: () -> Unit, vm: ContactDetailViewModel = hiltViewModel()) {
    val s = vm.state.collectAsStateWithLifecycle().value
    val ctx = LocalContext.current
    val call = rememberCallLauncher()
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(s.name.ifEmpty { "Contact" }) },
            navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = {
                IconButton(vm::toggleFavorite) { Icon(if (s.isFavorite) Icons.Default.Star else Icons.Default.StarBorder, if (s.isFavorite) "Remove from favorites" else "Add to favorites") }
                IconButton({ ContactIntents.edit(ctx.contentResolver, vm.lookupKey)?.let { ctx.startActivity(it) } }) { Icon(Icons.Default.Edit, "Edit contact") }
            },
        )
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item {
                Column(Modifier.fillMaxWidth().padding(Spacing.l), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    CallerAvatar(s.name, s.photoUri, size = 96.dp)
                    Text(s.name, style = MaterialTheme.typography.headlineSmall)
                }
            }
            items(s.numbers, key = { it.number }) { n ->
                ListItem(
                    headlineContent = { Text(PhoneFormat.format(n.number)) }, supportingContent = { Text(n.label) },
                    trailingContent = { IconButton({ call(n.number) }) { Icon(Icons.Default.Call, "Call ${n.label}") } },
                    modifier = Modifier.clickable { call(n.number) },
                )
            }
            if (s.history.isNotEmpty()) {
                item { Text("Recent calls", Modifier.padding(Spacing.m), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
                items(s.history, key = { it.id }) { r ->
                    ListItem(
                        headlineContent = { Text(Formats.typeLabel(r.type)) }, supportingContent = { Text(Formats.dateTime(r.timestampMs) + if (r.durationSec > 0) " · " + Formats.duration(r.durationSec) else "") },
                        leadingContent = { Icon(Formats.typeIcon(r.type), null) },
                    )
                }
            }
        }
    }
}
