package com.dailyframe.app.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.dailyframe.app.R
import com.dailyframe.app.data.AchievementCategory
import com.dailyframe.app.data.AchievementManager
import com.dailyframe.app.data.AchievementTier
import com.dailyframe.app.data.PhotoRepository
import com.dailyframe.app.data.ProfileRepository
import com.dailyframe.app.databinding.FragmentAchievementsBinding
import com.dailyframe.app.databinding.ItemAchievementBinding

class AchievementsFragment : Fragment() {

    private var _binding: FragmentAchievementsBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAchievementsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnAchBack.attachSpringPress(scaleDown = 0.90f)
        binding.btnAchBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }
        renderAchievements()
    }

    private fun renderAchievements() {
        val ctx = requireContext()
        val profile = ProfileRepository(ctx).getActiveProfile()
        val manager = AchievementManager(ctx)
        val photoRepo = PhotoRepository(ctx)
        val states = manager.getAllStates(profile.id)

        val unlockedCount = states.count { it.unlocked }
        val totalCount = states.size
        val pct = if (totalCount > 0) (unlockedCount * 100) / totalCount else 0

        binding.tvAchSummaryTitle.text = getString(
            R.string.achievements_summary_format,
            unlockedCount,
            totalCount,
            pct
        )
        binding.tvAchSummaryProfile.text = profile.name
        binding.pbAchOverall.max = 100
        binding.pbAchOverall.setProgressCompat(pct, true)

        binding.achCategoriesContainer.removeAllViews()
        val inflater = LayoutInflater.from(ctx)
        val dp = resources.displayMetrics.density

        AchievementCategory.entries.forEach { category ->
            val items = states.filter { it.def.category == category }
            if (items.isEmpty()) return@forEach

            val header = TextView(ctx).apply {
                text = getString(category.titleRes)
                setTextColor(ContextCompat.getColor(ctx, R.color.accent_violet_light))
                textSize = 12f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding((8 * dp).toInt(), (16 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt())
            }
            binding.achCategoriesContainer.addView(header)

            items.forEach { state ->
                val item = ItemAchievementBinding.inflate(inflater, binding.achCategoriesContainer, false)
                item.tvAchTitle.setText(state.def.titleRes)
                item.tvAchDesc.setText(state.def.descRes)
                item.ivAchIcon.setImageResource(state.def.iconRes)
                item.tvAchTier.text = when (state.def.tier) {
                    AchievementTier.BRONZE -> "I"
                    AchievementTier.SILVER -> "II"
                    AchievementTier.GOLD -> "III"
                    AchievementTier.PLATINUM -> "IV"
                }

                item.pbAchProgress.max = state.def.target
                item.pbAchProgress.progress = state.progress

                if (state.unlocked) {
                    item.root.alpha = 1f
                    item.badgeIconContainer.setBackgroundResource(R.drawable.bg_icon_badge_violet)
                    item.ivAchIcon.setColorFilter(ContextCompat.getColor(ctx, R.color.accent_violet))
                    item.pbAchProgress.setIndicatorColor(ContextCompat.getColor(ctx, R.color.accent_violet))
                    item.tvAchMeta.text = state.unlockDateKey?.let {
                        getString(R.string.achievements_unlocked_on, photoRepo.formatDisplayDate(it))
                    } ?: ""
                    item.tvAchMeta.setTextColor(ContextCompat.getColor(ctx, R.color.accent_violet))
                } else {
                    item.root.alpha = 0.72f
                    item.badgeIconContainer.setBackgroundResource(R.drawable.bg_pill_overlay)
                    item.ivAchIcon.setColorFilter(ContextCompat.getColor(ctx, R.color.text_muted))
                    item.pbAchProgress.setIndicatorColor(ContextCompat.getColor(ctx, R.color.text_muted))
                    item.tvAchMeta.text = "${state.progress} / ${state.def.target} • ${getString(R.string.achievements_locked)}"
                    item.tvAchMeta.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                }

                binding.achCategoriesContainer.addView(item.root)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
