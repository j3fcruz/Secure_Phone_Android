package com.patronhubdevs.securephone.feature.calls

import android.content.Context
import android.provider.CallLog
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.securephone.core.common.model.CallRecord
import com.patronhubdevs.securephone.core.common.model.CallType
import com.patronhubdevs.securephone.core.database.repo.BlockResult
import com.patronhubdevs.securephone.core.database.repo.BlocklistRepository
import com.patronhubdevs.securephone.core.database.repo.CallCursor
import com.patronhubdevs.securephone.core.database.repo.CallHistoryRepository
import com.patronhubdevs.securephone.core.permissions.AppPermission
import com.patronhubdevs.securephone.core.permissions.Permissions
import com.patronhubdevs.securephone.core.security.AppLockController
import com.patronhubdevs.securephone.core.security.LockAwareViewModel
import com.patronhubdevs.securephone.core.telecom.CallerIdentity
import com.patronhubdevs.securephone.core.telecom.CallerIdentityResolver
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class CallRow(val record: CallRecord, val identity: CallerIdentity?)
data class RecentsUiState(
    val filter: CallType? = null, val query: String = "", val rows: List<CallRow> = emptyList(),
    val next: CallCursor? = null, val loading: Boolean = false, val endReached: Boolean = false, val unreadable: Int = 0,
)

/**
 * Deletes entries from ANDROID'S system call log, which this app does not own and never reads. Only used when
 * the user explicitly asks while clearing history. Needs WRITE_CALL_LOG (granted automatically to the default
 * dialer role holder).
 */
class SystemCallLogCleaner @Inject constructor(@ApplicationContext private val ctx: Context) {
    fun canClear() = Permissions.isGranted(ctx, AppPermission.WRITE_CALL_LOG)
    fun clearAll(): Boolean = canClear() && try { ctx.contentResolver.delete(CallLog.Calls.CONTENT_URI, null, null); true } catch (e: Exception) { false }
}

@OptIn(FlowPreview::class)
@HiltViewModel
class RecentsViewModel @Inject constructor(
    private val history: CallHistoryRepository,
    private val identity: CallerIdentityResolver,
    private val blocklist: BlocklistRepository,
    val systemLog: SystemCallLogCleaner,
    lock: AppLockController,
) : LockAwareViewModel(lock) {
    private val _state = MutableStateFlow(RecentsUiState())
    val state: StateFlow<RecentsUiState> = _state.asStateFlow()
    private val _events = Channel<String>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()
    private val identityCache = HashMap<String, CallerIdentity?>()
    private var job: Job? = null
    private val queryFlow = MutableStateFlow("")

    init {
        viewModelScope.launch { history.changes().collect { reload() } }
        viewModelScope.launch { queryFlow.debounce(250).collect { q -> _state.update { it.copy(query = q) }; reload() } }
    }

    fun setFilter(f: CallType?) { _state.update { it.copy(filter = f) }; reload() }
    fun setQuery(q: String) { _state.update { it.copy(query = q) }; queryFlow.value = q }

    fun reload() {
        job?.cancel()
        job = viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val s = _state.value
            val page = history.page(s.filter, s.query, null, PAGE)
            _state.update { it.copy(rows = page.items.map(::row), next = page.next, endReached = page.next == null, loading = false, unreadable = page.unreadable) }
            resolveIdentities()
        }
    }

    fun loadMore() {
        val s = _state.value
        val cursor = s.next ?: return
        if (s.loading) return
        job = viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val page = history.page(s.filter, s.query, cursor, PAGE)
            _state.update { it.copy(rows = it.rows + page.items.map(::row), next = page.next, endReached = page.next == null, loading = false, unreadable = it.unreadable + page.unreadable) }
            resolveIdentities()
        }
    }

    fun delete(id: Long) = viewModelScope.launch { history.delete(id) }

    fun clearAll(alsoSystemLog: Boolean) = viewModelScope.launch {
        history.clear()
        val msg = if (!alsoSystemLog) "Private history cleared" else if (systemLog.clearAll()) "Private history and Android call log cleared" else "Private history cleared; Android's call log could not be cleared"
        _events.send(msg)
    }

    fun block(number: String) = viewModelScope.launch {
        _events.send(when (blocklist.add(number, null)) {
            BlockResult.Added -> "Number blocked"; BlockResult.Duplicate -> "Already blocked"
            BlockResult.Emergency -> "Emergency numbers can never be blocked"; BlockResult.Invalid -> "That number can't be blocked"
        })
    }

    private fun row(r: CallRecord) = CallRow(r, identityCache[r.number])

    private suspend fun resolveIdentities() {
        val missing = _state.value.rows.map { it.record.number }.filter { it.isNotEmpty() && it !in identityCache }.distinct()
        if (missing.isEmpty()) return
        withContext(Dispatchers.Default) { missing.forEach { identityCache[it] = identity.resolve(it) } }
        _state.update { s -> s.copy(rows = s.rows.map { it.copy(identity = identityCache[it.record.number]) }) }
    }

    override fun onLocked() { job?.cancel(); identityCache.clear(); _state.value = RecentsUiState() }
    private companion object { const val PAGE = 50 }
}
