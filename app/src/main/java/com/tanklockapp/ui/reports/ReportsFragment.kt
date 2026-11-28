package com.tanklockapp.ui.reports

import android.app.DatePickerDialog
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tanklockapp.databinding.FragmentReportsBinding
import com.tanklockapp.utils.toast
import java.text.SimpleDateFormat
import java.util.*

class ReportsFragment : Fragment() {

    private var _binding: FragmentReportsBinding? = null
    private val binding get() = _binding!!
    private val viewModel: ReportsViewModel by viewModels()
    private lateinit var auditAdapter: AuditLogAdapter
    private lateinit var monthlyAdapter: MonthlySummaryAdapter

    private var currentLogs = listOf<com.tanklockapp.data.model.AuditLog>()
    private val displayFmt  = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    private val monthDisplayFmt = SimpleDateFormat("MMMM yyyy", Locale.getDefault())

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentReportsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        auditAdapter = AuditLogAdapter()
        monthlyAdapter = MonthlySummaryAdapter()

        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = auditAdapter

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
                    binding.btnGeneratePdf.text = "📄 PDF"
                    binding.recyclerView.adapter = auditAdapter
                    viewModel.loadTodayLogs()
                }

                binding.rbCustomDate.id -> {
                    hideTlSearch()
                    binding.btnGeneratePdf.text = "📄 PDF"
                    binding.recyclerView.adapter = auditAdapter
                    showDatePicker()
                }

                binding.rbRange.id -> {
                    hideTlSearch()
                    binding.btnGeneratePdf.text = "📄 Bulk PDF"
                    binding.recyclerView.adapter = auditAdapter
                    showDateRangePicker()
                }

                binding.rbAll.id -> {
                    hideTlSearch()
                    hideDateLabel()
                    binding.btnGeneratePdf.text = "📄 PDF"
                    binding.recyclerView.adapter = auditAdapter
                    viewModel.loadAllLogs()
                }

                binding.rbMonthly.id -> {
                    hideTlSearch()
                    binding.btnGeneratePdf.text = "📄 PDF"
                    binding.recyclerView.adapter = monthlyAdapter
                    showMonthPicker()
                }

                binding.rbTL.id -> {
                    hideDateLabel()
                    binding.btnGeneratePdf.text = "📄 PDF"
                    binding.recyclerView.adapter = auditAdapter
                    showTlSearch()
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
            setOnCancelListener {
                binding.rbToday.isChecked = true
            }
        }.show()
    }

    // ── Date range picker (Day-Wise Bulk Report) ──────────────────
    private fun showDateRangePicker() {
        val picker = MaterialDatePicker.Builder.dateRangePicker()
            .setTitleText("Select Date Range (1 Date / Page)")
            .build()

        picker.addOnPositiveButtonClickListener { selection ->
            val startUtc = selection.first ?: return@addOnPositiveButtonClickListener
            val endUtc = selection.second ?: startUtc

            val startDate = utcMillisToLocalDate(startUtc)
            val endDate = utcMillisToLocalDate(endUtc)

            binding.tvSelectedDate.text = "📆 ${displayFmt.format(startDate)} → ${displayFmt.format(endDate)} (1 date/page PDF)"
            binding.tvSelectedDate.visibility = View.VISIBLE
            viewModel.loadLogsForDateRange(startDate, endDate)
        }
        picker.addOnNegativeButtonClickListener {
            binding.rbToday.isChecked = true
        }
        picker.addOnCancelListener {
            binding.rbToday.isChecked = true
        }
        picker.show(parentFragmentManager, "date_range_picker")
    }

    private fun utcMillisToLocalDate(utcMillis: Long): Date {
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcMillis
        }
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
            set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.time
    }

    // ── Month picker (Single, Range, or Multi-Select) ────────────
    private fun showMonthPicker() {
        val options = arrayOf(
            "Single Month",
            "Month Range (Bulk 1 Month / Page)",
            "Select Specific Months (Bulk)"
        )
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Monthly Stock Summary")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showSingleMonthPicker()
                    1 -> showMonthRangeDialog()
                    2 -> showMultiMonthPickerDialog()
                }
            }
            .setOnCancelListener {
                binding.rbToday.isChecked = true
            }
            .show()
    }

    private fun showSingleMonthPicker() {
        val cal = Calendar.getInstance()
        DatePickerDialog(
            requireContext(),
            { _, year, month, _ ->
                val pickedCal = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, 1)
                }
                binding.tvSelectedDate.text = "📆 ${monthDisplayFmt.format(pickedCal.time)}"
                binding.tvSelectedDate.visibility = View.VISIBLE
                binding.btnGeneratePdf.text = "📄 PDF"
                viewModel.loadMonthlyStockSummary(year, month + 1)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).apply {
            setTitle("Select Month")
            setOnCancelListener {
                binding.rbToday.isChecked = true
            }
        }.show()
    }

    private fun showMonthRangeDialog() {
        val ctx = requireContext()
        val now = Calendar.getInstance()
        val currentYear = now.get(Calendar.YEAR)
        val years = ((currentYear - 3)..(currentYear + 1)).toList()
        val monthNames = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }

        val spStartMonth = Spinner(ctx).apply {
            adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, monthNames)
            setSelection((now.get(Calendar.MONTH) - 1).coerceAtLeast(0))
        }
        val spStartYear = Spinner(ctx).apply {
            adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, years)
            setSelection(years.indexOf(currentYear).coerceAtLeast(0))
        }
        val spEndMonth = Spinner(ctx).apply {
            adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, monthNames)
            setSelection(now.get(Calendar.MONTH))
        }
        val spEndYear = Spinner(ctx).apply {
            adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, years)
            setSelection(years.indexOf(currentYear).coerceAtLeast(0))
        }

        container.addView(TextView(ctx).apply { text = "From Month:" })
        container.addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(spStartMonth, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(spStartYear, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        })
        container.addView(TextView(ctx).apply {
            text = "To Month:"
            setPadding(0, 24, 0, 0)
        })
        container.addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(spEndMonth, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(spEndYear, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        })

        MaterialAlertDialogBuilder(ctx)
            .setTitle("Select Month Range")
            .setView(container)
            .setPositiveButton("Load Range") { _, _ ->
                val sYear = years[spStartYear.selectedItemPosition]
                val sMonth = spStartMonth.selectedItemPosition + 1
                val eYear = years[spEndYear.selectedItemPosition]
                val eMonth = spEndMonth.selectedItemPosition + 1

                val sIdx = sYear * 12 + (sMonth - 1)
                val eIdx = eYear * 12 + (eMonth - 1)
                val (fromIdx, toIdx) = if (sIdx <= eIdx) sIdx to eIdx else eIdx to sIdx

                val months = mutableListOf<Pair<Int, Int>>()
                for (idx in fromIdx..toIdx) {
                    if (months.size >= 36) break
                    months.add((idx / 12) to ((idx % 12) + 1))
                }

                val firstLabel = "${monthNames[months.first().second - 1]} ${months.first().first}"
                val lastLabel = "${monthNames[months.last().second - 1]} ${months.last().first}"
                binding.tvSelectedDate.text = "📆 $firstLabel → $lastLabel (${months.size} months)"
                binding.tvSelectedDate.visibility = View.VISIBLE
                binding.btnGeneratePdf.text = "📄 Bulk PDF"
                viewModel.loadBulkMonthlyStockSummaries(months)
            }
            .setNegativeButton("Cancel") { _, _ ->
                binding.rbToday.isChecked = true
            }
            .show()
    }

    private fun showMultiMonthPickerDialog() {
        val now = Calendar.getInstance()
        val choices = mutableListOf<Pair<Int, Int>>()
        val labels = mutableListOf<String>()
        val cursor = now.clone() as Calendar
        cursor.set(Calendar.DAY_OF_MONTH, 1)
        repeat(36) {
            choices.add(cursor.get(Calendar.YEAR) to (cursor.get(Calendar.MONTH) + 1))
            labels.add(monthDisplayFmt.format(cursor.time))
            cursor.add(Calendar.MONTH, -1)
        }

        val checked = BooleanArray(labels.size) { it == 0 }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Select Months (Bulk 1/Page)")
            .setMultiChoiceItems(labels.toTypedArray(), checked) { _, which, isChecked ->
                checked[which] = isChecked
            }
            .setPositiveButton("Load Selected") { _, _ ->
                val selected = choices.filterIndexed { index, _ -> checked[index] }
                    .sortedBy { (y, m) -> y * 12 + m }
                if (selected.isEmpty()) {
                    requireContext().toast("No months selected")
                    binding.rbToday.isChecked = true
                } else {
                    binding.tvSelectedDate.text = "📆 ${selected.size} month(s) selected"
                    binding.tvSelectedDate.visibility = View.VISIBLE
                    binding.btnGeneratePdf.text = if (selected.size > 1) "📄 Bulk PDF" else "📄 PDF"
                    viewModel.loadBulkMonthlyStockSummaries(selected)
                }
            }
            .setNegativeButton("Cancel") { _, _ ->
                binding.rbToday.isChecked = true
            }
            .show()
    }

    // ── Buttons ───────────────────────────────────────────────────
    private fun setupButtons() {
        binding.btnGeneratePdf.setOnClickListener {
            if (viewModel.isMonthlyMode) {
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Select PDF Orientation")
                    .setItems(arrayOf("Landscape (Recommended)", "Portrait")) { _, which ->
                        val isLandscape = which == 0
                        viewModel.generatePdf(requireContext(), isLandscape = isLandscape)
                    }
                    .show()
            } else {
                viewModel.generatePdf(requireContext())
            }
        }
        binding.btnExportCsv.setOnClickListener {
            viewModel.exportCsv(requireContext(), currentLogs)
        }
    }

    // ── Observers ─────────────────────────────────────────────────
    private fun setupObservers() {
        viewModel.logs.observe(viewLifecycleOwner) { logs ->
            if (!viewModel.isMonthlyMode) {
                currentLogs = logs
                binding.recyclerView.adapter = auditAdapter
                auditAdapter.submitList(logs)
                binding.tvLogCount.text = "${logs.size} record(s)"
                binding.tvEmpty.visibility = if (logs.isEmpty()) View.VISIBLE else View.GONE
            }
        }

        viewModel.monthlySummaries.observe(viewLifecycleOwner) { summaries ->
            if (viewModel.isMonthlyMode) {
                binding.recyclerView.adapter = monthlyAdapter
                monthlyAdapter.submitList(summaries)
                binding.tvLogCount.text = "${summaries.size} day(s)"
                binding.tvEmpty.visibility = if (summaries.isEmpty()) View.VISIBLE else View.GONE
            }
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
