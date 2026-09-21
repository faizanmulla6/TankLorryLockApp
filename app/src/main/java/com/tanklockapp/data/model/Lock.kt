package com.tanklockapp.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

data class Lock(
    @DocumentId val id: String = "",
    val lockId: String = "",
    val status: LockStatus = LockStatus.HEALTHY,
    val location: String = "Store",
    val assignedVehicle: String? = null,
    val lastUpdatedBy: String? = null,
    val createdAt: Timestamp = Timestamp.now(),
    val updatedAt: Timestamp = Timestamp.now()
)

enum class LockStatus(val displayName: String) {
    HEALTHY("Healthy"),
    ISSUED("Issued"),
    FAULTY("Faulty"),
    REPAIR("Repair"),
    LOST("Lost")
}
