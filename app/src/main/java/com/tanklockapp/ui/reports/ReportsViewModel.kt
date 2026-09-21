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

    private var selectedDate: Date? = null

    // ── Log loaders ───────────────────────────────────────────────

    fun loadTodayLogs() {
        selectedDate = Date()
        viewModelScope.launch {
            _isLoading.value = true
            try { _logs.value = repo.getTodayLogs() }
            catch (e: Exception) { _message.value = "Error: ${e.message}" }
            finally { _isLoading.value = false }
        }
    }

    fun loadLogsForDate(date: Date) {
        selectedDate = date
        viewModelScope.launch {
            _isLoading.value = true
            try { _logs.value = repo.getLogsForDate(date) }
            catch (e: Exception) { _message.value = "Error: ${e.message}" }
            finally { _isLoading.value = false }
        }
    }

    fun loadAllLogs() {
        selectedDate = null
        viewModelScope.launch {
            _isLoading.value = true
            try { _logs.value = repo.getAllLogs() }
            catch (e: Exception) { _message.value = "Error: ${e.message}" }
            finally { _isLoading.value = false }
        }
    }

    /**
     * TL-wise history — Firestore has no "contains" query, so we fetch ALL logs
     * then filter client-side for partial vehicle number match.
     * This correctly handles partial input like "MH26" or "CU99".
     */
    fun loadLogsForVehicle(query: String) {
        selectedDate = null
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

    fun generatePdf(context: Context) {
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

    // ── CSV Export ────────────────────────────────────────────────

    fun exportCsv(context: Context, logs: List<AuditLog>) {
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
}
