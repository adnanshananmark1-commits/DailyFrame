package com.dailyframe.app.data

import android.content.Context

class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var ghostEnabled: Boolean
        get() = prefs.getBoolean(KEY_GHOST_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_GHOST_ENABLED, value).apply()

    var ghostOpacity: Int
        get() = prefs.getInt(KEY_GHOST_OPACITY, 35).coerceIn(5, 85)
        set(value) = prefs.edit().putInt(KEY_GHOST_OPACITY, value.coerceIn(5, 85)).apply()

    var faceGuideEnabled: Boolean
        get() = prefs.getBoolean(KEY_FACE_GUIDE, true)
        set(value) = prefs.edit().putBoolean(KEY_FACE_GUIDE, value).apply()

    // Photo aspect ratio: "3:4" (default), "9:16", "1:1"
    var aspectRatio: String
        get() = prefs.getString(KEY_ASPECT_RATIO, RATIO_3_4) ?: RATIO_3_4
        set(value) = prefs.edit().putString(KEY_ASPECT_RATIO, value).apply()

    // Max photo dimension: 800 (Compact), 1280 (HD default), 1920 (Full HD)
    var photoMaxDimension: Int
        get() = prefs.getInt(KEY_PHOTO_RES, RES_HD)
        set(value) = prefs.edit().putInt(KEY_PHOTO_RES, value).apply()

    var activeProfileId: String
        get() = prefs.getString(KEY_ACTIVE_PROFILE, DEFAULT_PROFILE_ID) ?: DEFAULT_PROFILE_ID
        set(value) = prefs.edit().putString(KEY_ACTIVE_PROFILE, value).apply()

    var profilesJson: String?
        get() = prefs.getString(KEY_PROFILES_JSON, null)
        set(value) = prefs.edit().putString(KEY_PROFILES_JSON, value).apply()

    // Timelapse frame delay in milliseconds (50ms = 20fps, 100ms = 10fps, 200ms = 5fps, 500ms = 2fps)
    var timelapseDelayMs: Int
        get() = prefs.getInt(KEY_TIMELAPSE_DELAY_MS, 200).coerceIn(50, 1000)
        set(value) = prefs.edit().putInt(KEY_TIMELAPSE_DELAY_MS, value.coerceIn(50, 1000)).apply()

    var crossfadeEnabled: Boolean
        get() = prefs.getBoolean(KEY_CROSSFADE, true)
        set(value) = prefs.edit().putBoolean(KEY_CROSSFADE, value).apply()

    var sortNewestFirst: Boolean
        get() = prefs.getBoolean(KEY_SORT_NEWEST, true)
        set(value) = prefs.edit().putBoolean(KEY_SORT_NEWEST, value).apply()

    var demoSeeded: Boolean
        get() = prefs.getBoolean(KEY_DEMO_SEEDED, false)
        set(value) = prefs.edit().putBoolean(KEY_DEMO_SEEDED, value).apply()

    var onboardingShown: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING_SHOWN, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDING_SHOWN, value).apply()

    var demoPhotoKeys: Set<String>
        get() = prefs.getStringSet(KEY_DEMO_PHOTO_KEYS, emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet(KEY_DEMO_PHOTO_KEYS, value).apply()

    // Theme mode: "system" (default), "light", "dark"
    var themeMode: String
        get() = prefs.getString(KEY_THEME_MODE, THEME_SYSTEM) ?: THEME_SYSTEM
        set(value) = prefs.edit().putString(KEY_THEME_MODE, value).apply()

    var defaultReminderApplied: Boolean
        get() = prefs.getBoolean(KEY_DEFAULT_REMINDER_APPLIED, false)
        set(value) = prefs.edit().putBoolean(KEY_DEFAULT_REMINDER_APPLIED, value).apply()

    // Smart notification settings
    var notificationTone: String
        get() = prefs.getString(KEY_NOTIF_TONE, "friendly") ?: "friendly"
        set(value) = prefs.edit().putString(KEY_NOTIF_TONE, value).apply()

    var secondReminderEnabled: Boolean
        get() = prefs.getBoolean(KEY_SECOND_REMINDER, true)
        set(value) = prefs.edit().putBoolean(KEY_SECOND_REMINDER, value).apply()

    var secondReminderHour: Int
        get() = prefs.getInt(KEY_SECOND_REMINDER_HOUR, 14).coerceIn(0, 23)
        set(value) = prefs.edit().putInt(KEY_SECOND_REMINDER_HOUR, value.coerceIn(0, 23)).apply()

    var secondReminderMinute: Int
        get() = prefs.getInt(KEY_SECOND_REMINDER_MINUTE, 0).coerceIn(0, 59)
        set(value) = prefs.edit().putInt(KEY_SECOND_REMINDER_MINUTE, value.coerceIn(0, 59)).apply()

    var secondReminderDateKey: String?
        get() = prefs.getString(KEY_SECOND_REMINDER_DATE, null)
        set(value) = prefs.edit().putString(KEY_SECOND_REMINDER_DATE, value).apply()

    var secondReminderCustomTime: Boolean
        get() = prefs.getBoolean(KEY_SECOND_REMINDER_CUSTOM, false)
        set(value) = prefs.edit().putBoolean(KEY_SECOND_REMINDER_CUSTOM, value).apply()

    var quietHoursEnabled: Boolean
        get() = prefs.getBoolean(KEY_QUIET_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_QUIET_ENABLED, value).apply()

    var quietStartHour: Int
        get() = prefs.getInt(KEY_QUIET_START, 23).coerceIn(0, 23)
        set(value) = prefs.edit().putInt(KEY_QUIET_START, value.coerceIn(0, 23)).apply()

    var quietEndHour: Int
        get() = prefs.getInt(KEY_QUIET_END, 7).coerceIn(0, 23)
        set(value) = prefs.edit().putInt(KEY_QUIET_END, value.coerceIn(0, 23)).apply()

    var lastFirstReminderMsgId: String?
        get() = prefs.getString(KEY_LAST_FIRST_MSG_ID, null)
        set(value) = prefs.edit().putString(KEY_LAST_FIRST_MSG_ID, value).apply()

    companion object {
        private const val PREFS_NAME = "dailyframe_prefs"
        const val DEFAULT_PROFILE_ID = "default"
        const val RATIO_3_4 = "3:4"
        const val RATIO_9_16 = "9:16"
        const val RATIO_1_1 = "1:1"
        const val RES_COMPACT = 800
        const val RES_HD = 1280
        const val RES_FHD = 1920

        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"

        private const val KEY_GHOST_ENABLED = "ghost_enabled"
        private const val KEY_GHOST_OPACITY = "ghost_opacity"
        private const val KEY_FACE_GUIDE = "face_guide_enabled"
        private const val KEY_ASPECT_RATIO = "aspect_ratio"
        private const val KEY_PHOTO_RES = "photo_max_dimension"
        private const val KEY_ACTIVE_PROFILE = "active_profile_id"
        private const val KEY_PROFILES_JSON = "profiles_json"
        private const val KEY_TIMELAPSE_DELAY_MS = "timelapse_delay_ms"
        private const val KEY_CROSSFADE = "crossfade_enabled"
        private const val KEY_SORT_NEWEST = "sort_newest_first"
        private const val KEY_DEMO_SEEDED = "demo_seeded"
        private const val KEY_ONBOARDING_SHOWN = "onboarding_shown"
        private const val KEY_DEMO_PHOTO_KEYS = "demo_photo_keys"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DEFAULT_REMINDER_APPLIED = "default_reminder_20h_applied"
        private const val KEY_NOTIF_TONE = "notif_tone"
        private const val KEY_SECOND_REMINDER = "second_reminder_enabled"
        private const val KEY_SECOND_REMINDER_HOUR = "second_reminder_hour"
        private const val KEY_SECOND_REMINDER_MINUTE = "second_reminder_minute"
        private const val KEY_SECOND_REMINDER_DATE = "second_reminder_date"
        private const val KEY_SECOND_REMINDER_CUSTOM = "second_reminder_custom"
        private const val KEY_QUIET_ENABLED = "quiet_hours_enabled"
        private const val KEY_QUIET_START = "quiet_start_hour"
        private const val KEY_QUIET_END = "quiet_end_hour"
        private const val KEY_LAST_FIRST_MSG_ID = "last_first_msg_id"
    }
}
