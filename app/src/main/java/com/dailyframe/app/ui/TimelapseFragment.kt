package com.dailyframe.app.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.dailyframe.app.MainActivity
import com.dailyframe.app.R
import com.dailyframe.app.data.AppPrefs
import com.dailyframe.app.data.DailyPhoto
import com.dailyframe.app.data.PhotoRepository
import com.dailyframe.app.data.ProfileRepository
import com.dailyframe.app.databinding.FragmentTimelapseBinding
import com.dailyframe.app.media.Mp4Exporter
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.slider.Slider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class TimelapseFragment : Fragment() {

    private var _binding: FragmentTimelapseBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefs: AppPrefs
    private lateinit var repository: PhotoRepository
    private lateinit var profileRepo: ProfileRepository

    private var photos: List<DailyPhoto> = emptyList()
    private var frames: MutableList<Bitmap?> = mutableListOf()

    private var currentIndex = 0
    private var isPlaying = false
    private var isLooping = true
    private var isReversed = false
    private var crossfadeEnabled = true
    private var delayMs = 200
    private var isExporting = false

    private val handler = Handler(Looper.getMainLooper())
    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!isPlaying || photos.isEmpty() || _binding == null) return

            val prevIndex = currentIndex
            val nextIndex = if (isReversed) currentIndex - 1 else currentIndex + 1
            when {
                nextIndex >= photos.size -> {
                    if (isLooping) currentIndex = 0 else { stopPlayback(); return }
                }
                nextIndex < 0 -> {
                    if (isLooping) currentIndex = photos.lastIndex else { stopPlayback(); return }
                }
                else -> currentIndex = nextIndex
            }

            displayCurrentFrame(prevIndex = prevIndex, animateFade = crossfadeEnabled)
            handler.postDelayed(this, delayMs.toLong().coerceAtLeast(50L))
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTimelapseBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefs = AppPrefs(requireContext())
        repository = PhotoRepository(requireContext())
        profileRepo = ProfileRepository(requireContext())

        delayMs = prefs.timelapseDelayMs
        crossfadeEnabled = prefs.crossfadeEnabled

        setupControls()
        loadFrames()
    }

    private fun setupControls() {
        binding.btnPlayPause.attachSpringPress(scaleDown = 0.90f)
        binding.btnLoop.attachSpringPress(scaleDown = 0.90f)
        binding.btnReverse.attachSpringPress(scaleDown = 0.90f)
        binding.btnCrossfade.attachSpringPress(scaleDown = 0.94f)
        binding.btnExportMp4.attachSpringPress(scaleDown = 0.94f)
        binding.btnTimelapseProfile.attachSpringPress(scaleDown = 0.94f)
        binding.btnGoCamera.attachSpringPress(scaleDown = 0.94f)

        binding.btnTimelapseProfile.setOnClickListener {
            stopPlayback()
            ProfilePickerDialog.showSwitchDialog(requireContext()) {
                loadFrames()
            }
        }

        binding.btnGoCamera.setOnClickListener {
            (activity as? MainActivity)?.switchToTab(R.id.nav_camera)
        }

        binding.btnPlayPause.setOnClickListener {
            if (photos.size <= 1) return@setOnClickListener
            if (isPlaying) stopPlayback() else startPlayback()
        }

        binding.btnLoop.setOnClickListener {
            isLooping = !isLooping
            updateToggleTints()
        }

        binding.btnReverse.setOnClickListener {
            isReversed = !isReversed
            updateToggleTints()
        }

        binding.btnCrossfade.setOnClickListener {
            crossfadeEnabled = !crossfadeEnabled
            prefs.crossfadeEnabled = crossfadeEnabled
            updateToggleTints()
        }

        binding.btnExportMp4.setOnClickListener {
            exportMp4Video()
        }

        updateToggleTints()

        binding.seekFrame.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(slider: Slider) {
                if (isPlaying) stopPlayback()
            }

            override fun onStopTrackingTouch(slider: Slider) {}
        })

        binding.seekFrame.addOnChangeListener { _, value, fromUser ->
            if (fromUser && photos.isNotEmpty()) {
                val prev = currentIndex
                currentIndex = value.toInt().coerceIn(0, photos.lastIndex)
                displayCurrentFrame(prevIndex = prev, animateFade = false)
            }
        }

        // Speed slider in ms (50..1000)
        binding.seekSpeedMs.value = delayMs.toFloat().coerceIn(50f, 1000f)
        updateSpeedLabel()
        syncSpeedChip()

        binding.seekSpeedMs.addOnChangeListener { _, value, fromUser ->
            delayMs = value.toInt().coerceIn(50, 1000)
            if (fromUser) {
                prefs.timelapseDelayMs = delayMs
                syncSpeedChip()
            }
            updateSpeedLabel()
        }

        binding.chip50ms.setOnClickListener { setSpeedPreset(50) }
        binding.chip100ms.setOnClickListener { setSpeedPreset(100) }
        binding.chip200ms.setOnClickListener { setSpeedPreset(200) }
        binding.chip500ms.setOnClickListener { setSpeedPreset(500) }
    }

    private fun setSpeedPreset(ms: Int) {
        delayMs = ms
        prefs.timelapseDelayMs = ms
        binding.seekSpeedMs.value = ms.toFloat()
        updateSpeedLabel()
    }

    private fun syncSpeedChip() {
        val chipId = when (delayMs) {
            50 -> R.id.chip50ms
            100 -> R.id.chip100ms
            200 -> R.id.chip200ms
            500 -> R.id.chip500ms
            else -> View.NO_ID
        }
        if (chipId != View.NO_ID) {
            binding.chipGroupSpeed.check(chipId)
        } else {
            binding.chipGroupSpeed.clearCheck()
        }
    }

    private fun updateSpeedLabel() {
        val fps = (1000f / delayMs.coerceAtLeast(1)).roundToInt().coerceAtLeast(1)
        binding.tvSpeedLabel.text = getString(R.string.timelapse_speed_ms_format, delayMs, fps)
    }

    private fun updateToggleTints() {
        val ctx = requireContext()
        val loopIcon = if (isLooping) R.color.accent_cyan else R.color.text_secondary
        val loopBg = if (isLooping) R.color.accent_cyan_dim else R.color.surface_elevated
        binding.btnLoop.iconTint = ColorStateList.valueOf(ContextCompat.getColor(ctx, loopIcon))
        binding.btnLoop.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, loopBg))

        val revIcon = if (isReversed) R.color.accent_violet_light else R.color.text_secondary
        val revBg = if (isReversed) R.color.accent_violet_dim else R.color.surface_elevated
        binding.btnReverse.iconTint = ColorStateList.valueOf(ContextCompat.getColor(ctx, revIcon))
        binding.btnReverse.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, revBg))

        val cfBg = if (crossfadeEnabled) R.color.accent_cyan_dim else R.color.surface_elevated
        val cfText = if (crossfadeEnabled) R.color.on_secondary_container else R.color.text_secondary
        val cfIcon = if (crossfadeEnabled) R.color.accent_cyan else R.color.text_secondary
        binding.btnCrossfade.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, cfBg))
        binding.btnCrossfade.setTextColor(ContextCompat.getColor(ctx, cfText))
        binding.btnCrossfade.iconTint = ColorStateList.valueOf(ContextCompat.getColor(ctx, cfIcon))
    }

    private fun loadFrames() {
        val active = profileRepo.getActiveProfile()
        binding.btnTimelapseProfile.text = active.name

        photos = repository.getPhotosChronological(active.id)
        if (photos.isEmpty()) {
            binding.playerContainer.isVisible = false
            binding.emptyState.isVisible = true
            binding.tvFrameBadge.isVisible = false
            return
        }

        binding.playerContainer.isVisible = true
        binding.emptyState.isVisible = false
        binding.tvFrameBadge.isVisible = true
        binding.tvSinglePhotoHint.isVisible = photos.size == 1

        if (photos.size <= 1) {
            binding.seekFrame.isEnabled = false
            binding.seekFrame.valueFrom = 0f
            binding.seekFrame.valueTo = 1f
            binding.seekFrame.value = 0f
        } else {
            binding.seekFrame.isEnabled = true
            binding.seekFrame.valueFrom = 0f
            binding.seekFrame.valueTo = photos.lastIndex.toFloat()
            binding.seekFrame.stepSize = 1f
        }

        currentIndex = if (isReversed) photos.lastIndex else 0

        val maxDim = when {
            photos.size <= 30 -> 900
            photos.size <= 80 -> 680
            photos.size <= 160 -> 500
            else -> 360
        }

        binding.progressLoading.isVisible = true
        viewLifecycleOwner.lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                photos.map { photo -> repository.decodeScaledBitmap(photo.path, maxDim) }
                    .toMutableList()
            }
            if (_binding == null) {
                loaded.forEach { it?.recycle() }
                return@launch
            }
            releaseBitmaps()
            frames = loaded
            binding.progressLoading.isVisible = false
            displayCurrentFrame(prevIndex = currentIndex, animateFade = false)
            if (photos.size > 1) {
                startPlayback()
            }
        }
    }

    private fun displayCurrentFrame(prevIndex: Int, animateFade: Boolean) {
        if (photos.isEmpty() || _binding == null) return
        val index = currentIndex.coerceIn(0, photos.lastIndex)
        val photo = photos[index]
        val currBmp = frames.getOrNull(index)
        val prevBmp = frames.getOrNull(prevIndex)

        if (currBmp != null && !currBmp.isRecycled) {
            if (animateFade && prevBmp != null && !prevBmp.isRecycled && prevIndex != index) {
                binding.ivTimelapsePrev.setImageBitmap(prevBmp)
                binding.ivTimelapseFrame.animate().cancel()
                binding.ivTimelapseFrame.alpha = 0f
                binding.ivTimelapseFrame.setImageBitmap(currBmp)
                val fadeDuration = (delayMs * 0.65f).toLong().coerceIn(35L, 260L)
                binding.ivTimelapseFrame.animate()
                    .alpha(1f)
                    .setDuration(fadeDuration)
                    .start()
            } else {
                binding.ivTimelapseFrame.animate().cancel()
                binding.ivTimelapseFrame.alpha = 1f
                binding.ivTimelapseFrame.setImageBitmap(currBmp)
            }
        }

        binding.tvFrameDay.text = getString(R.string.day_badge_format, photo.dayNumber)
        binding.tvFrameDate.text = repository.formatDisplayDate(photo.dateKey)
        binding.tvFrameBadge.text = getString(
            R.string.timelapse_day_counter,
            photo.dayNumber,
            photos.size
        )
        if (photos.size > 1) {
            binding.seekFrame.value = index.toFloat().coerceIn(
                binding.seekFrame.valueFrom,
                binding.seekFrame.valueTo
            )
        }
    }

    private fun exportMp4Video() {
        if (isExporting) return
        if (photos.size < 2) {
            Toast.makeText(requireContext(), R.string.timelapse_export_need_two, Toast.LENGTH_SHORT).show()
            return
        }

        stopPlayback()
        isExporting = true
        binding.exportProgressOverlay.isVisible = true
        binding.tvExportProgress.text = getString(R.string.timelapse_exporting, 0)
        binding.btnExportMp4.isEnabled = false

        val exportPhotos = if (isReversed) photos.reversed() else photos
        val activeProfile = profileRepo.getActiveProfile()

        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    Mp4Exporter.exportToGallery(
                        context = requireContext().applicationContext,
                        photos = exportPhotos,
                        repository = repository,
                        aspectRatio = prefs.aspectRatio,
                        delayMs = delayMs,
                        crossfade = crossfadeEnabled,
                        profileName = activeProfile.name,
                        onProgress = { pct ->
                            activity?.runOnUiThread {
                                _binding?.tvExportProgress?.text =
                                    getString(R.string.timelapse_exporting, pct)
                            }
                        }
                    )
                }
            }
            isExporting = false
            if (_binding == null) return@launch
            binding.exportProgressOverlay.isVisible = false
            binding.btnExportMp4.isEnabled = true

            if (result.isSuccess) {
                val videoUri = result.getOrThrow()
                showExportDoneDialog(videoUri)
            } else {
                Toast.makeText(requireContext(), R.string.timelapse_export_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun showExportDoneDialog(videoUri: Uri) {
        MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_DailyFrame_Dialog)
            .setTitle(R.string.timelapse_export_mp4)
            .setMessage(R.string.timelapse_export_success)
            .setPositiveButton(R.string.timelapse_share) { _, _ ->
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "video/mp4"
                    putExtra(Intent.EXTRA_STREAM, videoUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(shareIntent, getString(R.string.timelapse_share)))
            }
            .setNegativeButton(R.string.btn_close, null)
            .show()
    }

    private fun startPlayback() {
        if (photos.size <= 1) return
        isPlaying = true
        binding.btnPlayPause.setImageResource(R.drawable.ic_pause)
        binding.btnPlayPause.contentDescription = getString(R.string.timelapse_pause)
        handler.removeCallbacks(frameRunnable)
        handler.postDelayed(frameRunnable, delayMs.toLong().coerceAtLeast(50L))
    }

    private fun stopPlayback() {
        isPlaying = false
        handler.removeCallbacks(frameRunnable)
        _binding?.btnPlayPause?.setImageResource(R.drawable.ic_play)
        _binding?.btnPlayPause?.contentDescription = getString(R.string.timelapse_play)
    }

    private fun releaseBitmaps() {
        frames.forEach { bmp ->
            if (bmp != null && !bmp.isRecycled) bmp.recycle()
        }
        frames.clear()
    }

    override fun onPause() {
        super.onPause()
        stopPlayback()
    }

    override fun onDestroyView() {
        stopPlayback()
        releaseBitmaps()
        super.onDestroyView()
        _binding = null
    }
}
