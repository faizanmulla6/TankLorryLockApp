package com.tanklockapp.utils

import android.content.Context
import com.tanklockapp.data.model.AuditLog
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

object CsvExporter {

    private val stampFmt = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())
    private val fileFmt  = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.getDefault())

    fun export(context: Context, logs: List<AuditLog>): File {
        val dir = File(context.getExternalFilesDir(null), "reports")
        dir.mkdirs()
        val file = File(dir, "TankLock_Export_${fileFmt.format(Date())}.csv")

        file.bufferedWriter().use { w ->
            // BOM for Excel UTF-8 detection
            w.write("\uFEFF")
            // Header
            w.write(
                "Date/Time,Transaction Type,Lock ID," +
                "Previous Status,New Status,Previous Location,New Location," +
                "Vehicle,Condition,Remark,User\r\n"
            )
            // Rows
            logs.forEach { log ->
                w.write(
                    listOf(
                        stampFmt.format(log.timestamp.toDate()),
                        log.transactionType.displayName,
                        log.lockId,
                        log.previousStatus,
                        log.newStatus,
                        log.previousLocation,
                        log.newLocation,
                        log.vehicleNumber ?: "",
                        conditionLabel(log.returnCondition),
                        csvEscape(log.remark),
                        log.userId
                    ).joinToString(",") + "\r\n"
                )
            }
        }
        return file
    }

    private fun conditionLabel(condition: String): String = when (condition) {
        "GOOD"         -> "Good"
        "FAULTY"       -> "Faulty"
        "TERMINAL_CUT" -> "Terminal Cut"
        "RO_CUT"       -> "RO Cut"
        "LOST"         -> "Lost / Missing"
        else           -> condition
    }

    /** Wrap in quotes and escape internal quotes for CSV safety */
    private fun csvEscape(value: String): String {
        if (value.isEmpty()) return ""
        val escaped = value.replace("\"", "\"\"")
        return if (value.contains(",") || value.contains("\"") || value.contains("\n"))
            "\"$escaped\""
        else escaped
    }
}
