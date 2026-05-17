package com.tanklockapp

import android.app.Application
import com.tanklockapp.utils.NotificationScheduler

class TankLockApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        // Schedule daily 9 PM summary notification
        NotificationScheduler.scheduleDailySummary(this)
    }
}
