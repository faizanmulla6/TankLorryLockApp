package com.tanklockapp.ui.vehicles

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.tanklockapp.data.model.AuditLog
import com.tanklockapp.data.model.LockStatus
import com.tanklockapp.data.model.TransactionType
import com.tanklockapp.data.repository.FirestoreRepository
import com.tanklockapp.utils.SessionManager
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

            val currentUserId = SessionManager.currentUserId
            val currentUserName = SessionManager.currentUserName

            rows.forEachIndexed { index, (rawVehicleNo, rawLock1, rawLock2) ->
                _status.postValue("Processing ${index + 1} / ${rows.size}…")

                val vehicleNo = rawVehicleNo.trim().uppercase()
                val locks = listOf(rawLock1.trim(), rawLock2.trim()).filter { it.isNotEmpty() }

                if (vehicleNo.length < 4) {
                    errorCount++
                    _status.postValue("⚠️ Invalid vehicle number: $vehicleNo")
                    return@forEachIndexed
                }

                try {
                    val batch = db.batch()
                    val existing = repo.getVehicleByNumber(vehicleNo)
                    
                    if (existing == null) {
                        val vRef = db.collection("vehicles").document()
                        batch.set(vRef, mapOf(
                            "vehicleNumber" to vehicleNo,
                            "assignedLocks" to locks,
                            "createdAt"     to Timestamp.now()
                        ))
                        vehiclesAdded++
                    } else {
                        batch.update(db.collection("vehicles").document(existing.id), "assignedLocks", locks)
                        vehiclesUpdated++
                    }

                    locks.forEach { lockId ->
                        if (lockId.length < 3) return@forEach
                        
                        val existingLock = repo.getLockByBarcode(lockId)
                        if (existingLock == null) {
                            val lRef = db.collection("locks").document()
                            batch.set(lRef, mapOf(
                                "lockId"          to lockId,
                                "status"          to LockStatus.ISSUED.name,
                                "location"        to vehicleNo,
                                "assignedVehicle" to vehicleNo,
                                "lastUpdatedBy"   to "Bulk Upload",
                                "createdAt"       to Timestamp.now(),
                                "updatedAt"       to Timestamp.now()
                            ))
                            
                            // Audit Log for new lock
                            val logRef = db.collection("audit_logs").document()
                            batch.set(logRef, AuditLog(
                                userId = currentUserId,
                                userName = currentUserName,
                                transactionType = TransactionType.NEW_RECEIPT,
                                lockId = lockId,
                                newStatus = LockStatus.ISSUED.name,
                                newLocation = vehicleNo,
                                vehicleNumber = vehicleNo,
                                notes = "Added via Bulk Upload"
                            ))
                            locksAdded++
                        } else {
                            // Update existing lock if needed
                            batch.update(db.collection("locks").document(existingLock.id), mapOf(
                                "status" to LockStatus.ISSUED.name,
                                "location" to vehicleNo,
                                "assignedVehicle" to vehicleNo,
                                "lastUpdatedBy" to "Bulk Upload",
                                "updatedAt" to Timestamp.now()
                            ))
                            
                            val logRef = db.collection("audit_logs").document()
                            batch.set(logRef, AuditLog(
                                userId = currentUserId,
                                userName = currentUserName,
                                transactionType = TransactionType.ISSUE_TO_VEHICLE,
                                lockId = lockId,
                                previousStatus = existingLock.status.name,
                                newStatus = LockStatus.ISSUED.name,
                                previousLocation = existingLock.location,
                                newLocation = vehicleNo,
                                vehicleNumber = vehicleNo,
                                notes = "Updated via Bulk Upload"
                            ))
                        }
                    }
                    
                    batch.commit().await()
                    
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
            var skipped  = 0
            var errorCount = 0

            val currentUserId = SessionManager.currentUserId
            val currentUserName = SessionManager.currentUserName

            rows.forEachIndexed { index, (rawLockId, _, _) ->
                _status.postValue("Processing ${index + 1} / ${rows.size}…")
                
                val lockId = rawLockId.trim()
                if (lockId.length < 3) {
                    skipped++
                    return@forEachIndexed
                }

                try {
                    val batch = db.batch()
                    val existing = repo.getLockByBarcode(lockId)
                    if (existing != null) {
                        skipped++
                    } else {
                        val lRef = db.collection("locks").document()
                        batch.set(lRef, mapOf(
                            "lockId"          to lockId,
                            "status"          to LockStatus.HEALTHY.name,
                            "location"        to "Store",
                            "assignedVehicle" to null,
                            "lastUpdatedBy"   to "Bulk Upload",
                            "createdAt"       to Timestamp.now(),
                            "updatedAt"       to Timestamp.now()
                        ))
                        
                        val logRef = db.collection("audit_logs").document()
                        batch.set(logRef, AuditLog(
                            userId = currentUserId,
                            userName = currentUserName,
                            transactionType = TransactionType.NEW_RECEIPT,
                            lockId = lockId,
                            newStatus = LockStatus.HEALTHY.name,
                            newLocation = "Store",
                            notes = "Bulk Upload Receipt"
                        ))
                        
                        batch.commit().await()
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
                if (skipped > 0)    appendLine("    Skipped/Invalid            : $skipped")
                if (errorCount > 0) appendLine("⚠️  Errors                     : $errorCount")
            })
            _isLoading.value      = false
            _uploadComplete.value = true
        }
    }
}
