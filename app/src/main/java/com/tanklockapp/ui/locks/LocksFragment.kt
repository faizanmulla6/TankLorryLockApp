package com.tanklockapp.ui.locks

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tanklockapp.R
import com.tanklockapp.data.model.AuditLog
import com.tanklockapp.data.model.Lock
import com.tanklockapp.data.model.LockStatus
import com.tanklockapp.databinding.FragmentLocksBinding
import com.tanklockapp.ui.transactions.BarcodeScanActivity
import com.tanklockapp.utils.SessionManager
import com.tanklockapp.utils.toast
import java.text.SimpleDateFormat
import java.util.Locale

class LocksFragment : Fragment() {

    private var _binding: FragmentLocksBinding? = null
    private val binding get() = _binding!!
    private val viewModel: LocksViewModel by viewModels()
    private lateinit var adapter: LockAdapter
    private val historyDateFmt = SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault())

    private val barcodeLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val barcode = result.data?.getStringExtra(BarcodeScanActivity.RESULT_BARCODE)
                ?: return@registerForActivityResult
            binding.chipAll.isChecked = true
            binding.etSearch.setText(barcode)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLocksBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = LockAdapter(
            onOverrideClick = { lock -> showOverrideDialog(lock) },
            onDeleteClick   = { lock -> showDeleteConfirm(lock) },
            onLockClick     = { lock -> viewModel.loadLockHistory(lock) }
        )
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter

        // Pre-select status chip if navigated from Dashboard status card
        when (arguments?.getString("statusFilter")) {
            "HEALTHY" -> binding.chipHealthy.isChecked = true
            "ISSUED"  -> binding.chipIssued.isChecked = true
            "FAULTY"  -> binding.chipFaulty.isChecked = true
            "REPAIR"  -> binding.chipRepair.isChecked = true
            "LOST"    -> binding.chipLost.isChecked = true
            else      -> binding.chipAll.isChecked = true
        }

        setupChips()
        setupSearch()
        setupObservers()

        binding.btnScanSearch.setOnClickListener {
            barcodeLauncher.launch(Intent(requireContext(), BarcodeScanActivity::class.java))
        }

        binding.swipeRefresh.setOnRefreshListener {
            viewModel.loadLocks()
        }

        applyFilter()
        viewModel.loadLocks()
    }

    private fun setupChips() {
        binding.chipGroup.setOnCheckedStateChangeListener { _, _ ->
            applyFilter()
        }
    }

    private fun setupSearch() {
        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { applyFilter() }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
    }

    private fun applyFilter() {
        val status = currentStatusFilter()
        val query  = binding.etSearch.text.toString()
        viewModel.filter(status, query)
    }

    private fun currentStatusFilter(): String {
        return when (binding.chipGroup.checkedChipId) {
            R.id.chipHealthy -> "HEALTHY"
            R.id.chipIssued  -> "ISSUED"
            R.id.chipFaulty  -> "FAULTY"
            R.id.chipRepair  -> "REPAIR"
            R.id.chipLost    -> "LOST"
            else             -> "ALL"
        }
    }

    private fun setupObservers() {
        viewModel.locks.observe(viewLifecycleOwner) { locks ->
            adapter.submitList(locks)
            binding.tvCount.text = "${locks.size} locks"
            binding.tvEmpty.visibility = if (locks.isEmpty()) View.VISIBLE else View.GONE
        }
        viewModel.isLoading.observe(viewLifecycleOwner) { loading ->
            binding.progressBar.visibility = if (loading) View.VISIBLE else View.GONE
            if (!loading) binding.swipeRefresh.isRefreshing = false
        }
        viewModel.lockHistory.observe(viewLifecycleOwner) { pair ->
            pair?.let { (lock, logs) ->
                showLockHistoryDialog(lock, logs)
                viewModel.clearLockHistory()
            }
        }
        viewModel.message.observe(viewLifecycleOwner) { msg ->
            msg?.let { requireContext().toast(it); viewModel.clearMessage() }
        }
    }

    private fun showLockHistoryDialog(lock: Lock, logs: List<AuditLog>) {
        val body = if (logs.isEmpty()) {
            "Current Status: ${lock.status.displayName}\nLocation: ${lock.location}\n\nNo audit history recorded yet."
        } else {
            buildString {
                appendLine("Current: ${lock.status.displayName}  •  📍 ${lock.location}")
                appendLine("─────────────────────────")
                logs.take(15).forEach { log ->
                    val stamp = historyDateFmt.format(log.timestamp.toDate())
                    val target = log.vehicleNumber ?: log.newLocation.ifEmpty { "-" }
                    appendLine("• $stamp | ${log.transactionType.displayName}")
                    appendLine("  ${log.previousStatus.ifEmpty { "-" }} → ${log.newStatus} ($target) by ${log.userName}")
                    if (log.remark.isNotBlank()) appendLine("  Remark: ${log.remark}")
                }
                if (logs.size > 15) appendLine("\n… and ${logs.size - 15} older event(s)")
            }.trim()
        }

        val builder = MaterialAlertDialogBuilder(requireContext())
            .setTitle("🔒 ${lock.lockId}")
            .setMessage(body)
            .setNegativeButton("Close", null)

        if (lock.status == LockStatus.REPAIR && SessionManager.canWrite) {
            builder.setPositiveButton("Return from Repair (Healthy)") { _, _ ->
                viewModel.overrideStatus(
                    lockId = lock.lockId,
                    newStatus = LockStatus.HEALTHY,
                    newLocation = "Store",
                    notes = "Returned from vendor repair"
                )
            }
        }
        builder.show()
    }

    private fun showOverrideDialog(lock: Lock) {
        val allStatuses  = LockStatus.values()
        val statusLabels = allStatuses.map { it.displayName }.toTypedArray()
        var selectedIdx  = if (lock.status == LockStatus.REPAIR) {
            allStatuses.indexOf(LockStatus.HEALTHY)
        } else {
            allStatuses.indexOfFirst { it == lock.status }.coerceAtLeast(0)
        }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Override Status: ${lock.lockId}")
            .setSingleChoiceItems(statusLabels, selectedIdx) { _, which ->
                selectedIdx = which
            }
            .setPositiveButton("Override") { _, _ ->
                val newStatus = allStatuses[selectedIdx]
                val newLocation = when (newStatus) {
                    LockStatus.HEALTHY, LockStatus.FAULTY -> "Store"
                    LockStatus.REPAIR                     -> "Vendor"
                    LockStatus.LOST                       -> "Unknown"
                    LockStatus.ISSUED                     -> lock.location
                }
                val note = if (lock.status == LockStatus.REPAIR && newStatus == LockStatus.HEALTHY) {
                    "Returned from vendor repair"
                } else {
                    "Manual status override"
                }
                if (newStatus == LockStatus.LOST) {
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle("⚠️ Mark as Lost?")
                        .setMessage("Marking '${lock.lockId}' as LOST will remove it from any vehicle assignment. Proceed?")
                        .setPositiveButton("Yes, Mark Lost") { _, _ ->
                            viewModel.overrideStatus(lock.lockId, newStatus, newLocation, note)
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                } else {
                    viewModel.overrideStatus(lock.lockId, newStatus, newLocation, note)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showDeleteConfirm(lock: Lock) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Delete Lock")
            .setMessage("Delete '${lock.lockId}'? This cannot be undone.")
            .setPositiveButton("Delete") { _, _ -> viewModel.deleteLock(lock) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
