package com.tanklockapp.ui.vehicles

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.tanklockapp.R
import com.tanklockapp.databinding.FragmentVehiclesBinding
import com.tanklockapp.utils.TLExporter
import com.tanklockapp.utils.toast

class VehiclesFragment : Fragment() {

    private var _binding: FragmentVehiclesBinding? = null
    private val binding get() = _binding!!
    private val viewModel: VehiclesViewModel by viewModels()
    private lateinit var adapter: VehicleAdapter

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentVehiclesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = VehicleAdapter { vehicle ->
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete Vehicle")
                .setMessage(
                    "Delete '${vehicle.vehicleNumber}'?\n\n" +
                    "Any lock assignments will remain in the system " +
                    "but will no longer be linked to this vehicle."
                )
                .setPositiveButton("Delete") { _, _ -> viewModel.deleteVehicle(vehicle.id) }
                .setNegativeButton("Cancel", null)
                .show()
        }
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter

        setupSearch()
        setupChips()
        setupObservers()

        binding.fabAdd.visibility =
            if (com.tanklockapp.utils.SessionManager.canWrite) View.VISIBLE else View.GONE
        binding.fabAdd.setOnClickListener { showAddDialog() }

        // ── Export all TL with locks to CSV ──────────────────────
        binding.btnExportTl.setOnClickListener { exportTlCsv() }

        binding.swipeRefresh.setOnRefreshListener {
            binding.etSearch.text?.clear()
            binding.chipAll.isChecked = true
            viewModel.loadVehicles()
        }

        viewModel.loadVehicles()
    }

    private fun exportTlCsv() {
        val vehicles = viewModel.allVehiclesList
        if (vehicles.isEmpty()) {
            requireContext().toast("No vehicles to export"); return
        }
        try {
            val file = TLExporter.exportVehiclesWithLocks(requireContext(), vehicles)
            val uri  = FileProvider.getUriForFile(
                requireContext(), "${requireContext().packageName}.provider", file
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, "Share TL Export"))
            requireContext().toast("✅ Exported ${vehicles.size} lorries")
        } catch (e: Exception) {
            requireContext().toast("Export failed: ${e.message}")
        }
    }

    private fun setupSearch() {
        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { viewModel.search(s.toString()) }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
    }

    private fun setupChips() {
        binding.chipGroup.setOnCheckedStateChangeListener { _, _ ->
            val filter = when (binding.chipGroup.checkedChipId) {
                R.id.chipNoLock   -> 0
                R.id.chipOneLock  -> 1
                R.id.chipTwoLocks -> 2
                else              -> null
            }
            viewModel.filterByLockCount(filter)
        }
    }

    private fun setupObservers() {
        viewModel.vehicles.observe(viewLifecycleOwner) { vehicles ->
            adapter.submitList(vehicles)
            binding.tvCount.text =
                "${vehicles.size} lorr${if (vehicles.size == 1) "y" else "ies"}"
            binding.tvEmpty.visibility =
                if (vehicles.isEmpty()) View.VISIBLE else View.GONE
            binding.recyclerView.visibility =
                if (vehicles.isEmpty()) View.GONE else View.VISIBLE
        }
        viewModel.lockCounts.observe(viewLifecycleOwner) { counts ->
            binding.chipAll.text      = "All (${counts.total})"
            binding.chipNoLock.text   = "No Lock (${counts.noLock})"
            binding.chipOneLock.text  = "1 Lock (${counts.oneLock})"
            binding.chipTwoLocks.text = "2 Locks (${counts.twoLocks})"
        }
        viewModel.isLoading.observe(viewLifecycleOwner) { loading ->
            binding.progressBar.visibility = if (loading) View.VISIBLE else View.GONE
            if (!loading) binding.swipeRefresh.isRefreshing = false
        }
        viewModel.message.observe(viewLifecycleOwner) { msg ->
            msg?.let { requireContext().toast(it); viewModel.clearMessage() }
        }
    }

    private fun showAddDialog() {
        val inputView = LayoutInflater.from(requireContext())
            .inflate(R.layout.dialog_add_vehicle, null)
        val etVehicle = inputView.findViewById<TextInputEditText>(R.id.etVehicleNumber)

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Add Tank Lorry")
            .setView(inputView)
            .setPositiveButton("Add") { _, _ ->
                val number = etVehicle.text.toString().trim()
                if (number.isNotEmpty()) viewModel.addVehicle(number)
                else requireContext().toast("Please enter a vehicle number")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
