package com.patronhubdevs.securephone.feature.dialer

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.patronhubdevs.securephone.core.common.phone.PhoneNumbers
import com.patronhubdevs.securephone.core.design.AppSettings
import com.patronhubdevs.securephone.core.design.CallerAvatar
import com.patronhubdevs.securephone.core.design.Spacing
import com.patronhubdevs.securephone.core.telecom.ContactIntents

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DialerScreen(settings: AppSettings, prefill: String?, onPrefillConsumed: () -> Unit, vm: DialerViewModel = hiltViewModel()) {
    val state = vm.state.collectAsStateWithLifecycle().value
    val ui = settings.ui.collectAsStateWithLifecycle().value
    val ctx = LocalContext.current
    val call = rememberCallLauncher()
    val voicemail = rememberVoicemailLauncher()

    LaunchedEffect(prefill) { if (!prefill.isNullOrEmpty()) { vm.set(prefill); onPrefillConsumed() } }

    Column(Modifier.fillMaxSize().padding(horizontal = Spacing.m), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
            state.suggestions.take(5).forEach { s ->
                Row(Modifier.fillMaxWidth().clickable { call(s.number) }.padding(vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    CallerAvatar(s.title, s.photoUri, size = 36.dp)
                    Column(Modifier.padding(start = Spacing.m)) {
                        Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                        Text(s.number, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = Spacing.s), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        val clip = (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()
                        if (!clip.isNullOrEmpty()) vm.set(clip)
                    },
                    Modifier.size(Spacing.minTouch),
                ) { Icon(Icons.Default.ContentPaste, "Paste number") }
                Text(
                    state.display, Modifier.weight(1f).semantics { contentDescription = "Number: ${state.display}" },
                    fontSize = when { state.display.length > 20 -> 22.sp; state.display.length > 14 -> 28.sp; else -> 36.sp },
                    textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Clip, color = MaterialTheme.colorScheme.onSurface,
                )
                if (PhoneNumbers.isPlausibleNumber(state.input) && state.suggestions.none { it.isContact }) {
                    IconButton({ ctx.startActivity(ContactIntents.insert(state.input).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }, Modifier.size(Spacing.minTouch)) {
                        Icon(Icons.Default.PersonAdd, "Add to contacts")
                    }
                } else Box(Modifier.size(Spacing.minTouch))
            }
        }
        DialPad(onKey = vm::press, onVoicemail = voicemail, tones = ui.dialpadTones, modifier = Modifier.weight(2.4f))
        Row(Modifier.fillMaxWidth().padding(vertical = Spacing.m), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Box(Modifier.weight(1f))
            FilledIconButton(onClick = { if (state.input.isNotEmpty()) call(state.input) }, Modifier.size(72.dp), enabled = state.input.isNotEmpty()) {
                Icon(Icons.Default.Call, "Call", Modifier.size(32.dp))
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                if (state.input.isNotEmpty()) Box(
                    Modifier.size(Spacing.minTouch + 8.dp).semantics { contentDescription = "Delete digit. Long press to clear" }
                        .combinedClickable(onClick = vm::delete, onLongClick = vm::clear),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.AutoMirrored.Filled.Backspace, null) }
            }
        }
    }
}
