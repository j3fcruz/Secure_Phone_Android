package com.patronhubdevs.securephone.feature.calls

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.patronhubdevs.securephone.core.common.model.CallType
import com.patronhubdevs.securephone.core.design.CallerAvatar
import com.patronhubdevs.securephone.core.design.ConfirmDialog
import com.patronhubdevs.securephone.core.design.EmptyState
import com.patronhubdevs.securephone.core.design.Formats
import com.patronhubdevs.securephone.core.design.Spacing
import com.patronhubdevs.securephone.core.telecom.ContactIntents
import com.patronhubdevs.securephone.core.telecom.PhoneFormat
import com.patronhubdevs.securephone.feature.dialer.rememberCallLauncher
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecentsScreen(onOpenContact: (String) -> Unit, vm: RecentsViewModel = hiltViewModel()) {
    val s = vm.state.collectAsStateWithLifecycle().value
    val ctx = LocalContext.current
    val call = rememberCallLauncher()
    val list = rememberLazyListState()
    var menuFor by remember { mutableStateOf<Long?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var alsoSystem by remember { mutableStateOf(false) }
    var overflow by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.reload(); vm.events.collect { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show() } }
    LaunchedEffect(list, s.rows.size) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.distinctUntilChanged().collect { if (it >= s.rows.size - 10) vm.loadMore() }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.m), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(s.query, vm::setQuery, Modifier.weight(1f), singleLine = true, shape = RoundedCornerShape(28.dp),
                leadingIcon = { Icon(Icons.Default.Search, null) }, placeholder = { Text("Search recent calls") })
            IconButton({ overflow = true }) { Icon(Icons.Default.MoreVert, "More options") }
            DropdownMenu(overflow, { overflow = false }) {
                DropdownMenuItem({ Text("Clear call history") }, { overflow = false; confirmClear = true })
            }
        }
        LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Spacing.m), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Spacing.s)) {
            item { FilterChip(s.filter == null, { vm.setFilter(null) }, { Text("All") }) }
            items(CallType.entries.toList()) { t -> FilterChip(s.filter == t, { vm.setFilter(if (s.filter == t) null else t) }, { Text(Formats.typeLabel(t)) }) }
        }
        if (s.unreadable > 0) Text("${s.unreadable} entries could not be decrypted and are hidden.", Modifier.padding(Spacing.m), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        if (s.rows.isEmpty() && !s.loading) EmptyState("No calls", "Calls made and received while this app is your default phone app are listed here, encrypted on this device.")
        LazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
            items(s.rows, key = { it.record.id }) { row ->
                val r = row.record
                val title = row.identity?.displayName ?: r.displayName ?: if (r.number.isEmpty()) "Unknown caller" else PhoneFormat.format(r.number)
                Column {
                    ListItem(
                        headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (r.type == CallType.MISSED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) },
                        supportingContent = { Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Formats.typeIcon(r.type), Formats.typeLabel(r.type), Modifier.padding(end = 4.dp).then(Modifier))
                            Text(Formats.dateTime(r.timestampMs) + if (r.durationSec > 0) " · " + Formats.duration(r.durationSec) else "", maxLines = 1)
                        } },
                        leadingContent = { CallerAvatar(title, row.identity?.photoUri) },
                        trailingContent = { if (r.number.isNotEmpty()) IconButton({ call(r.number) }) { Icon(Icons.Default.Call, "Call $title") } },
                        modifier = Modifier.combinedClickable(onClick = { if (r.number.isNotEmpty()) call(r.number) }, onLongClick = { menuFor = r.id }),
                    )
                    DropdownMenu(menuFor == r.id, { menuFor = null }) {
                        row.identity?.lookupKey?.let { k -> DropdownMenuItem({ Text("Contact details") }, { menuFor = null; onOpenContact(k) }) }
                        if (row.identity == null && r.number.isNotEmpty()) DropdownMenuItem({ Text("Add to contacts") }, { menuFor = null; ctx.startActivity(ContactIntents.insert(r.number).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) })
                        if (r.number.isNotEmpty()) DropdownMenuItem({ Text("Block number") }, { menuFor = null; vm.block(r.number) })
                        DropdownMenuItem({ Text("Delete entry") }, { menuFor = null; vm.delete(r.id) })
                    }
                }
            }
        }
    }

    if (confirmClear) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear call history?") },
            text = { Column {
                Text("This deletes the encrypted call history kept by this app. It cannot be undone.")
                if (vm.systemLog.canClear()) Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(alsoSystem, { alsoSystem = it })
                    Text("Also delete Android's own call log (not encrypted by this app)")
                }
            } },
            confirmButton = { TextButton({ confirmClear = false; vm.clearAll(alsoSystem && vm.systemLog.canClear()); alsoSystem = false }) { Text("Clear") } },
            dismissButton = { TextButton({ confirmClear = false }) { Text("Cancel") } },
        )
    }
}
