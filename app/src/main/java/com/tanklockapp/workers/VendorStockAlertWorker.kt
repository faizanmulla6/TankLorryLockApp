package com.tanklockapp.workers

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.tanklockapp.R
import com.tanklockapp.data.repository.FirestoreRepository

class VendorStockAlertWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        const val CHANNEL_ID   = "vendor_alert_channel"
        const val CHANNEL_NAME = "Stock Alerts"
        const val NOTIF_ID     = 1003
    }

    override suspend fun doWork(): Result {
        return try {
            val repo = FirestoreRepository()
            val summary = repo.getInventorySummary()

            // Condition: Healthy locks < 5% of Issued locks
            // (Only alert if there are actually some issued locks, to avoid 0/0 or alerts on empty systems)
            if (summary.totalIssued > 0 && summary.totalHealthy < (summary.totalIssued * 0.05)) {
                
                val emailBody = """
                    Dear Sir,
                    
                    This is an automated alert regarding our current inventory levels.
                    
                    Our current in-stock healthy spare locks are only ${summary.totalHealthy}, which is currently less than 5% of our total issued locks (${summary.totalIssued}).
                    
                    Kindly dispatch the spare locks at the earliest convenience to ensure uninterrupted operations.
                    
                    Regards,
                    Tank Lock Management System
                """.trimIndent()

                val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("mailto:")
                    putExtra(Intent.EXTRA_SUBJECT, "Urgent: Low Stock of Healthy Spare Locks")
                    putExtra(Intent.EXTRA_TEXT, emailBody)
                }

                val chooserIntent = Intent.createChooser(emailIntent, "Send email to vendor…")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

                val pendingIntent = PendingIntent.getActivity(
                    context, 0, chooserIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                fireNotification(
                    title = "⚠️ Low Healthy Stock Alert",
                    body = "Healthy stock is critically low (${summary.totalHealthy}). Tap to email the vendor for more spare locks.",
                    pendingIntent = pendingIntent
                )
            }

            Result.success()
        } catch (e: Exception) {
            Result.failure()
        }
    }

    private fun fireNotification(
        title: String, body: String, pendingIntent: PendingIntent
    ) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "Alerts when healthy stock falls below safety levels" }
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
