package com.tanklockapp.utils

import android.content.Context
import com.itextpdf.kernel.colors.ColorConstants
import com.itextpdf.kernel.colors.DeviceRgb
import com.itextpdf.kernel.pdf.PdfDocument
import com.itextpdf.kernel.pdf.PdfWriter
import com.itextpdf.layout.Document
import com.itextpdf.layout.borders.Border
import com.itextpdf.layout.element.*
import com.itextpdf.layout.properties.TextAlignment
import com.itextpdf.layout.properties.UnitValue
import com.tanklockapp.data.model.AuditLog
import com.tanklockapp.data.model.TransactionType
import com.tanklockapp.data.repository.InventorySummary
import java.io.File
import java.text.SimpleDateFormat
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
        reportDate: Date = Date()
    ): File {
        val dateStr   = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(reportDate)
        val dateLabel = SimpleDateFormat("dd MMMM yyyy", Locale.getDefault()).format(reportDate)
        val timeFmt   = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        val genTime   = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())

        val outputDir = File(context.getExternalFilesDir(null), "reports")
        outputDir.mkdirs()
        val file = File(outputDir, "TankLock_Report_$dateStr.pdf")

        val document = Document(PdfDocument(PdfWriter(file)))
        document.setMargins(36f, 36f, 36f, 36f)

        // ── PAGE HEADER ──────────────────────────────────────────
        document.add(
            Paragraph("TANK LORRY LOCK MANAGEMENT SYSTEM")
                .setFontSize(15f).setBold()
                .setFontColor(colorPrimary)
                .setTextAlignment(TextAlignment.CENTER)
        )
        document.add(
            Paragraph("Daily Transaction Report  —  $dateLabel")
                .setFontSize(12f).setFontColor(colorGray)
                .setTextAlignment(TextAlignment.CENTER)
        )
        document.add(Paragraph(" "))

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
        document.add(Paragraph(" "))

        // ── STOCK SNAPSHOT ───────────────────────────────────────
        document.add(sectionHeading("Current Stock Snapshot"))

        val stockTable = Table(UnitValue.createPercentArray(floatArrayOf(25f, 25f, 25f, 25f)))
            .setWidth(UnitValue.createPercentValue(100f))
        stockTable.addCell(kpiCell("🟢 Healthy\n(In Store)",   summary.totalHealthy.toString(), colorGreen))
        stockTable.addCell(kpiCell("🟠 Issued\n(On Vehicles)", summary.totalIssued.toString(),  colorAmber))
        stockTable.addCell(kpiCell("🔴 Faulty\n(In Store)",    summary.totalFaulty.toString(),  colorRed))
        stockTable.addCell(kpiCell("🟣 Under\nRepair",         summary.totalRepair.toString(),  colorPurple))
        document.add(stockTable)
        document.add(Paragraph(" "))

        // ────────────────────────────────────────────────────────
        // SECTION 1 — RECEIPT LOCKS
        // ────────────────────────────────────────────────────────
        val receiptLogs = logs.filter { it.transactionType == TransactionType.NEW_RECEIPT }
        document.add(sectionHeading("1.  Receipt Locks  (${receiptLogs.size})", colorGreen))

        if (receiptLogs.isEmpty()) {
            document.add(emptyNote("No receipts recorded for this date."))
        } else {
            val t = threeColTable("Time", "Lock ID", "Recorded By")
            receiptLogs.sortedBy { it.timestamp }.forEach { log ->
                t.addCell(dataCell(timeFmt.format(log.timestamp.toDate())))
                t.addCell(dataCell(log.lockId, bold = true))
                t.addCell(dataCell(log.userId))
            }
            document.add(t)
        }
        document.add(Paragraph(" "))

        // ────────────────────────────────────────────────────────
        // SECTION 2 — ISSUED LOCKS
        // ────────────────────────────────────────────────────────
        val issueLogs = logs.filter { it.transactionType == TransactionType.ISSUE_TO_VEHICLE }
        document.add(sectionHeading("2.  Issued Locks  (${issueLogs.size})", colorPrimary))

        if (issueLogs.isEmpty()) {
            document.add(emptyNote("No issuances recorded for this date."))
        } else {
            val t = Table(UnitValue.createPercentArray(floatArrayOf(18f, 30f, 35f, 17f)))
                .setWidth(UnitValue.createPercentValue(100f))
            t.addHeaderCell(headerCell("Time"))
            t.addHeaderCell(headerCell("Lock ID"))
            t.addHeaderCell(headerCell("Issued To (Vehicle)"))
            t.addHeaderCell(headerCell("By"))
            issueLogs.sortedBy { it.timestamp }.forEach { log ->
                t.addCell(dataCell(timeFmt.format(log.timestamp.toDate())))
                t.addCell(dataCell(log.lockId, bold = true))
                t.addCell(dataCell(log.vehicleNumber ?: log.newLocation))
                t.addCell(dataCell(log.userId))
            }
            document.add(t)
        }
        document.add(Paragraph(" "))

        // ────────────────────────────────────────────────────────
        // SECTION 3 — DAMAGE / RETURNED LOCKS
        // ────────────────────────────────────────────────────────
        val damageLogs = logs.filter {
            it.transactionType == TransactionType.DAMAGE_RECEIVE ||
            it.transactionType == TransactionType.RETURN_GOOD
        }
        document.add(sectionHeading("3.  Damage / Returned Locks  (${damageLogs.size})", colorRed))

        if (damageLogs.isEmpty()) {
            document.add(emptyNote("No damage or return transactions recorded for this date."))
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
                    TransactionType.DAMAGE_RECEIVE -> "❌  Damaged"
                    TransactionType.RETURN_GOOD    -> "✅  Good Return"
                    else -> log.transactionType.displayName
                }
                t.addCell(dataCell(timeFmt.format(log.timestamp.toDate())))
                t.addCell(dataCell(log.lockId, bold = true))
                t.addCell(dataCell(condition))
                t.addCell(dataCell(log.vehicleNumber ?: log.previousLocation.ifEmpty { "-" }))
                t.addCell(dataCell(log.userId))
            }
            document.add(t)
        }
        document.add(Paragraph(" "))

        // ────────────────────────────────────────────────────────
        // SECTION 4 — SENT TO REPAIR
        // ────────────────────────────────────────────────────────
        val repairLogs = logs.filter { it.transactionType == TransactionType.SEND_TO_REPAIR }
        document.add(sectionHeading("4.  Sent to Repair  (${repairLogs.size})", colorPurple))

        if (repairLogs.isEmpty()) {
            document.add(emptyNote("No locks sent for repair on this date."))
        } else {
            val t = threeColTable("Time", "Lock ID", "Sent By")
            repairLogs.sortedBy { it.timestamp }.forEach { log ->
                t.addCell(dataCell(timeFmt.format(log.timestamp.toDate())))
                t.addCell(dataCell(log.lockId, bold = true))
                t.addCell(dataCell(log.userId))
            }
            document.add(t)
        }

        // ── PAGE FOOTER ──────────────────────────────────────────
        document.add(Paragraph(" "))
        document.add(
            Paragraph("Total Transactions: ${logs.size}   |   Tank Lock Manager   |   $genTime")
                .setFontSize(8f).setFontColor(colorGray)
                .setTextAlignment(TextAlignment.CENTER)
        )

        // ── OFFICER SIGNATURE — bottom right ─────────────────────
        document.add(Paragraph(" "))
        document.add(Paragraph(" "))

        val signTable = Table(UnitValue.createPercentArray(floatArrayOf(50f, 50f)))
            .setWidth(UnitValue.createPercentValue(100f))
            .setBorder(Border.NO_BORDER)

        signTable.addCell(Cell().setBorder(Border.NO_BORDER))   // left spacer

        signTable.addCell(
            Cell().setBorder(Border.NO_BORDER)
                .add(
                    Paragraph("\n\n________________________________")
                        .setFontSize(10f)
                        .setTextAlignment(TextAlignment.RIGHT)
                )
                .add(
                    Paragraph("Officer Signature")
                        .setFontSize(9f).setBold()
                        .setFontColor(colorGray)
                        .setTextAlignment(TextAlignment.RIGHT)
                )
        )

        document.add(signTable)

        document.close()
        return file
    }

    // ── Builder Helpers ──────────────────────────────────────────

    private fun sectionHeading(text: String, color: DeviceRgb = colorPrimary): Paragraph =
        Paragraph(text)
            .setFontSize(12f).setBold()
            .setFontColor(color)
            .setBackgroundColor(colorLightBg)
            .setPaddingLeft(8f).setPaddingTop(5f).setPaddingBottom(5f)
            .setMarginBottom(4f)

    private fun emptyNote(text: String): Paragraph =
        Paragraph("    $text")
            .setFontSize(9f).setItalic()
            .setFontColor(colorGray)
            .setMarginBottom(4f)

    private fun headerCell(text: String): Cell =
        Cell().add(
            Paragraph(text).setBold().setFontSize(9f)
                .setFontColor(ColorConstants.WHITE)
        ).setBackgroundColor(colorPrimary).setPadding(5f)

    private fun dataCell(text: String, bold: Boolean = false): Cell {
        val p = Paragraph(text).setFontSize(9f)
        if (bold) p.setBold()
        return Cell().add(p).setPadding(5f)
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
            .add(Text("$value\n").setFontSize(20f).setBold().setFontColor(color))
            .add(Text(label).setFontSize(9f).setFontColor(colorGray))
        return Cell().add(p).setPadding(8f).setTextAlignment(TextAlignment.CENTER)
    }
}
