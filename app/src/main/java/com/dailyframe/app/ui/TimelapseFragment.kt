package com.dailyframe.app.ui

import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.dailyframe.app.MainActivity
import com.dailyframe.app.R
import com.dailyframe.app.data.AppPrefs
import com.dailyframe.app.data.DailyPhoto
import com.dailyframe.app.data.PhotoRepository
import com.dailyframe.app.databinding.FragmentTimelapseBinding
import com.google.android.material.slider.Slider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TimelapseFragment : Fragment() {

    private var _binding: FragmentTimelapseBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefs: AppPrefs
    private lateinit var repository: PhotoRepository

    private var photos: List<DailyPhoto> = emptyList()
    private var frames: MutableList<Bitmap?> = mutableListOf()

    private var currentIndex = 0
    private var isPlaying = false
    private var isLooping = true
    private var isReversed = false
    private var fps = 6

    private val handler = Handler(Looper.getMainLooper())
    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!isPlaying || photos.isEmpty() || _binding == null) return

            val nextIndex = if (isReversed) currentIndex - 1 else currentIndex + 1
            when {
                nextIndex >= photos.size -> {
                    if (isLooping) {
                        currentIndex = 0
                    } else {
                        stopPlayback()
                        return
                    }
                }
                nextIndex < 0 -> {
                    if (isLooping) {
                        currentIndex = photos.lastIndex
                    } else {
                        stopPlayback()
                        return
                    }
                }
                else -> currentIndex = nextIndex
            }

            displayCurrentFrame()
            val delayMs = (1000L / fps.coerceAtLeast(1)).coerceAtLeast(33L)
            handler.postDelayed(this, delayMs)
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
        fps = prefs.timelapseFps

        setupControls()
        loadFrames()
    }

    private fun setupControls() {
        binding.btnPlayPause.attachSpringPress(scaleDown = 0.90f)
        binding.btnLoop.attachSpringPress(scaleDown = 0.90f)
        binding.btnReverse.attachSpringPress(scaleDown = 0.90f)
        binding.btnGoCamera.attachSpringPress(scaleDown = 0.94f)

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
        updateToggleTints()

        binding.seekFrame.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(slider: Slider) {
                if (isPlaying) stopPlayback()
            }

            override fun onStopTrackingTouch(slider: Slider) {}
        })

        binding.seekFrame.addOnChangeListener { _, value, fromUser ->
            if (fromUser && photos.isNotEmpty()) {
                currentIndex = value.toInt().coerceIn(0, photos.lastIndex)
                displayCurrentFrame()
            }
        }

        // FPS M3 Slider (1..24)
        binding.seekFps.value = fps.toFloat().coerceIn(1f, 24f)
        updateFpsLabel()
        syncFpsChip()

        binding.seekFps.addOnChangeListener { _, value, fromUser ->
            fps = value.toInt().coerceIn(1, 24)
            if (fromUser) {
                prefs.timelapseFps = fps
                syncFpsChip()
            }
            updateFpsLabel()
        }

        binding.chipFps2.setOnClickListener { setFpsPreset(2) }
        binding.chipFps4.setOnClickListener { setFpsPreset(4) }
        binding.chipFps8.setOnClickListener { setFpsPreset(8) }
        binding.chipFps12.setOnClickListener { setFpsPreset(12) }
        binding.chipFps24.setOnClickListener { setFpsPreset(24) }
    }

    private fun setFpsPreset(targetFps: Int) {
        fps = targetFps
        prefs.timelapseFps = targetFps
        binding.seekFps.value = targetFps.toFloat()
        updateFpsLabel()
    }

    private fun syncFpsChip() {
        val chipId = when (fps) {
            2 -> R.id.chipFps2
            4 -> R.id.chipFps4
            8 -> R.id.chipFps8
            12 -> R.id.chipFps12
            24 -> R.id.chipFps24
            else -> View.NO_ID
        }
        if (chipId != View.NO_ID) {
            binding.chipGroupFps.check(chipId)
        } else {
            binding.chipGroupFps.clearCheck()
        }
    }

    private fun updateFpsLabel() {
        binding.tvFpsLabel.text = getString(R.string.timelapse_fps_label, fps)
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
    }

    private fun loadFrames() {
        photos = repository.getPhotosChronological()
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
                photos.map { photo ->
                    repository.decodeScaledBitmap(photo.path, maxDim)
                }.toMutableList()
            }
            if (_binding == null) {
                loaded.forEach { it?.recycle() }
                return@launch
            }
            releaseBitmaps()
            frames = loaded
            binding.progressLoading.isVisible = false
            displayCurrentFrame()
            if (photos.size > 1) {
                startPlayback()
            }
        }
    }

    private fun displayCurrentFrame() {
        if (photos.isEmpty() || _binding == null) return
        val index = currentIndex.coerceIn(0, photos.lastIndex)
        val photo = photos[index]
        val bitmap = frames.getOrNull(index)

        if (bitmap != null && !bitmap.isRecycled) {
            binding.ivTimelapseFrame.setImageBitmap(bitmap)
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

    private fun startPlayback() {
        if (photos.size <= 1) return
        isPlaying = true
        binding.btnPlayPause.setImageResource(R.drawable.ic_pause)
        binding.btnPlayPause.contentDescription = getString(R.string.timelapse_pause)
        handler.removeCallbacks(frameRunnable)
        val delayMs = (1000L / fps.coerceAtLeast(1)).coerceAtLeast(33L)
        handler.postDelayed(frameRunnable, delayMs)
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
