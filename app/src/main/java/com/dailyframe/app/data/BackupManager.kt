package com.dailyframe.app.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Exports and imports all DailyFrame profiles, metadata, and photos as a single ZIP archive.
 */
object BackupManager {

    private const val MANIFEST_NAME = "backup_manifest.json"

    fun exportBackup(context: Context, destinationUri: Uri): Int {
        val profileRepo = ProfileRepository(context)
        val profiles = profileRepo.getProfiles()
        var photoCount = 0

        context.contentResolver.openOutputStream(destinationUri)?.use { os ->
            ZipOutputStream(os).use { zos ->
                // Write profiles manifest
                val manifestArray = JSONArray()
                profiles.forEach { p ->
                    val obj = JSONObject().apply {
                        put("id", p.id)
                        put("name", p.name)
                        put("reminderEnabled", p.reminderEnabled)
                        put("reminderHour", p.reminderHour)
                        put("reminderMinute", p.reminderMinute)
                    }
                    manifestArray.put(obj)
                }
                val manifestBytes = manifestArray.toString(2).toByteArray(Charsets.UTF_8)
                zos.putNextEntry(ZipEntry(MANIFEST_NAME))
                zos.write(manifestBytes)
                zos.closeEntry()

                // Write all profile photos
                profiles.forEach { p ->
                    val dir = ProfileRepository.profilePhotosDir(context, p.id)
                    dir.listFiles { f -> f.isFile && f.extension.equals("jpg", ignoreCase = true) }
                        ?.forEach { photoFile ->
                            val entryName = "profiles/${p.id}/${photoFile.name}"
                            zos.putNextEntry(ZipEntry(entryName))
                            FileInputStream(photoFile).use { fis -> fis.copyTo(zos) }
                            zos.closeEntry()
                            photoCount++
                        }
                }
            }
        } ?: throw IllegalStateException("Cannot open destination URI")

        return photoCount
    }

    fun importBackup(context: Context, sourceUri: Uri): Int {
        val profileRepo = ProfileRepository(context)
        val existingById = profileRepo.getProfiles().associateBy { it.id }.toMutableMap()
        var importedPhotos = 0

        context.contentResolver.openInputStream(sourceUri)?.use { ins ->
            ZipInputStream(ins).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (!entry.isDirectory) {
                        when {
                            name == MANIFEST_NAME -> {
                                val jsonText = zis.readBytes().toString(Charsets.UTF_8)
                                val array = JSONArray(jsonText)
                                for (i in 0 until array.length()) {
                                    val obj = array.getJSONObject(i)
                                    val id = obj.getString("id")
                                    if (!existingById.containsKey(id)) {
                                        existingById[id] = Profile(
                                            id = id,
                                            name = obj.getString("name"),
                                            reminderEnabled = obj.optBoolean("reminderEnabled", false),
                                            reminderHour = obj.optInt("reminderHour", 21),
                                            reminderMinute = obj.optInt("reminderMinute", 0)
                                        )
                                    }
                                }
                            }
                            name.startsWith("profiles/") && name.endsWith(".jpg", ignoreCase = true) -> {
                                val parts = name.split("/")
                                if (parts.size == 3) {
                                    val profileId = parts[1]
                                    val fileName = parts[2]
                                    if (!fileName.contains("..")) {
                                        val targetDir = ProfileRepository.profilePhotosDir(context, profileId)
                                        val targetFile = File(targetDir, fileName)
                                        FileOutputStream(targetFile).use { fos -> zis.copyTo(fos) }
                                        importedPhotos++
                                    }
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } ?: throw IllegalStateException("Cannot open backup URI")

        if (existingById.isNotEmpty()) {
            profileRepo.saveProfiles(existingById.values.toList())
        }
        return importedPhotos
    }
}
