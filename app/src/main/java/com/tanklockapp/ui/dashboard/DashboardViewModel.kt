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

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    fun loadSummary() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                _summary.value = repo.getInventorySummary()
            } catch (e: Exception) {
                // Handle error
            } finally {
                _isLoading.value = false
            }
        }
    }
}
