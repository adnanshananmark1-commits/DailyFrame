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

    fun resolveSecondReminderTime(prefs: AppPrefs, profile: Profile, dateKey: String): Pair<Int, Int> {
        if (prefs.secondReminderCustomTime) {
            return prefs.secondReminderHour to prefs.secondReminderMinute
        }
        if (prefs.secondReminderDateKey == dateKey) {
            return prefs.secondReminderHour to prefs.secondReminderMinute
        }
        // Pick a fresh random time starting from 10:00 AM up to 19:29 (or up to 21:30 avoiding primary +/- 30 min)
        val primaryTotal = profile.reminderHour * 60 + profile.reminderMinute
        val minTotal = 10 * 60 // 10:00 AM
        val maxTotal = (21 * 60 + 30)
        var picked = kotlin.random.Random.nextInt(minTotal, maxTotal + 1)
        var tries = 0
        while (kotlin.math.abs(picked - primaryTotal) < 30 && tries < 20) {
            picked = kotlin.random.Random.nextInt(minTotal, maxTotal + 1)
            tries++
        }
        val hour = picked / 60
        val minute = picked % 60
        prefs.secondReminderHour = hour
        prefs.secondReminderMinute = minute
        prefs.secondReminderDateKey = dateKey
        return hour to minute
    }

    fun scheduleForProfile(
        context: Context,
        profile: Profile,
        forceNextDay: Boolean = false,
        onlySecond: Boolean = false
    ) {
        if (!profile.reminderEnabled) {
            cancelForProfile(context, profile.id)
            return
        }

        val prefs = AppPrefs(context)
        val photoRepo = PhotoRepository(context)
        val targetCal = Calendar.getInstance().apply {
            if (forceNextDay) add(Calendar.DAY_OF_YEAR, 1)
        }
        val targetKey = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(targetCal.time)

        if (!onlySecond) {
            scheduleSingleAlarm(
                context = context,
                profileId = profile.id,
                hour = profile.reminderHour,
                minute = profile.reminderMinute,
                isSecond = false,
                forceNextDay = forceNextDay
            )
        }

        if (prefs.secondReminderEnabled) {
            val (secHour, secMin) = resolveSecondReminderTime(prefs, profile, targetKey)
            // If we're scheduling for today and that random time already passed, leave today alone
            // (it will fire tomorrow with a new random time).
            val calCheck = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, secHour)
                set(Calendar.MINUTE, secMin)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val shouldPushNextDay = forceNextDay || calCheck.timeInMillis <= System.currentTimeMillis()
            val finalTime = if (shouldPushNextDay && !forceNextDay) {
                val tomorrowKey = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(
                    Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }.time
                )
                resolveSecondReminderTime(prefs, profile, tomorrowKey)
            } else {
                secHour to secMin
            }
            scheduleSingleAlarm(
                context = context,
                profileId = profile.id,
                hour = finalTime.first,
                minute = finalTime.second,
                isSecond = true,
                forceNextDay = shouldPushNextDay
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
