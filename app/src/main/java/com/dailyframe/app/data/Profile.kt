package com.dailyframe.app.data

data class Profile(
    val id: String,
    val name: String,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 20,
    val reminderMinute: Int = 0,
    val ghostReferencePath: String? = null
)
