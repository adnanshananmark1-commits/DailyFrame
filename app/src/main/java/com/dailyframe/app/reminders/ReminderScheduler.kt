package com.dailyframe.app.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dailyframe.app.MainActivity
import com.dailyframe.app.R
import com.dailyframe.app.data.AppPrefs
import com.dailyframe.app.data.PhotoRepository
import com.dailyframe.app.data.Profile
import com.dailyframe.app.data.ProfileRepository
import java.util.Calendar

object ReminderScheduler {
    const val CHANNEL_ID = "daily_frame_reminders_sound"
    const val EXTRA_PROFILE_ID = "extra_profile_id"
    const val EXTRA_IS_SECOND = "extra_is_second"

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notification_channel_desc)
                enableVibration(true)
                setSound(soundUri, audioAttrs)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun requestCodeFor(profileId: String, isSecond: Boolean = false): Int {
        val base = 1000 + (profileId.hashCode() and 0x3FFF)
        return if (isSecond) base + 5000 else base
    }

    fun isInQuietHours(prefs: AppPrefs, hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Boolean {
        if (!prefs.quietHoursEnabled) return false
        val start = prefs.quietStartHour
        val end = prefs.quietEndHour
        return if (start < end) {
            hour in start until end
        } else {
            // Wraps past midnight (e.g. 23 -> 7)
            hour >= start || hour < end
        }
    }

    fun scheduleForProfile(context: Context, profile: Profile, forceNextDay: Boolean = false) {
        if (!profile.reminderEnabled) {
            cancelForProfile(context, profile.id)
            return
        }

        val prefs = AppPrefs(context)
        scheduleSingleAlarm(
            context = context,
            profileId = profile.id,
            hour = profile.reminderHour,
            minute = profile.reminderMinute,
            isSecond = false,
            forceNextDay = forceNextDay
        )

        if (prefs.secondReminderEnabled) {
            scheduleSingleAlarm(
                context = context,
                profileId = profile.id,
                hour = prefs.secondReminderHour,
                minute = 0,
                isSecond = true,
                forceNextDay = forceNextDay
            )
        } else {
            cancelSingleAlarm(context, profile.id, isSecond = true)
        }
    }

    private fun scheduleSingleAlarm(
        context: Context,
        profileId: String,
        hour: Int,
        minute: Int,
        isSecond: Boolean,
        forceNextDay: Boolean
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_PROFILE_ID, profileId)
            putExtra(EXTRA_IS_SECOND, isSecond)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCodeFor(profileId, isSecond),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (forceNextDay || timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pendingIntent)
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pendingIntent)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pendingIntent)
        }
    }

    private fun cancelSingleAlarm(context: Context, profileId: String, isSecond: Boolean) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCodeFor(profileId, isSecond),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
    }

    fun cancelForProfile(context: Context, profileId: String) {
        cancelSingleAlarm(context, profileId, isSecond = false)
        cancelSingleAlarm(context, profileId, isSecond = true)
    }

    /**
     * Immediately stops all remaining photo reminders for today once today's photo
     * is saved, and schedules cleanly for tomorrow.
     */
    fun onTodayPhotoCaptured(context: Context, profileId: String) {
        cancelForProfile(context, profileId)
        NotificationManagerCompat.from(context).cancel(requestCodeFor(profileId, false))
        NotificationManagerCompat.from(context).cancel(requestCodeFor(profileId, true))
        val profile = ProfileRepository(context).getProfiles().find { it.id == profileId } ?: return
        if (profile.reminderEnabled) {
            scheduleForProfile(context, profile, forceNextDay = true)
        }
    }

    fun rescheduleAllEnabled(context: Context) {
        val profileRepo = ProfileRepository(context)
        val photoRepo = PhotoRepository(context)
        profileRepo.getProfiles().forEach { profile ->
            if (profile.reminderEnabled) {
                val hasToday = photoRepo.hasTodayPhoto(profile.id)
                scheduleForProfile(context, profile, forceNextDay = hasToday)
            }
        }
    }

    fun showNotification(
        context: Context,
        profileId: String,
        isSecond: Boolean = false,
        isPreview: Boolean = false
    ) {
        createNotificationChannel(context)
        val prefs = AppPrefs(context)
        val photoRepo = PhotoRepository(context)

        // Never send scheduled reminder if today's photo is already taken or inside quiet hours
        if (!isPreview) {
            if (photoRepo.hasTodayPhoto(profileId)) return
            if (isInQuietHours(prefs)) return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val profileRepo = ProfileRepository(context)
        val profile = profileRepo.getProfiles().find { it.id == profileId }
            ?: profileRepo.getActiveProfile()

        val excludeId = if (isSecond) prefs.lastFirstReminderMsgId else null
        val chosen = NotificationMessages.pickMessage(
            context = context,
            tone = prefs.notificationTone,
            excludeId = excludeId,
            persistHistory = !isPreview
        )
        if (!isSecond && !isPreview) {
            prefs.lastFirstReminderMsgId = chosen.id
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_camera)
            .setContentTitle(profile.name)
            .setContentText(chosen.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(chosen.text))
            .setSound(soundUri)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(requestCodeFor(profile.id, isSecond), notification)
    }
}
