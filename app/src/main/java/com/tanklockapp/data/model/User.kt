package com.tanklockapp.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.PropertyName

data class User(
    @DocumentId val id: String = "",
    val email: String = "",
    val name: String = "",
    @get:PropertyName("role") @set:PropertyName("role") var roleString: String = "OPERATOR",
    val createdAt: Timestamp = Timestamp.now(),
    val createdBy: String = ""
) {
    // Helper to get actual enum from string safely
    @get:Exclude
    val role: UserRole
        get() = try { UserRole.valueOf(roleString) } catch (e: Exception) { UserRole.OPERATOR }
}

enum class UserRole(val displayName: String) {
    ADMIN("Admin"),
    OPERATOR("Operator"),
    VIEWER("Viewer")
}
