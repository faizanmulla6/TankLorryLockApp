package com.tanklockapp.ui.users

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tanklockapp.data.model.UserRole
import com.tanklockapp.databinding.FragmentManageUsersBinding
import com.tanklockapp.ui.auth.LoginActivity
import com.tanklockapp.utils.SessionManager
import com.tanklockapp.utils.toast

class ManageUsersFragment : Fragment() {

    private var _binding: FragmentManageUsersBinding? = null
    private val binding get() = _binding!!
    private val viewModel: ManageUsersViewModel by viewModels()
    private lateinit var adapter: UserAdapter

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentManageUsersBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = UserAdapter(
            onRoleClick   = { user -> showRoleDialog(user) },
            onDeleteClick = { user -> showDeleteConfirm(user) }
        )
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter

        binding.btnAddUser.setOnClickListener { showAddUserDialog() }

        binding.btnLogout.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Logout")
                .setMessage("Are you sure you want to logout?")
                .setPositiveButton("Logout") { _, _ ->
                    SessionManager.logout()
                    startActivity(
                        Intent(requireContext(), LoginActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    )
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        // Show logged-in user info
        binding.tvCurrentUser.text =
            "Logged in as: ${SessionManager.currentUserEmail}  (${SessionManager.currentRole.displayName})"

        setupObservers()
        viewModel.loadUsers()
    }

    private fun setupObservers() {
        viewModel.users.observe(viewLifecycleOwner) { users ->
            adapter.submitList(users)
            binding.tvUserCount.text = "${users.size} user(s)"
            binding.tvEmpty.visibility = if (users.isEmpty()) View.VISIBLE else View.GONE
        }
        viewModel.isLoading.observe(viewLifecycleOwner) {
            binding.progressBar.visibility = if (it) View.VISIBLE else View.GONE
        }
        viewModel.message.observe(viewLifecycleOwner) { msg ->
            msg?.let { requireContext().toast(it); viewModel.clearMessage() }
        }
    }

    private fun showAddUserDialog() {
        val dialogView = LayoutInflater.from(requireContext())
            .inflate(com.tanklockapp.R.layout.dialog_add_user, null)

        val etName     = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(com.tanklockapp.R.id.etUserName)
        val etEmail    = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(com.tanklockapp.R.id.etUserEmail)
        val etPassword = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(com.tanklockapp.R.id.etUserPassword)
        val spinnerRole = dialogView.findViewById<android.widget.Spinner>(com.tanklockapp.R.id.spinnerRole)

        val roles = UserRole.values()
        spinnerRole.adapter = android.widget.ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            roles.map { it.displayName }
        )

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("➕ Add New User")
            .setView(dialogView)
            .setPositiveButton("Create") { _, _ ->
                val name     = etName.text.toString().trim()
                val email    = etEmail.text.toString().trim()
                val password = etPassword.text.toString().trim()
                val role     = roles[spinnerRole.selectedItemPosition]

                when {
                    name.isEmpty()     -> requireContext().toast("Enter name")
                    email.isEmpty()    -> requireContext().toast("Enter email")
                    password.length < 6 -> requireContext().toast("Password must be 6+ characters")
                    else -> viewModel.createUser(email, password, name, role)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showRoleDialog(user: com.tanklockapp.data.model.User) {
        val roles  = UserRole.values()
        val labels = roles.map { it.displayName }.toTypedArray()
        var selectedIdx = roles.indexOfFirst { it == user.role }.coerceAtLeast(0)

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Change Role: ${user.name.ifEmpty { user.email }}")
            .setSingleChoiceItems(labels, selectedIdx) { _, which -> selectedIdx = which }
            .setPositiveButton("Update") { _, _ ->
                viewModel.updateRole(user.id, roles[selectedIdx])
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showDeleteConfirm(user: com.tanklockapp.data.model.User) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Delete User")
            .setMessage("Delete '${user.name.ifEmpty { user.email }}'?\n\nNote: This removes their profile but not their Firebase Auth account.")
            .setPositiveButton("Delete") { _, _ -> viewModel.deleteUser(user.id) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
