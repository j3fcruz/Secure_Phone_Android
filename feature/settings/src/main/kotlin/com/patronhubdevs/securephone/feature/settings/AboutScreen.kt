package com.patronhubdevs.securephone.feature.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.patronhubdevs.securephone.core.design.SectionHeader
import com.patronhubdevs.securephone.core.design.Spacing

/** Settings → About. Stateless content is in [AboutContent] so it can be tested with fixed data. */
@Composable
fun AboutScreen(buildType: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val info = remember(buildType) { AboutInfoProvider.load(ctx, buildType) }
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize()) {
        TextButton(onBack, Modifier.padding(horizontal = Spacing.s).testTag("about_back")) { Text("← Back to settings") }
        AboutContent(info, onOpenUrl = { openExternal(ctx, it) })
    }
}

@Composable
fun AboutContent(info: AboutInfo, onOpenUrl: (String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        SectionHeader("Application information")
        Section {
            InfoRow("Application", info.appName)
            InfoRow("Version", info.versionName)
            InfoRow("Build number", info.buildNumber.toString())
            InfoRow("Publisher", info.publisherName)
            InfoRow("Package name", info.packageName)
            InfoRow("Build type", info.buildType)
        }
        SectionHeader("Device information")
        Section { InfoRow("Android version", "Android ${info.androidRelease} (API ${info.apiLevel})") }

        SectionHeader("What's new in ${info.versionName}")
        Section {
            val notes = info.releaseNotes
            if (notes == null || notes.entries.isEmpty()) {
                Text("No release notes are available for this version.", Modifier.testTag("about_no_notes"), style = MaterialTheme.typography.bodyMedium)
            } else notes.entries.forEach { (cat, items) ->
                Text(cat.title, style = MaterialTheme.typography.titleSmall)
                items.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
            }
        }

        if (info.showProductWebsite) {
            SectionHeader(ProductIdentity.WEBSITE_LABEL)
            Section { LinkRow(info.productWebsite!!, "about_product_link", onOpenUrl) }
        }
        SectionHeader(PublisherIdentity.WEBSITE_LABEL)
        Section { LinkRow(info.publisherWebsite, "about_publisher_link", onOpenUrl) }

        Text(info.copyrightLine, Modifier.fillMaxWidth().padding(Spacing.m).testTag("about_copyright"),
            style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Section(content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(horizontal = Spacing.m)) {
        Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) { content() }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "$label: $value" }) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun LinkRow(url: String, tag: String, onOpen: (String) -> Unit) {
    Text(url, Modifier.fillMaxWidth().testTag(tag).clickable(onClickLabel = "Open in browser", role = Role.Button) { onOpen(url) }.padding(vertical = Spacing.s),
        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
}

/** Opens an https URL in the user's default external browser. Rejects anything that is not a safe https URL. */
internal fun openExternal(ctx: Context, url: String): Boolean {
    if (!SafeLinks.isSafeHttps(url)) return false
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try { ctx.startActivity(intent); true } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, "No web browser found", Toast.LENGTH_SHORT).show(); false
    }
}
