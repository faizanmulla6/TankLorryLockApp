package com.tanklockapp.ui.reports

import android.app.DatePickerDialog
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
import com.tanklockapp.databinding.FragmentReportsBinding
import com.tanklockapp.utils.toast
import java.text.SimpleDateFormat
import java.util.*

class ReportsFragment : Fragment() {

    private var _binding: FragmentReportsBinding? = null
    private val binding get() = _binding!!
    private val viewModel: ReportsViewModel by viewModels()
    private lateinit var adapter: AuditLogAdapter

    private var currentLogs = listOf<com.tanklockapp.data.model.AuditLog>()
    private val displayFmt  = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentReportsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = AuditLogAdapter()
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter

        setupFilterRadios()
        setupTlSearch()
        setupButtons()
        setupObservers()

        viewModel.loadTodayLogs()
    }

    // ── Filter radio group ────────────────────────────────────────
    private fun setupFilterRadios() {
        binding.rgFilter.setOnCheckedChangeListener { _, checkedId ->
            when (checkedId) {

                binding.rbToday.id -> {
                    hideTlSearch()
                    hideDateLabel()
                    viewModel.loadTodayLogs()
                }

                binding.rbCustomDate.id -> {
                    hideTlSearch()
                    showDatePicker()
                }

                binding.rbAll.id -> {
                    hideTlSearch()
                    hideDateLabel()
                    viewModel.loadAllLogs()
                }

                binding.rbTL.id -> {
                    hideDateLabel()
                    showTlSearch()
                    // Clear list until user types
                    binding.etVehicleSearch.text?.clear()
                }
            }
        }
    }

    // ── TL search ─────────────────────────────────────────────────
    private fun setupTlSearch() {
        binding.etVehicleSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                val query = s.toString().trim()
                if (query.length >= 3) {
                    viewModel.loadLogsForVehicle(query)
                } else if (query.isEmpty() && binding.rbTL.isChecked) {
                    // Empty search while in TL mode — clear list
                    viewModel.loadLogsForVehicle("")
                }
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
    }

    // ── Date picker ───────────────────────────────────────────────
    private fun showDatePicker() {
        val cal = Calendar.getInstance()
        DatePickerDialog(
            requireContext(),
            { _, year, month, day ->
                val picked = Calendar.getInstance().apply {
                    set(year, month, day)
                }.time
                binding.tvSelectedDate.text = "📅 ${displayFmt.format(picked)}"
                binding.tvSelectedDate.visibility = View.VISIBLE
                viewModel.loadLogsForDate(picked)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).apply {
            // If user cancels date picker, revert to Today
            setOnCancelListener {
                binding.rbToday.isChecked = true
            }
        }.show()
    }

    // ── Buttons ───────────────────────────────────────────────────
    private fun setupButtons() {
        binding.btnGeneratePdf.setOnClickListener {
            viewModel.generatePdf(requireContext())
        }
        binding.btnExportCsv.setOnClickListener {
            if (currentLogs.isEmpty()) {
                requireContext().toast("No logs to export"); return@setOnClickListener
            }
            viewModel.exportCsv(requireContext(), currentLogs)
        }
    }

    // ── Observers ─────────────────────────────────────────────────
    private fun setupObservers() {
        viewModel.logs.observe(viewLifecycleOwner) { logs ->
            currentLogs = logs
            adapter.submitList(logs)
            binding.tvLogCount.text = "${logs.size} record(s)"
            binding.tvEmpty.visibility = if (logs.isEmpty()) View.VISIBLE else View.GONE
        }

        viewModel.isLoading.observe(viewLifecycleOwner) {
            binding.progressBar.visibility = if (it) View.VISIBLE else View.GONE
        }

        viewModel.pdfFile.observe(viewLifecycleOwner) { file ->
            file?.let { openFile(it, "application/pdf"); viewModel.clearPdf() }
        }

        viewModel.shareFile.observe(viewLifecycleOwner) { file ->
            file?.let { openFile(it, "text/csv"); viewModel.clearShareFile() }
        }

        viewModel.message.observe(viewLifecycleOwner) { msg ->
            msg?.let { requireContext().toast(it); viewModel.clearMessage() }
        }
    }

    // ── Helpers ───────────────────────────────────────────────────

    private fun showTlSearch() {
        binding.tilVehicleSearch.visibility = View.VISIBLE
        binding.etVehicleSearch.requestFocus()
    }

    private fun hideTlSearch() {
        binding.tilVehicleSearch.visibility = View.GONE
        binding.etVehicleSearch.text?.clear()
    }

    private fun hideDateLabel() {
        binding.tvSelectedDate.visibility = View.GONE
    }

    private fun openFile(file: java.io.File, mimeType: String) {
        val uri = FileProvider.getUriForFile(
            requireContext(),
            "${requireContext().packageName}.provider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "Open File"))
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
