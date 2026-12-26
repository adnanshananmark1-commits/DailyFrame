package com.dailyframe.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dailyframe.app.data.ProfileRepository

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val profileRepo = ProfileRepository(context)
        val profileId = intent?.getStringExtra(ReminderScheduler.EXTRA_PROFILE_ID)
            ?: profileRepo.getActiveProfile().id

        ReminderScheduler.showNotification(context, profileId)
        profileRepo.getProfiles().find { it.id == profileId }?.let { profile ->
            ReminderScheduler.scheduleForProfile(context, profile)
        }
    }
}
