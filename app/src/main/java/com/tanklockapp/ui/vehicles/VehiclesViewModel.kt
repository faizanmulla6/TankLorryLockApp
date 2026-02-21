package com.tanklockapp.ui.vehicles

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tanklockapp.data.model.Vehicle
import com.tanklockapp.data.repository.FirestoreRepository
import kotlinx.coroutines.launch

// Holds the count for each chip badge
data class VehicleLockCounts(
    val total: Int,
    val noLock: Int,
    val oneLock: Int,
    val twoLocks: Int
)

class VehiclesViewModel : ViewModel() {

    private val repo = FirestoreRepository()

    // Full unfiltered list — never mutated after load
    private var allVehicles = listOf<Vehicle>()

    // Currently active lock-count filter (null = All)
    private var lockFilter: Int? = null

    // Current search query
    private var searchQuery = ""

    private val _vehicles = MutableLiveData<List<Vehicle>>()
    val vehicles: LiveData<List<Vehicle>> = _vehicles

    private val _lockCounts = MutableLiveData<VehicleLockCounts>()
    val lockCounts: LiveData<VehicleLockCounts> = _lockCounts

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _message = MutableLiveData<String?>()
    val message: LiveData<String?> = _message
    fun clearMessage() { _message.value = null }

    // ── Load ──────────────────────────────────────────────────────
    fun loadVehicles() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                allVehicles  = repo.getAllVehicles()
                postCounts()
                applyFilters()
            } catch (e: Exception) {
                _message.value = "Error loading vehicles: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    // ── Search ────────────────────────────────────────────────────
    fun search(query: String) {
        searchQuery = query
        applyFilters()
    }

    // ── Lock-count filter  (null = show all) ─────────────────────
    fun filterByLockCount(count: Int?) {
        lockFilter = count
        applyFilters()
    }

    // ── Apply both filters together ───────────────────────────────
    private fun applyFilters() {
        _vehicles.value = allVehicles.filter { vehicle ->
            val matchesSearch = searchQuery.isEmpty() ||
                    vehicle.vehicleNumber.contains(searchQuery, ignoreCase = true)
            val matchesLock = lockFilter == null ||
                    vehicle.lockCount == lockFilter
            matchesSearch && matchesLock
        }
    }

    // ── Compute badge counts from the full unfiltered list ────────
    private fun postCounts() {
        _lockCounts.value = VehicleLockCounts(
            total    = allVehicles.size,
            noLock   = allVehicles.count { it.lockCount == 0 },
            oneLock  = allVehicles.count { it.lockCount == 1 },
            twoLocks = allVehicles.count { it.lockCount == 2 }
        )
    }

    // ── Add ───────────────────────────────────────────────────────
    fun addVehicle(vehicleNumber: String) {
        viewModelScope.launch {
            _isLoading.value = true
            val result = repo.addVehicle(vehicleNumber)
            _message.value = if (result.isSuccess)
                "✅ '${vehicleNumber.uppercase()}' added"
            else
                "❌ ${result.exceptionOrNull()?.message}"
            if (result.isSuccess) loadVehicles()
            _isLoading.value = false
        }
    }

    // ── Delete ────────────────────────────────────────────────────
    fun deleteVehicle(vehicleId: String) {
        viewModelScope.launch {
            _isLoading.value = true
            val result = repo.deleteVehicle(vehicleId)
            _message.value = if (result.isSuccess)
                "✅ Vehicle deleted"
            else
                "❌ ${result.exceptionOrNull()?.message}"
            if (result.isSuccess) loadVehicles()
            _isLoading.value = false
        }
    }
}
