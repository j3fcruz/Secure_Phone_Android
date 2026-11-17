package com.patronhubdevs.securephone.core.design

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.patronhubdevs.securephone.core.permissions.AppPermission
import com.patronhubdevs.securephone.core.permissions.Permissions

private val avatarColors = listOf(0xFF5C6BC0, 0xFF26A69A, 0xFFEF6C00, 0xFF8E24AA, 0xFF00897B, 0xFFD81B60, 0xFF3949AB, 0xFF6D4C41).map(::Color)

/**
 * Contact avatar: the contact's photo (loaded from the Contacts Provider on demand, downsampled, never cached
 * to disk) or a colored monogram. No image-loading library is used on purpose (they bundle network stacks).
 */
@Composable
fun CallerAvatar(name: String?, photoUri: String?, size: Dp = 48.dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, photoUri) {
        value = if (photoUri == null) null else withContext(Dispatchers.IO) {
            runCatching {
                ctx.contentResolver.openInputStream(Uri.parse(photoUri))?.use { s ->
                    BitmapFactory.decodeStream(s, null, BitmapFactory.Options().apply { inSampleSize = 2 })
                }
            }.getOrNull()
        }
    }
    val label = name?.trim()?.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString()
    Box(
        modifier.size(size).clip(CircleShape)
            .background(avatarColors[(name?.hashCode() ?: 0).mod(avatarColors.size)])
            .semantics { contentDescription = if (name.isNullOrBlank()) "Unknown contact" else "Avatar of $name" },
        contentAlignment = Alignment.Center,
    ) {
        val bmp = bitmap
        if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.size(size), contentScale = ContentScale.Crop)
        else Text(label ?: "?", color = Color.White, fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(Spacing.xl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SectionHeader(text: String) =
    Text(text, Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

@Composable
fun ConfirmDialog(title: String, body: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) =
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(body) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )

/** Explains why a permission is needed and requests it on demand (never at startup). */
@Composable
fun PermissionCard(permission: AppPermission, onResult: (Boolean) -> Unit = {}, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(Permissions.isGranted(ctx, permission)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> granted = ok; onResult(ok) }
    if (granted) return
    Card(modifier.fillMaxWidth().padding(Spacing.m), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Text(permission.title, style = MaterialTheme.typography.titleSmall)
            Text(permission.reason, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                Button(onClick = { launcher.launch(permission.manifestName) }) { Text("Allow") }
            }
        }
    }
}
