package com.tanklockapp.ui.vehicles

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.tanklockapp.databinding.FragmentBulkUploadBinding
import com.tanklockapp.utils.LockIdUtils
import com.tanklockapp.utils.toast

class BulkUploadFragment : Fragment() {

    private var _binding: FragmentBulkUploadBinding? = null
    private val binding get() = _binding!!
    private val viewModel: BulkUploadViewModel by viewModels()

    enum class UploadMode { VEHICLES_WITH_LOCKS, LOCKS_RECEIPT }

    private var currentMode = UploadMode.VEHICLES_WITH_LOCKS

    // For VEHICLES_WITH_LOCKS : Triple(vehicleNo, lock1, lock2)
    // For LOCKS_RECEIPT        : Triple(lockId,   "",    ""  )
    private var parsedRows = listOf<Triple<String, String, String>>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentBulkUploadBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupModeSelector()
        setupListeners()
        setupObservers()
        updateHintForMode()
    }

    // ── Mode Selector ─────────────────────────────────────────────
    private fun setupModeSelector() {
        binding.rgMode.setOnCheckedChangeListener { _, checkedId ->
            currentMode = when (checkedId) {
                binding.rbLocksReceipt.id -> UploadMode.LOCKS_RECEIPT
                else                      -> UploadMode.VEHICLES_WITH_LOCKS
            }
            resetState()
            updateHintForMode()
        }
    }

    private fun updateHintForMode() {
        when (currentMode) {

            UploadMode.VEHICLES_WITH_LOCKS -> {
                binding.tvFormatTitle.text    = "📋  Format — Vehicle with Locks"
                binding.tvFormatLine1.text    = "VehicleNumber,Lock1Barcode,Lock2Barcode"
                binding.tvFormatExample1.text = "MH26CU9909,IB0000005994,IB0000039544"
                binding.tvFormatExample2.text = "MH13DQ6683,IB0000012523"
                binding.tvFormatNote.text     =
                    "• Lock2 column is optional\n" +
                    "• Numeric-only lock IDs (e.g. 05994) auto-prefix with IB00000\n" +
                    "• Existing vehicles will have their locks updated"
                binding.tilBulkData.hint      = "Paste vehicle,lock1,lock2 data here…"
            }

            UploadMode.LOCKS_RECEIPT -> {
                binding.tvFormatTitle.text    = "📋  Format — New Lock Receipt (Healthy / Store)"
                binding.tvFormatLine1.text    = "One lock barcode per line  OR  comma-separated"
                binding.tvFormatExample1.text = "IB0000005994  (or just 05994)"
                binding.tvFormatExample2.text = "IB0000039544,IB0000012523,19124"
                binding.tvFormatNote.text     =
                    "• Numeric-only IDs auto-prefix with IB00000\n" +
                    "• Each lock is registered as HEALTHY in Store\n" +
                    "• Locks already in the system are skipped (no duplicates)"
                binding.tilBulkData.hint      = "Paste lock barcodes here…"
            }
        }
    }

    // ── Listeners ─────────────────────────────────────────────────
    private fun setupListeners() {
        binding.etBulkData.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { resetState() }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        binding.btnValidate.setOnClickListener { validateData() }
        binding.btnUpload.setOnClickListener   { uploadData()   }
        binding.btnClear.setOnClickListener {
            binding.etBulkData.text?.clear()
            resetState()
        }
    }

    // ── Observers ─────────────────────────────────────────────────
    private fun setupObservers() {
        viewModel.status.observe(viewLifecycleOwner) { msg ->
            binding.tvStatus.text = msg
        }
        viewModel.isLoading.observe(viewLifecycleOwner) { loading ->
            binding.progressBar.visibility = if (loading) View.VISIBLE else View.GONE
            binding.btnUpload.isEnabled    = !loading
            binding.btnValidate.isEnabled  = !loading
            binding.btnClear.isEnabled     = !loading
            binding.rbVehiclesWithLocks.isEnabled = !loading
            binding.rbLocksReceipt.isEnabled      = !loading
        }
        viewModel.uploadComplete.observe(viewLifecycleOwner) { done ->
            if (done) {
                binding.etBulkData.text?.clear()
                resetState()
                viewModel.resetComplete()
            }
        }
    }

    // ── Validate ──────────────────────────────────────────────────
    private fun validateData() {
        val raw = binding.etBulkData.text.toString().trim()
        if (raw.isEmpty()) {
            requireContext().toast("Please paste data first")
            return
        }
        when (currentMode) {
            UploadMode.VEHICLES_WITH_LOCKS -> validateVehicleMode(raw)
            UploadMode.LOCKS_RECEIPT       -> validateLocksReceiptMode(raw)
        }
    }

    private fun validateVehicleMode(raw: String) {
        val rows   = mutableListOf<Triple<String, String, String>>()
        val errors = mutableListOf<String>()

        raw.split("\n").forEachIndexed { idx, line ->
            if (line.isBlank()) return@forEachIndexed
            val parts   = line.trim().split(",")
            val vehicle = parts.getOrNull(0)?.trim()?.uppercase() ?: ""
            val lock1   = LockIdUtils.normalizeDigitsOnlyToken(parts.getOrNull(1) ?: "")
            val lock2   = LockIdUtils.normalizeDigitsOnlyToken(parts.getOrNull(2) ?: "")
            when {
                vehicle.isEmpty()  -> errors.add("Row ${idx + 1}: Missing vehicle number")
                vehicle.length < 4 -> errors.add("Row ${idx + 1}: '$vehicle' looks too short")
                else               -> rows.add(Triple(vehicle, lock1, lock2))
            }
        }

        parsedRows = rows
        showPreview(rows, errors) { (v, l1, l2) ->
            val locks = listOf(l1, l2).filter { it.isNotEmpty() }
                .joinToString(", ").ifEmpty { "no locks" }
            "  • $v  →  $locks"
        }
    }

    private fun validateLocksReceiptMode(raw: String) {
        val rows   = mutableListOf<Triple<String, String, String>>()
        val errors = mutableListOf<String>()

        // Accept: one per line  OR  comma-separated  OR  mixed
        val tokens = raw.split("\n").flatMap { it.trim().split(",") }

        tokens.forEachIndexed { idx, token ->
            val lockId = LockIdUtils.normalizeDigitsOnlyToken(token)
            when {
                lockId.isEmpty()  -> { /* skip blank tokens silently */ }
                lockId.length < 4 -> errors.add("Entry ${idx + 1}: '$lockId' looks too short")
                else              -> rows.add(Triple(lockId, "", ""))
            }
        }

        parsedRows = rows
        showPreview(rows, errors) { (lockId, _, _) ->
            "  • $lockId  →  Healthy / Store"
        }
    }

    private fun showPreview(
        rows: List<Triple<String, String, String>>,
        errors: List<String>,
        mapper: (Triple<String, String, String>) -> String
    ) {
        val preview = buildString {
            appendLine("✅  Valid entries : ${rows.size}")
            if (errors.isNotEmpty()) {
                appendLine("⚠️  Errors         : ${errors.size}")
                errors.take(5).forEach { appendLine("    $it") }
                if (errors.size > 5) appendLine("    … and ${errors.size - 5} more")
            }
            appendLine()
            appendLine("Preview (first 5):")
            rows.take(5).forEach { appendLine(mapper(it)) }
        }
        binding.tvPreview.text         = preview
        binding.cardPreview.visibility = View.VISIBLE
        binding.btnUpload.visibility   = if (rows.isNotEmpty()) View.VISIBLE else View.GONE
    }

    // ── Upload ────────────────────────────────────────────────────
    private fun uploadData() {
        if (parsedRows.isEmpty()) {
            requireContext().toast("Nothing to upload — validate first")
            return
        }
        when (currentMode) {
            UploadMode.VEHICLES_WITH_LOCKS -> viewModel.uploadVehiclesWithLocks(parsedRows)
            UploadMode.LOCKS_RECEIPT       -> viewModel.uploadLocksReceipt(parsedRows)
        }
    }

    // ── Helpers ───────────────────────────────────────────────────
    private fun resetState() {
        binding.cardPreview.visibility = View.GONE
        binding.btnUpload.visibility   = View.GONE
        binding.tvStatus.text          = ""
        parsedRows                     = emptyList()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
