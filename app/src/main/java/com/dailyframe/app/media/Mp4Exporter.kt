package com.dailyframe.app.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.Surface
import com.dailyframe.app.R
import com.dailyframe.app.data.AppPrefs
import com.dailyframe.app.data.DailyPhoto
import com.dailyframe.app.data.PhotoRepository
import java.io.File
import java.io.FileInputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Exports a list of daily photos into a real H.264 MP4 video using Android's
 * built-in MediaCodec + MediaMuxer with Day/Date badge overlays and optional
 * smooth crossfade transitions.
 */
object Mp4Exporter {

    private const val MIME_TYPE = "video/avc"
    private const val I_FRAME_INTERVAL = 1
    private const val BIT_RATE = 4_000_000

    fun exportToGallery(
        context: Context,
        photos: List<DailyPhoto>,
        repository: PhotoRepository,
        aspectRatio: String,
        delayMs: Int,
        crossfade: Boolean,
        profileName: String,
        highQuality: Boolean = false,
        isCancelled: () -> Boolean = { false },
        onProgress: (Int) -> Unit
    ): Uri {
        require(photos.size >= 2) { "Need at least 2 photos" }

        val baseW = if (highQuality) 1080 else 720
        val (videoWidth, videoHeight) = when (aspectRatio) {
            AppPrefs.RATIO_9_16 -> baseW to (if (highQuality) 1920 else 1280)
            AppPrefs.RATIO_1_1 -> baseW to baseW
            else -> baseW to (if (highQuality) 1440 else 960) // 3:4 default
        }

        // Encode at 30fps timeline so even fast 50ms (20fps) and smooth crossfades look buttery
        val encodeFps = 30
        val bitRate = if (highQuality) 7_000_000 else BIT_RATE
        val tempFile = File(context.cacheDir, "dailyframe_export_${System.currentTimeMillis()}.mp4")
        val format = MediaFormat.createVideoFormat(MIME_TYPE, videoWidth, videoHeight).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            setInteger(MediaFormat.KEY_FRAME_RATE, encodeFps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, I_FRAME_INTERVAL)
        }

        val codec = MediaCodec.createEncoderByType(MIME_TYPE)
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1
        var surface: Surface? = null

        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            surface = codec.createInputSurface()
            codec.start()

            val activeMuxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = activeMuxer
            val bufferInfo = MediaCodec.BufferInfo()

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) codec.signalEndOfInputStream()
                while (true) {
                    val outIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                    when {
                        outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                trackIndex = activeMuxer.addTrack(codec.outputFormat)
                                activeMuxer.start()
                                muxerStarted = true
                            }
                        }
                        outIndex >= 0 -> {
                            val encodedData = codec.getOutputBuffer(outIndex)
                            if (encodedData != null && bufferInfo.size > 0 && muxerStarted) {
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                    bufferInfo.size = 0
                                }
                                if (bufferInfo.size > 0) {
                                    encodedData.position(bufferInfo.offset)
                                    encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                    activeMuxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                                }
                            }
                            codec.releaseOutputBuffer(outIndex, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            // Prepare reusable paints for Day/Date overlay
            val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(190, 14, 18, 28)
            }
            val dayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 36f
                isFakeBoldText = true
            }
            val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(220, 176, 184, 206)
                textSize = 24f
            }
            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(170, 255, 255, 255)
                textSize = 22f
                textAlign = Paint.Align.RIGHT
            }
            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            val framesPerPhoto = max(1, ((delayMs / 1000f) * encodeFps).roundToInt())
            val fadeSteps = if (crossfade) max(0, (framesPerPhoto * 0.45f).roundToInt().coerceAtMost(6)) else 0
            val totalVideoFrames = photos.size * framesPerPhoto
            var emittedFrames = 0

            var prevBitmap: Bitmap? = null

            for (i in photos.indices) {
                if (isCancelled()) throw java.util.concurrent.CancellationException("Export cancelled")
                val photo = photos[i]
                val currBitmap = repository.decodeScaledBitmap(photo.path, max(videoWidth, videoHeight))
                if (currBitmap == null) continue

                val dayText = context.getString(R.string.day_badge_format, photo.dayNumber)
                val dateText = repository.formatDisplayDate(photo.dateKey)

                for (f in 0 until framesPerPhoto) {
                    val canvas = surface.lockCanvas(null)
                    try {
                        canvas.drawColor(Color.BLACK)

                        if (prevBitmap != null && f < fadeSteps && fadeSteps > 0) {
                            val alpha = ((f + 1).toFloat() / (fadeSteps + 1).toFloat() * 255).toInt()
                                .coerceIn(0, 255)
                            bitmapPaint.alpha = 255
                            drawCenterCrop(canvas, prevBitmap, videoWidth, videoHeight, bitmapPaint)
                            bitmapPaint.alpha = alpha
                            drawCenterCrop(canvas, currBitmap, videoWidth, videoHeight, bitmapPaint)
                            bitmapPaint.alpha = 255
                        } else {
                            bitmapPaint.alpha = 255
                            drawCenterCrop(canvas, currBitmap, videoWidth, videoHeight, bitmapPaint)
                        }

                        // Day & Date glass badge
                        val pillW = max(dayPaint.measureText(dayText), datePaint.measureText(dateText)) + 56f
                        val pillH = 104f
                        val pillLeft = 32f
                        val pillTop = videoHeight - pillH - 36f
                        val rect = RectF(pillLeft, pillTop, pillLeft + pillW, pillTop + pillH)
                        canvas.drawRoundRect(rect, 28f, 28f, pillPaint)
                        canvas.drawText(dayText, pillLeft + 28f, pillTop + 48f, dayPaint)
                        canvas.drawText(dateText, pillLeft + 28f, pillTop + 82f, datePaint)

                        // Subtle watermark top-right
                        canvas.drawText(profileName, videoWidth - 32f, 52f, brandPaint)
                    } finally {
                        surface.unlockCanvasAndPost(canvas)
                    }

                    drainEncoder(false)
                    emittedFrames++
                    if (emittedFrames % 3 == 0 || emittedFrames == totalVideoFrames) {
                        val pct = ((emittedFrames.toFloat() / max(1, totalVideoFrames)) * 100)
                            .roundToInt().coerceIn(0, 99)
                        onProgress(pct)
                    }
                }

                prevBitmap?.recycle()
                prevBitmap = currBitmap
            }

            prevBitmap?.recycle()
            drainEncoder(true)

            muxer.stop()
            muxer.release()
            muxer = null
            codec.stop()
            codec.release()
            surface.release()
            surface = null

            val savedUri = saveMp4ToMediaStore(context, tempFile, profileName)
            onProgress(100)
            return savedUri
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { surface?.release() }
            tempFile.delete()
        }
    }

    private fun drawCenterCrop(
        canvas: Canvas,
        bmp: Bitmap,
        targetW: Int,
        targetH: Int,
        paint: Paint
    ) {
        val srcAspect = bmp.width.toFloat() / bmp.height.toFloat()
        val dstAspect = targetW.toFloat() / targetH.toFloat()
        val srcRect = if (srcAspect > dstAspect) {
            val cropW = (bmp.height * dstAspect).roundToInt()
            val left = (bmp.width - cropW) / 2
            Rect(left, 0, left + cropW, bmp.height)
        } else {
            val cropH = (bmp.width / dstAspect).roundToInt()
            val top = (bmp.height - cropH) / 2
            Rect(0, top, bmp.width, top + cropH)
        }
        val dstRect = Rect(0, 0, targetW, targetH)
        canvas.drawBitmap(bmp, srcRect, dstRect, paint)
    }

    private fun saveMp4ToMediaStore(context: Context, source: File, profileName: String): Uri {
        val safeName = profileName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "DailyFrame" }
        val fileName = "${safeName}_${System.currentTimeMillis()}.mp4"
        val resolver = context.contentResolver

        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/DailyFrame")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val uri = resolver.insert(collection, values)
            ?: throw IllegalStateException("Failed to create MediaStore video entry")

        resolver.openOutputStream(uri)?.use { out ->
            FileInputStream(source).use { ins -> ins.copyTo(out) }
        } ?: throw IllegalStateException("Failed to write MP4 data")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }

        return uri
    }
}
