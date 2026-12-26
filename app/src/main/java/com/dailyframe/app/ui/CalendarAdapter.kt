package com.dailyframe.app.ui

import android.graphics.Bitmap
import android.util.LruCache
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.dailyframe.app.R
import com.dailyframe.app.data.DailyPhoto
import com.dailyframe.app.data.PhotoRepository
import com.dailyframe.app.databinding.ItemCalendarDayBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CalendarDayCell(
    val dayOfMonth: Int?,
    val dateKey: String?,
    val photo: DailyPhoto?,
    val isToday: Boolean
)

class CalendarAdapter(
    private val repository: PhotoRepository,
    private val scope: CoroutineScope,
    private val onDayClick: (CalendarDayCell) -> Unit
) : RecyclerView.Adapter<CalendarAdapter.DayViewHolder>() {

    private var cells: List<CalendarDayCell> = emptyList()

    private val thumbCache = object : LruCache<String, Bitmap>(8 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    fun submitCells(newCells: List<CalendarDayCell>) {
        cells = newCells
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DayViewHolder {
        val binding = ItemCalendarDayBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return DayViewHolder(binding)
    }

    override fun onBindViewHolder(holder: DayViewHolder, position: Int) {
        holder.bind(cells[position])
    }

    override fun getItemCount(): Int = cells.size

    inner class DayViewHolder(
        private val binding: ItemCalendarDayBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        private var loadJob: Job? = null

        fun bind(cell: CalendarDayCell) {
            loadJob?.cancel()
            val ctx = binding.root.context

            if (cell.dayOfMonth == null) {
                binding.cardDayCell.visibility = View.INVISIBLE
                return
            }
            binding.cardDayCell.visibility = View.VISIBLE
            binding.tvDayNumberCell.text = cell.dayOfMonth.toString()

            val strokeColor = if (cell.isToday) {
                ContextCompat.getColor(ctx, R.color.accent_violet)
            } else {
                ContextCompat.getColor(ctx, R.color.surface_border)
            }
            binding.cardDayCell.strokeColor = strokeColor
            binding.cardDayCell.strokeWidth = if (cell.isToday) {
                (2 * ctx.resources.displayMetrics.density).toInt()
            } else {
                (1 * ctx.resources.displayMetrics.density).toInt()
            }

            binding.cardDayCell.setOnClickListener { onDayClick(cell) }

            val photo = cell.photo
            if (photo == null) {
                binding.ivDayThumb.isVisible = false
                binding.scrimDay.isVisible = false
                binding.dotEmpty.isVisible = true
                binding.tvDayNumberCell.setTextColor(
                    ContextCompat.getColor(
                        ctx,
                        if (cell.isToday) R.color.accent_violet else R.color.text_secondary
                    )
                )
            } else {
                binding.dotEmpty.isVisible = false
                binding.ivDayThumb.isVisible = true
                binding.scrimDay.isVisible = true
                binding.tvDayNumberCell.setTextColor(
                    ContextCompat.getColor(ctx, R.color.overlay_text_primary)
                )

                val cached = thumbCache.get(photo.path)
                if (cached != null && !cached.isRecycled) {
                    binding.ivDayThumb.setImageBitmap(cached)
                } else {
                    binding.ivDayThumb.setImageDrawable(null)
                    val targetPath = photo.path
                    loadJob = scope.launch {
                        val bmp = withContext(Dispatchers.IO) {
                            repository.decodeScaledBitmap(targetPath, 220)
                        }
                        if (bmp != null) {
                            thumbCache.put(targetPath, bmp)
                            if (bindingAdapterPosition != RecyclerView.NO_POSITION &&
                                cells.getOrNull(bindingAdapterPosition)?.photo?.path == targetPath
                            ) {
                                binding.ivDayThumb.setImageBitmap(bmp)
                            }
                        }
                    }
                }
            }
        }
    }
}
