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
        val isSecond = intent?.getBooleanExtra(ReminderScheduler.EXTRA_IS_SECOND, false) ?: false

        ReminderScheduler.showNotification(context, profileId, isSecond = isSecond)
        profileRepo.getProfiles().find { it.id == profileId }?.let { profile ->
            ReminderScheduler.scheduleForProfile(
                context,
                profile,
                forceNextDay = true,
                onlySecond = isSecond
            )
        }
    }
}
