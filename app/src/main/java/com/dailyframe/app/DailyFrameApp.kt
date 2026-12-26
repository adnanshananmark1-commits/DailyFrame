package com.dailyframe.app

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import com.dailyframe.app.data.AppPrefs
import com.dailyframe.app.data.ProfileRepository
import com.dailyframe.app.reminders.ReminderScheduler

class DailyFrameApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val prefs = AppPrefs(this)
        applyThemeMode(prefs.themeMode)
        ReminderScheduler.createNotificationChannel(this)

        // Enable default 8:00 PM (20:00) daily reminder once for existing/new installs
        if (!prefs.defaultReminderApplied) {
            val profileRepo = ProfileRepository(this)
            val updated = profileRepo.getProfiles().map { p ->
                if (!p.reminderEnabled) p.copy(reminderEnabled = true, reminderHour = 20, reminderMinute = 0)
                else p
            }
            profileRepo.saveProfiles(updated)
            prefs.defaultReminderApplied = true
        }

        ReminderScheduler.rescheduleAllEnabled(this)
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
