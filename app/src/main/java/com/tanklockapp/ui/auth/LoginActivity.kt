package com.tanklockapp.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.View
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

        binding.btnLogin.setOnClickListener {
            val username = binding.etUsername.text.toString().trim()
            val password = binding.etPassword.text.toString().trim()
            performLogin(username, password)
        }
    }

    private fun performLogin(username: String, password: String) {
        binding.progressBar.visibility = View.VISIBLE
        binding.btnLogin.isEnabled = false

        if (username == "admin" && password == "admin") {
            SessionManager.isLoggedIn = true
            SessionManager.currentUserId = username
            navigateToDashboard()
        } else {
            binding.progressBar.visibility = View.GONE
            binding.btnLogin.isEnabled = true
            binding.tilUsername.error = if (username != "admin") "Invalid username" else null
            binding.tilPassword.error = if (password != "admin") "Invalid password" else null
            toast("Invalid credentials")
        }
    }

    private fun navigateToDashboard() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}