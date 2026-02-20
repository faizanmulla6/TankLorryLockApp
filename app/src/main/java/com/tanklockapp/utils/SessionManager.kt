package com.tanklockapp.utils

import com.google.firebase.auth.FirebaseAuth

object SessionManager {
    var isLoggedIn: Boolean = false
    var currentUserId: String = "anonymous"
        get() = if (field == "anonymous") {
            FirebaseAuth.getInstance().currentUser?.uid ?: "anonymous"
        } else field
}
