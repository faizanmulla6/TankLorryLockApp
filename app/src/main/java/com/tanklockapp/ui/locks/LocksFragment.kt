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
import com.tanklockapp.data.model.Lock
import com.tanklockapp.data.model.LockStatus
import com.tanklockapp.databinding.FragmentLocksBinding
import com.tanklockapp.ui.transactions.BarcodeScanActivity
import com.tanklockapp.utils.toast

class LocksFragment : Fragment() {

    private var _binding: FragmentLocksBinding? = null
    private val binding get() = _binding!!
    private val viewModel: LocksViewModel by viewModels()
    private lateinit var adapter: LockAdapter

    private val barcodeLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val barcode = result.data
                ?.getStringExtra(BarcodeScanActivity.RESULT_BARCODE) ?: return@registerForActivityResult
            binding.etSearch.setText(barcode)
            // Auto-select All chip so scan result is always visible
            binding.chipAll.isChecked = true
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
            onDeleteClick = { lock -> showDeleteDialog(lock) }
        )
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter

        setupSearch()
        setupChips()
        setupObservers()

        binding.btnScanSearch.setOnClickListener {
            barcodeLauncher.launch(Intent(requireContext(), BarcodeScanActivity::class.java))
        }

        binding.swipeRefresh.setOnRefreshListener {
            viewModel.loadLocks()
            binding.swipeRefresh.isRefreshing = false
        }

        viewModel.loadLocks()
    }

    // ── Search ────────────────────────────────────────────────────
    private fun setupSearch() {
        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                viewModel.filter(currentStatusFilter(), s.toString())
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
    }

    // ── Chips ─────────────────────────────────────────────────────
    private fun setupChips() {
        binding.chipGroup.setOnCheckedStateChangeListener { _, _ ->
            viewModel.filter(currentStatusFilter(), binding.etSearch.text.toString())
        }
    }

    private fun currentStatusFilter(): String {
        return when (binding.chipGroup.checkedChipId) {
            R.id.chipHealthy -> "HEALTHY"
            R.id.chipIssued  -> "ISSUED"
            R.id.chipFaulty  -> "FAULTY"
            R.id.chipRepair  -> "REPAIR"
            else             -> "ALL"
        }
    }

    // ── Observers ─────────────────────────────────────────────────
    private fun setupObservers() {
        viewModel.locks.observe(viewLifecycleOwner) { locks ->
            adapter.submitList(locks)
            binding.tvCount.text = "${locks.size} lock${if (locks.size == 1) "" else "s"}"
            binding.tvEmpty.visibility  = if (locks.isEmpty()) View.VISIBLE else View.GONE
            binding.recyclerView.visibility = if (locks.isEmpty()) View.GONE else View.VISIBLE
        }
        viewModel.isLoading.observe(viewLifecycleOwner) {
            binding.progressBar.visibility = if (it) View.VISIBLE else View.GONE
        }
        viewModel.message.observe(viewLifecycleOwner) { msg ->
            msg?.let { requireContext().toast(it); viewModel.clearMessage() }
        }
    }

    // ── Override dialog ───────────────────────────────────────────
    private fun showOverrideDialog(lock: Lock) {
        val statusOptions = LockStatus.values().map { it.displayName }.toTypedArray()
        var selectedStatus = lock.status.ordinal
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Override Status: ${lock.lockId}")
            .setSingleChoiceItems(statusOptions, selectedStatus) { _, which ->
                selectedStatus = which
            }
            .setPositiveButton("Override") { _, _ ->
                val newStatus = LockStatus.values()[selectedStatus]
                val newLocation = when (newStatus) {
                    LockStatus.HEALTHY, LockStatus.FAULTY -> "Store"
                    LockStatus.REPAIR  -> "Vendor"
                    LockStatus.ISSUED  -> lock.location
                }
                viewModel.overrideStatus(lock.lockId, newStatus, newLocation)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showDeleteDialog(lock: Lock) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Delete Lock")
            .setMessage("Are you sure you want to delete lock ${lock.lockId}?")
            .setPositiveButton("Delete") { _, _ ->
                viewModel.deleteLock(lock)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
