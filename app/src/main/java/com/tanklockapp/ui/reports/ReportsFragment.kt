package com.tanklockapp.ui.reports

import android.app.DatePickerDialog
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.tanklockapp.R
import com.tanklockapp.databinding.FragmentReportsBinding
import com.tanklockapp.utils.toast
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class ReportsFragment : Fragment() {

    private var _binding: FragmentReportsBinding? = null
    private val binding get() = _binding!!
    private val viewModel: ReportsViewModel by viewModels()
    private lateinit var adapter: AuditLogAdapter

    private val displayFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    private var selectedCalendar = Calendar.getInstance()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentReportsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Setup RecyclerView
        adapter = AuditLogAdapter()
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter

        setupDatePicker()
        setupFilters()
        setupObservers()

        // PDF button
        binding.btnGeneratePdf.setOnClickListener {
            viewModel.generatePdf(requireContext())
        }

        // Default: load today
        viewModel.loadTodayLogs()
        binding.btnPickDate.text = "📅  ${displayFormat.format(selectedCalendar.time)}"
        binding.tvSelectedDate.text = "Showing: ${displayFormat.format(selectedCalendar.time)}"
    }

    // ─────────────────────────────────────────────────────────────
    // Date Picker
    // ─────────────────────────────────────────────────────────────
    private fun setupDatePicker() {
        binding.btnPickDate.setOnClickListener {
            val dpd = DatePickerDialog(
                requireContext(),
                { _, year, month, day ->
                    selectedCalendar.set(year, month, day)
                    val selected = selectedCalendar.time
                    binding.btnPickDate.text = "📅  ${displayFormat.format(selected)}"
                    binding.tvSelectedDate.text = "Showing: ${displayFormat.format(selected)}"
                    // Uncheck "All" radio — force date-specific load
                    binding.rbToday.isChecked = true
                    viewModel.setSelectedDate(selected)
                },
                selectedCalendar.get(Calendar.YEAR),
                selectedCalendar.get(Calendar.MONTH),
                selectedCalendar.get(Calendar.DAY_OF_MONTH)
            )
            // Prevent future date selection
            dpd.datePicker.maxDate = System.currentTimeMillis()
            dpd.show()
        }

        binding.btnClearDate.setOnClickListener {
            selectedCalendar = Calendar.getInstance()
            binding.btnPickDate.text = "📅  Today"
            binding.tvSelectedDate.text = "Showing: Today"
            binding.rbToday.isChecked = true
            viewModel.clearDateFilter()
        }
    }

    // ─────────────────────────────────────────────────────────────
    // Filters
    // ─────────────────────────────────────────────────────────────
    private fun setupFilters() {
        // Today / All radio buttons
        binding.rgFilter.setOnCheckedChangeListener { _, checkedId ->
            when (checkedId) {
                R.id.rbToday -> viewModel.loadLogsForSelectedDate()
                R.id.rbAll   -> viewModel.loadAllLogs()
            }
        }

        // Transaction type chip filter
        binding.chipGroupType.setOnCheckedStateChangeListener { _, checkedIds ->
            val type = when {
                checkedIds.contains(R.id.chipTxReceipt) -> "NEW_RECEIPT"
                checkedIds.contains(R.id.chipTxIssue)   -> "ISSUE_TO_VEHICLE"
                checkedIds.contains(R.id.chipTxReturn)  -> "RETURN_GOOD"
                checkedIds.contains(R.id.chipTxDamage)  -> "DAMAGE_RECEIVE"
                checkedIds.contains(R.id.chipTxRepair)  -> "SEND_TO_REPAIR"
                else                                    -> "ALL"
            }
            viewModel.filterByType(type)
        }
    }

    // ─────────────────────────────────────────────────────────────
    // Observers
    // ─────────────────────────────────────────────────────────────
    private fun setupObservers() {
        viewModel.logs.observe(viewLifecycleOwner) { logs ->
            adapter.submitList(logs)
            binding.tvEmpty.visibility  = if (logs.isEmpty()) View.VISIBLE else View.GONE
            binding.recyclerView.visibility = if (logs.isEmpty()) View.GONE else View.VISIBLE
        }

        viewModel.isLoading.observe(viewLifecycleOwner) { loading ->
            binding.progressBar.visibility = if (loading) View.VISIBLE else View.GONE
            binding.btnGeneratePdf.isEnabled = !loading
        }

        viewModel.pdfFile.observe(viewLifecycleOwner) { file ->
            file?.let {
                try {
                    val uri = FileProvider.getUriForFile(
                        requireContext(),
                        "${requireContext().packageName}.provider",
                        it
                    )
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/pdf")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(intent, "Open PDF Report"))
                } catch (e: Exception) {
                    requireContext().toast("No PDF viewer installed. File saved at: ${it.absolutePath}")
                }
                viewModel.clearPdf()
            }
        }

        viewModel.message.observe(viewLifecycleOwner) { msg ->
            msg?.let {
                requireContext().toast(it)
                viewModel.clearMessage()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
