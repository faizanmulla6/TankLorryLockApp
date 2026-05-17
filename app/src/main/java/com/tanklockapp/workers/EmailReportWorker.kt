package com.tanklockapp.workers

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.tanklockapp.R
import com.tanklockapp.data.repository.FirestoreRepository
import com.tanklockapp.utils.PdfReportGenerator
import java.util.Date

class EmailReportWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        const val CHANNEL_ID   = "email_report_channel"
        const val CHANNEL_NAME = "Daily Email Report"
        const val NOTIF_ID     = 1002
    }

    override suspend fun doWork(): Result {
        return try {
            val repo    = FirestoreRepository()
            val logs    = repo.getTodayLogs()
            val summary = repo.getInventorySummary()

            // Generate PDF
            val pdfFile = PdfReportGenerator.generateDailyReport(
                context     = context,
                logs        = logs,
                summary     = summary,
                reportDate  = Date()
            )

            // Build Gmail share intent
            val pdfUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                pdfFile
            )

            val emailIntent = Intent(Intent.ACTION_SEND).apply {
                type    = "application/pdf"
                putExtra(Intent.EXTRA_EMAIL,    arrayOf(""))   // recipient — fill manually
                putExtra(Intent.EXTRA_SUBJECT,  "Tank Lock Daily Report — ${pdfFile.nameWithoutExtension}")
                putExtra(Intent.EXTRA_TEXT,
                    "Please find attached the daily lock management report.\n\n" +
                    "Total transactions today: ${logs.size}\n" +
                    "Stock — Healthy: ${summary.totalHealthy}  " +
                    "Issued: ${summary.totalIssued}  " +
                    "Faulty: ${summary.totalFaulty}"
                )
                putExtra(Intent.EXTRA_STREAM, pdfUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val chooserIntent = Intent.createChooser(emailIntent, "Send report via…")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

            val pendingIntent = PendingIntent.getActivity(
                context, 0, chooserIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            // Fire notification — user taps to open Gmail
            fireNotification(
                title         = "📧 Daily Report Ready — Tap to Send",
                body          = "Today: ${logs.size} transactions. Stock: ${summary.totalHealthy} healthy, ${summary.totalIssued} issued. Tap to email the PDF report.",
                pendingIntent = pendingIntent
            )

            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    private fun fireNotification(
        title: String, body: String, pendingIntent: PendingIntent
    ) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "Tap to email today's PDF report" }
            )
        }

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_lock_notif)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        manager.notify(NOTIF_ID, notif)
    }
}
