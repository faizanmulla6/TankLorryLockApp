package com.tanklockapp.data.repository

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.tanklockapp.data.model.*
import kotlinx.coroutines.tasks.await
import java.util.Calendar

class FirestoreRepository {

    private val db = FirebaseFirestore.getInstance()
    private val locksCol = db.collection("locks")
    private val vehiclesCol = db.collection("vehicles")
    private val auditCol = db.collection("audit_logs")

    // ---- LOCKS ----

    suspend fun getAllLocks(): List<Lock> {
        return locksCol.get().await().toObjects(Lock::class.java)
    }

    suspend fun getLockByBarcode(barcode: String): Lock? {
        return locksCol.whereEqualTo("lockId", barcode).get().await()
            .toObjects(Lock::class.java).firstOrNull()
    }

    suspend fun searchLocks(query: String): List<Lock> {
        val all = getAllLocks()
        return all.filter { it.lockId.contains(query, ignoreCase = true) }
    }

    suspend fun registerLock(lockId: String, userId: String): Result<Lock> {
        val existing = getLockByBarcode(lockId)
        if (existing != null) return Result.failure(Exception("Lock '$lockId' already exists in inventory."))

        val lock = Lock(lockId = lockId, status = LockStatus.HEALTHY, location = "Store")
        val docRef = locksCol.add(lock).await()
        val created = lock.copy(id = docRef.id)
        addAuditLog(AuditLog(
            userId = userId,
            transactionType = TransactionType.NEW_RECEIPT,
            lockId = lockId,
            previousStatus = "",
            newStatus = LockStatus.HEALTHY.name,
            previousLocation = "",
            newLocation = "Store"
        ))
        return Result.success(created)
    }

    suspend fun issueToVehicle(lockId: String, vehicleNumber: String, userId: String): Result<Unit> {
        val lock = getLockByBarcode(lockId)
            ?: return Result.failure(Exception("Lock '$lockId' not found."))
        if (lock.status != LockStatus.HEALTHY)
            return Result.failure(Exception("Lock '$lockId' is not Healthy. Current status: ${lock.status.displayName}"))

        val vehicle = getVehicleByNumber(vehicleNumber)
            ?: return Result.failure(Exception("Vehicle '$vehicleNumber' not found."))
        if (!vehicle.canAcceptLock)
            return Result.failure(Exception("Vehicle '$vehicleNumber' already has 2 locks assigned. Return a lock first."))

        val prevStatus = lock.status.name
        val prevLocation = lock.location

        locksCol.document(lock.id).update(
            mapOf(
                "status" to LockStatus.ISSUED.name,
                "location" to vehicleNumber,
                "assignedVehicle" to vehicleNumber,
                "updatedAt" to Timestamp.now()
            )
        ).await()

        val newLocks = vehicle.assignedLocks.toMutableList().also { it.add(lockId) }
        vehiclesCol.document(vehicle.id).update("assignedLocks", newLocks).await()

        addAuditLog(AuditLog(
            userId = userId,
            transactionType = TransactionType.ISSUE_TO_VEHICLE,
            lockId = lockId,
            previousStatus = prevStatus,
            newStatus = LockStatus.ISSUED.name,
            previousLocation = prevLocation,
            newLocation = vehicleNumber,
            vehicleNumber = vehicleNumber
        ))
        return Result.success(Unit)
    }

    suspend fun returnLock(lockId: String, isDamaged: Boolean, userId: String): Result<Unit> {
        val lock = getLockByBarcode(lockId)
            ?: return Result.failure(Exception("Lock '$lockId' not found."))

        val newStatus = if (isDamaged) LockStatus.FAULTY else LockStatus.HEALTHY
        val transType = if (isDamaged) TransactionType.DAMAGE_RECEIVE else TransactionType.RETURN_GOOD
        val prevStatus = lock.status.name
        val prevLocation = lock.location

        // Remove from vehicle if assigned
        if (lock.assignedVehicle != null) {
            val vehicle = getVehicleByNumber(lock.assignedVehicle)
            if (vehicle != null) {
                val newLocks = vehicle.assignedLocks.toMutableList().also { it.remove(lockId) }
                vehiclesCol.document(vehicle.id).update("assignedLocks", newLocks).await()
            }
        }

        locksCol.document(lock.id).update(
            mapOf(
                "status" to newStatus.name,
                "location" to "Store",
                "assignedVehicle" to null,
                "updatedAt" to Timestamp.now()
            )
        ).await()

        addAuditLog(AuditLog(
            userId = userId,
            transactionType = transType,
            lockId = lockId,
            previousStatus = prevStatus,
            newStatus = newStatus.name,
            previousLocation = prevLocation,
            newLocation = "Store",
            vehicleNumber = lock.assignedVehicle
        ))
        return Result.success(Unit)
    }

    suspend fun sendToRepair(lockId: String, userId: String): Result<Unit> {
        val lock = getLockByBarcode(lockId)
            ?: return Result.failure(Exception("Lock '$lockId' not found."))
        if (lock.status != LockStatus.FAULTY)
            return Result.failure(Exception("Only Faulty locks can be sent to repair. Current status: ${lock.status.displayName}"))

        val prevStatus = lock.status.name

        locksCol.document(lock.id).update(
            mapOf(
                "status" to LockStatus.REPAIR.name,
                "location" to "Vendor",
                "updatedAt" to Timestamp.now()
            )
        ).await()

        addAuditLog(AuditLog(
            userId = userId,
            transactionType = TransactionType.SEND_TO_REPAIR,
            lockId = lockId,
            previousStatus = prevStatus,
            newStatus = LockStatus.REPAIR.name,
            previousLocation = lock.location,
            newLocation = "Vendor"
        ))
        return Result.success(Unit)
    }

    suspend fun overrideLockStatus(lockId: String, newStatus: LockStatus, newLocation: String, userId: String): Result<Unit> {
        val lock = getLockByBarcode(lockId)
            ?: return Result.failure(Exception("Lock '$lockId' not found."))

        val prevStatus = lock.status.name
        val prevLocation = lock.location

        // Handle vehicle lock count changes
        if (lock.assignedVehicle != null && newStatus != LockStatus.ISSUED) {
            val vehicle = getVehicleByNumber(lock.assignedVehicle)
            if (vehicle != null) {
                val newLocks = vehicle.assignedLocks.toMutableList().also { it.remove(lockId) }
                vehiclesCol.document(vehicle.id).update("assignedLocks", newLocks).await()
            }
        }

        locksCol.document(lock.id).update(
            mapOf(
                "status" to newStatus.name,
                "location" to newLocation,
                "assignedVehicle" to if (newStatus == LockStatus.ISSUED) newLocation else null,
                "updatedAt" to Timestamp.now()
            )
        ).await()

        addAuditLog(AuditLog(
            userId = userId,
            transactionType = TransactionType.STATUS_OVERRIDE,
            lockId = lockId,
            previousStatus = prevStatus,
            newStatus = newStatus.name,
            previousLocation = prevLocation,
            newLocation = newLocation,
            notes = "Manual status override"
        ))
        return Result.success(Unit)
    }

    suspend fun deleteLock(lock: Lock): Result<Unit> {
        // If assigned to a vehicle, remove it first
        if (lock.assignedVehicle != null) {
            val vehicle = getVehicleByNumber(lock.assignedVehicle)
            if (vehicle != null) {
                val newLocks = vehicle.assignedLocks.toMutableList().also { it.remove(lock.lockId) }
                vehiclesCol.document(vehicle.id).update("assignedLocks", newLocks).await()
            }
        }
        locksCol.document(lock.id).delete().await()
        return Result.success(Unit)
    }

    // ---- VEHICLES ----

    suspend fun getAllVehicles(): List<Vehicle> {
        return vehiclesCol.orderBy("vehicleNumber").get().await().toObjects(Vehicle::class.java)
    }

    suspend fun getVehicleByNumber(number: String): Vehicle? {
        return vehiclesCol.whereEqualTo("vehicleNumber", number).get().await()
            .toObjects(Vehicle::class.java).firstOrNull()
    }

    suspend fun searchVehicles(query: String): List<Vehicle> {
        val all = getAllVehicles()
        return all.filter { it.vehicleNumber.contains(query, ignoreCase = true) }
    }

    suspend fun addVehicle(vehicleNumber: String): Result<Vehicle> {
        val existing = getVehicleByNumber(vehicleNumber)
        if (existing != null) return Result.failure(Exception("Vehicle '$vehicleNumber' already exists."))

        val vehicle = Vehicle(vehicleNumber = vehicleNumber.uppercase())
        vehiclesCol.add(vehicle).await()
        return Result.success(vehicle)
    }

    suspend fun deleteVehicle(vehicleId: String): Result<Unit> {
        vehiclesCol.document(vehicleId).delete().await()
        return Result.success(Unit)
    }

    // ---- AUDIT LOGS ----

    private suspend fun addAuditLog(log: AuditLog) {
        auditCol.add(log).await()
    }

    suspend fun getTodayLogs(): List<AuditLog> {
        val startOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }.time
        return auditCol
            .whereGreaterThanOrEqualTo("timestamp", Timestamp(startOfDay))
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .get().await()
            .toObjects(AuditLog::class.java)
    }

    suspend fun getAllLogs(): List<AuditLog> {
        return auditCol
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .get().await()
            .toObjects(AuditLog::class.java)
    }

    suspend fun getInventorySummary(): InventorySummary {
        val locks = getAllLocks()
        return InventorySummary(
            totalHealthy = locks.count { it.status == LockStatus.HEALTHY },
            totalIssued = locks.count { it.status == LockStatus.ISSUED },
            totalFaulty = locks.count { it.status == LockStatus.FAULTY },
            totalRepair = locks.count { it.status == LockStatus.REPAIR },
            totalLocks = locks.size
        )
    }
}

data class InventorySummary(
    val totalHealthy: Int,
    val totalIssued: Int,
    val totalFaulty: Int,
    val totalRepair: Int,
    val totalLocks: Int
)
