package com.tanklockapp.workers

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.tanklockapp.ui.dashboard.MainActivity
import com.tanklockapp.R
import com.tanklockapp.data.model.TransactionType
import com.tanklockapp.data.repository.FirestoreRepository

class DailySummaryWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        const val CHANNEL_ID   = "daily_summary_channel"
        const val CHANNEL_NAME = "Daily Summary"
        const val NOTIF_ID     = 1001
    }

    override suspend fun doWork(): Result {
        return try {
            val repo    = FirestoreRepository()
            val logs    = repo.getTodayLogs()
            val summary = repo.getInventorySummary()

            val receipts = logs.count { it.transactionType == TransactionType.NEW_RECEIPT }
            val issued   = logs.count { it.transactionType == TransactionType.ISSUE_TO_VEHICLE }
            val returned = logs.count { it.transactionType == TransactionType.RETURN_GOOD }
            val damaged  = logs.count { it.transactionType == TransactionType.DAMAGE_RECEIVE }
            val lost     = logs.count { it.transactionType == TransactionType.LOCK_LOST }
            val repair   = logs.count { it.transactionType == TransactionType.SEND_TO_REPAIR }

            val title = "📊 Tank Lock — Daily Summary"
            val body  = buildString {
                appendLine("Total transactions today: ${logs.size}")
                if (receipts > 0) appendLine("📥 Received: $receipts")
                if (issued   > 0) appendLine("🚛 Issued: $issued")
                if (returned > 0) appendLine("↩️ Returned: $returned")
                if (damaged  > 0) appendLine("❌ Damaged: $damaged")
                if (lost     > 0) appendLine("❓ Lost: $lost")
                if (repair   > 0) appendLine("🔧 Sent to Repair: $repair")
                appendLine("━━━━━━━━━━━━━━━")
                appendLine("Stock: 🟢 ${summary.totalHealthy} Healthy  🟠 ${summary.totalIssued} Issued  🔴 ${summary.totalFaulty} Faulty")
            }.trim()

            fireNotification(title, body)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    private fun fireNotification(title: String, body: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager

        // Create channel (Android 8+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Daily lock activity summary at 9 PM"
            }
            manager.createNotificationChannel(channel)
        }

        // Tap notification → open app
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_lock_notif)   // add a 24dp lock icon drawable
            .setContentTitle(title)
            .setContentText("${body.lines().first()} — tap to view")
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        manager.notify(NOTIF_ID, notification)
    }
}
