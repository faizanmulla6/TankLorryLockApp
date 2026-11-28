package com.tanklockapp.ui.dashboard

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tanklockapp.data.repository.FirestoreRepository
import com.tanklockapp.data.repository.InventorySummary
import kotlinx.coroutines.launch

class DashboardViewModel : ViewModel() {

    private val repo = FirestoreRepository()

    private val _summary = MutableLiveData<InventorySummary>()
    val summary: LiveData<InventorySummary> = _summary

    private val _todayActivity = MutableLiveData<Int>()
    val todayActivity: LiveData<Int> = _todayActivity

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _errorMessage = MutableLiveData<String?>()
    val errorMessage: LiveData<String?> = _errorMessage
    fun clearError() { _errorMessage.value = null }

    fun loadSummary() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                _summary.value = repo.getInventorySummary()
                _todayActivity.value = repo.getTodayActivityCount()
            } catch (e: Exception) {
                _errorMessage.value = "Failed to load dashboard: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }
}
