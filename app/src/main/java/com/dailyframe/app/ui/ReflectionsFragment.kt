package com.dailyframe.app.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.dailyframe.app.R
import com.dailyframe.app.data.PhotoRepository
import com.dailyframe.app.data.ProfileRepository
import com.dailyframe.app.data.ReflectionEntry
import com.dailyframe.app.data.ReflectionRepository
import com.dailyframe.app.databinding.FragmentReflectionsBinding
import com.dailyframe.app.databinding.ItemReflectionBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReflectionsFragment : Fragment() {

    private var _binding: FragmentReflectionsBinding? = null
    private val binding get() = _binding!!

    private lateinit var reflectionRepo: ReflectionRepository
    private lateinit var photoRepo: PhotoRepository
    private lateinit var profileRepo: ProfileRepository
    private lateinit var adapter: ReflectionsAdapter

    private var allEntries: List<ReflectionEntry> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentReflectionsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        reflectionRepo = ReflectionRepository(requireContext())
        photoRepo = PhotoRepository(requireContext())
        profileRepo = ProfileRepository(requireContext())

        binding.btnRefBack.attachSpringPress(scaleDown = 0.90f)
        binding.btnRefBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.btnAddTodayReflection.attachSpringPress(scaleDown = 0.90f)
        binding.btnAddTodayReflection.setOnClickListener {
            val activeId = profileRepo.getActiveProfile().id
            val today = photoRepo.todayKey()
            val existing = reflectionRepo.getByDate(activeId, today)
            ReflectionDialog.show(
                context = requireContext(),
                profileId = activeId,
                dateKey = today,
                existing = existing,
                startInEditor = true
            ) { loadReflections() }
        }

        adapter = ReflectionsAdapter(
            onEdit = { entry ->
                val activeId = profileRepo.getActiveProfile().id
                ReflectionDialog.show(
                    context = requireContext(),
                    profileId = activeId,
                    dateKey = entry.dateKey,
                    existing = entry,
                    startInEditor = true
                ) { loadReflections() }
            },
            onDelete = { entry ->
                val activeId = profileRepo.getActiveProfile().id
                MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_DailyFrame_Dialog)
                    .setTitle(R.string.delete)
                    .setMessage(R.string.reflection_delete_confirm)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.delete) { _, _ ->
                        reflectionRepo.delete(activeId, entry.dateKey)
                        Toast.makeText(requireContext(), R.string.reflection_deleted, Toast.LENGTH_SHORT).show()
                        loadReflections()
                    }
                    .show()
            }
        )

        binding.rvReflections.layoutManager = LinearLayoutManager(requireContext())
        binding.rvReflections.adapter = adapter

        binding.etSearchReflections.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                applyFilter(s?.toString().orEmpty())
            }
        })

        loadReflections()
    }

    private fun loadReflections() {
        val activeId = profileRepo.getActiveProfile().id
        allEntries = reflectionRepo.getAll(activeId)
        applyFilter(binding.etSearchReflections.text?.toString().orEmpty())
    }

    private fun applyFilter(query: String) {
        val q = query.trim().lowercase()
        val filtered = if (q.isEmpty()) {
            allEntries
        } else {
            allEntries.filter {
                it.answer.lowercase().contains(q) ||
                    it.question.lowercase().contains(q) ||
                    it.dateKey.contains(q)
            }
        }
        adapter.submit(filtered)
        binding.rvReflections.isVisible = filtered.isNotEmpty()
        binding.emptyReflections.isVisible = filtered.isEmpty()
    }

    private inner class ReflectionsAdapter(
        private val onEdit: (ReflectionEntry) -> Unit,
        private val onDelete: (ReflectionEntry) -> Unit
    ) : RecyclerView.Adapter<ReflectionsAdapter.VH>() {

        private var items: List<ReflectionEntry> = emptyList()

        fun submit(newItems: List<ReflectionEntry>) {
            items = newItems
            notifyDataSetChanged()
        }

        inner class VH(val b: ItemReflectionBinding) : RecyclerView.ViewHolder(b.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val b = ItemReflectionBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return VH(b)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val entry = items[position]
            val b = holder.b
            b.tvRefDate.text = photoRepo.formatDisplayDate(entry.dateKey)
            b.tvRefQuestion.text = entry.question
            b.tvRefAnswer.text = entry.answer
            b.btnRefEdit.setOnClickListener { onEdit(entry) }
            b.btnRefDelete.setOnClickListener { onDelete(entry) }

            val activeId = profileRepo.getActiveProfile().id
            val photo = photoRepo.getPhotosChronological(activeId).find { it.dateKey == entry.dateKey }
            if (photo != null) {
                b.thumbCard.isVisible = true
                b.ivRefThumb.setImageDrawable(null)
                viewLifecycleOwner.lifecycleScope.launch {
                    val bmp = withContext(Dispatchers.IO) {
                        photoRepo.decodeScaledBitmap(photo.path, 220)
                    }
                    if (bmp != null) {
                        b.ivRefThumb.setImageBitmap(bmp)
                    }
                }
            } else {
                b.thumbCard.isVisible = false
            }
        }

        override fun getItemCount(): Int = items.size
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
