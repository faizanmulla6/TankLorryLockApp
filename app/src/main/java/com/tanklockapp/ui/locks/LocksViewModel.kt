package com.tanklockapp.ui.locks

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tanklockapp.data.model.Lock
import com.tanklockapp.data.model.LockStatus
import com.tanklockapp.data.repository.FirestoreRepository
import com.tanklockapp.utils.SessionManager
import kotlinx.coroutines.launch

class LocksViewModel : ViewModel() {

    private val repo = FirestoreRepository()
    private var allLocks = listOf<Lock>()

    private val _locks = MutableLiveData<List<Lock>>()
    val locks: LiveData<List<Lock>> = _locks

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _message = MutableLiveData<String?>()
    val message: LiveData<String?> = _message
    fun clearMessage() { _message.value = null }

    fun loadLocks() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                allLocks = repo.getAllLocks().sortedBy { it.lockId }
                _locks.value = allLocks
            } catch (e: Exception) {
                _message.value = "Error: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun search(query: String) {
        _locks.value = if (query.isEmpty()) allLocks
        else allLocks.filter { it.lockId.contains(query, ignoreCase = true) }
    }

    fun overrideStatus(lockId: String, newStatus: LockStatus, newLocation: String) {
        viewModelScope.launch {
            _isLoading.value = true
            val r = repo.overrideLockStatus(lockId, newStatus, newLocation, SessionManager.currentUserId)
            _message.value = if (r.isSuccess) "✅ Status overridden successfully" else "❌ ${r.exceptionOrNull()?.message}"
            if (r.isSuccess) loadLocks()
            _isLoading.value = false
        }
    }

    fun deleteLock(lock: Lock) {
        viewModelScope.launch {
            _isLoading.value = true
            val r = repo.deleteLock(lock)
            _message.value = if (r.isSuccess) "🗑 Lock deleted" else "❌ ${r.exceptionOrNull()?.message}"
            if (r.isSuccess) loadLocks()
            _isLoading.value = false
        }
    }
}
