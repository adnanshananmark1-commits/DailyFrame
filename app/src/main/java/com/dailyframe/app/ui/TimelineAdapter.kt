package com.dailyframe.app.ui

import android.graphics.Bitmap
import android.util.LruCache
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.dailyframe.app.R
import com.dailyframe.app.data.DailyPhoto
import com.dailyframe.app.data.PhotoRepository
import com.dailyframe.app.databinding.ItemTimelinePhotoBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TimelineAdapter(
    private val repository: PhotoRepository,
    private val scope: CoroutineScope,
    private val onPhotoClick: (DailyPhoto) -> Unit
) : RecyclerView.Adapter<TimelineAdapter.PhotoViewHolder>() {

    private var items: List<DailyPhoto> = emptyList()
    private var ghostRefPath: String? = null

    private val thumbCache = object : LruCache<String, Bitmap>(16 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    fun submitList(newItems: List<DailyPhoto>, currentGhostPath: String?) {
        items = newItems
        ghostRefPath = currentGhostPath
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PhotoViewHolder {
        val binding = ItemTimelinePhotoBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return PhotoViewHolder(binding)
    }

    override fun onBindViewHolder(holder: PhotoViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class PhotoViewHolder(
        private val binding: ItemTimelinePhotoBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        private var loadJob: Job? = null

        fun bind(photo: DailyPhoto) {
            val ctx = binding.root.context
            binding.tvDayNumber.text = ctx.getString(R.string.day_badge_format, photo.dayNumber)
            binding.tvDate.text = repository.formatDisplayDate(photo.dateKey)
            binding.tvGhostBadge.isVisible = photo.path == ghostRefPath

            binding.root.setOnClickListener { onPhotoClick(photo) }

            loadJob?.cancel()
            val cached = thumbCache.get(photo.path)
            if (cached != null && !cached.isRecycled) {
                binding.ivThumb.setImageBitmap(cached)
            } else {
                binding.ivThumb.setImageDrawable(null)
                val targetPath = photo.path
                loadJob = scope.launch {
                    val bmp = withContext(Dispatchers.IO) {
                        repository.decodeScaledBitmap(targetPath, 360)
                    }
                    if (bmp != null) {
                        thumbCache.put(targetPath, bmp)
                        if (bindingAdapterPosition != RecyclerView.NO_POSITION &&
                            items.getOrNull(bindingAdapterPosition)?.path == targetPath
                        ) {
                            binding.ivThumb.setImageBitmap(bmp)
                        }
                    }
                }
            }
        }
    }
}
