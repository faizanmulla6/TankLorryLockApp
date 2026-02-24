package com.tanklockapp.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

data class AuditLog(
    @DocumentId val id: String = "",
    val timestamp: Timestamp = Timestamp.now(),
    val userId: String = "",
    val transactionType: TransactionType = TransactionType.NEW_RECEIPT,
    val lockId: String = "",
    val previousStatus: String = "",
    val newStatus: String = "",
    val previousLocation: String = "",
    val newLocation: String = "",
    val vehicleNumber: String? = null,
    val notes: String = "",

    // Return / Damage specific fields
    val returnCondition: String = "",   // GOOD | FAULTY | TERMINAL_CUT | RO_CUT
    val remark: String = "",            // free text remark
    val removeVehicle: String = ""      // optional vehicle reference
)

enum class TransactionType(val displayName: String) {
    NEW_RECEIPT("New Receipt"),
    ISSUE_TO_VEHICLE("Issue to Tank Lorry"),
    RETURN_GOOD("Return - Good Condition"),
    DAMAGE_RECEIVE("Return - Damaged"),
    SEND_TO_REPAIR("Send to Repair"),
    STATUS_OVERRIDE("Status Override")
}

// Condition options for Return / Damage screen
enum class LockCondition(val displayName: String) {
    GOOD("Good"),
    FAULTY("Faulty"),
    TERMINAL_CUT("Terminal Cut"),
    RO_CUT("RO Cut")
}
