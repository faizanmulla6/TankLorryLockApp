package com.tanklockapp.ui.dashboard

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tanklockapp.R
import com.tanklockapp.databinding.FragmentDashboardBinding
import com.tanklockapp.ui.auth.LoginActivity
import com.tanklockapp.utils.SessionManager

class DashboardFragment : Fragment() {

    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!
    private val viewModel: DashboardViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupObservers()
        setupClickListeners()
        setupRoleBasedUI()
        viewModel.loadSummary()
    }

    private fun setupRoleBasedUI() {
        val isAdmin = SessionManager.isAdmin
        val canWrite = SessionManager.canWrite

        binding.tvUserRoleBadge.text =
            "👤 ${SessionManager.currentUserName}  •  ${SessionManager.currentRole.displayName}"

        // Quick Actions (Operator + Admin only)
        val writeVisibility = if (canWrite) View.VISIBLE else View.GONE
        binding.cardNewReceipt.visibility = writeVisibility
        binding.cardIssue.visibility = writeVisibility
        binding.cardReturn.visibility = writeVisibility
        binding.cardRepair.visibility = writeVisibility
        binding.cardSendEmail.visibility = writeVisibility
        binding.tvViewerNotice.visibility = if (canWrite) View.GONE else View.VISIBLE

        // Admin-only section
        binding.tvAdminSection.visibility = if (isAdmin) View.VISIBLE else View.GONE
        binding.cardManageUsers.visibility = if (isAdmin) View.VISIBLE else View.GONE
        binding.cardBulkUpload.visibility = if (isAdmin) View.VISIBLE else View.GONE
    }

    private fun setupObservers() {
        viewModel.summary.observe(viewLifecycleOwner) { s ->
            binding.tvHealthyCount.text = s.totalHealthy.toString()
            binding.tvIssuedCount.text = s.totalIssued.toString()
            binding.tvFaultyCount.text = s.totalFaulty.toString()
            binding.tvRepairCount.text = s.totalRepair.toString()
            binding.tvTotalCount.text = "Total Locks: ${s.totalLocks}  •  Lost: ${s.totalLost}"

            val lowStock = s.totalIssued > 0 && s.totalHealthy < (s.totalIssued * 0.05)
            binding.cardLowStockAlert.visibility = if (lowStock) View.VISIBLE else View.GONE
            if (lowStock) {
                binding.tvLowStockMsg.text =
                    "⚠️ Low Healthy Stock: only ${s.totalHealthy} spare locks (< 5% of ${s.totalIssued} issued). Tap to email vendor."
            }
        }
        viewModel.todayActivity.observe(viewLifecycleOwner) { count ->
            binding.tvTodayActivity.text = "$count transactions"
        }
        viewModel.isLoading.observe(viewLifecycleOwner) { loading ->
            binding.progressBar.visibility = if (loading) View.VISIBLE else View.GONE
            if (!loading) {
                binding.swipeRefresh.isRefreshing = false
            }
        }
        viewModel.errorMessage.observe(viewLifecycleOwner) { err ->
            err?.let {
                Toast.makeText(requireContext(), it, Toast.LENGTH_SHORT).show()
                viewModel.clearError()
            }
        }
    }

    private fun setupClickListeners() {
        // Status card shortcuts → Locks tab pre-filtered
        binding.cardHealthy.setOnClickListener { openLocksWithFilter("HEALTHY") }
        binding.cardIssuedCard.setOnClickListener { openLocksWithFilter("ISSUED") }
        binding.cardFaulty.setOnClickListener { openLocksWithFilter("FAULTY") }
        binding.cardRepairCard.setOnClickListener { openLocksWithFilter("REPAIR") }

        binding.cardLowStockAlert.setOnClickListener { sendEmailToVendor() }

        binding.cardNewReceipt.setOnClickListener {
            findNavController().navigate(R.id.action_dashboard_to_transaction, Bundle().apply {
                putString("transactionType", "NEW_RECEIPT")
            })
        }
        binding.cardIssue.setOnClickListener {
            findNavController().navigate(R.id.action_dashboard_to_transaction, Bundle().apply {
                putString("transactionType", "ISSUE_TO_VEHICLE")
            })
        }
        binding.cardReturn.setOnClickListener {
            findNavController().navigate(R.id.action_dashboard_to_transaction, Bundle().apply {
                putString("transactionType", "RETURN")
            })
        }
        binding.cardRepair.setOnClickListener {
            findNavController().navigate(R.id.action_dashboard_to_transaction, Bundle().apply {
                putString("transactionType", "SEND_TO_REPAIR")
            })
        }
        binding.cardManageUsers.setOnClickListener {
            findNavController().navigate(R.id.manageUsersFragment)
        }
        binding.cardBulkUpload.setOnClickListener {
            findNavController().navigate(R.id.bulkUploadFragment)
        }
        binding.cardSendEmail.setOnClickListener {
            sendEmailToVendor()
        }
        binding.btnLogout.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Logout")
                .setMessage("Are you sure you want to logout?")
                .setPositiveButton("Logout") { _, _ ->
                    SessionManager.logout()
                    requireActivity().finish()
                    startActivity(Intent(requireContext(), LoginActivity::class.java))
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
        binding.swipeRefresh.setOnRefreshListener {
            viewModel.loadSummary()
        }
    }

    private fun openLocksWithFilter(status: String) {
        findNavController().navigate(
            R.id.locksFragment,
            Bundle().apply { putString("statusFilter", status) }
        )
    }

    private fun sendEmailToVendor() {
        val summary = viewModel.summary.value ?: return
        val emailBody = """
            Dear Sir,
            
            Our current in-stock healthy spare locks are only ${summary.totalHealthy}, which is currently less than 5% of our total issued locks (${summary.totalIssued}).
            
            Kindly dispatch the spare locks at the earliest convenience to ensure uninterrupted operations.
            
            Regards,
            Mohammed Faizan
            BPCL Pakni Depot
        """.trimIndent()

        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            putExtra(Intent.EXTRA_SUBJECT, "Urgent: Stock Request for Healthy Spare Locks")
            putExtra(Intent.EXTRA_TEXT, emailBody)
        }
        try {
            startActivity(Intent.createChooser(intent, "Send Email..."))
        } catch (_: Exception) {
            Toast.makeText(requireContext(), "No email app found", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
