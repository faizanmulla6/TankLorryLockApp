package com.tanklockapp.ui.vehicles

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tanklockapp.data.model.Vehicle
import com.tanklockapp.data.repository.FirestoreRepository
import kotlinx.coroutines.launch

class VehiclesViewModel : ViewModel() {

    private val repo = FirestoreRepository()

    private val _vehicles = MutableLiveData<List<Vehicle>>()
    val vehicles: LiveData<List<Vehicle>> = _vehicles

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _message = MutableLiveData<String?>()
    val message: LiveData<String?> = _message
    fun clearMessage() { _message.value = null }

    fun loadVehicles() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                allVehicles = repo.getAllVehicles()   // ← ADD THIS LINE
                _vehicles.value = allVehicles          // ← CHANGE from repo.getAllVehicles() to allVehicles
            }
            catch (e: Exception) { _message.value = "Error: ${e.message}" }
            finally { _isLoading.value = false }
        }
    }
    fun addVehicle(vehicleNumber: String) {
        viewModelScope.launch {
            _isLoading.value = true
            val r = repo.addVehicle(vehicleNumber)
            _message.value = if (r.isSuccess) "✅ Vehicle added" else "❌ ${r.exceptionOrNull()?.message}"
            if (r.isSuccess) loadVehicles()
            _isLoading.value = false
        }
    }
    private var allVehicles = listOf<Vehicle>()

    fun search(query: String) {
        _vehicles.value = if (query.isEmpty()) allVehicles
        else allVehicles.filter { it.vehicleNumber.contains(query, ignoreCase = true) }
    }
    fun deleteVehicle(vehicleId: String) {
        viewModelScope.launch {
            _isLoading.value = true
            val r = repo.deleteVehicle(vehicleId)
            _message.value = if (r.isSuccess) "✅ Vehicle deleted" else "❌ ${r.exceptionOrNull()?.message}"
            if (r.isSuccess) loadVehicles()
            _isLoading.value = false
        }
    }
}
