package com.tanklockapp.ui.vehicles

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tanklockapp.data.model.Vehicle
import com.tanklockapp.data.repository.FirestoreRepository
import kotlinx.coroutines.launch

data class VehicleLockCounts(
    val total: Int, val noLock: Int, val oneLock: Int, val twoLocks: Int
)

class VehiclesViewModel : ViewModel() {

    private val repo = FirestoreRepository()

    /** Full unfiltered list — exposed publicly for TL CSV export */
    var allVehiclesList = listOf<Vehicle>()
        private set

    private var lockFilter:  Int?   = null
    private var searchQuery: String = ""

    private val _vehicles   = MutableLiveData<List<Vehicle>>()
    val vehicles: LiveData<List<Vehicle>> = _vehicles

    private val _lockCounts = MutableLiveData<VehicleLockCounts>()
    val lockCounts: LiveData<VehicleLockCounts> = _lockCounts

    private val _isLoading  = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _message    = MutableLiveData<String?>()
    val message: LiveData<String?> = _message
    fun clearMessage() { _message.value = null }

    fun loadVehicles() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                allVehiclesList = repo.getAllVehicles()
                postCounts()
                applyFilters()
            } catch (e: Exception) {
                _message.value = "Error loading vehicles: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun search(query: String) { searchQuery = query; applyFilters() }

    fun filterByLockCount(count: Int?) { lockFilter = count; applyFilters() }

    private fun applyFilters() {
        _vehicles.value = allVehiclesList.filter { vehicle ->
            val matchesSearch = searchQuery.isEmpty() ||
                vehicle.vehicleNumber.contains(searchQuery, ignoreCase = true) ||
                vehicle.assignedLocks.any { it.contains(searchQuery, ignoreCase = true) }
            val matchesLock = lockFilter == null || vehicle.lockCount == lockFilter
            matchesSearch && matchesLock
        }
    }

    private fun postCounts() {
        _lockCounts.value = VehicleLockCounts(
            total    = allVehiclesList.size,
            noLock   = allVehiclesList.count { it.lockCount == 0 },
            oneLock  = allVehiclesList.count { it.lockCount == 1 },
            twoLocks = allVehiclesList.count { it.lockCount == 2 }
        )
    }

    fun addVehicle(vehicleNumber: String) {
        viewModelScope.launch {
            _isLoading.value = true
            val r = repo.addVehicle(vehicleNumber)
            _message.value = if (r.isSuccess) "✅ '${vehicleNumber.uppercase()}' added"
                             else "❌ ${r.exceptionOrNull()?.message}"
            if (r.isSuccess) loadVehicles()
            _isLoading.value = false
        }
    }

    fun deleteVehicle(vehicleId: String) {
        viewModelScope.launch {
            _isLoading.value = true
            val r = repo.deleteVehicle(vehicleId)
            _message.value = if (r.isSuccess) "✅ Vehicle deleted"
                             else "❌ ${r.exceptionOrNull()?.message}"
            if (r.isSuccess) loadVehicles()
            _isLoading.value = false
        }
    }
}
