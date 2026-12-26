package com.dailyframe.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

class PhotoRepository(private val context: Context) {

    private val prefs = AppPrefs(context)
    private val profileRepo = ProfileRepository(context)
    private val dateKeyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    init {
        migrateLegacyPhotosIfNeeded()
        seedDemoPhotosIfNeeded()
        // If the user upgraded from an older version where they already took a real photo,
        // clean up the leftover demo photos immediately!
        if (hasAnyRealPhoto()) {
            clearDemoPhotosIfPresent()
        }
    }

    private fun sha256(bytes: ByteArray): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun demoAssetHashes(): Set<String> {
        val cached = cachedDemoHashes
        if (cached != null) return cached
        val hashes = mutableSetOf<String>()
        for (i in 1..5) {
            runCatching {
                context.assets.open("demo_photos/day$i.jpg").use { ins ->
                    hashes.add(sha256(ins.readBytes()))
                }
            }
        }
        cachedDemoHashes = hashes
        return hashes
    }

    fun isDemoPhoto(file: File): Boolean {
        if (file.nameWithoutExtension in prefs.demoPhotoKeys) return true
        val hashes = demoAssetHashes()
        if (hashes.isEmpty()) return false
        return runCatching { sha256(file.readBytes()) in hashes }.getOrDefault(false)
    }

    fun hasAnyRealPhoto(profileId: String = AppPrefs.DEFAULT_PROFILE_ID): Boolean {
        val files = photosDir(profileId).listFiles { f ->
            f.isFile && f.extension.equals("jpg", ignoreCase = true)
        } ?: return false
        return files.any { !isDemoPhoto(it) }
    }

    fun getRealPhotosChronological(profileId: String = activeProfileId()): List<DailyPhoto> {
        val files = photosDir(profileId).listFiles { file ->
            file.isFile && file.extension.equals("jpg", ignoreCase = true) && !isDemoPhoto(file)
        } ?: emptyArray()

        return files
            .sortedBy { it.nameWithoutExtension }
            .mapIndexed { index, file ->
                DailyPhoto(
                    dateKey = file.nameWithoutExtension,
                    file = file,
                    dayNumber = index + 1
                )
            }
    }

    private fun seedDemoPhotosIfNeeded() {
        if (prefs.demoSeeded) return
        val defaultDir = ProfileRepository.profilePhotosDir(context, AppPrefs.DEFAULT_PROFILE_ID)
        val existing = defaultDir.listFiles { f -> f.isFile && f.extension.equals("jpg", ignoreCase = true) }
        if (!existing.isNullOrEmpty()) {
            prefs.demoSeeded = true
            return
        }
        try {
            val cal = Calendar.getInstance()
            val seededKeys = mutableSetOf<String>()
            for (i in 1..5) {
                val targetCal = (cal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, -(6 - i))
                }
                val dateKey = dateKeyFormat.format(targetCal.time)
                val dest = File(defaultDir, "$dateKey.jpg")
                context.assets.open("demo_photos/day$i.jpg").use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                }
                seededKeys.add(dateKey)
            }
            prefs.demoPhotoKeys = seededKeys
            prefs.demoSeeded = true
        } catch (_: Exception) {
            // Ignore if assets unavailable
        }
    }

    /**
     * Removes ALL temporary demo photos (both tracked keys and legacy hash matches)
     * as soon as the user saves their first real photo so they start cleanly at Day 1.
     */
    fun clearDemoPhotosIfPresent() {
        val defaultDir = ProfileRepository.profilePhotosDir(context, AppPrefs.DEFAULT_PROFILE_ID)
        val defaultProfile = profileRepo.getProfiles().find { it.id == AppPrefs.DEFAULT_PROFILE_ID }
        var ghostCleared = false

        val allFiles = defaultDir.listFiles { f ->
            f.isFile && f.extension.equals("jpg", ignoreCase = true)
        } ?: emptyArray()

        allFiles.forEach { file ->
            if (isDemoPhoto(file)) {
                if (defaultProfile?.ghostReferencePath == file.absolutePath) {
                    ghostCleared = true
                }
                file.delete()
            }
        }

        if (ghostCleared && defaultProfile != null) {
            profileRepo.updateProfile(defaultProfile.copy(ghostReferencePath = null))
        }
        prefs.demoPhotoKeys = emptySet()
    }

    private fun migrateLegacyPhotosIfNeeded() {
        val legacyDir = File(context.filesDir, "daily_photos")
        if (!legacyDir.exists() || !legacyDir.isDirectory) return
        val targetDir = ProfileRepository.profilePhotosDir(context, AppPrefs.DEFAULT_PROFILE_ID)
        legacyDir.listFiles { f -> f.isFile && f.extension.equals("jpg", ignoreCase = true) }
            ?.forEach { oldFile ->
                val dest = File(targetDir, oldFile.name)
                if (!dest.exists()) {
                    oldFile.copyTo(dest, overwrite = false)
                }
                oldFile.delete()
            }
        if (legacyDir.listFiles().isNullOrEmpty()) {
            legacyDir.delete()
        }
    }

    fun activeProfileId(): String = profileRepo.getActiveProfile().id

    fun photosDir(profileId: String = activeProfileId()): File =
        ProfileRepository.profilePhotosDir(context, profileId)

    fun todayKey(): String = dateKeyFormat.format(Date())

    fun fileForDate(dateKey: String, profileId: String = activeProfileId()): File =
        File(photosDir(profileId), "$dateKey.jpg")

    fun hasTodayPhoto(profileId: String = activeProfileId()): Boolean =
        fileForDate(todayKey(), profileId).exists()

    fun getPhotosChronological(profileId: String = activeProfileId()): List<DailyPhoto> {
        val files = photosDir(profileId).listFiles { file ->
            file.isFile && file.extension.equals("jpg", ignoreCase = true)
        } ?: emptyArray()

        return files
            .sortedBy { it.nameWithoutExtension }
            .mapIndexed { index, file ->
                DailyPhoto(
                    dateKey = file.nameWithoutExtension,
                    file = file,
                    dayNumber = index + 1
                )
            }
    }

    fun getGhostReferenceFile(profileId: String = activeProfileId()): File? {
        val profile = profileRepo.getProfiles().find { it.id == profileId }
        val savedPath = profile?.ghostReferencePath
        if (!savedPath.isNullOrBlank()) {
            val ref = File(savedPath)
            if (ref.exists()) return ref
        }
        return getPhotosChronological(profileId).lastOrNull()?.file
    }

    fun setGhostReference(path: String?, profileId: String = activeProfileId()) {
        val profile = profileRepo.getProfiles().find { it.id == profileId } ?: return
        profileRepo.updateProfile(profile.copy(ghostReferencePath = path))
    }

    fun deletePhoto(photo: DailyPhoto, profileId: String = activeProfileId()): Boolean {
        val deleted = photo.file.delete()
        val profile = profileRepo.getProfiles().find { it.id == profileId }
        if (deleted && profile?.ghostReferencePath == photo.path) {
            profileRepo.updateProfile(profile.copy(ghostReferencePath = null))
        }
        return deleted
    }

    /**
     * Normalizes orientation, mirrors horizontally for front camera, crops to the
     * selected aspect ratio (default 3:4), and scales to the selected max resolution.
     */
    fun saveCapturedPhoto(
        tempFile: File,
        dateKey: String,
        mirrorHorizontally: Boolean,
        profileId: String = activeProfileId()
    ): File {
        clearDemoPhotosIfPresent()
        val maxDim = prefs.photoMaxDimension
        val ratio = prefs.aspectRatio
        val normalized = decodeAndNormalize(tempFile.absolutePath, maxDim, mirrorHorizontally)
            ?: throw IllegalStateException("Failed to decode captured image")
        val cropped = cropToAspectRatio(normalized, ratio)
        if (cropped != normalized) normalized.recycle()

        val target = fileForDate(dateKey, profileId)
        FileOutputStream(target).use { out ->
            cropped.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        }
        cropped.recycle()
        tempFile.delete()
        return target
    }

    fun importPhotoFromUri(
        uri: Uri,
        dateKey: String,
        profileId: String = activeProfileId()
    ): File {
        val tempFile = File(context.cacheDir, "import_tmp_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Unable to open image stream")

        return saveCapturedPhoto(tempFile, dateKey, mirrorHorizontally = false, profileId = profileId)
    }

    fun decodeScaledBitmap(path: String, maxDimension: Int): Bitmap? {
        return decodeAndNormalize(path, maxDimension, mirrorHorizontally = false)
    }

    fun calculateCurrentStreak(profileId: String = activeProfileId()): Int {
        val keys = getPhotosChronological(profileId).map { it.dateKey }.toSet()
        if (keys.isEmpty()) return 0

        val cal = Calendar.getInstance()
        val today = dateKeyFormat.format(cal.time)
        if (!keys.contains(today)) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
            val yesterday = dateKeyFormat.format(cal.time)
            if (!keys.contains(yesterday)) return 0
        }

        var streak = 0
        while (keys.contains(dateKeyFormat.format(cal.time))) {
            streak++
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return streak
    }

    data class ProgressStats(
        val totalPhotos: Int,
        val totalDaysTracked: Int,
        val currentStreak: Int,
        val longestStreak: Int,
        val completionPercent: Int,
        val firstDateKey: String?,
        val latestDateKey: String?
    )

    data class MemoryItem(
        val labelResId: Int,
        val photo: DailyPhoto,
        val daysAgo: Int,
        val isExactMatch: Boolean
    )

    fun calculateProgressStats(profileId: String = activeProfileId()): ProgressStats {
        val real = getRealPhotosChronological(profileId)
        if (real.isEmpty()) {
            return ProgressStats(0, 0, 0, 0, 0, null, null)
        }

        val keys = real.map { it.dateKey }
        val firstDate = runCatching { dateKeyFormat.parse(keys.first()) }.getOrNull()
        val latestDate = runCatching { dateKeyFormat.parse(keys.last()) }.getOrNull()

        val daysTracked = if (firstDate != null && latestDate != null) {
            val today = dateKeyFormat.parse(todayKey()) ?: latestDate
            val end = if (today.after(latestDate)) today else latestDate
            val diffMs = (end.time - firstDate.time).coerceAtLeast(0L)
            (diffMs / (24L * 60L * 60L * 1000L)).toInt() + 1
        } else {
            real.size
        }

        // Calculate longest consecutive-day streak
        var longest = 1
        var run = 1
        for (i in 1 until keys.size) {
            val prev = runCatching { dateKeyFormat.parse(keys[i - 1]) }.getOrNull()
            val curr = runCatching { dateKeyFormat.parse(keys[i]) }.getOrNull()
            if (prev != null && curr != null) {
                val diffDays = ((curr.time - prev.time) / (24L * 60L * 60L * 1000L)).toInt()
                if (diffDays == 1) {
                    run++
                    if (run > longest) longest = run
                } else if (diffDays > 1) {
                    run = 1
                }
            }
        }

        val currentStreak = calculateCurrentStreak(profileId)
        val completion = ((real.size.toFloat() / daysTracked.coerceAtLeast(1)) * 100f)
            .roundToInt().coerceIn(0, 100)

        return ProgressStats(
            totalPhotos = real.size,
            totalDaysTracked = daysTracked,
            currentStreak = currentStreak,
            longestStreak = longest.coerceAtLeast(currentStreak),
            completionPercent = completion,
            firstDateKey = keys.first(),
            latestDateKey = keys.last()
        )
    }

    fun findMemories(profileId: String = activeProfileId()): List<MemoryItem> {
        val real = getRealPhotosChronological(profileId)
        if (real.isEmpty()) return emptyList()
        val byKey = real.associateBy { it.dateKey }
        val todayStr = todayKey()
        val todayDate = runCatching { dateKeyFormat.parse(todayStr) }.getOrNull() ?: return emptyList()
        val results = mutableListOf<MemoryItem>()
        val usedKeys = mutableSetOf<String>()

        fun addIfPresent(daysAgo: Int, labelRes: Int) {
            val cal = Calendar.getInstance().apply {
                time = todayDate
                add(Calendar.DAY_OF_YEAR, -daysAgo)
            }
            val key = dateKeyFormat.format(cal.time)
            val match = byKey[key]
            if (match != null && usedKeys.add(key)) {
                results.add(MemoryItem(labelRes, match, daysAgo, isExactMatch = true))
            }
        }

        addIfPresent(7, com.dailyframe.app.R.string.memory_7_days)
        addIfPresent(30, com.dailyframe.app.R.string.memory_30_days)
        addIfPresent(365, com.dailyframe.app.R.string.memory_1_year)

        // If no exact anniversary exists yet, show the oldest historical photo (not today)
        // explicitly marked with isExactMatch = false so dates are always transparent.
        if (results.isEmpty()) {
            val oldestPast = real.firstOrNull { it.dateKey != todayStr }
            if (oldestPast != null) {
                val pDate = runCatching { dateKeyFormat.parse(oldestPast.dateKey) }.getOrNull()
                if (pDate != null) {
                    val diffDays = ((todayDate.time - pDate.time) / (24L * 60L * 60L * 1000L)).toInt()
                    if (diffDays >= 1) {
                        results.add(
                            MemoryItem(
                                labelResId = com.dailyframe.app.R.string.stats_days_suffix,
                                photo = oldestPast,
                                daysAgo = diffDays,
                                isExactMatch = false
                            )
                        )
                    }
                }
            }
        }
        return results
    }

    fun getTotalStorageBytes(): Long {
        return ProfileRepository.profilesRootDir(context)
            .walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
    }

    fun getTotalPhotoCount(): Int {
        return ProfileRepository.profilesRootDir(context)
            .walkTopDown()
            .count { it.isFile && it.extension.equals("jpg", ignoreCase = true) }
    }

    fun formatStorageSize(bytes: Long): String {
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    fun formatDisplayDate(dateKey: String, locale: Locale = Locale.getDefault()): String {
        return try {
            val parsed = dateKeyFormat.parse(dateKey) ?: return dateKey
            SimpleDateFormat("d MMM yyyy", locale).format(parsed)
        } catch (_: Exception) {
            dateKey
        }
    }

    private fun cropToAspectRatio(bitmap: Bitmap, ratio: String): Bitmap {
        val targetAspect = when (ratio) {
            AppPrefs.RATIO_9_16 -> 9f / 16f
            AppPrefs.RATIO_1_1 -> 1f
            else -> 3f / 4f
        }
        val w = bitmap.width
        val h = bitmap.height
        val currentAspect = w.toFloat() / h.toFloat()

        if (kotlin.math.abs(currentAspect - targetAspect) < 0.01f) return bitmap

        val cropW: Int
        val cropH: Int
        if (currentAspect > targetAspect) {
            cropH = h
            cropW = (h * targetAspect).roundToInt().coerceIn(1, w)
        } else {
            cropW = w
            cropH = (w / targetAspect).roundToInt().coerceIn(1, h)
        }
        val left = (w - cropW) / 2
        val top = (h - cropH) / 2
        return Bitmap.createBitmap(bitmap, left, top, cropW, cropH)
    }

    private fun decodeAndNormalize(
        path: String,
        maxDimension: Int,
        mirrorHorizontally: Boolean
    ): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        val largest = max(boundsOpts.outWidth, boundsOpts.outHeight)
        var sampleSize = 1
        while (largest / sampleSize > maxDimension * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeFile(path, decodeOpts) ?: return null

        val exifOrientation = try {
            ExifInterface(path).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val matrix = Matrix()
        when (exifOrientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        }
        if (mirrorHorizontally) {
            matrix.postScale(-1f, 1f)
        }

        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (rotated != raw) raw.recycle()

        val currentMax = max(rotated.width, rotated.height)
        if (currentMax <= maxDimension) return rotated

        val scale = maxDimension.toFloat() / currentMax.toFloat()
        val targetW = (rotated.width * scale).toInt().coerceAtLeast(1)
        val targetH = (rotated.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(rotated, targetW, targetH, true)
        if (scaled != rotated) rotated.recycle()
        return scaled
    }

    companion object {
        private const val JPEG_QUALITY = 92
        @Volatile
        private var cachedDemoHashes: Set<String>? = null
    }
}
