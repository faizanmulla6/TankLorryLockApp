package com.tanklockapp.utils

import android.content.Context
import androidx.work.*
import com.tanklockapp.workers.DailySummaryWorker
import com.tanklockapp.workers.EmailReportWorker
import java.util.Calendar
import java.util.concurrent.TimeUnit

object NotificationScheduler {

    private const val SUMMARY_WORK_TAG = "daily_summary_work"
    private const val EMAIL_WORK_TAG   = "daily_email_report_work"
    private const val STOCK_ALERT_TAG  = "low_stock_alert_work"

    fun scheduleDailySummary(context: Context) {
        val delay = calculateDelayUntil(hour = 21, minute = 0)

        // 1 — In-app summary notification at 9:00 PM
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            SUMMARY_WORK_TAG,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DailySummaryWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .addTag(SUMMARY_WORK_TAG)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                ).build()
        )

        // 2 — Email report notification at 9:02 PM
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            EMAIL_WORK_TAG,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<EmailReportWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(delay + TimeUnit.MINUTES.toMillis(2), TimeUnit.MILLISECONDS)
                .addTag(EMAIL_WORK_TAG)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                ).build()
        )

        // 3 — Low Stock Alert check (Every 8 hours)
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            STOCK_ALERT_TAG,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<com.tanklockapp.workers.VendorStockAlertWorker>(8, TimeUnit.HOURS)
                .addTag(STOCK_ALERT_TAG)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                ).build()
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelAllWorkByTag(SUMMARY_WORK_TAG)
        WorkManager.getInstance(context).cancelAllWorkByTag(EMAIL_WORK_TAG)
        WorkManager.getInstance(context).cancelAllWorkByTag(STOCK_ALERT_TAG)
    }

    private fun calculateDelayUntil(hour: Int, minute: Int): Long {
        val now    = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (target.before(now)) target.add(Calendar.DAY_OF_MONTH, 1)
        return target.timeInMillis - now.timeInMillis
    }
}
