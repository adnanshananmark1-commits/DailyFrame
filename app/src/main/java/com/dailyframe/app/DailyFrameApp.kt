package com.dailyframe.app

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import com.dailyframe.app.data.AppPrefs
import com.dailyframe.app.reminders.ReminderScheduler

class DailyFrameApp : Application() {
    override fun onCreate() {
        super.onCreate()
        applyThemeMode(AppPrefs(this).themeMode)
        ReminderScheduler.createNotificationChannel(this)
    }

    companion object {
        fun applyThemeMode(mode: String) {
            val nightMode = when (mode) {
                AppPrefs.THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                AppPrefs.THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
            AppCompatDelegate.setDefaultNightMode(nightMode)
        }
    }
}
