package com.tanklockapp.utils

import android.content.Context
import androidx.work.*
import com.tanklockapp.workers.DailySummaryWorker
import java.util.Calendar
import java.util.concurrent.TimeUnit

object NotificationScheduler {

    private const val WORK_TAG = "daily_summary_work"

    /**
     * Call once from Application.onCreate() or MainActivity.onCreate().
     * Schedules a daily notification at 21:00 (9 PM).
     * Uses KEEP policy — won't reschedule if already enqueued.
     */
    fun scheduleDailySummary(context: Context) {
        val delay = calculateDelayUntil(hour = 21, minute = 0)

        val request = PeriodicWorkRequestBuilder<DailySummaryWorker>(
            repeatInterval = 24,
            repeatIntervalTimeUnit = TimeUnit.HOURS
        )
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .addTag(WORK_TAG)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_TAG,
            ExistingPeriodicWorkPolicy.KEEP,   // don't reset if already scheduled
            request
        )
    }

    /**
     * Call this if the user changes the notification time in settings.
     * Cancels existing work and reschedules.
     */
    fun reschedule(context: Context) {
        WorkManager.getInstance(context).cancelAllWorkByTag(WORK_TAG)
        scheduleDailySummary(context)
    }

    /** Cancel all daily summary notifications */
    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelAllWorkByTag(WORK_TAG)
    }

    /**
     * Calculates milliseconds from now until the next occurrence of [hour]:[minute].
     * If that time has already passed today, schedules for tomorrow.
     */
    private fun calculateDelayUntil(hour: Int, minute: Int): Long {
        val now    = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        // If 9 PM already passed today, aim for tomorrow
        if (target.before(now)) {
            target.add(Calendar.DAY_OF_MONTH, 1)
        }
        return target.timeInMillis - now.timeInMillis
    }
}
