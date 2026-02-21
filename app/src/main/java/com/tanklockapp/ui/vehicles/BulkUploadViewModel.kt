package com.tanklockapp.ui.vehicles

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.tanklockapp.data.model.LockStatus
import com.tanklockapp.data.repository.FirestoreRepository
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class BulkUploadViewModel : ViewModel() {

    private val db   = FirebaseFirestore.getInstance()
    private val repo = FirestoreRepository()

    private val _status = MutableLiveData<String>()
    val status: LiveData<String> = _status

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _uploadComplete = MutableLiveData(false)
    val uploadComplete: LiveData<Boolean> = _uploadComplete
    fun resetComplete() { _uploadComplete.value = false }

    // ── Mode 1: Vehicles with assigned locks ─────────────────────
    fun uploadVehiclesWithLocks(rows: List<Triple<String, String, String>>) {
        viewModelScope.launch {
            _isLoading.value = true

            var vehiclesAdded   = 0
            var vehiclesUpdated = 0
            var locksAdded      = 0
            var errorCount      = 0

            rows.forEachIndexed { index, (vehicleNo, lock1, lock2) ->
                _status.postValue("Processing ${index + 1} / ${rows.size}…")

                val locks = listOf(lock1, lock2).filter { it.isNotEmpty() }

                try {
                    val existing = repo.getVehicleByNumber(vehicleNo)
                    if (existing == null) {
                        db.collection("vehicles").add(mapOf(
                            "vehicleNumber" to vehicleNo,
                            "assignedLocks" to locks,
                            "createdAt"     to Timestamp.now()
                        )).await()
                        vehiclesAdded++
                    } else {
                        db.collection("vehicles").document(existing.id)
                            .update("assignedLocks", locks).await()
                        vehiclesUpdated++
                    }

                    locks.forEach { lockId ->
                        try {
                            if (repo.getLockByBarcode(lockId) == null) {
                                db.collection("locks").add(mapOf(
                                    "lockId"          to lockId,
                                    "status"          to LockStatus.ISSUED.name,
                                    "location"        to vehicleNo,
                                    "assignedVehicle" to vehicleNo,
                                    "createdAt"       to Timestamp.now(),
                                    "updatedAt"       to Timestamp.now()
                                )).await()
                                locksAdded++
                            }
                        } catch (e: Exception) { errorCount++ }
                    }
                } catch (e: Exception) {
                    errorCount++
                    _status.postValue("⚠️ Error on '$vehicleNo': ${e.message}")
                }
            }

            _status.postValue(buildString {
                appendLine("✅  Upload complete!")
                appendLine("    Vehicles added   : $vehiclesAdded")
                appendLine("    Vehicles updated : $vehiclesUpdated")
                appendLine("    Locks added      : $locksAdded")
                if (errorCount > 0) appendLine("⚠️  Errors           : $errorCount")
            })
            _isLoading.value      = false
            _uploadComplete.value = true
        }
    }

    // ── Mode 2: New lock receipt — Healthy in Store ───────────────
    fun uploadLocksReceipt(rows: List<Triple<String, String, String>>) {
        viewModelScope.launch {
            _isLoading.value = true

            var added    = 0
            var skipped  = 0   // already exists in Firestore
            var errorCount = 0

            rows.forEachIndexed { index, (lockId, _, _) ->
                _status.postValue("Processing ${index + 1} / ${rows.size}…")

                try {
                    val existing = repo.getLockByBarcode(lockId)
                    if (existing != null) {
                        // Lock already in system — skip, do not overwrite
                        skipped++
                    } else {
                        db.collection("locks").add(mapOf(
                            "lockId"          to lockId,
                            "status"          to LockStatus.HEALTHY.name,
                            "location"        to "Store",
                            "assignedVehicle" to null,
                            "createdAt"       to Timestamp.now(),
                            "updatedAt"       to Timestamp.now()
                        )).await()
                        added++
                    }
                } catch (e: Exception) {
                    errorCount++
                    _status.postValue("⚠️ Error on '$lockId': ${e.message}")
                }
            }

            _status.postValue(buildString {
                appendLine("✅  Upload complete!")
                appendLine("    Locks added (Healthy/Store) : $added")
                if (skipped > 0)    appendLine("    Skipped (already exist)    : $skipped")
                if (errorCount > 0) appendLine("⚠️  Errors                     : $errorCount")
            })
            _isLoading.value      = false
            _uploadComplete.value = true
        }
    }
}
