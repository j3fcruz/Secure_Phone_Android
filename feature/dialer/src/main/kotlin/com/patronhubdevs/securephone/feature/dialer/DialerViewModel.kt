package com.patronhubdevs.securephone.feature.dialer

import androidx.lifecycle.viewModelScope
import com.patronhubdevs.securephone.core.common.phone.PhoneNumbers
import com.patronhubdevs.securephone.core.database.repo.CallHistoryRepository
import com.patronhubdevs.securephone.core.security.AppLockController
import com.patronhubdevs.securephone.core.security.LockAwareViewModel
import com.patronhubdevs.securephone.core.telecom.ContactSearch
import com.patronhubdevs.securephone.core.telecom.PhoneFormat
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class Suggestion(val title: String, val number: String, val photoUri: String?, val isContact: Boolean)
data class DialerUiState(val input: String = "", val display: String = "", val suggestions: List<Suggestion> = emptyList())

@HiltViewModel
class DialerViewModel @Inject constructor(
    private val search: ContactSearch,
    private val history: CallHistoryRepository,
    lock: AppLockController,
) : LockAwareViewModel(lock) {
    private val _state = MutableStateFlow(DialerUiState())
    val state: StateFlow<DialerUiState> = _state.asStateFlow()
    private var job: Job? = null

    fun press(c: Char) = update(PhoneNumbers.append(_state.value.input, c))
    fun delete() = update(PhoneNumbers.deleteLast(_state.value.input))
    fun clear() = update("")
    /** Paste / ACTION_DIAL prefill: anything non-dialable is stripped. */
    fun set(text: String) = update(PhoneNumbers.sanitizeDialable(text))

    private fun update(input: String) {
        val display = if (input.any { it == '*' || it == '#' }) input else PhoneFormat.format(input)
        _state.update { it.copy(input = input, display = display) }
        job?.cancel()
        job = viewModelScope.launch(Dispatchers.Default) {
            delay(60)                                               // debounce fast keypad taps
            val digits = input.filter { it in '0'..'9' }
            if (digits.length < 2) { _state.update { it.copy(suggestions = emptyList()) }; return@launch }
            val contacts = search.t9(digits, 5).map { Suggestion(it.displayName, it.number, it.photoUri, true) }
            val known = contacts.map { PhoneNumbers.matchKey(it.number) }.toSet()
            val recents = history.page(null, null, null, 60).items
                .filter { it.number.isNotEmpty() && PhoneNumbers.digitsOnly(it.number).contains(digits) }
                .distinctBy { PhoneNumbers.matchKey(it.number) }
                .filter { PhoneNumbers.matchKey(it.number) !in known }
                .take(3).map { Suggestion(it.displayName ?: PhoneFormat.format(it.number), it.number, null, false) }
            _state.update { s -> if (s.input == input) s.copy(suggestions = contacts + recents) else s }
        }
    }

    override fun onLocked() { job?.cancel(); search.dropCache(); _state.value = DialerUiState() }
}
