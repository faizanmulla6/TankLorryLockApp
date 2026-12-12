package com.tanklockapp.ui.transactions

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tanklockapp.R
import com.tanklockapp.data.model.LockCondition
import com.tanklockapp.data.model.Vehicle
import com.tanklockapp.databinding.FragmentTransactionBinding
import com.tanklockapp.utils.LockIdUtils
import com.tanklockapp.utils.toast

class TransactionFragment : Fragment() {

    private var _binding: FragmentTransactionBinding? = null
    private val binding get() = _binding!!
    private val viewModel: TransactionViewModel by viewModels()

    private var transactionType: String = "NEW_RECEIPT"
    private val scannedLockIds = mutableListOf<String>()
    private var vehiclesMap = mapOf<String, Vehicle>()

    private val barcodeLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val multi = result.data?.getStringArrayListExtra(BarcodeScanActivity.RESULT_BARCODES)
            if (!multi.isNullOrEmpty()) {
                multi.forEach { code ->
                    handleScannedBarcode(LockIdUtils.normalizeManual(code, usePrefix = false))
                }
            } else {
                val barcode = result.data
                    ?.getStringExtra(BarcodeScanActivity.RESULT_BARCODE)
                    ?: return@registerForActivityResult
                val normalized = LockIdUtils.normalizeManual(barcode, usePrefix = false)
                handleScannedBarcode(normalized)
            }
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

        // Prefix toggle (IB00000 by default)
        applyPrefixMode(binding.cbUsePrefix.isChecked)
        binding.cbUsePrefix.setOnCheckedChangeListener { _, isChecked ->
            applyPrefixMode(isChecked)
        }

        // If user pastes full IB00000... into the field while prefix is shown, strip duplicate prefix
        binding.etManualBarcode.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                if (!binding.cbUsePrefix.isChecked || s == null) return
                val text = s.toString()
                if (text.uppercase().startsWith(LockIdUtils.COMMON_PREFIX)) {
                    val stripped = LockIdUtils.stripPrefixIfPresent(text)
                    binding.etManualBarcode.setText(stripped)
                    binding.etManualBarcode.setSelection(stripped.length)
                }
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        // Support keyboard Done/Enter to quickly add lock
        binding.etManualBarcode.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_NEXT) {
                addManualLock()
                true
            } else {
                false
            }
        }

        binding.btnScan.setOnClickListener {
            val intent = Intent(requireContext(), BarcodeScanActivity::class.java).apply {
                putExtra(BarcodeScanActivity.EXTRA_ALLOW_BATCH, true)
            }
            barcodeLauncher.launch(intent)
        }

        binding.btnManualEntry.setOnClickListener {
            addManualLock()
        }

        binding.btnClearScanned.setOnClickListener {
            scannedLockIds.clear()
            updateScannedList()
        }

        // Show vehicle dropdown on click and update slot info on selection/text change
        binding.actvVehicle.setOnClickListener {
            (binding.actvVehicle as? AutoCompleteTextView)?.showDropDown()
        }
        binding.actvVehicle.setOnItemClickListener { _, _, _, _ ->
            updateVehicleSlotInfo(binding.actvVehicle.text.toString().trim().uppercase())
        }
        binding.actvVehicle.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                updateVehicleSlotInfo(s?.toString()?.trim()?.uppercase().orEmpty())
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        binding.btnSubmit.setOnClickListener { performTransaction() }
        updateScannedList()
    }

    private fun applyPrefixMode(usePrefix: Boolean) {
        if (usePrefix) {
            binding.tilManualBarcode.prefixText = LockIdUtils.COMMON_PREFIX
            binding.tilManualBarcode.hint = "Number after IB00000"
            binding.etManualBarcode.inputType = InputType.TYPE_CLASS_NUMBER
        } else {
            binding.tilManualBarcode.prefixText = null
            binding.tilManualBarcode.hint = "Enter full lock barcode"
            binding.etManualBarcode.inputType =
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        }
    }

    private fun addManualLock() {
        val raw = binding.etManualBarcode.text.toString().trim()
        if (raw.isEmpty()) {
            requireContext().toast(
                if (binding.cbUsePrefix.isChecked) "Please enter lock number after IB00000"
                else "Please enter a barcode"
            )
            return
        }

        val fullLockId = LockIdUtils.normalizeManual(raw, binding.cbUsePrefix.isChecked)
        if (fullLockId.length < 3) {
            requireContext().toast("Lock ID is too short")
            return
        }

        handleScannedBarcode(fullLockId)
        binding.etManualBarcode.text?.clear()
    }

    private fun setupObservers() {
        viewModel.vehicles.observe(viewLifecycleOwner) { vehicles ->
            vehiclesMap = vehicles.associateBy { it.vehicleNumber.uppercase() }
            val vehicleNumbers = vehicles.map { it.vehicleNumber }
            val adapter = ArrayAdapter(
                requireContext(),
                android.R.layout.simple_dropdown_item_1line,
                vehicleNumbers
            )
            (binding.actvVehicle as? AutoCompleteTextView)?.setAdapter(adapter)
            updateVehicleSlotInfo(binding.actvVehicle.text.toString().trim().uppercase())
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
                        if (it.contains("✅")) {
                            clearForm()
                            if (transactionType == "ISSUE_TO_VEHICLE") {
                                viewModel.loadVehicles()
                            }
                        }
                    }
                    .show()
                viewModel.clearMessage()
            }
        }
    }

    private fun updateVehicleSlotInfo(vehicleNo: String) {
        val vehicle = vehiclesMap[vehicleNo]
        if (vehicle == null) {
            binding.tvVehicleSlotInfo.visibility = View.GONE
            return
        }
        binding.tvVehicleSlotInfo.visibility = View.VISIBLE
        val count = vehicle.lockCount
        val locksText = if (vehicle.assignedLocks.isEmpty()) "None"
        else vehicle.assignedLocks.joinToString(", ")

        if (count >= 2) {
            binding.tvVehicleSlotInfo.text = "⚠️ Full ($count/2 locks): $locksText"
            binding.tvVehicleSlotInfo.setTextColor(
                ContextCompat.getColor(requireContext(), R.color.status_faulty)
            )
        } else {
            binding.tvVehicleSlotInfo.text = "Assigned: $count/2 ($locksText) • ${2 - count} slot free"
            binding.tvVehicleSlotInfo.setTextColor(
                ContextCompat.getColor(requireContext(), R.color.status_healthy)
            )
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
        binding.tvScannedLabel.text = "Scanned Locks (${scannedLockIds.size}):"
        val hasItems = scannedLockIds.isNotEmpty()
        binding.btnClearScanned.visibility = if (hasItems) View.VISIBLE else View.GONE
        binding.chipGroupScanned.visibility = if (hasItems) View.VISIBLE else View.GONE
        binding.tvScannedLocks.visibility = if (hasItems) View.GONE else View.VISIBLE

        binding.chipGroupScanned.removeAllViews()
        scannedLockIds.forEach { lockId ->
            val chip = Chip(requireContext()).apply {
                text = lockId
                isCloseIconVisible = true
                setOnCloseIconClickListener {
                    scannedLockIds.remove(lockId)
                    updateScannedList()
                }
            }
            binding.chipGroupScanned.addView(chip)
        }
    }

    private fun performTransaction() {
        if (scannedLockIds.isEmpty()) {
            requireContext().toast("Please scan or add at least one lock")
            return
        }

        when (transactionType) {
            "NEW_RECEIPT" -> viewModel.newReceipt(scannedLockIds.toList())

            "ISSUE_TO_VEHICLE" -> {
                val vehicle = binding.actvVehicle.text.toString().trim().uppercase()
                if (vehicle.isEmpty()) {
                    requireContext().toast("Please select a vehicle"); return
                }
                val vObj = vehiclesMap[vehicle]
                if (vObj == null) {
                    requireContext().toast("Vehicle '$vehicle' not found in list"); return
                }
                if (!vObj.canAcceptLock) {
                    requireContext().toast("Vehicle '$vehicle' already has 2/2 locks"); return
                }
                viewModel.issueToVehicle(scannedLockIds.toList(), vehicle)
            }

            "RETURN" -> {
                val condition = selectedCondition()
                if (condition == null) {
                    requireContext().toast("Please select a lock condition"); return
                }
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
        binding.etManualBarcode.text?.clear()
        binding.actvVehicle.text?.clear()
        binding.tvVehicleSlotInfo.visibility = View.GONE
        binding.rgCondition.clearCheck()
        binding.etRemark.text?.clear()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
