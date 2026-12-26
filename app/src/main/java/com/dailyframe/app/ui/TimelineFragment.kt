package com.dailyframe.app.ui

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import com.dailyframe.app.R
import com.dailyframe.app.data.AppPrefs
import com.dailyframe.app.data.DailyPhoto
import com.dailyframe.app.data.PhotoRepository
import com.dailyframe.app.data.ProfileRepository
import com.dailyframe.app.databinding.DialogPhotoPreviewBinding
import com.dailyframe.app.databinding.FragmentTimelineBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TimelineFragment : Fragment() {

    private var _binding: FragmentTimelineBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefs: AppPrefs
    private lateinit var repository: PhotoRepository
    private lateinit var profileRepo: ProfileRepository
    private lateinit var adapter: TimelineAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTimelineBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefs = AppPrefs(requireContext())
        repository = PhotoRepository(requireContext())
        profileRepo = ProfileRepository(requireContext())

        adapter = TimelineAdapter(repository, viewLifecycleOwner.lifecycleScope) { photo ->
            showPhotoPreviewDialog(photo)
        }

        binding.rvTimeline.layoutManager = GridLayoutManager(requireContext(), 3)
        binding.rvTimeline.adapter = adapter

        binding.btnTimelineProfile.attachSpringPress(scaleDown = 0.94f)
        binding.btnTimelineProfile.setOnClickListener {
            ProfilePickerDialog.showSwitchDialog(requireContext()) {
                refreshData()
            }
        }

        binding.btnToggleSort.attachSpringPress(scaleDown = 0.94f)
        binding.btnTimelineSettings.attachSpringPress(scaleDown = 0.90f)
        binding.btnTimelineSettings.setOnClickListener {
            (activity as? com.dailyframe.app.MainActivity)?.openSettings()
        }
        binding.btnToggleSort.setOnClickListener {
            prefs.sortNewestFirst = !prefs.sortNewestFirst
            refreshData()
        }

        refreshData()
    }

    private fun refreshData() {
        val active = profileRepo.getActiveProfile()
        binding.btnTimelineProfile.text = active.name

        val chronological = repository.getPhotosChronological(active.id)
        val displayList = if (prefs.sortNewestFirst) chronological.reversed() else chronological

        binding.btnToggleSort.setText(
            if (prefs.sortNewestFirst) R.string.sort_newest else R.string.sort_oldest
        )

        val realPhotos = repository.getRealPhotosChronological(active.id)
        binding.tvStatTotal.text = realPhotos.size.toString()
        binding.tvStatStreak.text = if (realPhotos.isEmpty()) "0" else repository.calculateCurrentStreak(active.id).toString()
        binding.tvStatFirstDay.text = realPhotos.firstOrNull()?.let {
            repository.formatDisplayDate(it.dateKey)
        } ?: "—"

        binding.emptyTimeline.isVisible = displayList.isEmpty()
        binding.rvTimeline.isVisible = displayList.isNotEmpty()

        val ghostPath = repository.getGhostReferenceFile(active.id)?.absolutePath
        adapter.submitList(displayList, ghostPath)
    }

    private fun showPhotoPreviewDialog(photo: DailyPhoto) {
        val activeId = profileRepo.getActiveProfile().id
        val dialog = Dialog(requireContext())
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val previewBinding = DialogPhotoPreviewBinding.inflate(layoutInflater)
        dialog.setContentView(previewBinding.root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.92).toInt(),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        previewBinding.tvPreviewDay.text = getString(R.string.day_badge_format, photo.dayNumber)
        previewBinding.tvPreviewDate.text = repository.formatDisplayDate(photo.dateKey)

        viewLifecycleOwner.lifecycleScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                repository.decodeScaledBitmap(photo.path, 1080)
            }
            if (bitmap != null) {
                previewBinding.ivPreviewPhoto.setImageBitmap(bitmap)
            }
        }

        previewBinding.btnClosePreview.setOnClickListener { dialog.dismiss() }

        previewBinding.btnUseAsGhost.setOnClickListener {
            repository.setGhostReference(photo.path, activeId)
            prefs.ghostEnabled = true
            Toast.makeText(requireContext(), R.string.ghost_ref_updated, Toast.LENGTH_SHORT).show()
            refreshData()
            dialog.dismiss()
        }

        previewBinding.btnDeletePhoto.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_DailyFrame_Dialog)
                .setTitle(R.string.delete_confirm_title)
                .setMessage(R.string.delete_confirm_desc)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete) { _, _ ->
                    if (repository.deletePhoto(photo, activeId)) {
                        Toast.makeText(requireContext(), R.string.photo_deleted, Toast.LENGTH_SHORT)
                            .show()
                        refreshData()
                    }
                    dialog.dismiss()
                }
                .show()
        }

        dialog.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
