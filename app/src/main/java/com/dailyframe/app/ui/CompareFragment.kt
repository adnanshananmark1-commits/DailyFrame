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
import com.dailyframe.app.databinding.FragmentCompareBinding
import com.dailyframe.app.media.Mp4Exporter
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Unified Compare & Timelapse Studio with 3 modes:
 * 1) Auto Timelapse (50ms / 100ms / 200ms / 500ms + Crossfade + Export MP4)
 * 2) Manual Scrub (drag slider with your finger to flip frame-by-frame)
 * 3) Before / After (interactive split curtain slider between any 2 days)
 */
class CompareFragment : Fragment() {

    private enum class Mode { TIMELAPSE, SCRUB, SPLIT }

    private var _binding: FragmentCompareBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefs: AppPrefs
    private lateinit var repository: PhotoRepository
    private lateinit var profileRepo: ProfileRepository

    private var mode = Mode.TIMELAPSE
    private var photos: List<DailyPhoto> = emptyList()
    private var frames: MutableList<Bitmap?> = mutableListOf()

    private var currentIndex = 0
    private var beforeIndex = 0
    private var afterIndex = 0

    private var isPlaying = false
    private var isLooping = true
    private var isReversed = false
    private var crossfadeEnabled = true
    private var delayMs = 200
    private var isExporting = false
    private var suppressModeListener = false

    private val handler = Handler(Looper.getMainLooper())
    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!isPlaying || mode != Mode.TIMELAPSE || photos.isEmpty() || _binding == null) return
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
            displayFrame(prevIndex = prevIndex, animateFade = crossfadeEnabled)
            handler.postDelayed(this, delayMs.toLong().coerceAtLeast(50L))
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCompareBinding.inflate(inflater, container, false)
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
        loadProfilePhotos()
    }

    private fun setupControls() {
        binding.btnCompareProfile.attachSpringPress(scaleDown = 0.94f)
        binding.btnCompareSettings.attachSpringPress(scaleDown = 0.90f)
        binding.btnPlayPause.attachSpringPress(scaleDown = 0.90f)
        binding.btnLoop.attachSpringPress(scaleDown = 0.90f)
        binding.btnReverse.attachSpringPress(scaleDown = 0.90f)
        binding.btnCrossfade.attachSpringPress(scaleDown = 0.94f)
        binding.btnExportMp4.attachSpringPress(scaleDown = 0.94f)
        binding.btnPickBefore.attachSpringPress(scaleDown = 0.94f)
        binding.btnPickAfter.attachSpringPress(scaleDown = 0.94f)
        binding.btnSwapCompare.attachSpringPress(scaleDown = 0.90f)

        binding.btnCompareSettings.setOnClickListener {
            (activity as? MainActivity)?.openSettings()
        }
        binding.btnCompareGoCamera.attachSpringPress(scaleDown = 0.94f)
        binding.btnCompareGoCamera.setOnClickListener {
            (activity as? MainActivity)?.switchToTab(R.id.nav_camera)
        }

        binding.btnCompareProfile.setOnClickListener {
            stopPlayback()
            ProfilePickerDialog.showSwitchDialog(requireContext()) {
                loadProfilePhotos()
            }
        }

        suppressModeListener = true
        binding.toggleCompareMode.check(R.id.btnModeTimelapse)
        suppressModeListener = false

        binding.toggleCompareMode.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked || suppressModeListener) return@addOnButtonCheckedListener
            val nextMode = when (checkedId) {
                R.id.btnModeScrub -> Mode.SCRUB
                R.id.btnModeSplit -> Mode.SPLIT
                else -> Mode.TIMELAPSE
            }
            applyMode(nextMode)
        }

        // Timelapse controls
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
        binding.btnExportMp4.setOnClickListener { exportMp4Video() }
        updateToggleTints()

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

        // Manual scrub slider
        binding.seekManualScrub.addOnChangeListener { _, value, fromUser ->
            if (fromUser && photos.isNotEmpty()) {
                val prev = currentIndex
                currentIndex = value.toInt().coerceIn(0, photos.lastIndex)
                displayFrame(prevIndex = prev, animateFade = false)
            }
        }

        // Split curtain controls
        binding.btnPickBefore.setOnClickListener { showPhotoSelector(isBefore = true) }
        binding.btnPickAfter.setOnClickListener { showPhotoSelector(isBefore = false) }
        binding.btnSwapCompare.setOnClickListener {
            if (photos.size >= 2) {
                val tmp = beforeIndex
                beforeIndex = afterIndex
                afterIndex = tmp
                renderSplitPair()
            }
        }
    }

    private fun applyMode(newMode: Mode) {
        mode = newMode
        if (newMode != Mode.TIMELAPSE) stopPlayback()

        binding.frameStage.isVisible = (newMode != Mode.SPLIT)
        binding.splitCompareView.isVisible = (newMode == Mode.SPLIT)

        binding.controlsTimelapse.isVisible = (newMode == Mode.TIMELAPSE)
        binding.controlsScrub.isVisible = (newMode == Mode.SCRUB)
        binding.controlsSplit.isVisible = (newMode == Mode.SPLIT)

        if (photos.isEmpty()) return
        when (newMode) {
            Mode.TIMELAPSE -> {
                displayFrame(prevIndex = currentIndex, animateFade = false)
                if (photos.size > 1) startPlayback()
            }
            Mode.SCRUB -> {
                displayFrame(prevIndex = currentIndex, animateFade = false)
            }
            Mode.SPLIT -> {
                renderSplitPair()
            }
        }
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

    private fun loadProfilePhotos() {
        val active = profileRepo.getActiveProfile()
        binding.btnCompareProfile.text = active.name

        photos = repository.getPhotosChronological(active.id)
        val hasEnoughToCompare = photos.size >= 2
        binding.toggleCompareMode.isEnabled = hasEnoughToCompare
        binding.btnModeTimelapse.isEnabled = hasEnoughToCompare
        binding.btnModeScrub.isEnabled = hasEnoughToCompare
        binding.btnModeSplit.isEnabled = hasEnoughToCompare
        binding.toggleCompareMode.alpha = if (hasEnoughToCompare) 1f else 0.45f

        if (!hasEnoughToCompare) {
            binding.studioContainer.isVisible = false
            binding.emptyCompare.isVisible = true
            releaseBitmaps()
            return
        }

        binding.studioContainer.isVisible = true
        binding.emptyCompare.isVisible = false
        currentIndex = 0
        beforeIndex = 0
        afterIndex = photos.lastIndex

        binding.seekManualScrub.valueFrom = 0f
        binding.seekManualScrub.valueTo = photos.lastIndex.toFloat()
        binding.seekManualScrub.stepSize = 1f
        binding.seekManualScrub.value = 0f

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
            applyMode(mode)
        }
    }

    private fun displayFrame(prevIndex: Int, animateFade: Boolean) {
        if (photos.isEmpty() || _binding == null) return
        val index = currentIndex.coerceIn(0, photos.lastIndex)
        val photo = photos[index]
        val currBmp = frames.getOrNull(index)
        val prevBmp = frames.getOrNull(prevIndex)

        if (currBmp != null && !currBmp.isRecycled) {
            if (animateFade && prevBmp != null && !prevBmp.isRecycled && prevIndex != index) {
                binding.ivPrevFrame.setImageBitmap(prevBmp)
                binding.ivCurrFrame.animate().cancel()
                binding.ivCurrFrame.alpha = 0f
                binding.ivCurrFrame.setImageBitmap(currBmp)
                val fadeMs = (delayMs * 0.65f).toLong().coerceIn(35L, 260L)
                binding.ivCurrFrame.animate().alpha(1f).setDuration(fadeMs).start()
            } else {
                binding.ivCurrFrame.animate().cancel()
                binding.ivCurrFrame.alpha = 1f
                binding.ivCurrFrame.setImageBitmap(currBmp)
            }
        }

        binding.tvFrameDay.text = getString(R.string.day_badge_format, photo.dayNumber)
        binding.tvFrameDate.text = repository.formatDisplayDate(photo.dateKey)
        binding.tvFrameBadge.text = getString(
            R.string.timelapse_day_counter,
            photo.dayNumber,
            photos.size
        )
        if (photos.size > 1 && mode == Mode.SCRUB) {
            binding.seekManualScrub.value = index.toFloat().coerceIn(0f, photos.lastIndex.toFloat())
        }
    }

    private fun renderSplitPair() {
        if (photos.size < 2 || _binding == null) return
        val pBefore = photos[beforeIndex.coerceIn(0, photos.lastIndex)]
        val pAfter = photos[afterIndex.coerceIn(0, photos.lastIndex)]
        val beforeBmp = frames.getOrNull(beforeIndex.coerceIn(0, photos.lastIndex))
        val afterBmp = frames.getOrNull(afterIndex.coerceIn(0, photos.lastIndex))

        val beforeText = "${getString(R.string.day_badge_format, pBefore.dayNumber)} • ${repository.formatDisplayDate(pBefore.dateKey)}"
        val afterText = "${getString(R.string.day_badge_format, pAfter.dayNumber)} • ${repository.formatDisplayDate(pAfter.dateKey)}"
        binding.btnPickBefore.text = getString(R.string.day_badge_format, pBefore.dayNumber)
        binding.btnPickAfter.text = getString(R.string.day_badge_format, pAfter.dayNumber)

        binding.splitCompareView.setImages(beforeBmp, afterBmp, beforeText, afterText)
    }

    private fun showPhotoSelector(isBefore: Boolean) {
        if (photos.isEmpty()) return
        val items = photos.map { p ->
            "${getString(R.string.day_badge_format, p.dayNumber)} • ${repository.formatDisplayDate(p.dateKey)}"
        }.toTypedArray()

        val title = if (isBefore) R.string.compare_pick_before else R.string.compare_pick_after
        MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_DailyFrame_Dialog)
            .setTitle(title)
            .setItems(items) { _, which ->
                if (isBefore) beforeIndex = which else afterIndex = which
                renderSplitPair()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private var exportCancelled = false

    private fun exportMp4Video() {
        if (isExporting) return
        if (photos.size < 2) {
            Toast.makeText(requireContext(), R.string.timelapse_export_need_two, Toast.LENGTH_SHORT).show()
            return
        }

        val options = arrayOf(
            getString(R.string.export_quality_720),
            getString(R.string.export_quality_1080)
        )
        MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_DailyFrame_Dialog)
            .setTitle(R.string.export_options_title)
            .setItems(options) { _, which ->
                startMp4Export(highQuality = (which == 1))
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun startMp4Export(highQuality: Boolean) {
        stopPlayback()
        isExporting = true
        exportCancelled = false
        binding.exportProgressOverlay.isVisible = true
        binding.tvExportProgress.text = getString(R.string.timelapse_exporting, 0)
        binding.btnExportMp4.isEnabled = false
        binding.btnCancelExport.setOnClickListener {
            exportCancelled = true
        }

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
                        highQuality = highQuality,
                        isCancelled = { exportCancelled },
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

            if (exportCancelled || result.exceptionOrNull() is java.util.concurrent.CancellationException) {
                Toast.makeText(requireContext(), R.string.export_cancelled, Toast.LENGTH_SHORT).show()
            } else if (result.isSuccess) {
                val videoUri = result.getOrThrow()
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
            } else {
                Toast.makeText(requireContext(), R.string.timelapse_export_failed, Toast.LENGTH_LONG).show()
            }
        }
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
