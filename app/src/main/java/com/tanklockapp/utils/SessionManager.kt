package com.tanklockapp.utils

import com.google.firebase.auth.FirebaseAuth
import com.tanklockapp.data.model.UserRole

object SessionManager {

    var isLoggedIn: Boolean = false

    private var _currentUserId: String? = null
    var currentUserId: String
        get() = _currentUserId ?: FirebaseAuth.getInstance().currentUser?.uid ?: "anonymous"
        set(value) {
            _currentUserId = value
        }

    val currentUserEmail: String
        get() = FirebaseAuth.getInstance().currentUser?.email ?: ""

    // Role and Name are set after login by querying Firestore users collection
    var currentRole: UserRole = UserRole.OPERATOR
    var currentUserName: String = "Operator"

    val isAdmin: Boolean
        get() = currentRole == UserRole.ADMIN

    fun logout() {
        FirebaseAuth.getInstance().signOut()
        isLoggedIn = false
        currentRole = UserRole.OPERATOR
        currentUserName = "Operator"
        _currentUserId = null
    }
}
