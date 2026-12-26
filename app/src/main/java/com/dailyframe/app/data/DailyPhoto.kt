package com.dailyframe.app.data

import java.io.File

data class DailyPhoto(
    val dateKey: String,   // yyyy-MM-dd
    val file: File,
    val dayNumber: Int     // 1-based chronological index
) {
    val path: String get() = file.absolutePath
}
