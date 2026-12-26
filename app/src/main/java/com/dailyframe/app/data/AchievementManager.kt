package com.dailyframe.app.data

import android.content.Context
import com.dailyframe.app.R
import org.json.JSONObject

/**
 * Local-first Achievement & Milestone engine.
 * - Permanently stores unlocked achievements + unlock date per profile.
 * - Missed days / reset streaks NEVER remove previously unlocked badges.
 */
class AchievementManager(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val photoRepo = PhotoRepository(context)

    fun allDefinitions(): List<AchievementDef> = listOf(
        // Getting Started (total days tracked)
        AchievementDef("start_1", AchievementCategory.GETTING_STARTED, AchievementTier.BRONZE, R.string.ach_first_photo_title, R.string.ach_first_photo_desc, 1, R.drawable.ic_camera),
        AchievementDef("start_7", AchievementCategory.GETTING_STARTED, AchievementTier.BRONZE, R.string.ach_first_week_title, R.string.ach_first_week_desc, 7, R.drawable.ic_calendar),
        AchievementDef("start_14", AchievementCategory.GETTING_STARTED, AchievementTier.SILVER, R.string.ach_14_days_title, R.string.ach_14_days_desc, 14, R.drawable.ic_calendar),
        AchievementDef("start_30", AchievementCategory.GETTING_STARTED, AchievementTier.SILVER, R.string.ach_30_days_title, R.string.ach_30_days_desc, 30, R.drawable.ic_calendar),
        AchievementDef("start_90", AchievementCategory.GETTING_STARTED, AchievementTier.GOLD, R.string.ach_90_days_title, R.string.ach_90_days_desc, 90, R.drawable.ic_calendar),
        AchievementDef("start_180", AchievementCategory.GETTING_STARTED, AchievementTier.GOLD, R.string.ach_180_days_title, R.string.ach_180_days_desc, 180, R.drawable.ic_calendar),
        AchievementDef("start_365", AchievementCategory.GETTING_STARTED, AchievementTier.PLATINUM, R.string.ach_365_days_title, R.string.ach_365_days_desc, 365, R.drawable.ic_timelapse),
        AchievementDef("start_1000", AchievementCategory.GETTING_STARTED, AchievementTier.PLATINUM, R.string.ach_1000_days_title, R.string.ach_1000_days_desc, 1000, R.drawable.ic_timelapse),

        // Photo Milestones (total photos captured)
        AchievementDef("photos_10", AchievementCategory.PHOTO_MILESTONES, AchievementTier.BRONZE, R.string.ach_photos_10_title, R.string.ach_photos_10_desc, 10, R.drawable.ic_timeline),
        AchievementDef("photos_50", AchievementCategory.PHOTO_MILESTONES, AchievementTier.SILVER, R.string.ach_photos_50_title, R.string.ach_photos_50_desc, 50, R.drawable.ic_timeline),
        AchievementDef("photos_100", AchievementCategory.PHOTO_MILESTONES, AchievementTier.SILVER, R.string.ach_photos_100_title, R.string.ach_photos_100_desc, 100, R.drawable.ic_timeline),
        AchievementDef("photos_365", AchievementCategory.PHOTO_MILESTONES, AchievementTier.GOLD, R.string.ach_photos_365_title, R.string.ach_photos_365_desc, 365, R.drawable.ic_gallery),
        AchievementDef("photos_500", AchievementCategory.PHOTO_MILESTONES, AchievementTier.GOLD, R.string.ach_photos_500_title, R.string.ach_photos_500_desc, 500, R.drawable.ic_gallery),
        AchievementDef("photos_1000", AchievementCategory.PHOTO_MILESTONES, AchievementTier.PLATINUM, R.string.ach_photos_1000_title, R.string.ach_photos_1000_desc, 1000, R.drawable.ic_gallery),

        // Consistency (longest streak reached)
        AchievementDef("streak_3", AchievementCategory.CONSISTENCY, AchievementTier.BRONZE, R.string.ach_streak_3_title, R.string.ach_streak_3_desc, 3, R.drawable.ic_compare),
        AchievementDef("streak_7", AchievementCategory.CONSISTENCY, AchievementTier.BRONZE, R.string.ach_streak_7_title, R.string.ach_streak_7_desc, 7, R.drawable.ic_compare),
        AchievementDef("streak_14", AchievementCategory.CONSISTENCY, AchievementTier.SILVER, R.string.ach_streak_14_title, R.string.ach_streak_14_desc, 14, R.drawable.ic_compare),
        AchievementDef("streak_30", AchievementCategory.CONSISTENCY, AchievementTier.SILVER, R.string.ach_streak_30_title, R.string.ach_streak_30_desc, 30, R.drawable.ic_layers),
        AchievementDef("streak_100", AchievementCategory.CONSISTENCY, AchievementTier.GOLD, R.string.ach_streak_100_title, R.string.ach_streak_100_desc, 100, R.drawable.ic_layers),
        AchievementDef("streak_365", AchievementCategory.CONSISTENCY, AchievementTier.PLATINUM, R.string.ach_streak_365_title, R.string.ach_streak_365_desc, 365, R.drawable.ic_layers)
    )

    private fun unlockedMap(profileId: String): MutableMap<String, String> {
        val raw = prefs.getString(keyFor(profileId), null) ?: return mutableMapOf()
        return try {
            val obj = JSONObject(raw)
            val map = mutableMapOf<String, String>()
            val it = obj.keys()
            while (it.hasNext()) {
                val k = it.next()
                map[k] = obj.getString(k)
            }
            map
        } catch (_: Exception) {
            mutableMapOf()
        }
    }

    private fun saveUnlockedMap(profileId: String, map: Map<String, String>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(keyFor(profileId), obj.toString()).apply()
    }

    private fun keyFor(profileId: String) = "unlocked_$profileId"

    /**
     * Checks all achievements against current stats, permanently unlocks any newly met ones,
     * and returns the list of newly unlocked AchievementStates for celebration.
     */
    fun checkAndUnlockNew(profileId: String = photoRepo.activeProfileId()): List<AchievementState> {
        val stats = photoRepo.calculateProgressStats(profileId)
        val unlocked = unlockedMap(profileId)
        val today = photoRepo.todayKey()
        val newlyUnlocked = mutableListOf<AchievementState>()

        allDefinitions().forEach { def ->
            val currentVal = valueFor(def, stats)
            if (!unlocked.containsKey(def.id) && currentVal >= def.target) {
                unlocked[def.id] = today
                newlyUnlocked.add(
                    AchievementState(
                        def = def,
                        unlocked = true,
                        unlockDateKey = today,
                        progress = currentVal.coerceAtMost(def.target)
                    )
                )
            }
        }

        if (newlyUnlocked.isNotEmpty()) {
            saveUnlockedMap(profileId, unlocked)
        }
        return newlyUnlocked
    }

    fun getAllStates(profileId: String = photoRepo.activeProfileId()): List<AchievementState> {
        checkAndUnlockNew(profileId)
        val stats = photoRepo.calculateProgressStats(profileId)
        val unlocked = unlockedMap(profileId)
        return allDefinitions().map { def ->
            val dateKey = unlocked[def.id]
            val currentVal = valueFor(def, stats)
            AchievementState(
                def = def,
                unlocked = dateKey != null,
                unlockDateKey = dateKey,
                progress = if (dateKey != null) def.target else currentVal.coerceAtMost(def.target)
            )
        }
    }

    private fun valueFor(def: AchievementDef, stats: PhotoRepository.ProgressStats): Int = when (def.category) {
        AchievementCategory.GETTING_STARTED -> stats.totalDaysTracked
        AchievementCategory.PHOTO_MILESTONES -> stats.totalPhotos
        AchievementCategory.CONSISTENCY -> stats.longestStreak
    }

    companion object {
        private const val PREFS_NAME = "visage_achievements"
    }
}
