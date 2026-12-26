package com.dailyframe.app.ui

import android.graphics.Bitmap
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.dailyframe.app.R
import com.dailyframe.app.data.DailyPhoto
import com.dailyframe.app.data.PhotoRepository
import com.dailyframe.app.data.ProfileRepository
import com.dailyframe.app.databinding.FragmentCompareBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CompareFragment : Fragment() {

    private var _binding: FragmentCompareBinding? = null
    private val binding get() = _binding!!

    private lateinit var repository: PhotoRepository
    private lateinit var profileRepo: ProfileRepository

    private var photos: List<DailyPhoto> = emptyList()
    private var beforeIndex = 0
    private var afterIndex = 0
    private var beforeBitmap: Bitmap? = null
    private var afterBitmap: Bitmap? = null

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
        repository = PhotoRepository(requireContext())
        profileRepo = ProfileRepository(requireContext())

        binding.btnCompareProfile.attachSpringPress(scaleDown = 0.94f)
        binding.btnPickBefore.attachSpringPress(scaleDown = 0.94f)
        binding.btnPickAfter.attachSpringPress(scaleDown = 0.94f)
        binding.btnSwapCompare.attachSpringPress(scaleDown = 0.90f)

        binding.btnCompareProfile.setOnClickListener {
            ProfilePickerDialog.showSwitchDialog(requireContext()) {
                loadProfilePhotos()
            }
        }

        binding.btnPickBefore.setOnClickListener { showPhotoSelector(isBefore = true) }
        binding.btnPickAfter.setOnClickListener { showPhotoSelector(isBefore = false) }
        binding.btnSwapCompare.setOnClickListener {
            if (photos.size >= 2) {
                val tmp = beforeIndex
                beforeIndex = afterIndex
                afterIndex = tmp
                renderSelectedPair()
            }
        }

        loadProfilePhotos()
    }

    private fun loadProfilePhotos() {
        val active = profileRepo.getActiveProfile()
        binding.btnCompareProfile.text = active.name

        photos = repository.getPhotosChronological(active.id)
        if (photos.size < 2) {
            binding.compareContainer.isVisible = false
            binding.emptyCompare.isVisible = true
            return
        }

        binding.compareContainer.isVisible = true
        binding.emptyCompare.isVisible = false
        beforeIndex = 0
        afterIndex = photos.lastIndex
        renderSelectedPair()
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
                renderSelectedPair()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun renderSelectedPair() {
        if (photos.size < 2 || _binding == null) return
        val pBefore = photos[beforeIndex.coerceIn(0, photos.lastIndex)]
        val pAfter = photos[afterIndex.coerceIn(0, photos.lastIndex)]

        val beforeText = "${getString(R.string.day_badge_format, pBefore.dayNumber)} • ${repository.formatDisplayDate(pBefore.dateKey)}"
        val afterText = "${getString(R.string.day_badge_format, pAfter.dayNumber)} • ${repository.formatDisplayDate(pAfter.dateKey)}"

        binding.btnPickBefore.text = getString(R.string.day_badge_format, pBefore.dayNumber)
        binding.btnPickAfter.text = getString(R.string.day_badge_format, pAfter.dayNumber)

        viewLifecycleOwner.lifecycleScope.launch {
            val (bmpB, bmpA) = withContext(Dispatchers.IO) {
                val b = repository.decodeScaledBitmap(pBefore.path, 1080)
                val a = repository.decodeScaledBitmap(pAfter.path, 1080)
                b to a
            }
            if (_binding == null) {
                bmpB?.recycle()
                bmpA?.recycle()
                return@launch
            }
            beforeBitmap?.recycle()
            afterBitmap?.recycle()
            beforeBitmap = bmpB
            afterBitmap = bmpA
            binding.splitCompareView.setImages(bmpB, bmpA, beforeText, afterText)
        }
    }

    override fun onDestroyView() {
        beforeBitmap?.recycle()
        afterBitmap?.recycle()
        beforeBitmap = null
        afterBitmap = null
        super.onDestroyView()
        _binding = null
    }
}
