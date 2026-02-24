package com.tanklockapp.ui.transactions

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tanklockapp.data.model.Vehicle
import com.tanklockapp.data.repository.FirestoreRepository
import com.tanklockapp.utils.SessionManager
import kotlinx.coroutines.launch

class TransactionViewModel : ViewModel() {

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
            try { _vehicles.value = repo.getAllVehicles() } catch (_: Exception) {}
        }
    }

    fun newReceipt(lockIds: List<String>) {
        viewModelScope.launch {
            _isLoading.value = true
            val results = StringBuilder()
            lockIds.forEach { lockId ->
                val r = repo.registerLock(lockId, SessionManager.currentUserId)
                results.appendLine(
                    if (r.isSuccess) "✅ $lockId registered"
                    else "❌ $lockId: ${r.exceptionOrNull()?.message}"
                )
            }
            _message.value = results.toString().trim()
            _isLoading.value = false
        }
    }

    fun issueToVehicle(lockIds: List<String>, vehicleNumber: String) {
        viewModelScope.launch {
            _isLoading.value = true
            val results = StringBuilder()
            lockIds.forEach { lockId ->
                val r = repo.issueToVehicle(lockId, vehicleNumber, SessionManager.currentUserId)
                results.appendLine(
                    if (r.isSuccess) "✅ $lockId issued to $vehicleNumber"
                    else "❌ $lockId: ${r.exceptionOrNull()?.message}"
                )
            }
            _message.value = results.toString().trim()
            _isLoading.value = false
        }
    }

    // ── Updated returnLock — takes condition, remark, removeVehicle ──────────
    fun returnLock(
        lockIds: List<String>,
        condition: String,       // LockCondition.name
        remark: String,
        removeVehicle: String
    ) {
        viewModelScope.launch {
            _isLoading.value = true
            val results = StringBuilder()
            lockIds.forEach { lockId ->
                val r = repo.returnLock(
                    lockId        = lockId,
                    condition     = condition,
                    remark        = remark,
                    removeVehicle = removeVehicle,
                    userId        = SessionManager.currentUserId
                )
                results.appendLine(
                    if (r.isSuccess)
                        "✅ $lockId returned ($condition)"
                    else
                        "❌ $lockId: ${r.exceptionOrNull()?.message}"
                )
            }
            _message.value = results.toString().trim()
            _isLoading.value = false
        }
    }

    fun sendToRepair(lockIds: List<String>) {
        viewModelScope.launch {
            _isLoading.value = true
            val results = StringBuilder()
            lockIds.forEach { lockId ->
                val r = repo.sendToRepair(lockId, SessionManager.currentUserId)
                results.appendLine(
                    if (r.isSuccess) "✅ $lockId sent to repair"
                    else "❌ $lockId: ${r.exceptionOrNull()?.message}"
                )
            }
            _message.value = results.toString().trim()
            _isLoading.value = false
        }
    }
}
