package com.tanklockapp.data.repository

import com.google.firebase.Timestamp
import com.tanklockapp.data.model.User
import com.tanklockapp.data.model.UserRole
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.tanklockapp.data.model.*
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.Date

class FirestoreRepository {

    private val db          = FirebaseFirestore.getInstance()
    private val locksCol    = db.collection("locks")
    private val vehiclesCol = db.collection("vehicles")
    private val auditCol    = db.collection("audit_logs")
    private val usersCol = db.collection("users")

    // ── LOCKS ─────────────────────────────────────────────────────

    suspend fun getAllLocks(): List<Lock> =
        locksCol.get().await().toObjects(Lock::class.java)

    suspend fun getLockByBarcode(barcode: String): Lock? =
        locksCol.whereEqualTo("lockId", barcode).get().await()
            .toObjects(Lock::class.java).firstOrNull()

    suspend fun searchLocks(query: String): List<Lock> =
        getAllLocks().filter { it.lockId.contains(query, ignoreCase = true) }

    suspend fun registerLock(lockId: String, userId: String, userName: String = "Operator"): Result<Lock> {
        val existing = getLockByBarcode(lockId)
        if (existing != null)
            return Result.failure(Exception("Lock '$lockId' already exists in inventory."))

        val lock   = Lock(lockId = lockId, status = LockStatus.HEALTHY, location = "Store")
        val docRef = locksCol.add(lock).await()
        val created = lock.copy(id = docRef.id)

        addAuditLog(AuditLog(
            userId           = userId,
            userName         = userName,
            transactionType  = TransactionType.NEW_RECEIPT,
            lockId           = lockId,
            previousStatus   = "",
            newStatus        = LockStatus.HEALTHY.name,
            previousLocation = "",
            newLocation      = "Store"
        ))
        return Result.success(created)
    }

    suspend fun issueToVehicle(
        lockId: String, vehicleNumber: String, userId: String, userName: String = "Operator"
    ): Result<Unit> {
        val lock = getLockByBarcode(lockId)
            ?: return Result.failure(Exception("Lock '$lockId' not found."))
        if (lock.status != LockStatus.HEALTHY)
            return Result.failure(
                Exception("Lock '$lockId' is not Healthy. Status: ${lock.status.displayName}")
            )

        val vehicle = getVehicleByNumber(vehicleNumber)
            ?: return Result.failure(Exception("Vehicle '$vehicleNumber' not found."))
        if (!vehicle.canAcceptLock)
            return Result.failure(
                Exception("Vehicle '$vehicleNumber' already has 2 locks. Return a lock first.")
            )

        locksCol.document(lock.id).update(mapOf(
            "status"          to LockStatus.ISSUED.name,
            "location"        to vehicleNumber,
            "assignedVehicle" to vehicleNumber,
            "updatedAt"       to Timestamp.now()
        )).await()

        vehiclesCol.document(vehicle.id)
            .update("assignedLocks",
                vehicle.assignedLocks.toMutableList().also { it.add(lockId) })
            .await()

        addAuditLog(AuditLog(
            userId           = userId,
            userName         = userName,
            transactionType  = TransactionType.ISSUE_TO_VEHICLE,
            lockId           = lockId,
            previousStatus   = lock.status.name,
            newStatus        = LockStatus.ISSUED.name,
            previousLocation = lock.location,
            newLocation      = vehicleNumber,
            vehicleNumber    = vehicleNumber
        ))
        return Result.success(Unit)
    }

    // ── Return / Damage / Lost ─────────────────────────────────────
    suspend fun returnLock(
        lockId: String,
        condition: String,   // LockCondition.name
        remark: String,
        userId: String,
        userName: String = "Operator"
    ): Result<Unit> {
        val lock = getLockByBarcode(lockId)
            ?: return Result.failure(Exception("Lock '$lockId' not found."))

        val newStatus: LockStatus
        val transType: TransactionType

        when (condition) {
            LockCondition.GOOD.name -> {
                newStatus = LockStatus.HEALTHY
                transType = TransactionType.RETURN_GOOD
            }
            LockCondition.LOST.name -> {
                newStatus = LockStatus.LOST
                transType = TransactionType.LOCK_LOST
            }
            else -> {
                // FAULTY, TERMINAL_CUT, RO_CUT all → FAULTY status
                newStatus = LockStatus.FAULTY
                transType = TransactionType.DAMAGE_RECEIVE
            }
        }

        // Remove from vehicle if assigned
        if (lock.assignedVehicle != null) {
            val vehicle = getVehicleByNumber(lock.assignedVehicle)
            if (vehicle != null) {
                vehiclesCol.document(vehicle.id)
                    .update("assignedLocks",
                        vehicle.assignedLocks.toMutableList().also { it.remove(lockId) })
                    .await()
            }
        }

        locksCol.document(lock.id).update(mapOf(
            "status"          to newStatus.name,
            "location"        to if (newStatus == LockStatus.LOST) "Unknown" else "Store",
            "assignedVehicle" to null,
            "updatedAt"       to Timestamp.now()
        )).await()

        addAuditLog(AuditLog(
            userId           = userId,
            userName         = userName,
            transactionType  = transType,
            lockId           = lockId,
            previousStatus   = lock.status.name,
            newStatus        = newStatus.name,
            previousLocation = lock.location,
            newLocation      = if (newStatus == LockStatus.LOST) "Unknown" else "Store",
            vehicleNumber    = lock.assignedVehicle,
            returnCondition  = condition,
            remark           = remark
        ))
        return Result.success(Unit)
    }

    suspend fun sendToRepair(lockId: String, userId: String, userName: String = "Operator"): Result<Unit> {
        val lock = getLockByBarcode(lockId)
            ?: return Result.failure(Exception("Lock '$lockId' not found."))
        if (lock.status != LockStatus.FAULTY)
            return Result.failure(
                Exception("Only Faulty locks can be sent to repair. Status: ${lock.status.displayName}")
            )

        locksCol.document(lock.id).update(mapOf(
            "status"    to LockStatus.REPAIR.name,
            "location"  to "Vendor",
            "updatedAt" to Timestamp.now()
        )).await()

        addAuditLog(AuditLog(
            userId           = userId,
            userName         = userName,
            transactionType  = TransactionType.SEND_TO_REPAIR,
            lockId           = lockId,
            previousStatus   = lock.status.name,
            newStatus        = LockStatus.REPAIR.name,
            previousLocation = lock.location,
            newLocation      = "Vendor"
        ))
        return Result.success(Unit)
    }

    // ── Override (now includes LOST) ──────────────────────────────
    suspend fun overrideLockStatus(
        lockId: String,
        newStatus: LockStatus,
        newLocation: String,
        userId: String,
        userName: String = "Operator",
        notes: String = "Manual status override"
    ): Result<Unit> {
        val lock = getLockByBarcode(lockId)
            ?: return Result.failure(Exception("Lock '$lockId' not found."))

        // Remove from vehicle when un-issuing
        if (lock.assignedVehicle != null && newStatus != LockStatus.ISSUED) {
            val vehicle = getVehicleByNumber(lock.assignedVehicle)
            if (vehicle != null) {
                vehiclesCol.document(vehicle.id)
                    .update("assignedLocks",
                        vehicle.assignedLocks.toMutableList().also { it.remove(lockId) })
                    .await()
            }
        }

        locksCol.document(lock.id).update(mapOf(
            "status"          to newStatus.name,
            "location"        to newLocation,
            "assignedVehicle" to if (newStatus == LockStatus.ISSUED) newLocation else null,
            "updatedAt"       to Timestamp.now()
        )).await()

        addAuditLog(AuditLog(
            userId           = userId,
            userName         = userName,
            transactionType  = TransactionType.STATUS_OVERRIDE,
            lockId           = lockId,
            previousStatus   = lock.status.name,
            newStatus        = newStatus.name,
            previousLocation = lock.location,
            newLocation      = newLocation,
            notes            = notes
        ))
        return Result.success(Unit)
    }

    suspend fun deleteLock(lock: Lock): Result<Unit> {
        locksCol.document(lock.id).delete().await()
        return Result.success(Unit)
    }

    // ── VEHICLES ──────────────────────────────────────────────────

    suspend fun getAllVehicles(): List<Vehicle> =
        vehiclesCol.orderBy("vehicleNumber").get().await().toObjects(Vehicle::class.java)

    suspend fun getVehicleByNumber(number: String): Vehicle? =
        vehiclesCol.whereEqualTo("vehicleNumber", number).get().await()
            .toObjects(Vehicle::class.java).firstOrNull()

    suspend fun searchVehicles(query: String): List<Vehicle> =
        getAllVehicles().filter { it.vehicleNumber.contains(query, ignoreCase = true) }

    suspend fun addVehicle(vehicleNumber: String): Result<Vehicle> {
        val existing = getVehicleByNumber(vehicleNumber)
        if (existing != null)
            return Result.failure(Exception("Vehicle '$vehicleNumber' already exists."))
        val vehicle = Vehicle(vehicleNumber = vehicleNumber.uppercase())
        vehiclesCol.add(vehicle).await()
        return Result.success(vehicle)
    }

    suspend fun deleteVehicle(vehicleId: String): Result<Unit> {
        vehiclesCol.document(vehicleId).delete().await()
        return Result.success(Unit)
    }

    // ── AUDIT LOGS ────────────────────────────────────────────────

    private suspend fun addAuditLog(log: AuditLog) {
        auditCol.add(log).await()
    }

    /** Today's logs (midnight → 23:59:59) */
    suspend fun getTodayLogs(): List<AuditLog> =
        getLogsForDate(Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0);      set(Calendar.MILLISECOND, 0)
        }.time)

    /** All logs for a specific date */
    suspend fun getLogsForDate(date: Date): List<AuditLog> {
        val startCal = Calendar.getInstance().apply {
            time = date
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0);      set(Calendar.MILLISECOND, 0)
        }
        val endCal = Calendar.getInstance().apply {
            time = date
            set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59);      set(Calendar.MILLISECOND, 999)
        }
        return auditCol
            .whereGreaterThanOrEqualTo("timestamp", Timestamp(startCal.time))
            .whereLessThanOrEqualTo("timestamp", Timestamp(endCal.time))
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .get().await()
            .toObjects(AuditLog::class.java)
    }

    /** All logs ever, newest first */
    suspend fun getAllLogs(): List<AuditLog> =
        auditCol.orderBy("timestamp", Query.Direction.DESCENDING)
            .get().await()
            .toObjects(AuditLog::class.java)

    /** Logs for a date range — used for vehicle history & CSV export */
    suspend fun getLogsForRange(start: Date, end: Date): List<AuditLog> =
        auditCol
            .whereGreaterThanOrEqualTo("timestamp", Timestamp(start))
            .whereLessThanOrEqualTo("timestamp", Timestamp(end))
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .get().await()
            .toObjects(AuditLog::class.java)

    /** All logs for a specific vehicle (by vehicle number) */
    suspend fun getLogsForVehicle(vehicleNumber: String): List<AuditLog> =
        auditCol
            .whereEqualTo("vehicleNumber", vehicleNumber)
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .get().await()
            .toObjects(AuditLog::class.java)

    // ── SUMMARY ───────────────────────────────────────────────────

    suspend fun getInventorySummary(): InventorySummary {
        val locks = getAllLocks()
        return InventorySummary(
            totalHealthy = locks.count { it.status == LockStatus.HEALTHY },
            totalIssued  = locks.count { it.status == LockStatus.ISSUED  },
            totalFaulty  = locks.count { it.status == LockStatus.FAULTY  },
            totalRepair  = locks.count { it.status == LockStatus.REPAIR  },
            totalLost    = locks.count { it.status == LockStatus.LOST    },
            totalLocks   = locks.size
        )
    }

    /** Historical summary — reconstructs stock status by analyzing logs up to [date] */
    suspend fun getInventorySummaryAtDate(date: Date): InventorySummary {
        val endOfDate = Calendar.getInstance().apply {
            time = date
            set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59);      set(Calendar.MILLISECOND, 999)
        }.time
        val tsEnd = Timestamp(endOfDate)

        // 1. Get all logs up to that date, ascending so later logs overwrite earlier ones in our map
        val allLogsUpToDate = auditCol
            .whereLessThanOrEqualTo("timestamp", tsEnd)
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .get().await()
            .toObjects(AuditLog::class.java)

        // 2. Map lockId -> last known status on that date
        val lockStatuses = mutableMapOf<String, String>()
        allLogsUpToDate.forEach { log ->
            lockStatuses[log.lockId] = log.newStatus
        }

        // 3. Count them up
        var h = 0; var i = 0; var f = 0; var r = 0; var l = 0
        lockStatuses.values.forEach { status ->
            when (status) {
                LockStatus.HEALTHY.name -> h++
                LockStatus.ISSUED.name  -> i++
                LockStatus.FAULTY.name  -> f++
                LockStatus.REPAIR.name  -> r++
                LockStatus.LOST.name    -> l++
            }
        }

        return InventorySummary(
            totalHealthy = h, totalIssued = i, totalFaulty = f,
            totalRepair = r, totalLost = l, totalLocks = lockStatuses.size
        )
    }

    // ── USER MANAGEMENT ───────────────────────────────────────────

    /** Get the role for the currently logged-in user */
    suspend fun getCurrentUserRole(): UserRole {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return UserRole.OPERATOR
        return try {
            val doc = usersCol.document(uid).get().await()
            val roleName = doc.getString("role") ?: return UserRole.OPERATOR
            UserRole.valueOf(roleName)
        } catch (e: Exception) {
            UserRole.OPERATOR
        }
    }

    /** Get all users */
    suspend fun getAllUsers(): List<User> =
        usersCol.orderBy("name").get().await().toObjects(User::class.java)

    /**
     * Create a new user with Firebase Auth + save profile in Firestore.
     * Only call this from an Admin account.
     */
    suspend fun createUser(
        email: String,
        password: String,
        name: String,
        role: UserRole,
        createdByEmail: String
    ): Result<User> {
        return try {
            // Create auth account
            val authResult = FirebaseAuth.getInstance()
                .createUserWithEmailAndPassword(email, password)
                .await()
            val uid = authResult.user?.uid
                ?: return Result.failure(Exception("Failed to create auth user"))

            // Save profile in Firestore
            val user = User(
                id         = uid,
                email      = email,
                name       = name,
                roleString = role.name,
                createdBy  = createdByEmail
            )
            usersCol.document(uid).set(user).await()
            Result.success(user)
        } catch (e: Exception) {
            Result.failure(Exception(e.message ?: "User creation failed"))
        }
    }

    /** Delete user from Firestore (Auth deletion requires Admin SDK — mark inactive instead) */
    suspend fun deleteUser(userId: String): Result<Unit> {
        return try {
            usersCol.document(userId).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Update a user's role */
    suspend fun updateUserRole(userId: String, newRole: UserRole): Result<Unit> {
        return try {
            usersCol.document(userId).update("role", newRole.name).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

data class InventorySummary(
    val totalHealthy: Int,
    val totalIssued:  Int,
    val totalFaulty:  Int,
    val totalRepair:  Int,
    val totalLost:    Int = 0,
    val totalLocks:   Int
)
