package com.tanklockapp.ui.transactions

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.tanklockapp.data.model.Vehicle
import com.tanklockapp.data.repository.FirestoreRepository
import com.tanklockapp.utils.SessionManager
import com.tanklockapp.workers.VendorStockAlertWorker
import kotlinx.coroutines.launch

class TransactionViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = FirestoreRepository()
    private val workManager = WorkManager.getInstance(application)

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
                val r = repo.registerLock(lockId, SessionManager.currentUserId, SessionManager.currentUserName)
                results.appendLine(
                    if (r.isSuccess) "✅ $lockId registered"
                    else "❌ $lockId: ${r.exceptionOrNull()?.message}"
                )
            }
            _message.value = results.toString().trim()
            _isLoading.value = false
            checkStockAlert()
        }
    }

    fun issueToVehicle(lockIds: List<String>, vehicleNumber: String) {
        viewModelScope.launch {
            _isLoading.value = true
            val results = StringBuilder()
            lockIds.forEach { lockId ->
                val r = repo.issueToVehicle(lockId, vehicleNumber, SessionManager.currentUserId, SessionManager.currentUserName)
                results.appendLine(
                    if (r.isSuccess) "✅ $lockId issued to $vehicleNumber"
                    else "❌ $lockId: ${r.exceptionOrNull()?.message}"
                )
            }
            _message.value = results.toString().trim()
            _isLoading.value = false
            checkStockAlert()
        }
    }

    fun returnLock(lockIds: List<String>, condition: String, remark: String) {
        viewModelScope.launch {
            _isLoading.value = true
            val results = StringBuilder()
            lockIds.forEach { lockId ->
                val r = repo.returnLock(
                    lockId    = lockId,
                    condition = condition,
                    remark    = remark,
                    userId    = SessionManager.currentUserId,
                    userName  = SessionManager.currentUserName
                )
                results.appendLine(
                    if (r.isSuccess) "✅ $lockId — $condition"
                    else "❌ $lockId: ${r.exceptionOrNull()?.message}"
                )
            }
            _message.value = results.toString().trim()
            _isLoading.value = false
            checkStockAlert()
        }
    }

    fun sendToRepair(lockIds: List<String>) {
        viewModelScope.launch {
            _isLoading.value = true
            val results = StringBuilder()
            lockIds.forEach { lockId ->
                val r = repo.sendToRepair(lockId, SessionManager.currentUserId, SessionManager.currentUserName)
                results.appendLine(
                    if (r.isSuccess) "✅ $lockId sent to repair"
                    else "❌ $lockId: ${r.exceptionOrNull()?.message}"
                )
            }
            _message.value = results.toString().trim()
            _isLoading.value = false
            checkStockAlert()
        }
    }

    private fun checkStockAlert() {
        viewModelScope.launch {
            try {
                val summary = repo.getInventorySummary()
                // Alert if healthy stock < 5% of issued locks
                if (summary.totalIssued > 0 && summary.totalHealthy < (summary.totalIssued * 0.05)) {
                    val alertRequest = OneTimeWorkRequestBuilder<VendorStockAlertWorker>().build()
                    workManager.enqueue(alertRequest)
                }
            } catch (e: Exception) {
                // Silently ignore alert check failures
            }
        }
    }
}
