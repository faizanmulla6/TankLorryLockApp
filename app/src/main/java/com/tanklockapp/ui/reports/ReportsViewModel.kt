package com.tanklockapp.ui.reports

import android.content.Context
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tanklockapp.data.model.AuditLog
import com.tanklockapp.data.repository.FirestoreRepository
import com.tanklockapp.utils.CsvExporter
import com.tanklockapp.utils.PdfReportGenerator
import kotlinx.coroutines.launch
import java.io.File
import java.util.Date

class ReportsViewModel : ViewModel() {

    private val repo = FirestoreRepository()

    private val _logs = MutableLiveData<List<AuditLog>>()
    val logs: LiveData<List<AuditLog>> = _logs

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _message = MutableLiveData<String?>()
    val message: LiveData<String?> = _message
    fun clearMessage() { _message.value = null }

    private val _pdfFile = MutableLiveData<File?>()
    val pdfFile: LiveData<File?> = _pdfFile
    fun clearPdf() { _pdfFile.value = null }

    private val _shareFile = MutableLiveData<File?>()
    val shareFile: LiveData<File?> = _shareFile
    fun clearShareFile() { _shareFile.value = null }

    private val _monthlySummaries = MutableLiveData<List<com.tanklockapp.data.model.DailyStockSummary>>()
    val monthlySummaries: LiveData<List<com.tanklockapp.data.model.DailyStockSummary>> = _monthlySummaries

    var selectedDate: Date? = null
    var selectedStartDate: Date? = null
    var selectedEndDate: Date? = null
    var selectedMonthDate: Date? = null
    var monthlyBundles: List<Pair<Date, List<com.tanklockapp.data.model.DailyStockSummary>>> = emptyList()
    var isMonthlyMode: Boolean = false
    var isRangeMode: Boolean = false

    // ── Log loaders ───────────────────────────────────────────────

    fun loadTodayLogs() {
        isMonthlyMode = false
        isRangeMode = false
        selectedDate = Date()
        selectedStartDate = null
        selectedEndDate = null
        viewModelScope.launch {
            _isLoading.value = true
            try { _logs.value = repo.getTodayLogs() }
            catch (e: Exception) { _message.value = "Error: ${e.message}" }
            finally { _isLoading.value = false }
        }
    }

    fun loadLogsForDate(date: Date) {
        isMonthlyMode = false
        isRangeMode = false
        selectedDate = date
        selectedStartDate = null
        selectedEndDate = null
        viewModelScope.launch {
            _isLoading.value = true
            try { _logs.value = repo.getLogsForDate(date) }
            catch (e: Exception) { _message.value = "Error: ${e.message}" }
            finally { _isLoading.value = false }
        }
    }

    fun loadLogsForDateRange(startDate: Date, endDate: Date) {
        isMonthlyMode = false
        isRangeMode = true
        selectedDate = null
        selectedStartDate = startDate
        selectedEndDate = endDate
        viewModelScope.launch {
            _isLoading.value = true
            try { _logs.value = repo.getLogsForDateRange(startDate, endDate) }
            catch (e: Exception) { _message.value = "Error: ${e.message}" }
            finally { _isLoading.value = false }
        }
    }

    fun loadAllLogs() {
        isMonthlyMode = false
        isRangeMode = false
        selectedDate = null
        selectedStartDate = null
        selectedEndDate = null
        viewModelScope.launch {
            _isLoading.value = true
            try { _logs.value = repo.getAllLogs() }
            catch (e: Exception) { _message.value = "Error: ${e.message}" }
            finally { _isLoading.value = false }
        }
    }

    fun loadMonthlyStockSummary(year: Int, month: Int) {
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.YEAR, year)
            set(java.util.Calendar.MONTH, month - 1)
            set(java.util.Calendar.DAY_OF_MONTH, 1)
        }
        selectedMonthDate = cal.time
        isMonthlyMode = true
        isRangeMode = false
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val list = repo.getMonthlyStockSummary(year, month)
                monthlyBundles = listOf(cal.time to list)
                _monthlySummaries.value = list
            } catch (e: Exception) {
                _message.value = "Error: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun loadBulkMonthlyStockSummaries(months: List<Pair<Int, Int>>) {
        isMonthlyMode = true
        isRangeMode = false
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val bundles = mutableListOf<Pair<Date, List<com.tanklockapp.data.model.DailyStockSummary>>>()
                val combined = mutableListOf<com.tanklockapp.data.model.DailyStockSummary>()
                months.forEach { (year, month) ->
                    val cal = java.util.Calendar.getInstance().apply {
                        set(java.util.Calendar.YEAR, year)
                        set(java.util.Calendar.MONTH, month - 1)
                        set(java.util.Calendar.DAY_OF_MONTH, 1)
                    }
                    val list = repo.getMonthlyStockSummary(year, month)
                    if (list.isNotEmpty()) {
                        bundles.add(cal.time to list)
                        combined.addAll(list)
                    }
                }
                monthlyBundles = bundles
                selectedMonthDate = bundles.firstOrNull()?.first
                _monthlySummaries.value = combined
            } catch (e: Exception) {
                _message.value = "Error: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    /**
     * TL-wise history — Firestore has no "contains" query, so we fetch ALL logs
     * then filter client-side for partial vehicle number match.
     * This correctly handles partial input like "MH26" or "CU99".
     */
    fun loadLogsForVehicle(query: String) {
        isMonthlyMode = false
        isRangeMode = false
        selectedDate = null
        selectedStartDate = null
        selectedEndDate = null
        if (query.isBlank()) {
            loadTodayLogs()
            return
        }
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val allLogs = repo.getAllLogs()
                _logs.value = allLogs.filter { log ->
                    log.vehicleNumber?.contains(query.trim(), ignoreCase = true) == true ||
                    log.lockId.contains(query.trim(), ignoreCase = true) ||
                    log.newLocation.contains(query.trim(), ignoreCase = true) ||
                    log.previousLocation.contains(query.trim(), ignoreCase = true)
                }
            } catch (e: Exception) {
                _message.value = "Error: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    // ── PDF ───────────────────────────────────────────────────────

    fun generatePdf(context: Context, isLandscape: Boolean = true) {
        if (isMonthlyMode) {
            generateMonthlyPdf(context, isLandscape)
            return
        }
        if (isRangeMode && selectedStartDate != null && selectedEndDate != null) {
            generateBulkRangePdf(context, selectedStartDate!!, selectedEndDate!!)
            return
        }
        val currentLogs = _logs.value ?: emptyList()
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val dateForSummary = selectedDate ?: Date()
                val summary = if (selectedDate == null) {
                    repo.getInventorySummary()
                } else {
                    repo.getInventorySummaryAtDate(dateForSummary)
                }
                val vehicles = repo.getAllVehicles()
                val file    = PdfReportGenerator.generateDailyReport(
                    context, 
                    currentLogs, 
                    summary, 
                    dateForSummary,
                    vehicles
                )
                _pdfFile.value = file
                _message.value = "✅ Report generated: ${file.name}"
            } catch (e: Exception) {
                _message.value = "❌ PDF generation failed: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun generateBulkRangePdf(context: Context, startDate: Date, endDate: Date) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val endForQuery = if (startDate.time <= endDate.time) endDate else startDate
                val allLogsUpToEnd = repo.getAllLogsUpToDate(endForQuery)
                val vehicles = repo.getAllVehicles()
                val file = PdfReportGenerator.generateBulkDailyRangeReport(
                    context = context,
                    startDate = startDate,
                    endDate = endDate,
                    allLogsUpToEnd = allLogsUpToEnd,
                    vehicles = vehicles
                )
                _pdfFile.value = file
                _message.value = "✅ Bulk Day-Wise PDF generated: ${file.name}"
            } catch (e: Exception) {
                _message.value = "❌ Bulk PDF failed: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun generateMonthlyPdf(context: Context, isLandscape: Boolean) {
        val bundles = monthlyBundles
        val summaries = _monthlySummaries.value ?: emptyList()
        val mDate = selectedMonthDate ?: Date()
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val file = if (bundles.size > 1) {
                    PdfReportGenerator.generateBulkMonthlyReport(context, bundles, isLandscape)
                } else {
                    PdfReportGenerator.generateMonthlyReport(context, mDate, summaries, isLandscape)
                }
                _pdfFile.value = file
                _message.value = "✅ Monthly Report generated: ${file.name}"
            } catch (e: Exception) {
                _message.value = "❌ Monthly PDF failed: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    // ── CSV Export ────────────────────────────────────────────────

    fun exportCsv(context: Context, logs: List<AuditLog>) {
        if (isMonthlyMode) {
            exportMonthlyCsv(context)
            return
        }
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val file = CsvExporter.export(context, logs)
                _shareFile.value = file
                _message.value = "✅ CSV exported: ${file.name}"
            } catch (e: Exception) {
                _message.value = "❌ CSV export failed: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun exportMonthlyCsv(context: Context) {
        val bundles = monthlyBundles
        val summaries = _monthlySummaries.value ?: emptyList()
        val mDate = selectedMonthDate ?: Date()
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val file = if (bundles.size > 1) {
                    CsvExporter.exportBulkMonthlySummary(context, bundles)
                } else {
                    CsvExporter.exportMonthlySummary(context, mDate, summaries)
                }
                _shareFile.value = file
                _message.value = "✅ Monthly CSV exported: ${file.name}"
            } catch (e: Exception) {
                _message.value = "❌ Monthly CSV failed: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }
}
