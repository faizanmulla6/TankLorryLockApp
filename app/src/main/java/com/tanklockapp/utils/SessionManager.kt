package com.tanklockapp.utils

import android.content.Context
import android.content.SharedPreferences
import com.google.firebase.auth.FirebaseAuth
import com.tanklockapp.data.model.UserRole

object SessionManager {

    private const val PREF_NAME = "tank_lock_prefs"
    private const val KEY_IS_LOGGED_IN = "is_logged_in"
    private const val KEY_USER_ID = "user_id"
    private const val KEY_USER_ROLE = "user_role"
    private const val KEY_USER_NAME = "user_name"

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        }
    }

    var isLoggedIn: Boolean
        get() = prefs?.getBoolean(KEY_IS_LOGGED_IN, false) ?: false
        set(value) {
            prefs?.edit()?.putBoolean(KEY_IS_LOGGED_IN, value)?.apply()
        }

    private var _currentUserId: String? = null
    var currentUserId: String
        get() = _currentUserId ?: prefs?.getString(KEY_USER_ID, null) ?: FirebaseAuth.getInstance().currentUser?.uid ?: "anonymous"
        set(value) {
            _currentUserId = value
            prefs?.edit()?.putString(KEY_USER_ID, value)?.apply()
        }

    val currentUserEmail: String
        get() = FirebaseAuth.getInstance().currentUser?.email ?: ""

    var currentRole: UserRole
        get() = try {
            val roleStr = prefs?.getString(KEY_USER_ROLE, UserRole.OPERATOR.name) ?: UserRole.OPERATOR.name
            UserRole.valueOf(roleStr)
        } catch (e: Exception) {
            UserRole.OPERATOR
        }
        set(value) {
            prefs?.edit()?.putString(KEY_USER_ROLE, value.name)?.apply()
        }

    var currentUserName: String
        get() = prefs?.getString(KEY_USER_NAME, "Operator") ?: "Operator"
        set(value) {
            prefs?.edit()?.putString(KEY_USER_NAME, value)?.apply()
        }

    val isAdmin: Boolean
        get() = currentRole == UserRole.ADMIN

    val isViewer: Boolean
        get() = currentRole == UserRole.VIEWER

    val canWrite: Boolean
        get() = currentRole == UserRole.ADMIN || currentRole == UserRole.OPERATOR

    fun logout() {
        try {
            FirebaseAuth.getInstance().signOut()
        } catch (e: Exception) {
            // Ignore if auth fails
        }
        prefs?.edit()?.clear()?.apply()
        _currentUserId = null
    }
}
