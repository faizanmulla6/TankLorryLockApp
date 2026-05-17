package com.tanklockapp.ui.dashboard

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.tanklockapp.R
import com.tanklockapp.databinding.FragmentDashboardBinding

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
        // Only Admin can see Manage Users and Bulk Upload
        val isAdmin = com.tanklockapp.utils.SessionManager.isAdmin
        binding.cardManageUsers.visibility = if (isAdmin) View.VISIBLE else View.GONE
        binding.cardBulkUpload.visibility = if (isAdmin) View.VISIBLE else View.GONE
    }

    private fun setupObservers() {
        viewModel.summary.observe(viewLifecycleOwner) { s ->
            binding.tvHealthyCount.text = s.totalHealthy.toString()
            binding.tvIssuedCount.text = s.totalIssued.toString()
            binding.tvFaultyCount.text = s.totalFaulty.toString()
            binding.tvRepairCount.text = s.totalRepair.toString()
            binding.tvTotalCount.text = s.totalLocks.toString()
        }
        viewModel.isLoading.observe(viewLifecycleOwner) {
            binding.progressBar.visibility = if (it) View.VISIBLE else View.GONE
        }
    }

    private fun setupClickListeners() {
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
        binding.btnLogout.setOnClickListener {
            com.tanklockapp.utils.SessionManager.logout()
            requireActivity().finish()
            startActivity(android.content.Intent(requireContext(), com.tanklockapp.ui.auth.LoginActivity::class.java))
        }
        binding.swipeRefresh.setOnRefreshListener {
            viewModel.loadSummary()
            binding.swipeRefresh.isRefreshing = false
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
