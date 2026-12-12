package com.tanklockapp.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.appcompat.app.AppCompatActivity
import com.tanklockapp.databinding.ActivityLoginBinding
import com.tanklockapp.ui.dashboard.MainActivity
import com.tanklockapp.utils.SessionManager
import com.tanklockapp.utils.toast


class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (SessionManager.isLoggedIn) {
            navigateToDashboard()
            return
        }

        binding.etPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                val username = binding.etUsername.text.toString().trim()
                val password = binding.etPassword.text.toString().trim()
                performLogin(username, password)
                true
            } else {
                false
            }
        }

        binding.btnLogin.setOnClickListener {
            val username = binding.etUsername.text.toString().trim()
            val password = binding.etPassword.text.toString().trim()
            performLogin(username, password)
        }
    }

    private fun performLogin(username: String, password: String) {
        if (username.isEmpty() || password.isEmpty()) {
            toast("Please enter email and password")
            return
        }

        binding.progressBar.visibility = View.VISIBLE
        binding.btnLogin.isEnabled = false

        // 1. Check for Hardcoded Admin (Optional, but kept for legacy/emergency)
        if (username == "admin" && password == "admin") {
            SessionManager.isLoggedIn = true
            SessionManager.currentUserId = "admin"
            SessionManager.currentUserName = "Admin"
            SessionManager.currentRole = com.tanklockapp.data.model.UserRole.ADMIN
            navigateToDashboard()
            return
        }

        // 2. Firebase Auth Login
        val auth = com.google.firebase.auth.FirebaseAuth.getInstance()
        auth.signInWithEmailAndPassword(username, password)
            .addOnCompleteListener(this) { task ->
                if (task.isSuccessful) {
                    val uid = task.result?.user?.uid
                    if (uid != null) {
                        // Fetch Role from Firestore
                        val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
                        db.collection("users").document(uid).get()
                            .addOnSuccessListener { doc ->
                                val roleName = doc.getString("role") ?: "OPERATOR"
                                SessionManager.isLoggedIn = true
                                SessionManager.currentUserId = uid
                                SessionManager.currentUserName = doc.getString("name") ?: username
                                SessionManager.currentRole = try {
                                    com.tanklockapp.data.model.UserRole.valueOf(roleName)
                                } catch (e: Exception) {
                                    com.tanklockapp.data.model.UserRole.OPERATOR
                                }
                                navigateToDashboard()
                            }
                            .addOnFailureListener {
                                binding.progressBar.visibility = View.GONE
                                binding.btnLogin.isEnabled = true
                                toast("Error fetching user data: ${it.message}")
                            }
                    }
                } else {
                    binding.progressBar.visibility = View.GONE
                    binding.btnLogin.isEnabled = true
                    toast("Login failed: ${task.exception?.message}")
                }
            }
    }

    private fun navigateToDashboard() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}