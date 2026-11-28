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

    fun exportMonthlySummary(
        context: Context,
        monthDate: Date,
        summaries: List<com.tanklockapp.data.model.DailyStockSummary>
    ): File {
        val monthFmt = SimpleDateFormat("yyyy-MM", Locale.getDefault())
        val dir = File(context.getExternalFilesDir(null), "reports")
        dir.mkdirs()
        val file = File(dir, "TankLock_Monthly_Stock_Summary_${monthFmt.format(monthDate)}.csv")

        file.bufferedWriter().use { w ->
            w.write("\uFEFF")
            w.write("Date,Opening Stock,Receipt,Lock Issue,Lock Return,Damaged Receive,Lock Sent for Repair,Lock Lost,Overrides (Net Healthy),Closing Stock\r\n")

            summaries.forEach { s ->
                w.write(
                    listOf(
                        s.formattedDate,
                        s.openingStock,
                        s.receipts,
                        s.issues,
                        s.returnsGood,
                        s.damagedReceive,
                        s.sentToRepair,
                        s.lost,
                        s.overridesNet,
                        s.closingStock
                    ).joinToString(",") + "\r\n"
                )
            }

            val totalReceipts = summaries.sumOf { it.receipts }
            val totalIssues = summaries.sumOf { it.issues }
            val totalReturns = summaries.sumOf { it.returnsGood }
            val totalDamaged = summaries.sumOf { it.damagedReceive }
            val totalRepair = summaries.sumOf { it.sentToRepair }
            val totalLost = summaries.sumOf { it.lost }
            val totalOverridesNet = summaries.sumOf { it.overridesNet }
            val finalClosing = summaries.lastOrNull()?.closingStock ?: 0

            w.write(
                listOf(
                    "TOTAL / FINAL",
                    "-",
                    totalReceipts,
                    totalIssues,
                    totalReturns,
                    totalDamaged,
                    totalRepair,
                    totalLost,
                    totalOverridesNet,
                    finalClosing
                ).joinToString(",") + "\r\n"
            )
        }
        return file
    }

    fun exportBulkMonthlySummary(
        context: Context,
        monthBundles: List<Pair<Date, List<com.tanklockapp.data.model.DailyStockSummary>>>
    ): File {
        val monthLabelFmt = SimpleDateFormat("MMM yyyy", Locale.getDefault())
        val dir = File(context.getExternalFilesDir(null), "reports")
        dir.mkdirs()
        val file = File(dir, "TankLock_Bulk_Monthly_Stock_Summary_${fileFmt.format(Date())}.csv")

        file.bufferedWriter().use { w ->
            w.write("\uFEFF")
            w.write("Month,Date,Opening Stock,Receipt,Lock Issue,Lock Return,Damaged Receive,Lock Sent for Repair,Lock Lost,Overrides (Net Healthy),Closing Stock\r\n")

            monthBundles.forEach { (monthDate, summaries) ->
                val monthLabel = monthLabelFmt.format(monthDate)
                summaries.forEach { s ->
                    w.write(
                        listOf(
                            monthLabel,
                            s.formattedDate,
                            s.openingStock,
                            s.receipts,
                            s.issues,
                            s.returnsGood,
                            s.damagedReceive,
                            s.sentToRepair,
                            s.lost,
                            s.overridesNet,
                            s.closingStock
                        ).joinToString(",") + "\r\n"
                    )
                }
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
