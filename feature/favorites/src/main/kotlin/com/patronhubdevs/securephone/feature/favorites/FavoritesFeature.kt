package com.patronhubdevs.securephone.feature.favorites

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.securephone.core.common.model.Favorite
import com.patronhubdevs.securephone.core.database.repo.FavoritesRepository
import com.patronhubdevs.securephone.core.design.CallerAvatar
import com.patronhubdevs.securephone.core.design.EmptyState
import com.patronhubdevs.securephone.core.design.PermissionCard
import com.patronhubdevs.securephone.core.design.Spacing
import com.patronhubdevs.securephone.core.permissions.AppPermission
import com.patronhubdevs.securephone.core.security.AppLockController
import com.patronhubdevs.securephone.core.security.LockAwareViewModel
import com.patronhubdevs.securephone.core.telecom.ContactDirectory
import com.patronhubdevs.securephone.core.telecom.ContactSummary
import com.patronhubdevs.securephone.feature.dialer.rememberCallLauncher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FavoriteUi(val favorite: Favorite, val contact: ContactSummary?)

@HiltViewModel
class FavoritesViewModel @Inject constructor(
    private val repo: FavoritesRepository,
    private val directory: ContactDirectory,
    lock: AppLockController,
) : LockAwareViewModel(lock) {
    private val _items = MutableStateFlow<List<FavoriteUi>>(emptyList())
    val items: StateFlow<List<FavoriteUi>> = _items.asStateFlow()

    init { viewModelScope.launch { repo.changes().collect { reload() } } }

    fun reload() = viewModelScope.launch {
        // Contacts are resolved live by reference; deleted contacts simply show as "Unavailable".
        _items.value = repo.list().items.map { FavoriteUi(it, directory.contact(it.contactLookupKey)) }
    }

    fun remove(id: Long) = viewModelScope.launch { repo.remove(id) }
    override fun onLocked() { _items.value = emptyList() }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FavoritesScreen(vm: FavoritesViewModel = hiltViewModel()) {
    val items = vm.items.collectAsStateWithLifecycle().value
    val call = rememberCallLauncher()
    LaunchedEffect(Unit) { vm.reload() }
    Column(Modifier.fillMaxSize()) {
        PermissionCard(AppPermission.READ_CONTACTS, onResult = { if (it) vm.reload() })
        if (items.isEmpty()) EmptyState("No favorites yet", "Open a contact and tap the star to pin it here. Only a reference to the contact is stored, not a copy.")
        LazyVerticalGrid(GridCells.Adaptive(104.dp), Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(Spacing.m),
            horizontalArrangement = Arrangement.spacedBy(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            items(items, key = { it.favorite.id }) { f ->
                val name = f.contact?.displayName ?: "Unavailable"
                Column(
                    Modifier.combinedClickable(
                        onClick = { f.contact?.primaryNumber?.let(call) },
                        onLongClick = { vm.remove(f.favorite.id) },
                        onLongClickLabel = "Remove from favorites",
                    ).semantics { contentDescription = "Call $name. Long press to remove from favorites" }.padding(Spacing.s),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CallerAvatar(name, f.contact?.photoUri, size = 72.dp)
                    Text(name, Modifier.padding(top = Spacing.xs), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
