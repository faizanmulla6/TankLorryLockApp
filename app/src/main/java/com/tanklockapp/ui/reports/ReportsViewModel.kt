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

    fun loadTodayLogs() {
        viewModelScope.launch {
            _isLoading.value = true
            try { _logs.value = repo.getTodayLogs() }
            catch (e: Exception) { _message.value = "Error: ${e.message}" }
            finally { _isLoading.value = false }
        }
    }

    fun loadAllLogs() {
        viewModelScope.launch {
            _isLoading.value = true
            try { _logs.value = repo.getAllLogs() }
            catch (e: Exception) { _message.value = "Error: ${e.message}" }
            finally { _isLoading.value = false }
        }
    }

    fun generatePdf(context: Context) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val logs = repo.getTodayLogs()
                val summary = repo.getInventorySummary()
                val file = PdfReportGenerator.generateDailyReport(context, logs, summary)
                _pdfFile.value = file
                _message.value = "✅ Report generated: ${file.name}"
            } catch (e: Exception) {
                _message.value = "❌ PDF generation failed: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }
}
