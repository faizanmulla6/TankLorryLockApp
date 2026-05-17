package com.tanklockapp.ui.users

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tanklockapp.data.model.User
import com.tanklockapp.data.model.UserRole
import com.tanklockapp.data.repository.FirestoreRepository
import com.tanklockapp.utils.SessionManager
import kotlinx.coroutines.launch

class ManageUsersViewModel : ViewModel() {

    private val repo = FirestoreRepository()

    private val _users = MutableLiveData<List<User>>()
    val users: LiveData<List<User>> = _users

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _message = MutableLiveData<String?>()
    val message: LiveData<String?> = _message
    fun clearMessage() { _message.value = null }

    fun loadUsers() {
        viewModelScope.launch {
            _isLoading.value = true
            try { _users.value = repo.getAllUsers() }
            catch (e: Exception) { _message.value = "Error: ${e.message}" }
            finally { _isLoading.value = false }
        }
    }

    fun createUser(email: String, password: String, name: String, role: UserRole) {
        viewModelScope.launch {
            _isLoading.value = true
            val r = repo.createUser(
                email          = email,
                password       = password,
                name           = name,
                role           = role,
                createdByEmail = SessionManager.currentUserEmail
            )
            _message.value = if (r.isSuccess) "✅ User '$name' created"
                             else "❌ ${r.exceptionOrNull()?.message}"
            if (r.isSuccess) loadUsers()
            _isLoading.value = false
        }
    }

    fun deleteUser(userId: String) {
        viewModelScope.launch {
            _isLoading.value = true
            val r = repo.deleteUser(userId)
            _message.value = if (r.isSuccess) "✅ User deleted"
                             else "❌ ${r.exceptionOrNull()?.message}"
            if (r.isSuccess) loadUsers()
            _isLoading.value = false
        }
    }

    fun updateRole(userId: String, newRole: UserRole) {
        viewModelScope.launch {
            _isLoading.value = true
            val r = repo.updateUserRole(userId, newRole)
            _message.value = if (r.isSuccess) "✅ Role updated to ${newRole.displayName}"
                             else "❌ ${r.exceptionOrNull()?.message}"
            if (r.isSuccess) loadUsers()
            _isLoading.value = false
        }
    }
}
