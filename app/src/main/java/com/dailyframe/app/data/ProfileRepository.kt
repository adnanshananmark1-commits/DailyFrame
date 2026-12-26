package com.dailyframe.app.data

import android.content.Context
import com.dailyframe.app.R
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class ProfileRepository(private val context: Context) {

    private val prefs = AppPrefs(context)

    fun getProfiles(): List<Profile> {
        val raw = prefs.profilesJson
        if (raw.isNullOrBlank()) {
            val defaultProfile = Profile(
                id = AppPrefs.DEFAULT_PROFILE_ID,
                name = context.getString(R.string.profile_default_name),
                reminderEnabled = true,
                reminderHour = 20,
                reminderMinute = 0
            )
            saveProfiles(listOf(defaultProfile))
            return listOf(defaultProfile)
        }

        return try {
            val array = JSONArray(raw)
            val list = mutableListOf<Profile>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    Profile(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        reminderEnabled = obj.optBoolean("reminderEnabled", true),
                        reminderHour = obj.optInt("reminderHour", 20).coerceIn(0, 23),
                        reminderMinute = obj.optInt("reminderMinute", 0).coerceIn(0, 59),
                        ghostReferencePath = obj.optString("ghostReferencePath").takeIf { it.isNotBlank() }
                    )
                )
            }
            if (list.isEmpty()) {
                val fallback = Profile(
                    id = AppPrefs.DEFAULT_PROFILE_ID,
                    name = context.getString(R.string.profile_default_name),
                    reminderEnabled = true,
                    reminderHour = 20,
                    reminderMinute = 0
                )
                saveProfiles(listOf(fallback))
                listOf(fallback)
            } else {
                list
            }
        } catch (_: Exception) {
            val fallback = Profile(
                id = AppPrefs.DEFAULT_PROFILE_ID,
                name = context.getString(R.string.profile_default_name),
                reminderEnabled = true,
                reminderHour = 20,
                reminderMinute = 0
            )
            saveProfiles(listOf(fallback))
            listOf(fallback)
        }
    }

    fun getActiveProfile(): Profile {
        val profiles = getProfiles()
        val activeId = prefs.activeProfileId
        return profiles.find { it.id == activeId } ?: profiles.first().also {
            prefs.activeProfileId = it.id
        }
    }

    fun setActiveProfile(profileId: String) {
        prefs.activeProfileId = profileId
    }

    fun createProfile(name: String): Profile {
        val cleanName = name.trim().ifBlank { context.getString(R.string.profile_default_name) }
        val newProfile = Profile(
            id = "p_${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            reminderEnabled = true,
            reminderHour = 20,
            reminderMinute = 0
        )
        val updated = getProfiles().toMutableList().apply { add(newProfile) }
        saveProfiles(updated)
        profilePhotosDir(context, newProfile.id).mkdirs()
        return newProfile
    }

    fun updateProfile(profile: Profile) {
        val list = getProfiles().map { if (it.id == profile.id) profile else it }
        saveProfiles(list)
    }

    fun deleteProfile(profileId: String): Boolean {
        val current = getProfiles()
        if (current.size <= 1) return false
        val remaining = current.filterNot { it.id == profileId }
        saveProfiles(remaining)
        profileDir(context, profileId).deleteRecursively()
        if (prefs.activeProfileId == profileId) {
            prefs.activeProfileId = remaining.first().id
        }
        return true
    }

    fun saveProfiles(profiles: List<Profile>) {
        val array = JSONArray()
        profiles.forEach { p ->
            val obj = JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("reminderEnabled", p.reminderEnabled)
                put("reminderHour", p.reminderHour)
                put("reminderMinute", p.reminderMinute)
                if (!p.ghostReferencePath.isNullOrBlank()) {
                    put("ghostReferencePath", p.ghostReferencePath)
                }
            }
            array.put(obj)
        }
        prefs.profilesJson = array.toString()
    }

    companion object {
        fun profilesRootDir(context: Context): File =
            File(context.filesDir, "profiles").apply { if (!exists()) mkdirs() }

        fun profileDir(context: Context, profileId: String): File =
            File(profilesRootDir(context), profileId).apply { if (!exists()) mkdirs() }

        fun profilePhotosDir(context: Context, profileId: String): File =
            File(profileDir(context, profileId), "daily_photos").apply { if (!exists()) mkdirs() }
    }
}
