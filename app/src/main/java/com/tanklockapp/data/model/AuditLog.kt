package com.tanklockapp.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

data class AuditLog(
    @DocumentId val id: String = "",
    val timestamp: Timestamp = Timestamp.now(),
    val userId: String = "",
    val userName: String = "",
    val transactionType: TransactionType = TransactionType.NEW_RECEIPT,
    val lockId: String = "",
    val previousStatus: String = "",
    val newStatus: String = "",
    val previousLocation: String = "",
    val newLocation: String = "",
    val vehicleNumber: String? = null,
    val notes: String = "",

    // Return / Damage / Lost specific fields
    val returnCondition: String = "",   // LockCondition.name
    val remark: String = "",
    val removeVehicle: String = ""
)

enum class TransactionType(val displayName: String) {
    NEW_RECEIPT("New Receipt"),
    ISSUE_TO_VEHICLE("Issue to Tank Lorry"),
    RETURN_GOOD("Return - Good"),
    DAMAGE_RECEIVE("Return - Damaged"),
    LOCK_LOST("Lock Lost / Missing"),
    SEND_TO_REPAIR("Send to Repair"),
    STATUS_OVERRIDE("Status Override")
}

// Condition options used in Return / Damage screen
enum class LockCondition(val displayName: String) {
    GOOD("Good"),
    FAULTY("Faulty"),
    TERMINAL_CUT("Terminal Cut"),
    RO_CUT("RO Cut"),
    LOST("Lost / Missing")
}
