package com.tanklockapp.ui.locks

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tanklockapp.data.model.AuditLog
import com.tanklockapp.data.model.Lock
import com.tanklockapp.data.model.LockStatus
import com.tanklockapp.data.repository.FirestoreRepository
import com.tanklockapp.utils.SessionManager
import kotlinx.coroutines.launch

class LocksViewModel : ViewModel() {

    private val repo = FirestoreRepository()
    private var allLocks = listOf<Lock>()
    private var currentStatusFilter: String = "ALL"
    private var currentSearchQuery: String = ""

    private val _locks = MutableLiveData<List<Lock>>()
    val locks: LiveData<List<Lock>> = _locks

    private val _lockHistory = MutableLiveData<Pair<Lock, List<AuditLog>>?>()
    val lockHistory: LiveData<Pair<Lock, List<AuditLog>>?> = _lockHistory
    fun clearLockHistory() { _lockHistory.value = null }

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
                applyCurrentFilter()
            } catch (e: Exception) {
                _message.value = "Error: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    /** Combined status + text filter (matches Lock ID, location, or assigned vehicle) */
    fun filter(statusFilter: String, searchQuery: String = "") {
        currentStatusFilter = statusFilter
        currentSearchQuery = searchQuery.trim()
        applyCurrentFilter()
    }

    private fun applyCurrentFilter() {
        _locks.value = allLocks.filter { lock ->
            val matchesStatus = currentStatusFilter == "ALL" ||
                    lock.status.name == currentStatusFilter
            val matchesSearch = currentSearchQuery.isEmpty() ||
                    lock.lockId.contains(currentSearchQuery, ignoreCase = true) ||
                    lock.location.contains(currentSearchQuery, ignoreCase = true) ||
                    (lock.assignedVehicle?.contains(currentSearchQuery, ignoreCase = true) == true)
            matchesStatus && matchesSearch
        }
    }

    /** Backward-compatible search-only call */
    fun search(query: String) = filter("ALL", query)

    fun loadLockHistory(lock: Lock) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val logs = repo.getLogsForLock(lock.lockId)
                _lockHistory.value = lock to logs
            } catch (e: Exception) {
                _message.value = "Error loading history: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun overrideStatus(
        lockId: String,
        newStatus: LockStatus,
        newLocation: String,
        notes: String = "Manual status override"
    ) {
        viewModelScope.launch {
            _isLoading.value = true
            val r = repo.overrideLockStatus(
                lockId = lockId,
                newStatus = newStatus,
                newLocation = newLocation,
                userId = SessionManager.currentUserId,
                userName = SessionManager.currentUserName,
                notes = notes
            )
            _message.value = if (r.isSuccess)
                "✅ Status updated to ${newStatus.displayName}"
            else
                "❌ ${r.exceptionOrNull()?.message}"
            if (r.isSuccess) loadLocks()
            _isLoading.value = false
        }
    }

    fun deleteLock(lock: Lock) {
        viewModelScope.launch {
            _isLoading.value = true
            val r = repo.deleteLock(lock)
            _message.value = if (r.isSuccess) "✅ Lock deleted" else "❌ ${r.exceptionOrNull()?.message}"
            if (r.isSuccess) loadLocks()
            _isLoading.value = false
        }
    }
}
