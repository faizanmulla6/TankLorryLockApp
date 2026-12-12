package com.tanklockapp.data.repository

import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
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
    private val usersCol    = db.collection("users")

    // ── LOCKS ─────────────────────────────────────────────────────

    suspend fun getAllLocks(): List<Lock> =
        locksCol.get().await().toObjects(Lock::class.java)

    suspend fun getLockByBarcode(barcode: String): Lock? =
        locksCol.whereEqualTo("lockId", barcode).get().await()
            .toObjects(Lock::class.java).firstOrNull()

    suspend fun searchLocks(query: String): List<Lock> =
        getAllLocks().filter { it.lockId.contains(query, ignoreCase = true) }

    suspend fun registerLock(lockId: String, userId: String, userName: String = "Operator"): Result<Lock> {
        val cleanId = lockId.trim()
        if (cleanId.length < 3)
            return Result.failure(Exception("Lock ID must be at least 3 characters."))

        val existing = getLockByBarcode(cleanId)
        if (existing != null)
            return Result.failure(Exception("Lock '$cleanId' already exists in inventory."))

        return try {
            val lock   = Lock(lockId = cleanId, status = LockStatus.HEALTHY, location = "Store")
            val docRef = locksCol.add(lock).await()
            val created = lock.copy(id = docRef.id)

            addAuditLog(AuditLog(
                userId           = userId,
                userName         = userName,
                transactionType  = TransactionType.NEW_RECEIPT,
                lockId           = cleanId,
                previousStatus   = "",
                newStatus        = LockStatus.HEALTHY.name,
                previousLocation = "",
                newLocation      = "Store"
            ))
            Result.success(created)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** ATOMIC: Issue lock to vehicle using WriteBatch */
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

        return try {
            val batch = db.batch()

            // 1. Update Lock status
            batch.update(locksCol.document(lock.id), mapOf(
                "status"          to LockStatus.ISSUED.name,
                "location"        to vehicleNumber,
                "assignedVehicle" to vehicleNumber,
                "lastUpdatedBy"   to userName,
                "updatedAt"       to Timestamp.now()
            ))

            // 2. Update Vehicle list
            batch.update(vehiclesCol.document(vehicle.id), 
                "assignedLocks", vehicle.assignedLocks.toMutableList().also { it.add(lockId) }
            )

            // 3. Add Log
            val logRef = auditCol.document()
            batch.set(logRef, AuditLog(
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

            batch.commit().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** ATOMIC: Return lock using WriteBatch */
    suspend fun returnLock(
        lockId: String,
        condition: String,   // LockCondition.name
        remark: String,
        userId: String,
        userName: String = "Operator"
    ): Result<Unit> {
        val lock = getLockByBarcode(lockId)
            ?: return Result.failure(Exception("Lock '$lockId' not found."))

        if (lock.status == LockStatus.HEALTHY && condition == LockCondition.GOOD.name) {
            return Result.failure(Exception("Lock '$lockId' is already Healthy in Store."))
        }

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
                newStatus = LockStatus.FAULTY
                transType = TransactionType.DAMAGE_RECEIVE
            }
        }

        return try {
            val batch = db.batch()

            // 1. Remove from vehicle if assigned
            if (lock.assignedVehicle != null) {
                val vehicle = getVehicleByNumber(lock.assignedVehicle)
                if (vehicle != null) {
                    batch.update(vehiclesCol.document(vehicle.id),
                        "assignedLocks", vehicle.assignedLocks.toMutableList().also { it.remove(lockId) }
                    )
                }
            }

            // 2. Update Lock
            batch.update(locksCol.document(lock.id), mapOf(
                "status"          to newStatus.name,
                "location"        to if (newStatus == LockStatus.LOST) "Unknown" else "Store",
                "assignedVehicle" to null,
                "lastUpdatedBy"   to userName,
                "updatedAt"       to Timestamp.now()
            ))

            // 3. Add Log
            val logRef = auditCol.document()
            batch.set(logRef, AuditLog(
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

            batch.commit().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendToRepair(lockId: String, userId: String, userName: String = "Operator"): Result<Unit> {
        val lock = getLockByBarcode(lockId)
            ?: return Result.failure(Exception("Lock '$lockId' not found."))
        if (lock.status != LockStatus.FAULTY)
            return Result.failure(
                Exception("Only Faulty locks can be sent to repair. Status: ${lock.status.displayName}")
            )

        return try {
            val batch = db.batch()
            batch.update(locksCol.document(lock.id), mapOf(
                "status"    to LockStatus.REPAIR.name,
                "location"  to "Vendor",
                "lastUpdatedBy" to userName,
                "updatedAt" to Timestamp.now()
            ))

            val logRef = auditCol.document()
            batch.set(logRef, AuditLog(
                userId           = userId,
                userName         = userName,
                transactionType  = TransactionType.SEND_TO_REPAIR,
                lockId           = lockId,
                previousStatus   = lock.status.name,
                newStatus        = LockStatus.REPAIR.name,
                previousLocation = lock.location,
                newLocation      = "Vendor"
            ))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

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

        return try {
            val batch = db.batch()

            // Remove from vehicle when un-issuing
            if (lock.assignedVehicle != null && newStatus != LockStatus.ISSUED) {
                val vehicle = getVehicleByNumber(lock.assignedVehicle)
                if (vehicle != null) {
                    batch.update(vehiclesCol.document(vehicle.id),
                        "assignedLocks", vehicle.assignedLocks.toMutableList().also { it.remove(lockId) }
                    )
                }
            }

            batch.update(locksCol.document(lock.id), mapOf(
                "status"          to newStatus.name,
                "location"        to newLocation,
                "assignedVehicle" to if (newStatus == LockStatus.ISSUED) newLocation else null,
                "lastUpdatedBy"   to userName,
                "updatedAt"       to Timestamp.now()
            ))

            val logRef = auditCol.document()
            batch.set(logRef, AuditLog(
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

            batch.commit().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteLock(lock: Lock): Result<Unit> {
        return try {
            val batch = db.batch()
            if (lock.assignedVehicle != null) {
                val vehicle = getVehicleByNumber(lock.assignedVehicle)
                if (vehicle != null) {
                    batch.update(
                        vehiclesCol.document(vehicle.id),
                        "assignedLocks",
                        vehicle.assignedLocks.toMutableList().also { it.remove(lock.lockId) }
                    )
                }
            }
            batch.delete(locksCol.document(lock.id))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ── VEHICLES ──────────────────────────────────────────────────

    suspend fun getAllVehicles(): List<Vehicle> =
        vehiclesCol.orderBy("vehicleNumber").get().await().toObjects(Vehicle::class.java)

    suspend fun getVehicleByNumber(number: String): Vehicle? =
        vehiclesCol.whereEqualTo("vehicleNumber", number).get().await()
            .toObjects(Vehicle::class.java).firstOrNull()

    suspend fun addVehicle(vehicleNumber: String): Result<Vehicle> {
        val cleanNumber = vehicleNumber.trim().uppercase()
        if (cleanNumber.length < 4)
            return Result.failure(Exception("Vehicle number must be at least 4 characters."))

        val existing = getVehicleByNumber(cleanNumber)
        if (existing != null)
            return Result.failure(Exception("Vehicle '$cleanNumber' already exists."))

        return try {
            val vehicle = Vehicle(vehicleNumber = cleanNumber)
            vehiclesCol.add(vehicle).await()
            Result.success(vehicle)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteVehicle(vehicleId: String): Result<Unit> {
        return try {
            vehiclesCol.document(vehicleId).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ── AUDIT LOGS ────────────────────────────────────────────────

    private suspend fun addAuditLog(log: AuditLog) {
        auditCol.add(log).await()
    }

    suspend fun getTodayLogs(): List<AuditLog> =
        getLogsForDate(Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0);      set(Calendar.MILLISECOND, 0)
        }.time)

    suspend fun getLogsForDate(date: Date): List<AuditLog> =
        getLogsForDateRange(date, date)

    suspend fun getLogsForDateRange(startDate: Date, endDate: Date): List<AuditLog> {
        val (sDate, eDate) = if (startDate.time <= endDate.time) startDate to endDate else endDate to startDate
        val startCal = Calendar.getInstance().apply {
            time = sDate
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0);      set(Calendar.MILLISECOND, 0)
        }
        val endCal = Calendar.getInstance().apply {
            time = eDate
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

    suspend fun getAllLogsUpToDate(date: Date): List<AuditLog> {
        val endOfDate = Calendar.getInstance().apply {
            time = date
            set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59);      set(Calendar.MILLISECOND, 999)
        }.time
        return auditCol
            .whereLessThanOrEqualTo("timestamp", Timestamp(endOfDate))
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .get().await()
            .toObjects(AuditLog::class.java)
    }

    suspend fun getAllLogs(): List<AuditLog> =
        auditCol.orderBy("timestamp", Query.Direction.DESCENDING)
            .get().await()
            .toObjects(AuditLog::class.java)

    suspend fun getLogsForLock(lockId: String): List<AuditLog> =
        auditCol.whereEqualTo("lockId", lockId)
            .get().await()
            .toObjects(AuditLog::class.java)
            .sortedByDescending { it.timestamp.toDate().time }

    // ── SUMMARY ───────────────────────────────────────────────────

    suspend fun getTodayActivityCount(): Int {
        return getTodayLogs().size
    }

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

    suspend fun getInventorySummaryAtDate(date: Date): InventorySummary {
        val allLogsUpToDate = getAllLogsUpToDate(date)
        return computeInventorySummaryFromLogs(allLogsUpToDate)
    }

    fun computeInventorySummaryFromLogs(logsUpToDate: List<AuditLog>): InventorySummary {
        val lockStatuses = mutableMapOf<String, String>()
        logsUpToDate.forEach { log ->
            if (log.lockId.isNotEmpty() && log.newStatus.isNotEmpty()) {
                lockStatuses[log.lockId] = log.newStatus
            }
        }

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

    suspend fun getMonthlyStockSummary(year: Int, month: Int): List<DailyStockSummary> {
        val dateFmt = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.getDefault())

        val startCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val daysInMonth = startCal.getActualMaximum(Calendar.DAY_OF_MONTH)

        val endCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, daysInMonth)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }

        val allLogsUpToMonthEnd = auditCol
            .whereLessThanOrEqualTo("timestamp", Timestamp(endCal.time))
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .get().await()
            .toObjects(AuditLog::class.java)

        val startOfFirstDay = startCal.timeInMillis
        val logsBeforeMonth = allLogsUpToMonthEnd.filter { it.timestamp.toDate().time < startOfFirstDay }
        val logsInMonth = allLogsUpToMonthEnd.filter { it.timestamp.toDate().time >= startOfFirstDay }

        val lockStatuses = mutableMapOf<String, String>()
        logsBeforeMonth.forEach { log ->
            if (log.lockId.isNotEmpty() && log.newStatus.isNotEmpty()) {
                lockStatuses[log.lockId] = log.newStatus
            }
        }

        val monthlySummaries = mutableListOf<DailyStockSummary>()
        val todayMs = System.currentTimeMillis()

        for (day in 1..daysInMonth) {
            val dayStartCal = Calendar.getInstance().apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month - 1)
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (dayStartCal.timeInMillis > todayMs) break

            val dayEndCal = Calendar.getInstance().apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month - 1)
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }

            val dStart = dayStartCal.timeInMillis
            val dEnd = dayEndCal.timeInMillis

            val dayLogs = logsInMonth.filter {
                val t = it.timestamp.toDate().time
                t in dStart..dEnd
            }

            val openingStock = lockStatuses.values.count { it == LockStatus.HEALTHY.name }

            var overridesNet = 0
            dayLogs.forEach { log ->
                if (log.lockId.isNotEmpty() && log.newStatus.isNotEmpty()) {
                    val prevStatus = lockStatuses[log.lockId]
                    val nextStatus = log.newStatus
                    if (log.transactionType == TransactionType.STATUS_OVERRIDE) {
                        val wasHealthy = prevStatus == LockStatus.HEALTHY.name
                        val isHealthy = nextStatus == LockStatus.HEALTHY.name
                        if (!wasHealthy && isHealthy) overridesNet++
                        else if (wasHealthy && !isHealthy) overridesNet--
                    }
                    lockStatuses[log.lockId] = nextStatus
                }
            }

            val closingStock = lockStatuses.values.count { it == LockStatus.HEALTHY.name }

            val receipts = dayLogs.count { it.transactionType == TransactionType.NEW_RECEIPT }
            val issues = dayLogs.count { it.transactionType == TransactionType.ISSUE_TO_VEHICLE }
            val returnsGood = dayLogs.count { it.transactionType == TransactionType.RETURN_GOOD }
            val damaged = dayLogs.count { it.transactionType == TransactionType.DAMAGE_RECEIVE }
            val repair = dayLogs.count { it.transactionType == TransactionType.SEND_TO_REPAIR }
            val lost = dayLogs.count { it.transactionType == TransactionType.LOCK_LOST }

            monthlySummaries.add(
                DailyStockSummary(
                    date = dayStartCal.time,
                    formattedDate = dateFmt.format(dayStartCal.time),
                    openingStock = openingStock,
                    receipts = receipts,
                    issues = issues,
                    returnsGood = returnsGood,
                    damagedReceive = damaged,
                    sentToRepair = repair,
                    lost = lost,
                    overridesNet = overridesNet,
                    closingStock = closingStock
                )
            )
        }

        return monthlySummaries
    }

    // ── USER MANAGEMENT ───────────────────────────────────────────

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

    suspend fun getAllUsers(): List<User> =
        usersCol.orderBy("name").get().await().toObjects(User::class.java)

    suspend fun createUser(
        email: String,
        password: String,
        name: String,
        role: UserRole,
        createdByEmail: String
    ): Result<User> {
        return try {
            // Use a secondary FirebaseApp so creating a user does not sign out the active Admin
            val primaryApp = FirebaseApp.getInstance()
            val secondaryApp = FirebaseApp.getApps(primaryApp.applicationContext)
                .firstOrNull { it.name == "SecondaryAuth" }
                ?: FirebaseApp.initializeApp(primaryApp.applicationContext, primaryApp.options, "SecondaryAuth")

            val secondaryAuth = FirebaseAuth.getInstance(secondaryApp)
            val authResult = secondaryAuth
                .createUserWithEmailAndPassword(email, password)
                .await()
            val uid = authResult.user?.uid
                ?: return Result.failure(Exception("Failed to create auth user"))
            secondaryAuth.signOut()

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

    suspend fun deleteUser(userId: String): Result<Unit> {
        return try {
            usersCol.document(userId).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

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
