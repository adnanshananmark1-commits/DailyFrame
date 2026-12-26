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

    var ghostReferencePath: String?
        get() = prefs.getString(KEY_GHOST_REF_PATH, null)
        set(value) = prefs.edit().putString(KEY_GHOST_REF_PATH, value).apply()

    var faceGuideEnabled: Boolean
        get() = prefs.getBoolean(KEY_FACE_GUIDE, true)
        set(value) = prefs.edit().putBoolean(KEY_FACE_GUIDE, value).apply()

    var reminderEnabled: Boolean
        get() = prefs.getBoolean(KEY_REMINDER_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_REMINDER_ENABLED, value).apply()

    var reminderHour: Int
        get() = prefs.getInt(KEY_REMINDER_HOUR, 20).coerceIn(0, 23)
        set(value) = prefs.edit().putInt(KEY_REMINDER_HOUR, value.coerceIn(0, 23)).apply()

    var reminderMinute: Int
        get() = prefs.getInt(KEY_REMINDER_MINUTE, 0).coerceIn(0, 59)
        set(value) = prefs.edit().putInt(KEY_REMINDER_MINUTE, value.coerceIn(0, 59)).apply()

    var timelapseFps: Int
        get() = prefs.getInt(KEY_TIMELAPSE_FPS, 6).coerceIn(1, 24)
        set(value) = prefs.edit().putInt(KEY_TIMELAPSE_FPS, value.coerceIn(1, 24)).apply()

    var sortNewestFirst: Boolean
        get() = prefs.getBoolean(KEY_SORT_NEWEST, true)
        set(value) = prefs.edit().putBoolean(KEY_SORT_NEWEST, value).apply()

    companion object {
        private const val PREFS_NAME = "dailyframe_prefs"
        private const val KEY_GHOST_ENABLED = "ghost_enabled"
        private const val KEY_GHOST_OPACITY = "ghost_opacity"
        private const val KEY_GHOST_REF_PATH = "ghost_ref_path"
        private const val KEY_FACE_GUIDE = "face_guide_enabled"
        private const val KEY_REMINDER_ENABLED = "reminder_enabled"
        private const val KEY_REMINDER_HOUR = "reminder_hour"
        private const val KEY_REMINDER_MINUTE = "reminder_minute"
        private const val KEY_TIMELAPSE_FPS = "timelapse_fps"
        private const val KEY_SORT_NEWEST = "sort_newest_first"
    }
}
