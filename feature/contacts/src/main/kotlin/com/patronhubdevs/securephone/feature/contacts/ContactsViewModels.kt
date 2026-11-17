package com.patronhubdevs.securephone.feature.contacts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.securephone.core.common.model.CallRecord
import com.patronhubdevs.securephone.core.database.repo.CallHistoryRepository
import com.patronhubdevs.securephone.core.database.repo.FavoritesRepository
import com.patronhubdevs.securephone.core.security.AppLockController
import com.patronhubdevs.securephone.core.security.LockAwareViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ContactsUiState(val query: String = "", val rows: List<ContactRow> = emptyList(), val loading: Boolean = false, val endReached: Boolean = false)

/** Paged contact list (50 per page) straight from the Contacts Provider. */
@HiltViewModel
class ContactsViewModel @Inject constructor(private val gateway: ContactsGateway, lock: AppLockController) : LockAwareViewModel(lock) {
    private val _state = MutableStateFlow(ContactsUiState())
    val state: StateFlow<ContactsUiState> = _state.asStateFlow()
    private var job: Job? = null

    fun setQuery(q: String) { _state.update { it.copy(query = q) }; reload() }

    fun reload() {
        job?.cancel()
        _state.update { it.copy(rows = emptyList(), endReached = false, loading = true) }
        job = viewModelScope.launch {
            val rows = gateway.page(_state.value.query, 0, PAGE)
            _state.update { it.copy(rows = rows, loading = false, endReached = rows.size < PAGE) }
        }
    }

    fun loadMore() {
        val s = _state.value
        if (s.loading || s.endReached) return
        _state.update { it.copy(loading = true) }
        job = viewModelScope.launch {
            val more = gateway.page(s.query, s.rows.size, PAGE)
            _state.update { it.copy(rows = it.rows + more, loading = false, endReached = more.size < PAGE) }
        }
    }

    override fun onLocked() { job?.cancel(); gateway.dropCache(); _state.value = ContactsUiState() }
    private companion object { const val PAGE = 50 }
}

data class ContactDetailState(
    val loading: Boolean = true, val name: String = "", val photoUri: String? = null,
    val numbers: List<ContactNumber> = emptyList(), val isFavorite: Boolean = false, val history: List<CallRecord> = emptyList(),
)

@HiltViewModel
class ContactDetailViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val gateway: ContactsGateway,
    private val favorites: FavoritesRepository,
    private val history: CallHistoryRepository,
    lock: AppLockController,
) : LockAwareViewModel(lock) {
    val lookupKey: String = checkNotNull(saved["key"])
    private val _state = MutableStateFlow(ContactDetailState())
    val state: StateFlow<ContactDetailState> = _state.asStateFlow()

    init { viewModelScope.launch { load() } }

    private suspend fun load() {
        val c = gateway.contact(lookupKey)
        val nums = gateway.numbersFor(lookupKey)
        val hist = nums.flatMap { history.forNumber(it.number, 10) }.sortedByDescending { it.timestampMs }.take(15)
        _state.value = ContactDetailState(false, c?.displayName.orEmpty(), c?.photoUri, nums, favorites.isFavorite(lookupKey), hist)
    }

    fun toggleFavorite() = viewModelScope.launch {
        if (_state.value.isFavorite) favorites.removeByLookupKey(lookupKey) else favorites.add(lookupKey)
        _state.update { it.copy(isFavorite = !it.isFavorite) }
    }

    override fun onLocked() { _state.value = ContactDetailState() }
}
