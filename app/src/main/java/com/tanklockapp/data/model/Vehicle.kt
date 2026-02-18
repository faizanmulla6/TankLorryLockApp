package com.tanklockapp.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

data class Vehicle(
    @DocumentId val id: String = "",
    val vehicleNumber: String = "",
    val assignedLocks: List<String> = emptyList(), // lock IDs
    val createdAt: Timestamp = Timestamp.now()
) {
    val lockCount: Int get() = assignedLocks.size
    val canAcceptLock: Boolean get() = lockCount < 2
}
