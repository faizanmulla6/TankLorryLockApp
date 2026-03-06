package com.tanklockapp.ui.transactions

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tanklockapp.R
import com.tanklockapp.data.model.LockCondition
import com.tanklockapp.databinding.FragmentTransactionBinding
import com.tanklockapp.utils.toast

class TransactionFragment : Fragment() {

    private var _binding: FragmentTransactionBinding? = null
    private val binding get() = _binding!!
    private val viewModel: TransactionViewModel by viewModels()

    private var transactionType: String = "NEW_RECEIPT"
    private val scannedLockIds = mutableListOf<String>()
    private var vehicleList = listOf<String>()

    private val barcodeLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val barcode = result.data
                ?.getStringExtra(BarcodeScanActivity.RESULT_BARCODE)
                ?: return@registerForActivityResult
            handleScannedBarcode(barcode)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTransactionBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        transactionType = arguments?.getString("transactionType") ?: "NEW_RECEIPT"
        setupUI()
        setupObservers()
        viewModel.loadVehicles()
    }

    private fun setupUI() {
        when (transactionType) {
            "NEW_RECEIPT" -> {
                binding.tvTitle.text = "New Receipt"
                binding.vehicleSection.visibility = View.GONE
                binding.returnConditionSection.visibility = View.GONE
            }
            "ISSUE_TO_VEHICLE" -> {
                binding.tvTitle.text = "Issue to Tank Lorry"
                binding.vehicleSection.visibility = View.VISIBLE
                binding.returnConditionSection.visibility = View.GONE
            }
            "RETURN" -> {
                binding.tvTitle.text = "Return / Damage Receive"
                binding.vehicleSection.visibility = View.GONE
                binding.returnConditionSection.visibility = View.VISIBLE
            }
            "SEND_TO_REPAIR" -> {
                binding.tvTitle.text = "Send to Repair"
                binding.vehicleSection.visibility = View.GONE
                binding.returnConditionSection.visibility = View.GONE
            }
        }

        binding.btnScan.setOnClickListener {
            barcodeLauncher.launch(Intent(requireContext(), BarcodeScanActivity::class.java))
        }

        binding.btnManualEntry.setOnClickListener {
            val input = binding.etManualBarcode.text.toString().trim()
            if (input.isNotEmpty()) {
                handleScannedBarcode(input)
                binding.etManualBarcode.text?.clear()
            } else {
                requireContext().toast("Please enter a barcode")
            }
        }

        binding.btnSubmit.setOnClickListener { performTransaction() }
    }

    private fun setupObservers() {
        viewModel.vehicles.observe(viewLifecycleOwner) { vehicles ->
            vehicleList = vehicles.map { it.vehicleNumber }
            val adapter = ArrayAdapter(
                requireContext(),
                android.R.layout.simple_dropdown_item_1line,
                vehicleList
            )
            (binding.actvVehicle as? AutoCompleteTextView)?.setAdapter(adapter)
        }

        viewModel.isLoading.observe(viewLifecycleOwner) {
            binding.progressBar.visibility = if (it) View.VISIBLE else View.GONE
            binding.btnSubmit.isEnabled = !it
        }

        viewModel.message.observe(viewLifecycleOwner) { msg ->
            msg?.let {
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(if (it.startsWith("✅")) "Success" else "Result")
                    .setMessage(it)
                    .setPositiveButton("OK") { _, _ ->
                        if (it.contains("✅")) clearForm()
                    }
                    .show()
                viewModel.clearMessage()
            }
        }
    }

    private fun handleScannedBarcode(barcode: String) {
        if (scannedLockIds.contains(barcode)) {
            requireContext().toast("Lock '$barcode' already in list")
            return
        }
        scannedLockIds.add(barcode)
        updateScannedList()
    }

    private fun updateScannedList() {
        binding.tvScannedLocks.text = if (scannedLockIds.isEmpty()) {
            "No locks scanned yet"
        } else {
            scannedLockIds.joinToString("\n") { "• $it" }
        }
    }

    private fun performTransaction() {
        if (scannedLockIds.isEmpty()) {
            requireContext().toast("Please scan at least one lock")
            return
        }

        when (transactionType) {
            "NEW_RECEIPT" -> viewModel.newReceipt(scannedLockIds.toList())

            "ISSUE_TO_VEHICLE" -> {
                val vehicle = binding.actvVehicle.text.toString().trim()
                if (vehicle.isEmpty()) {
                    requireContext().toast("Please select a vehicle"); return
                }
                viewModel.issueToVehicle(scannedLockIds.toList(), vehicle)
            }

            "RETURN" -> {
                val condition = selectedCondition()
                if (condition == null) {
                    requireContext().toast("Please select a lock condition"); return
                }
                // Warn before confirming Lost
                if (condition == LockCondition.LOST.name) {
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle("⚠️ Mark as Lost / Missing?")
                        .setMessage("This will mark the lock(s) as LOST. This action is logged and cannot be undone without a manual override. Proceed?")
                        .setPositiveButton("Yes, Mark Lost") { _, _ ->
                            submitReturn(condition)
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                } else {
                    submitReturn(condition)
                }
            }

            "SEND_TO_REPAIR" -> viewModel.sendToRepair(scannedLockIds.toList())
        }
    }

    private fun submitReturn(condition: String) {
        val remark = binding.etRemark.text.toString().trim()
        viewModel.returnLock(
            lockIds   = scannedLockIds.toList(),
            condition = condition,
            remark    = remark
        )
    }

    private fun selectedCondition(): String? {
        return when (binding.rgCondition.checkedRadioButtonId) {
            R.id.rbGood        -> LockCondition.GOOD.name
            R.id.rbFaulty      -> LockCondition.FAULTY.name
            R.id.rbTerminalCut -> LockCondition.TERMINAL_CUT.name
            R.id.rbRoCut       -> LockCondition.RO_CUT.name
            R.id.rbLost        -> LockCondition.LOST.name
            else               -> null
        }
    }

    private fun clearForm() {
        scannedLockIds.clear()
        updateScannedList()
        binding.actvVehicle.text?.clear()
        binding.rgCondition.clearCheck()
        binding.etRemark.text?.clear()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
