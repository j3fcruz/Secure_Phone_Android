package com.patronhubdevs.securephone.core.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Base for ViewModels holding decrypted data: [onLocked] must drop all sensitive state when the app locks. */
abstract class LockAwareViewModel(lock: AppLockController) : ViewModel() {
    init {
        viewModelScope.launch {
            // viewModelScope runs on Dispatchers.Main.immediate, so the FIRST collected value is delivered while the
            // base-class constructor is still running; calling onLocked() then would touch uninitialised subclass
            // fields (NPE). drop(1) skips that initial snapshot: a ViewModel created while locked holds no data yet.
            lock.state.map { it.isLocked }.distinctUntilChanged().drop(1).collect { locked -> if (locked) onLocked() }
        }
    }
    protected abstract fun onLocked()
}
