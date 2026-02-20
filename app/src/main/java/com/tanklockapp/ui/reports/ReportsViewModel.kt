package com.tanklockapp.ui.reports

import android.content.Context
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tanklockapp.data.model.AuditLog
import com.tanklockapp.data.repository.FirestoreRepository
import com.tanklockapp.utils.PdfReportGenerator
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar
import java.util.Date

class ReportsViewModel : ViewModel() {

    private val repo = FirestoreRepository()

    // Full unfiltered list from Firestore
    private var allLogs = listOf<AuditLog>()

    // Currently selected date (null = today)
    private var selectedDate: Date? = null

    // Current transaction type filter
    private var currentTypeFilter = "ALL"

    // ── LiveData ─────────────────────────────────────────────────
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

    // ── Date Selection ───────────────────────────────────────────
    fun setSelectedDate(date: Date) {
        selectedDate = date
        loadLogsForDate(date)
    }

    fun clearDateFilter() {
        selectedDate = null
        loadTodayLogs()
    }

    /** Called when radio button switches back to "Today" */
    fun loadLogsForSelectedDate() {
        val date = selectedDate ?: getTodayMidnight()
        loadLogsForDate(date)
    }

    // ── Load Logs ────────────────────────────────────────────────
    fun loadTodayLogs() {
        loadLogsForDate(getTodayMidnight())
    }

    fun loadAllLogs() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                allLogs = repo.getAllLogs()
                applyTypeFilter()
            } catch (e: Exception) {
                _message.value = "Error loading logs: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun loadLogsForDate(date: Date) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                allLogs = repo.getLogsForDate(date)
                applyTypeFilter()
            } catch (e: Exception) {
                _message.value = "Error loading logs: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    // ── Type Filter ──────────────────────────────────────────────
    fun filterByType(type: String) {
        currentTypeFilter = type
        applyTypeFilter()
    }

    private fun applyTypeFilter() {
        _logs.value = if (currentTypeFilter == "ALL") {
            allLogs
        } else {
            allLogs.filter { it.transactionType.name == currentTypeFilter }
        }
    }

    // ── PDF Generation ───────────────────────────────────────────
    fun generatePdf(context: Context) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val targetDate = selectedDate ?: getTodayMidnight()
                val logs    = repo.getLogsForDate(targetDate)
                val summary = repo.getInventorySummary()
                val file    = PdfReportGenerator.generateDailyReport(
                    context  = context,
                    logs     = logs,
                    summary  = summary,
                    reportDate = targetDate
                )
                _pdfFile.value = file
                _message.value = "✅ PDF ready — ${logs.size} transactions"
            } catch (e: Exception) {
                _message.value = "❌ PDF error: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    // ── Helpers ──────────────────────────────────────────────────
    private fun getTodayMidnight(): Date {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.time
    }
}
