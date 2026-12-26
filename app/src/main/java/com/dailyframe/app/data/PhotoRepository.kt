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

class PhotoRepository(private val context: Context) {

    private val photosDir: File by lazy {
        File(context.filesDir, DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
    }

    private val dateKeyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun todayKey(): String = dateKeyFormat.format(Date())

    fun fileForDate(dateKey: String): File = File(photosDir, "$dateKey.jpg")

    fun hasTodayPhoto(): Boolean = fileForDate(todayKey()).exists()

    /**
     * Returns all saved daily photos sorted chronologically (oldest -> newest).
     */
    fun getPhotosChronological(): List<DailyPhoto> {
        val files = photosDir.listFiles { file ->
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

    fun getGhostReferenceFile(prefs: AppPrefs): File? {
        val savedPath = prefs.ghostReferencePath
        if (!savedPath.isNullOrBlank()) {
            val ref = File(savedPath)
            if (ref.exists()) return ref
        }
        return getPhotosChronological().lastOrNull()?.file
    }

    fun deletePhoto(photo: DailyPhoto, prefs: AppPrefs): Boolean {
        val deleted = photo.file.delete()
        if (deleted && prefs.ghostReferencePath == photo.path) {
            prefs.ghostReferencePath = null
        }
        return deleted
    }

    /**
     * Processes a freshly captured camera JPEG: applies EXIF rotation, optionally
     * mirrors horizontally (for front camera), caps max dimension to 1280px so
     * storage and timelapse playback stay super fast, and writes to yyyy-MM-dd.jpg.
     */
    fun saveCapturedPhoto(tempFile: File, dateKey: String, mirrorHorizontally: Boolean): File {
        val bitmap = decodeAndNormalize(tempFile.absolutePath, MAX_STORED_DIMENSION, mirrorHorizontally)
            ?: throw IllegalStateException("Failed to decode captured image")
        val target = fileForDate(dateKey)
        FileOutputStream(target).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        }
        bitmap.recycle()
        tempFile.delete()
        return target
    }

    /**
     * Imports a photo from the system gallery URI for a specified dateKey.
     */
    fun importPhotoFromUri(uri: Uri, dateKey: String): File {
        val tempFile = File(context.cacheDir, "import_tmp_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Unable to open image stream")

        return saveCapturedPhoto(tempFile, dateKey, mirrorHorizontally = false)
    }

    fun decodeScaledBitmap(path: String, maxDimension: Int): Bitmap? {
        return decodeAndNormalize(path, maxDimension, mirrorHorizontally = false)
    }

    fun calculateCurrentStreak(): Int {
        val keys = getPhotosChronological().map { it.dateKey }.toSet()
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

    fun getStorageBytes(): Long {
        return photosDir.listFiles()?.sumOf { it.length() } ?: 0L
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
        private const val DIR_NAME = "daily_photos"
        private const val MAX_STORED_DIMENSION = 1280
        private const val JPEG_QUALITY = 90
    }
}
