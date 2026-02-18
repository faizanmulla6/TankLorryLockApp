package com.tanklockapp.utils

import android.content.Context
import com.itextpdf.kernel.colors.ColorConstants
import com.itextpdf.kernel.colors.DeviceRgb
import com.itextpdf.kernel.font.PdfFontFactory
import com.itextpdf.kernel.pdf.PdfDocument
import com.itextpdf.kernel.pdf.PdfWriter
import com.itextpdf.layout.Document
import com.itextpdf.layout.element.*
import com.itextpdf.layout.properties.TextAlignment
import com.itextpdf.layout.properties.UnitValue
import com.tanklockapp.data.model.AuditLog
import com.tanklockapp.data.model.TransactionType
import com.tanklockapp.data.repository.InventorySummary
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

object PdfReportGenerator {

    fun generateDailyReport(
        context: Context,
        logs: List<AuditLog>,
        summary: InventorySummary
    ): File {
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val outputDir = File(context.getExternalFilesDir(null), "reports")
        outputDir.mkdirs()
        val file = File(outputDir, "TankLock_Report_$dateStr.pdf")

        val pdfWriter = PdfWriter(file)
        val pdfDoc = PdfDocument(pdfWriter)
        val document = Document(pdfDoc)

        val primaryColor = DeviceRgb(0x1A, 0x73, 0xE8)
        val greenColor = DeviceRgb(0x2E, 0x7D, 0x32)
        val redColor = DeviceRgb(0xC6, 0x28, 0x28)
        val amberColor = DeviceRgb(0xF5, 0x7C, 0x00)

        // Title
        document.add(
            Paragraph("Tank Lorry Lock Management System")
                .setFontSize(20f)
                .setBold()
                .setFontColor(primaryColor)
                .setTextAlignment(TextAlignment.CENTER)
        )
        document.add(
            Paragraph("Daily Activity Report — $dateStr")
                .setFontSize(13f)
                .setFontColor(ColorConstants.GRAY)
                .setTextAlignment(TextAlignment.CENTER)
        )
        document.add(Paragraph("\n"))

        // Executive Summary
        document.add(
            Paragraph("Executive Summary")
                .setFontSize(14f)
                .setBold()
                .setFontColor(primaryColor)
        )

        val todayLogs = logs
        val receipts = todayLogs.count { it.transactionType == TransactionType.NEW_RECEIPT }
        val issues = todayLogs.count { it.transactionType == TransactionType.ISSUE_TO_VEHICLE }
        val repairs = todayLogs.count { it.transactionType == TransactionType.SEND_TO_REPAIR }
        val damages = todayLogs.count { it.transactionType == TransactionType.DAMAGE_RECEIVE }

        val summaryTable = Table(UnitValue.createPercentArray(floatArrayOf(50f, 50f)))
            .setWidth(UnitValue.createPercentValue(100f))

        summaryTable.addCell(createSummaryCell("Total Receipts Today", receipts.toString(), greenColor))
        summaryTable.addCell(createSummaryCell("Total Issues Today", issues.toString(), primaryColor))
        summaryTable.addCell(createSummaryCell("Repairs Sent Today", repairs.toString(), amberColor))
        summaryTable.addCell(createSummaryCell("Damage Received Today", damages.toString(), redColor))
        document.add(summaryTable)

        document.add(Paragraph("\n"))

        // Stock Snapshot
        document.add(
            Paragraph("Stock Snapshot")
                .setFontSize(14f)
                .setBold()
                .setFontColor(primaryColor)
        )

        val stockTable = Table(UnitValue.createPercentArray(floatArrayOf(25f, 25f, 25f, 25f)))
            .setWidth(UnitValue.createPercentValue(100f))

        stockTable.addHeaderCell(createHeaderCell("Healthy (Store)"))
        stockTable.addHeaderCell(createHeaderCell("Issued (Vehicles)"))
        stockTable.addHeaderCell(createHeaderCell("Faulty (Store)"))
        stockTable.addHeaderCell(createHeaderCell("Under Repair"))

        stockTable.addCell(createStockCell(summary.totalHealthy.toString(), greenColor))
        stockTable.addCell(createStockCell(summary.totalIssued.toString(), amberColor))
        stockTable.addCell(createStockCell(summary.totalFaulty.toString(), redColor))
        stockTable.addCell(createStockCell(summary.totalRepair.toString(), ColorConstants.GRAY as DeviceRgb? ?: DeviceRgb(0x61, 0x61, 0x61)))

        document.add(stockTable)
        document.add(Paragraph("\n"))

        // Detailed Logs
        document.add(
            Paragraph("Transaction Details")
                .setFontSize(14f)
                .setBold()
                .setFontColor(primaryColor)
        )

        val logTable = Table(UnitValue.createPercentArray(floatArrayOf(20f, 15f, 20f, 15f, 15f, 15f)))
            .setWidth(UnitValue.createPercentValue(100f))

        logTable.addHeaderCell(createHeaderCell("Time"))
        logTable.addHeaderCell(createHeaderCell("Lock ID"))
        logTable.addHeaderCell(createHeaderCell("Transaction"))
        logTable.addHeaderCell(createHeaderCell("Prev Status"))
        logTable.addHeaderCell(createHeaderCell("New Status"))
        logTable.addHeaderCell(createHeaderCell("Vehicle"))

        val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        todayLogs.sortedBy { it.timestamp }.forEach { log ->
            logTable.addCell(Cell().add(Paragraph(timeFormat.format(log.timestamp.toDate())).setFontSize(8f)))
            logTable.addCell(Cell().add(Paragraph(log.lockId).setFontSize(8f)))
            logTable.addCell(Cell().add(Paragraph(log.transactionType.displayName).setFontSize(8f)))
            logTable.addCell(Cell().add(Paragraph(log.previousStatus).setFontSize(8f)))
            logTable.addCell(Cell().add(Paragraph(log.newStatus).setFontSize(8f)))
            logTable.addCell(Cell().add(Paragraph(log.vehicleNumber ?: "-").setFontSize(8f)))
        }

        document.add(logTable)

        // Footer
        document.add(Paragraph("\n"))
        document.add(
            Paragraph("Generated: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())}")
                .setFontSize(9f)
                .setFontColor(ColorConstants.GRAY)
                .setTextAlignment(TextAlignment.RIGHT)
        )

        document.close()
        return file
    }

    private fun createHeaderCell(text: String): Cell {
        return Cell().add(
            Paragraph(text)
                .setBold()
                .setFontSize(9f)
                .setFontColor(ColorConstants.WHITE)
        ).setBackgroundColor(DeviceRgb(0x1A, 0x73, 0xE8))
    }

    private fun createSummaryCell(label: String, value: String, color: DeviceRgb): Cell {
        val p = Paragraph()
            .add(Text("$value\n").setFontSize(24f).setBold().setFontColor(color))
            .add(Text(label).setFontSize(10f))
        return Cell().add(p).setPadding(12f)
    }

    private fun createStockCell(value: String, color: DeviceRgb): Cell {
        return Cell().add(
            Paragraph(value)
                .setFontSize(20f)
                .setBold()
                .setFontColor(color)
                .setTextAlignment(TextAlignment.CENTER)
        ).setPadding(10f)
    }
}
