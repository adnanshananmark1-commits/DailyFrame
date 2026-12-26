package com.dailyframe.app

import android.app.Application
import com.dailyframe.app.reminders.ReminderScheduler

class DailyFrameApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ReminderScheduler.createNotificationChannel(this)
    }
}
