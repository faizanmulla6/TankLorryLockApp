package com.tanklockapp

import android.app.Application
import com.tanklockapp.utils.NotificationScheduler
import com.tanklockapp.utils.SessionManager

class TankLockApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        SessionManager.init(this)
        // Schedule daily 9 PM summary notification
        NotificationScheduler.scheduleDailySummary(this)
    }
}
