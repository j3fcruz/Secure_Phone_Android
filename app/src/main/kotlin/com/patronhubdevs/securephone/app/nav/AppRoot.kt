package com.patronhubdevs.securephone.app.nav

import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.clickable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.patronhubdevs.securephone.app.lock.LockScreen
import com.patronhubdevs.securephone.core.design.AppSettings
import com.patronhubdevs.securephone.core.design.Spacing
import com.patronhubdevs.securephone.core.permissions.DefaultDialerRole
import com.patronhubdevs.securephone.core.security.AppLockController
import com.patronhubdevs.securephone.feature.blocking.BlockingScreen
import com.patronhubdevs.securephone.feature.calls.RecentsScreen
import com.patronhubdevs.securephone.feature.contacts.ContactDetailScreen
import com.patronhubdevs.securephone.feature.contacts.ContactsScreen
import com.patronhubdevs.securephone.feature.dialer.DialerScreen
import com.patronhubdevs.securephone.feature.favorites.FavoritesScreen
import com.patronhubdevs.securephone.feature.privacy.PrivacyScreen
import com.patronhubdevs.securephone.BuildConfig
import com.patronhubdevs.securephone.feature.settings.SettingsScreen

private object Route {
    const val RECENTS = "recents"; const val FAVORITES = "favorites"; const val CONTACTS = "contacts"; const val DIALER = "dialer"
    const val MORE = "more"; const val BLOCKING = "blocking"; const val PRIVACY = "privacy"; const val SETTINGS = "settings"
    const val CONTACT = "contact/{key}"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)
private val tabs = listOf(
    Tab(Route.RECENTS, "Recents", Icons.Default.History), Tab(Route.FAVORITES, "Favorites", Icons.Default.Star),
    Tab(Route.CONTACTS, "Contacts", Icons.Default.Contacts), Tab(Route.DIALER, "Keypad", Icons.Default.Dialpad),
    Tab(Route.MORE, "More", Icons.Default.MoreHoriz),
)

private fun title(route: String?) = when (route) {
    Route.RECENTS -> "Recents"; Route.FAVORITES -> "Favorites"; Route.CONTACTS -> "Contacts"; Route.DIALER -> "Keypad"
    Route.MORE -> "More"; Route.BLOCKING -> "Blocked numbers"; Route.PRIVACY -> "Privacy & security"; Route.SETTINGS -> "Settings"; else -> ""
}

/** Lock gate + navigation. When locked NOTHING from the nav graph is composed, so no decrypted UI state remains. */
@Composable
fun AppRoot(lock: AppLockController, settings: AppSettings, prefill: String?, onPrefillConsumed: () -> Unit) {
    val state = lock.state.collectAsStateWithLifecycle().value
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (state.isLocked) LockScreen() else MainScaffold(settings, prefill, onPrefillConsumed)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScaffold(settings: AppSettings, prefill: String?, onPrefillConsumed: () -> Unit) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val ctx = LocalContext.current
    val role = remember { DefaultDialerRole(ctx) }
    val isTab = tabs.any { it.route == route }

    // An incoming tel:/DIAL intent jumps to the keypad.
    androidx.compose.runtime.LaunchedEffect(prefill) {
        if (!prefill.isNullOrEmpty()) nav.navigate(Route.DIALER) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true }
    }

    Scaffold(
        topBar = {
            Column {
                if (route != Route.DIALER || !isTab) TopAppBar(
                    title = { Text(if (route?.startsWith("contact/") == true) "" else title(route)) },
                    navigationIcon = { if (!isTab && route?.startsWith("contact/") != true) IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                )
                if (!role.isDefaultDialer() && isTab) LimitedModeBanner { nav.navigate(Route.SETTINGS) }
            }
        },
        bottomBar = {
            if (isTab) NavigationBar {
                tabs.forEach { t ->
                    NavigationBarItem(route == t.route, {
                        nav.navigate(t.route) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
                    }, { Icon(t.icon, null) }, label = { Text(t.label) })
                }
            }
        },
    ) { pad ->
        NavHost(
            nav, startDestination = Route.RECENTS, modifier = Modifier.padding(pad),
            enterTransition = { fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 24 } }, exitTransition = { fadeOut(tween(120)) },
            popEnterTransition = { fadeIn(tween(180)) }, popExitTransition = { fadeOut(tween(120)) },
        ) {
            composable(Route.RECENTS) { RecentsScreen(onOpenContact = { nav.navigate("contact/${Uri.encode(it)}") }) }
            composable(Route.FAVORITES) { FavoritesScreen() }
            composable(Route.CONTACTS) { ContactsScreen(onOpen = { nav.navigate("contact/${Uri.encode(it)}") }) }
            composable(Route.DIALER) { DialerScreen(settings, prefill, onPrefillConsumed) }
            composable(Route.MORE) { MoreScreen(onNavigate = { nav.navigate(it) }) }
            composable(Route.BLOCKING) { BlockingScreen() }
            composable(Route.PRIVACY) { PrivacyScreen() }
            composable(Route.SETTINGS) { SettingsScreen(buildType = BuildConfig.BUILD_TYPE) }
            composable(Route.CONTACT, arguments = listOf(navArgument("key") { type = NavType.StringType })) { ContactDetailScreen(onBack = { nav.popBackStack() }) }
        }
    }
}

@Composable
private fun LimitedModeBanner(onSetUp: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
        androidx.compose.foundation.layout.Row(Modifier.padding(horizontal = Spacing.m), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("Limited mode: not your default phone app", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            TextButton(onSetUp) { Text("Set up") }
        }
    }
}

@Composable
private fun MoreScreen(onNavigate: (String) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        ListItem({ Text("Blocked numbers") }, Modifier.clickable { onNavigate(Route.BLOCKING) }, supportingContent = { Text("Blocklist and local rules") }, leadingContent = { Icon(Icons.Default.Block, null) })
        ListItem({ Text("Privacy & security") }, Modifier.clickable { onNavigate(Route.PRIVACY) }, supportingContent = { Text("App lock, encrypted backup, key status") }, leadingContent = { Icon(Icons.Default.Security, null) })
        ListItem({ Text("Settings") }, Modifier.clickable { onNavigate(Route.SETTINGS) }, supportingContent = { Text("Default phone app, appearance, SIM") }, leadingContent = { Icon(Icons.Default.Settings, null) })
    }
}
