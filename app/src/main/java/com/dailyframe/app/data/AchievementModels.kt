package com.dailyframe.app.data

import com.dailyframe.app.R

enum class AchievementCategory(val titleRes: Int) {
    GETTING_STARTED(R.string.ach_cat_getting_started),
    PHOTO_MILESTONES(R.string.ach_cat_photo_milestones),
    CONSISTENCY(R.string.ach_cat_consistency)
}

enum class AchievementTier {
    BRONZE, SILVER, GOLD, PLATINUM
}

data class AchievementDef(
    val id: String,
    val category: AchievementCategory,
    val tier: AchievementTier,
    val titleRes: Int,
    val descRes: Int,
    val target: Int,
    val iconRes: Int
)

data class AchievementState(
    val def: AchievementDef,
    val unlocked: Boolean,
    val unlockDateKey: String?,
    val progress: Int
) {
    val progressPercent: Int
        get() = ((progress.toFloat() / def.target.coerceAtLeast(1)) * 100f).toInt().coerceIn(0, 100)
}
