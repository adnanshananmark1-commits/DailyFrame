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
import com.dailyframe.app.MainActivity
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class TimelineFragment : Fragment() {

    private var _binding: FragmentTimelineBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefs: AppPrefs
    private lateinit var repository: PhotoRepository
    private lateinit var profileRepo: ProfileRepository
    private lateinit var adapter: TimelineAdapter
    private lateinit var calendarAdapter: CalendarAdapter

    private var showingCalendar = false
    private val calendarCursor: Calendar = Calendar.getInstance()
    private val monthFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
    private val dateKeyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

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

        calendarAdapter = CalendarAdapter(repository, viewLifecycleOwner.lifecycleScope) { cell ->
            if (cell.photo != null) {
                showPhotoPreviewDialog(cell.photo)
            } else if (cell.isToday) {
                (activity as? MainActivity)?.switchToTab(R.id.nav_camera)
            } else {
                Toast.makeText(requireContext(), R.string.calendar_empty_day, Toast.LENGTH_SHORT).show()
            }
        }
        binding.rvCalendar.layoutManager = GridLayoutManager(requireContext(), 7)
        binding.rvCalendar.adapter = calendarAdapter

        binding.btnTimelineProfile.attachSpringPress(scaleDown = 0.94f)
        binding.btnTimelineProfile.setOnClickListener {
            ProfilePickerDialog.showSwitchDialog(requireContext()) { refreshData() }
        }

        binding.btnTimelineSettings.attachSpringPress(scaleDown = 0.90f)
        binding.btnTimelineSettings.setOnClickListener {
            (activity as? MainActivity)?.openSettings()
        }

        binding.cardAchievements.attachSpringPress(scaleDown = 0.95f)
        binding.cardAchievements.setOnClickListener {
            (activity as? MainActivity)?.openAchievements()
        }

        binding.cardReflections.attachSpringPress(scaleDown = 0.95f)
        binding.cardReflections.setOnClickListener {
            (activity as? MainActivity)?.openReflections()
        }

        binding.toggleViewMode.check(R.id.btnViewGrid)
        binding.toggleViewMode.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            showingCalendar = (checkedId == R.id.btnViewCalendar)
            applyViewMode()
        }

        binding.btnPrevMonth.setOnClickListener {
            calendarCursor.add(Calendar.MONTH, -1)
            renderCalendar(repository.getPhotosChronological(profileRepo.getActiveProfile().id))
        }
        binding.btnNextMonth.setOnClickListener {
            calendarCursor.add(Calendar.MONTH, 1)
            renderCalendar(repository.getPhotosChronological(profileRepo.getActiveProfile().id))
        }

        binding.btnToggleSort.setOnClickListener {
            prefs.sortNewestFirst = !prefs.sortNewestFirst
            refreshData()
        }

        refreshData()
    }

    private fun applyViewMode() {
        val hasAny = adapter.itemCount > 0
        binding.btnToggleSort.isVisible = !showingCalendar && hasAny
        binding.rvTimeline.isVisible = !showingCalendar && hasAny
        binding.calendarContainer.isVisible = showingCalendar
        binding.emptyTimeline.isVisible = !showingCalendar && !hasAny
    }

    private fun refreshData() {
        val active = profileRepo.getActiveProfile()
        binding.btnTimelineProfile.text = active.name

        val chronological = repository.getPhotosChronological(active.id)
        val displayList = if (prefs.sortNewestFirst) chronological.reversed() else chronological

        binding.btnToggleSort.setText(
            if (prefs.sortNewestFirst) R.string.sort_newest else R.string.sort_oldest
        )

        val stats = repository.calculateProgressStats(active.id)
        binding.tvStatTotal.text = stats.totalPhotos.toString()
        binding.tvStatStreak.text = stats.currentStreak.toString()
        binding.tvStatLongest.text = stats.longestStreak.toString()
        binding.tvStatCompletion.text = "${stats.completionPercent}%"
        binding.tvStatFirstDay.text = if (stats.firstDateKey != null && stats.latestDateKey != null) {
            "${repository.formatDisplayDate(stats.firstDateKey)}  →  ${repository.formatDisplayDate(stats.latestDateKey)}"
        } else {
            "—"
        }

        val achStates = com.dailyframe.app.data.AchievementManager(requireContext()).getAllStates(active.id)
        val achUnlocked = achStates.count { it.unlocked }
        binding.tvAchCardCount.text = "$achUnlocked / ${achStates.size}"

        val refRepo = com.dailyframe.app.data.ReflectionRepository(requireContext())
        val todayRef = refRepo.getByDate(active.id, repository.todayKey())
        val totalRefs = refRepo.getAll(active.id).size
        binding.tvRefCardSubtitle.text = when {
            todayRef != null -> todayRef.answer
            totalRefs > 0 -> "$totalRefs • ${getString(R.string.reflection_card_empty)}"
            else -> getString(R.string.reflection_card_empty)
        }

        val ghostPath = repository.getGhostReferenceFile(active.id)?.absolutePath
        adapter.submitList(displayList, ghostPath)

        renderMemories(active.id)
        renderCalendar(chronological)
        applyViewMode()
    }

    private fun renderMemories(profileId: String) {
        val memories = repository.findMemories(profileId)
        val top = memories.firstOrNull()
        if (top == null) {
            binding.memoryCard.isVisible = false
            return
        }
        binding.memoryCard.isVisible = true
        binding.tvMemoryTitle.text = if (top.isExactMatch) {
            "${getString(R.string.memories_title)} • ${getString(top.labelResId)}"
        } else {
            "${getString(R.string.memories_title)} • ${getString(R.string.stats_days_suffix, top.daysAgo)}"
        }
        binding.tvMemoryDate.text = repository.formatDisplayDate(top.photo.dateKey)
        binding.btnMemoryCompare.setOnClickListener {
            (activity as? MainActivity)?.switchToTab(R.id.nav_compare)
        }
        binding.memoryCard.setOnClickListener { showPhotoPreviewDialog(top.photo) }

        viewLifecycleOwner.lifecycleScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                repository.decodeScaledBitmap(top.photo.path, 220)
            }
            if (_binding != null && bmp != null) {
                binding.ivMemoryThumb.setImageBitmap(bmp)
            }
        }
    }

    private fun renderCalendar(photos: List<DailyPhoto>) {
        val byKey = photos.associateBy { it.dateKey }
        val todayKey = repository.todayKey()

        binding.tvCalendarMonth.text = monthFormat.format(calendarCursor.time)

        val cal = (calendarCursor.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val firstDayOffset = cal.get(Calendar.DAY_OF_WEEK) - 1
        val maxDays = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

        val cells = mutableListOf<CalendarDayCell>()
        repeat(firstDayOffset) {
            cells.add(CalendarDayCell(null, null, null, false))
        }

        var capturedCount = 0
        for (day in 1..maxDays) {
            cal.set(Calendar.DAY_OF_MONTH, day)
            val key = dateKeyFormat.format(cal.time)
            val p = byKey[key]
            if (p != null) capturedCount++
            cells.add(CalendarDayCell(day, key, p, key == todayKey))
        }

        val pct = ((capturedCount.toFloat() / maxDays.coerceAtLeast(1)) * 100f).toInt()
        binding.tvCalendarMonthStats.text = "$capturedCount / $maxDays  •  $pct%"
        calendarAdapter.submitCells(cells)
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

        previewBinding.btnSharePhoto.setOnClickListener {
            ShareHelper.showSharePhotoDialog(requireContext(), photo.file)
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
