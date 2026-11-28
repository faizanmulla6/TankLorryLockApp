package com.tanklockapp.utils

import android.content.Context
import com.itextpdf.kernel.colors.ColorConstants
import com.itextpdf.kernel.colors.DeviceRgb
import com.itextpdf.kernel.pdf.PdfDocument
import com.itextpdf.kernel.pdf.PdfWriter
import com.itextpdf.layout.Document
import com.itextpdf.layout.borders.Border
import com.itextpdf.layout.element.*
import com.itextpdf.layout.properties.AreaBreakType
import com.itextpdf.layout.properties.TextAlignment
import com.itextpdf.layout.properties.UnitValue
import com.tanklockapp.data.model.AuditLog
import com.tanklockapp.data.model.LockStatus
import com.tanklockapp.data.model.TransactionType
import com.tanklockapp.data.model.Vehicle
import com.tanklockapp.data.repository.InventorySummary
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object PdfReportGenerator {

    // ── Colours ──────────────────────────────────────────────────
    private val colorPrimary = DeviceRgb(0x1A, 0x73, 0xE8)
    private val colorGreen   = DeviceRgb(0x2E, 0x7D, 0x32)
    private val colorRed     = DeviceRgb(0xC6, 0x28, 0x28)
    private val colorAmber   = DeviceRgb(0xF5, 0x7C, 0x00)
    private val colorPurple  = DeviceRgb(0x6A, 0x1B, 0x9A)
    private val colorGray    = DeviceRgb(0x61, 0x61, 0x61)
    private val colorLightBg = DeviceRgb(0xF0, 0xF4, 0xFF)

    fun generateDailyReport(
        context: Context,
        logs: List<AuditLog>,
        summary: InventorySummary,
        reportDate: Date? = null,
        vehicles: List<Vehicle> = emptyList()
    ): File {
        val isFullReport = reportDate == null
        val dateStr = if (isFullReport) "FullHistory" else SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(reportDate!!)
        val dateLabel = if (isFullReport) "Full Transaction History" else SimpleDateFormat("dd MMMM yyyy", Locale.getDefault()).format(reportDate!!)
        val titleText = if (isFullReport) dateLabel else "Daily Transaction Report  —  $dateLabel"
        val snapshotLabel = if (isFullReport) "Current Stock Snapshot" else "Stock Snapshot as of $dateLabel"

        val outputDir = File(context.getExternalFilesDir(null), "reports")
        outputDir.mkdirs()
        val file = File(outputDir, "TankLock_Report_$dateStr.pdf")

        val document = Document(PdfDocument(PdfWriter(file)))
        document.setMargins(20f, 30f, 20f, 30f)

        appendDailyReportSection(
            document = document,
            logs = logs,
            summary = summary,
            titleText = titleText,
            snapshotLabel = snapshotLabel,
            vehicles = vehicles
        )

        document.close()
        return file
    }

    /**
     * Generates a multi-day bulk PDF for [startDate]..[endDate] with strictly one date starting per page.
     */
    fun generateBulkDailyRangeReport(
        context: Context,
        startDate: Date,
        endDate: Date,
        allLogsUpToEnd: List<AuditLog>,
        vehicles: List<Vehicle> = emptyList()
    ): File {
        val (sDate, eDate) = if (startDate.time <= endDate.time) startDate to endDate else endDate to startDate
        val fileFmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val labelFmt = SimpleDateFormat("dd MMMM yyyy", Locale.getDefault())

        val startCal = Calendar.getInstance().apply {
            time = sDate
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0);      set(Calendar.MILLISECOND, 0)
        }
        val endCal = Calendar.getInstance().apply {
            time = eDate
            set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59);      set(Calendar.MILLISECOND, 999)
        }

        val dates = mutableListOf<Date>()
        val cursor = startCal.clone() as Calendar
        while (cursor.timeInMillis <= endCal.timeInMillis) {
            dates.add(cursor.time)
            cursor.add(Calendar.DAY_OF_MONTH, 1)
        }

        val outputDir = File(context.getExternalFilesDir(null), "reports")
        outputDir.mkdirs()
        val file = File(outputDir, "TankLock_Bulk_Report_${fileFmt.format(sDate)}_to_${fileFmt.format(eDate)}.pdf")

        val document = Document(PdfDocument(PdfWriter(file)))
        document.setMargins(20f, 30f, 20f, 30f)

        val sortedAllAsc = allLogsUpToEnd.sortedBy { it.timestamp.toDate().time }

        dates.forEachIndexed { idx, dayDate ->
            if (idx > 0) {
                document.add(AreaBreak(AreaBreakType.NEXT_PAGE))
            }

            val dayStartMs = Calendar.getInstance().apply {
                time = dayDate
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0);      set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val dayEndMs = Calendar.getInstance().apply {
                time = dayDate
                set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59);      set(Calendar.MILLISECOND, 999)
            }.timeInMillis

            val dayLogs = sortedAllAsc.filter {
                val t = it.timestamp.toDate().time
                t in dayStartMs..dayEndMs
            }

            // Compute inventory snapshot as of end of this day
            val lockStatuses = mutableMapOf<String, String>()
            sortedAllAsc.forEach { log ->
                if (log.timestamp.toDate().time <= dayEndMs && log.lockId.isNotEmpty() && log.newStatus.isNotEmpty()) {
                    lockStatuses[log.lockId] = log.newStatus
                }
            }
            val summary = InventorySummary(
                totalHealthy = lockStatuses.values.count { it == LockStatus.HEALTHY.name },
                totalIssued  = lockStatuses.values.count { it == LockStatus.ISSUED.name },
                totalFaulty  = lockStatuses.values.count { it == LockStatus.FAULTY.name },
                totalRepair  = lockStatuses.values.count { it == LockStatus.REPAIR.name },
                totalLost    = lockStatuses.values.count { it == LockStatus.LOST.name },
                totalLocks   = lockStatuses.size
            )

            val dateLabel = labelFmt.format(dayDate)
            appendDailyReportSection(
                document = document,
                logs = dayLogs,
                summary = summary,
                titleText = "Daily Transaction Report  —  $dateLabel  (Day ${idx + 1} of ${dates.size})",
                snapshotLabel = "Stock Snapshot as of $dateLabel",
                vehicles = vehicles
            )
        }

        document.close()
        return file
    }

    private fun appendDailyReportSection(
        document: Document,
        logs: List<AuditLog>,
        summary: InventorySummary,
        titleText: String,
        snapshotLabel: String,
        vehicles: List<Vehicle>
    ) {
        val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        val genTime = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())

        // ── PAGE HEADER ──────────────────────────────────────────
        document.add(
            Paragraph("TANK LORRY LOCK MANAGEMENT SYSTEM")
                .setFontSize(14f).setBold()
                .setFontColor(colorPrimary)
                .setTextAlignment(TextAlignment.CENTER)
                .setMarginBottom(0f)
        )
        document.add(
            Paragraph(titleText)
                .setFontSize(10f).setFontColor(colorGray)
                .setTextAlignment(TextAlignment.CENTER)
                .setMarginBottom(10f)
        )

        // ── EXECUTIVE SUMMARY ────────────────────────────────────
        document.add(sectionHeading("Executive Summary"))

        val receipts = logs.count { it.transactionType == TransactionType.NEW_RECEIPT }
        val issues   = logs.count { it.transactionType == TransactionType.ISSUE_TO_VEHICLE }
        val damages  = logs.count { it.transactionType == TransactionType.DAMAGE_RECEIVE }
        val returned = logs.count { it.transactionType == TransactionType.RETURN_GOOD }
        val repairs  = logs.count { it.transactionType == TransactionType.SEND_TO_REPAIR }

        val execTable = Table(UnitValue.createPercentArray(floatArrayOf(20f, 20f, 20f, 20f, 20f)))
            .setWidth(UnitValue.createPercentValue(100f))
        execTable.addCell(kpiCell("📥 Receipts",    receipts.toString(), colorGreen))
        execTable.addCell(kpiCell("🚛 Issued",      issues.toString(),   colorPrimary))
        execTable.addCell(kpiCell("↩️ Returned",    returned.toString(), colorAmber))
        execTable.addCell(kpiCell("❌ Damaged",     damages.toString(),  colorRed))
        execTable.addCell(kpiCell("🔧 Sent Repair", repairs.toString(),  colorPurple))
        document.add(execTable)
        document.add(Paragraph(" ").setFontSize(4f))

        // ── STOCK SNAPSHOT ───────────────────────────────────────
        document.add(sectionHeading(snapshotLabel))

        val stockTable = Table(UnitValue.createPercentArray(floatArrayOf(20f, 20f, 20f, 20f, 20f)))
            .setWidth(UnitValue.createPercentValue(100f))
        stockTable.addCell(kpiCell("🟢 Healthy",   summary.totalHealthy.toString(), colorGreen))
        stockTable.addCell(kpiCell("🟠 Issued",    summary.totalIssued.toString(),  colorAmber))
        stockTable.addCell(kpiCell("🔴 Faulty",    summary.totalFaulty.toString(),  colorRed))
        stockTable.addCell(kpiCell("🟣 Repair",    summary.totalRepair.toString(),  colorPurple))
        stockTable.addCell(kpiCell("❓ Lost",      summary.totalLost.toString(),    colorGray))
        document.add(stockTable)
        document.add(Paragraph(" ").setFontSize(4f))

        // ────────────────────────────────────────────────────────
        // SECTION 1 — RECEIPT LOCKS
        // ────────────────────────────────────────────────────────
        val receiptLogs = logs.filter { it.transactionType == TransactionType.NEW_RECEIPT }
        document.add(sectionHeading("1. Receipt Locks (${receiptLogs.size})", colorGreen))

        if (receiptLogs.isEmpty()) {
            document.add(emptyNote("No receipts recorded."))
        } else {
            val t = threeColTable("Time", "Lock ID", "Recorded By")
            receiptLogs.sortedBy { it.timestamp }.forEach { log ->
                t.addCell(dataCell(timeFmt.format(log.timestamp.toDate())))
                t.addCell(dataCell(log.lockId, bold = true))
                t.addCell(dataCell(log.userName))
            }
            document.add(t)
        }
        document.add(Paragraph(" ").setFontSize(2f))

        // ────────────────────────────────────────────────────────
        // SECTION 2 — ISSUED LOCKS
        // ────────────────────────────────────────────────────────
        val issueLogs = logs.filter { it.transactionType == TransactionType.ISSUE_TO_VEHICLE }
        document.add(sectionHeading("2. Issued Locks (${issueLogs.size})", colorPrimary))

        if (issueLogs.isEmpty()) {
            document.add(emptyNote("No issuances recorded."))
        } else {
            val t = Table(UnitValue.createPercentArray(floatArrayOf(15f, 20f, 20f, 30f, 15f)))
                .setWidth(UnitValue.createPercentValue(100f))
            t.addHeaderCell(headerCell("Time"))
            t.addHeaderCell(headerCell("Issued Lock"))
            t.addHeaderCell(headerCell("Tank Lorry"))
            t.addHeaderCell(headerCell("Current Both Locks"))
            t.addHeaderCell(headerCell("By"))
            issueLogs.sortedBy { it.timestamp }.forEach { log ->
                val vehicle = vehicles.find { it.vehicleNumber == log.vehicleNumber }
                val bothLocks = vehicle?.assignedLocks?.joinToString(", ") ?: "-"

                t.addCell(dataCell(timeFmt.format(log.timestamp.toDate())))
                t.addCell(dataCell(log.lockId, bold = true))
                t.addCell(dataCell(log.vehicleNumber ?: log.newLocation))
                t.addCell(dataCell(bothLocks))
                t.addCell(dataCell(log.userName))
            }
            document.add(t)
        }
        document.add(Paragraph(" ").setFontSize(2f))

        // ────────────────────────────────────────────────────────
        // SECTION 3 — DAMAGE / RETURNED LOCKS
        // ────────────────────────────────────────────────────────
        val damageLogs = logs.filter {
            it.transactionType == TransactionType.DAMAGE_RECEIVE ||
            it.transactionType == TransactionType.RETURN_GOOD
        }
        document.add(sectionHeading("3. Damage / Returned Locks (${damageLogs.size})", colorRed))

        if (damageLogs.isEmpty()) {
            document.add(emptyNote("No damage or return transactions recorded."))
        } else {
            val t = Table(UnitValue.createPercentArray(floatArrayOf(17f, 27f, 22f, 20f, 14f)))
                .setWidth(UnitValue.createPercentValue(100f))
            t.addHeaderCell(headerCell("Time"))
            t.addHeaderCell(headerCell("Lock ID"))
            t.addHeaderCell(headerCell("Condition"))
            t.addHeaderCell(headerCell("From Vehicle"))
            t.addHeaderCell(headerCell("By"))
            damageLogs.sortedBy { it.timestamp }.forEach { log ->
                val condition = when (log.transactionType) {
                    TransactionType.DAMAGE_RECEIVE -> "❌ Damaged"
                    TransactionType.RETURN_GOOD    -> "✅ Good Return"
                    else -> log.transactionType.displayName
                }
                t.addCell(dataCell(timeFmt.format(log.timestamp.toDate())))
                t.addCell(dataCell(log.lockId, bold = true))
                t.addCell(dataCell(condition))
                t.addCell(dataCell(log.vehicleNumber ?: log.previousLocation.ifEmpty { "-" }))
                t.addCell(dataCell(log.userName))
            }
            document.add(t)
        }
        document.add(Paragraph(" ").setFontSize(2f))

        // ────────────────────────────────────────────────────────
        // SECTION 4 — SENT TO REPAIR
        // ────────────────────────────────────────────────────────
        val repairLogs = logs.filter { it.transactionType == TransactionType.SEND_TO_REPAIR }
        document.add(sectionHeading("4. Sent to Repair (${repairLogs.size})", colorPurple))

        if (repairLogs.isEmpty()) {
            document.add(emptyNote("No locks sent for repair."))
        } else {
            val t = threeColTable("Time", "Lock ID", "Sent By")
            repairLogs.sortedBy { it.timestamp }.forEach { log ->
                t.addCell(dataCell(timeFmt.format(log.timestamp.toDate())))
                t.addCell(dataCell(log.lockId, bold = true))
                t.addCell(dataCell(log.userName))
            }
            document.add(t)
        }

        // ── PAGE FOOTER ──────────────────────────────────────────
        document.add(Paragraph(" ").setFontSize(4f))
        document.add(
            Paragraph("Total Transactions: ${logs.size}   |   Tank Lock Manager   |   $genTime")
                .setFontSize(7f).setFontColor(colorGray)
                .setTextAlignment(TextAlignment.CENTER)
                .setMarginBottom(0f)
        )

        // ── OFFICER SIGNATURE — bottom right ─────────────────────
        val signTable = Table(UnitValue.createPercentArray(floatArrayOf(60f, 40f)))
            .setWidth(UnitValue.createPercentValue(100f))
            .setBorder(Border.NO_BORDER)
            .setMarginTop(5f)

        signTable.addCell(Cell().setBorder(Border.NO_BORDER))

        signTable.addCell(
            Cell().setBorder(Border.NO_BORDER)
                .add(
                    Paragraph("__________________________")
                        .setFontSize(9f)
                        .setTextAlignment(TextAlignment.RIGHT)
                        .setMarginBottom(0f)
                )
                .add(
                    Paragraph("Officer Signature")
                        .setFontSize(8f).setBold()
                        .setFontColor(colorGray)
                        .setTextAlignment(TextAlignment.RIGHT)
                )
        )

        document.add(signTable)
    }

    fun generateMonthlyReport(
        context: Context,
        monthDate: Date,
        summaries: List<com.tanklockapp.data.model.DailyStockSummary>,
        isLandscape: Boolean = true
    ): File {
        val fileFmt = SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(monthDate)
        val orientTag = if (isLandscape) "landscape" else "portrait"

        val outputDir = File(context.getExternalFilesDir(null), "reports")
        outputDir.mkdirs()
        val file = File(outputDir, "TankLock_Monthly_Report_${fileFmt}_$orientTag.pdf")

        val pageSize = if (isLandscape) {
            com.itextpdf.kernel.geom.PageSize.A4.rotate()
        } else {
            com.itextpdf.kernel.geom.PageSize.A4
        }
        val pdfDoc = PdfDocument(PdfWriter(file))
        val document = Document(pdfDoc, pageSize)
        if (isLandscape) {
            document.setMargins(12f, 18f, 12f, 18f)
        } else {
            document.setMargins(16f, 20f, 16f, 20f)
        }

        appendMonthlyReportPage(document, monthDate, summaries, isLandscape)

        document.close()
        return file
    }

    /**
     * Bulk monthly report: strictly 1 month fitted on 1 single page in Portrait or Landscape.
     */
    fun generateBulkMonthlyReport(
        context: Context,
        monthBundles: List<Pair<Date, List<com.tanklockapp.data.model.DailyStockSummary>>>,
        isLandscape: Boolean = true
    ): File {
        val orientTag = if (isLandscape) "landscape" else "portrait"
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.getDefault()).format(Date())

        val outputDir = File(context.getExternalFilesDir(null), "reports")
        outputDir.mkdirs()
        val file = File(
            outputDir,
            "TankLock_Bulk_Monthly_${monthBundles.size}months_${orientTag}_$stamp.pdf"
        )

        val pageSize = if (isLandscape) {
            com.itextpdf.kernel.geom.PageSize.A4.rotate()
        } else {
            com.itextpdf.kernel.geom.PageSize.A4
        }
        val pdfDoc = PdfDocument(PdfWriter(file))
        val document = Document(pdfDoc, pageSize)
        if (isLandscape) {
            document.setMargins(12f, 18f, 12f, 18f)
        } else {
            document.setMargins(16f, 20f, 16f, 20f)
        }

        monthBundles.forEachIndexed { idx, (monthDate, summaries) ->
            if (idx > 0) {
                document.add(AreaBreak(AreaBreakType.NEXT_PAGE))
            }
            appendMonthlyReportPage(document, monthDate, summaries, isLandscape)
        }

        document.close()
        return file
    }

    private fun appendMonthlyReportPage(
        document: Document,
        monthDate: Date,
        summaries: List<com.tanklockapp.data.model.DailyStockSummary>,
        isLandscape: Boolean
    ) {
        val monthStr = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(monthDate)
        val genTime = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())

        val titleSize = if (isLandscape) 11.5f else 12.5f
        val subSize = if (isLandscape) 9f else 10f
        val kpiValSize = if (isLandscape) 10.5f else 12f
        val kpiLblSize = if (isLandscape) 6.5f else 7f
        val kpiPad = if (isLandscape) 2f else 3f
        val rowFont = if (isLandscape) 6.5f else 7.2f
        val rowPad = if (isLandscape) 1.3f else 2.2f

        document.add(
            Paragraph("TANK LORRY LOCK MANAGEMENT SYSTEM")
                .setFontSize(titleSize).setBold()
                .setFontColor(colorPrimary)
                .setTextAlignment(TextAlignment.CENTER)
                .setMarginTop(0f)
                .setMarginBottom(0f)
        )
        document.add(
            Paragraph("Monthly Date-Wise Stock Summary Report  —  $monthStr")
                .setFontSize(subSize).setBold().setFontColor(colorGray)
                .setTextAlignment(TextAlignment.CENTER)
                .setMarginTop(0f)
                .setMarginBottom(if (isLandscape) 4f else 6f)
        )

        val totalReceipts = summaries.sumOf { it.receipts }
        val totalIssues = summaries.sumOf { it.issues }
        val totalReturns = summaries.sumOf { it.returnsGood }
        val totalDamaged = summaries.sumOf { it.damagedReceive }
        val totalRepair = summaries.sumOf { it.sentToRepair }
        val totalLost = summaries.sumOf { it.lost }
        val totalOverridesNet = summaries.sumOf { it.overridesNet }
        val finalClosing = summaries.lastOrNull()?.closingStock ?: 0

        fun compactKpi(label: String, value: String, color: DeviceRgb): Cell {
            val p = Paragraph()
                .add(Text("$value\n").setFontSize(kpiValSize).setBold().setFontColor(color))
                .add(Text(label).setFontSize(kpiLblSize).setFontColor(colorGray))
                .setMultipliedLeading(1.0f)
            return Cell().add(p).setPadding(kpiPad).setTextAlignment(TextAlignment.CENTER)
        }

        val execTable = Table(UnitValue.createPercentArray(floatArrayOf(14f, 14f, 14f, 14f, 15f, 13f, 16f)))
            .setWidth(UnitValue.createPercentValue(100f))
            .setMarginBottom(if (isLandscape) 3f else 5f)
        execTable.addCell(compactKpi("Receipts", totalReceipts.toString(), colorGreen))
        execTable.addCell(compactKpi("Issued", totalIssues.toString(), colorPrimary))
        execTable.addCell(compactKpi("Returned", totalReturns.toString(), colorAmber))
        execTable.addCell(compactKpi("Damaged", totalDamaged.toString(), colorRed))
        execTable.addCell(compactKpi("Sent Repair", totalRepair.toString(), colorPurple))
        execTable.addCell(compactKpi("Lost", totalLost.toString(), colorGray))
        execTable.addCell(compactKpi("Ending Stock", finalClosing.toString(), colorGreen))
        document.add(execTable)

        val table = Table(UnitValue.createPercentArray(floatArrayOf(12f, 11f, 9f, 9f, 9f, 9f, 11f, 8f, 10f, 12f)))
            .setWidth(UnitValue.createPercentValue(100f))

        fun mHeaderCell(text: String): Cell =
            Cell().add(
                Paragraph(text).setBold().setFontSize(rowFont)
                    .setFontColor(ColorConstants.WHITE)
                    .setMultipliedLeading(1.0f)
            ).setBackgroundColor(colorPrimary).setPadding(if (isLandscape) 1.8f else 2.5f)

        fun mDataCell(text: String, bold: Boolean = false): Cell {
            val p = Paragraph(text).setFontSize(rowFont).setMultipliedLeading(1.0f)
            if (bold) p.setBold()
            return Cell().add(p).setPaddingTop(rowPad).setPaddingBottom(rowPad).setPaddingLeft(2.5f).setPaddingRight(2.5f)
        }

        table.addHeaderCell(mHeaderCell("Date"))
        table.addHeaderCell(mHeaderCell("Opening"))
        table.addHeaderCell(mHeaderCell("Receipt"))
        table.addHeaderCell(mHeaderCell("Issue"))
        table.addHeaderCell(mHeaderCell("Return"))
        table.addHeaderCell(mHeaderCell("Damaged"))
        table.addHeaderCell(mHeaderCell("Repair"))
        table.addHeaderCell(mHeaderCell("Lost"))
        table.addHeaderCell(mHeaderCell("Overrides"))
        table.addHeaderCell(mHeaderCell("Closing"))

        summaries.forEach { s ->
            val ovStr = if (s.overridesNet > 0) "+${s.overridesNet}" else s.overridesNet.toString()
            table.addCell(mDataCell(s.formattedDate, bold = true))
            table.addCell(mDataCell(s.openingStock.toString()))
            table.addCell(mDataCell(s.receipts.toString()))
            table.addCell(mDataCell(s.issues.toString()))
            table.addCell(mDataCell(s.returnsGood.toString()))
            table.addCell(mDataCell(s.damagedReceive.toString()))
            table.addCell(mDataCell(s.sentToRepair.toString()))
            table.addCell(mDataCell(s.lost.toString()))
            table.addCell(mDataCell(ovStr))
            table.addCell(mDataCell(s.closingStock.toString(), bold = true))
        }

        val totalRowCell = { text: String, bold: Boolean ->
            Cell().add(
                Paragraph(text).setFontSize(rowFont).setMultipliedLeading(1.0f).also { if (bold) it.setBold() }
            )
                .setBackgroundColor(colorLightBg)
                .setPaddingTop(rowPad + 0.5f).setPaddingBottom(rowPad + 0.5f)
                .setPaddingLeft(2.5f).setPaddingRight(2.5f)
        }
        val totalOvStr = if (totalOverridesNet > 0) "+$totalOverridesNet" else totalOverridesNet.toString()
        table.addCell(totalRowCell("TOTAL / FINAL", true))
        table.addCell(totalRowCell("-", false))
        table.addCell(totalRowCell(totalReceipts.toString(), true))
        table.addCell(totalRowCell(totalIssues.toString(), true))
        table.addCell(totalRowCell(totalReturns.toString(), true))
        table.addCell(totalRowCell(totalDamaged.toString(), true))
        table.addCell(totalRowCell(totalRepair.toString(), true))
        table.addCell(totalRowCell(totalLost.toString(), true))
        table.addCell(totalRowCell(totalOvStr, true))
        table.addCell(totalRowCell(finalClosing.toString(), true))

        document.add(table)

        val signTable = Table(UnitValue.createPercentArray(floatArrayOf(65f, 35f)))
            .setWidth(UnitValue.createPercentValue(100f))
            .setBorder(Border.NO_BORDER)
            .setMarginTop(if (isLandscape) 4f else 8f)

        signTable.addCell(
            Cell().setBorder(Border.NO_BORDER)
                .add(
                    Paragraph("Monthly Days: ${summaries.size}   |   Tank Lock Manager   |   Generated: $genTime")
                        .setFontSize(6.5f).setFontColor(colorGray)
                )
        )
        signTable.addCell(
            Cell().setBorder(Border.NO_BORDER)
                .add(
                    Paragraph("__________________________")
                        .setFontSize(8f)
                        .setTextAlignment(TextAlignment.RIGHT)
                        .setMarginBottom(0f)
                )
                .add(
                    Paragraph("Officer Signature")
                        .setFontSize(7f).setBold()
                        .setFontColor(colorGray)
                        .setTextAlignment(TextAlignment.RIGHT)
                )
        )
        document.add(signTable)
    }

    // ── Builder Helpers ──────────────────────────────────────────

    private fun sectionHeading(text: String, color: DeviceRgb = colorPrimary): Paragraph =
        Paragraph(text)
            .setFontSize(10f).setBold() // Reduced from 12f
            .setFontColor(color)
            .setBackgroundColor(colorLightBg)
            .setPaddingLeft(5f).setPaddingTop(2f).setPaddingBottom(2f) // Reduced padding
            .setMarginBottom(2f) // Reduced from 4f

    private fun emptyNote(text: String): Paragraph =
        Paragraph("    $text")
            .setFontSize(8f).setItalic() // Reduced from 9f
            .setFontColor(colorGray)
            .setMarginBottom(2f) // Reduced from 4f

    private fun headerCell(text: String): Cell =
        Cell().add(
            Paragraph(text).setBold().setFontSize(8f) // Reduced from 9f
                .setFontColor(ColorConstants.WHITE)
        ).setBackgroundColor(colorPrimary).setPadding(3f) // Reduced padding from 5f

    private fun dataCell(text: String, bold: Boolean = false): Cell {
        val p = Paragraph(text).setFontSize(8f) // Reduced from 9f
        if (bold) p.setBold()
        return Cell().add(p).setPadding(3f) // Reduced padding from 5f
    }

    private fun threeColTable(h1: String, h2: String, h3: String): Table {
        val t = Table(UnitValue.createPercentArray(floatArrayOf(20f, 50f, 30f)))
            .setWidth(UnitValue.createPercentValue(100f))
        t.addHeaderCell(headerCell(h1))
        t.addHeaderCell(headerCell(h2))
        t.addHeaderCell(headerCell(h3))
        return t
    }

    private fun kpiCell(label: String, value: String, color: DeviceRgb): Cell {
        val p = Paragraph()
            .add(Text("$value\n").setFontSize(16f).setBold().setFontColor(color)) // Reduced from 20f
            .add(Text(label).setFontSize(8f).setFontColor(colorGray)) // Reduced from 9f
        return Cell().add(p).setPadding(4f).setTextAlignment(TextAlignment.CENTER) // Reduced padding from 8f
    }
}
