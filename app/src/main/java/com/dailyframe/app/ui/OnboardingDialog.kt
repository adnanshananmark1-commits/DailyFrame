package com.dailyframe.app.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import com.dailyframe.app.R
import com.dailyframe.app.databinding.DialogOnboardingBinding

object OnboardingDialog {

    private data class Step(
        val iconRes: Int,
        val badgeBgRes: Int,
        val iconTintRes: Int,
        val titleRes: Int,
        val descRes: Int
    )

    fun show(context: Context, onDismissed: () -> Unit) {
        val steps = listOf(
            Step(
                iconRes = R.drawable.ic_camera,
                badgeBgRes = R.drawable.bg_icon_badge_violet,
                iconTintRes = R.color.accent_violet_light,
                titleRes = R.string.tour_title_1,
                descRes = R.string.tour_desc_1
            ),
            Step(
                iconRes = R.drawable.ic_compare,
                badgeBgRes = R.drawable.bg_icon_badge_cyan,
                iconTintRes = R.color.accent_cyan,
                titleRes = R.string.tour_title_2,
                descRes = R.string.tour_desc_2
            ),
            Step(
                iconRes = R.drawable.ic_folder,
                badgeBgRes = R.drawable.bg_icon_badge_emerald,
                iconTintRes = R.color.accent_emerald,
                titleRes = R.string.tour_title_3,
                descRes = R.string.tour_desc_3
            ),
            Step(
                iconRes = R.drawable.ic_timelapse,
                badgeBgRes = R.drawable.bg_icon_badge_violet,
                iconTintRes = R.color.accent_violet_light,
                titleRes = R.string.tour_title_4,
                descRes = R.string.tour_desc_4
            )
        )

        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val binding = DialogOnboardingBinding.inflate(LayoutInflater.from(context))
        dialog.setContentView(binding.root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(
            (context.resources.displayMetrics.widthPixels * 0.90).toInt(),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        dialog.setCancelable(true)
        dialog.setOnDismissListener { onDismissed() }

        var index = 0
        val density = context.resources.displayMetrics.density

        fun renderStep() {
            val s = steps[index]
            binding.badgeContainer.setBackgroundResource(s.badgeBgRes)
            binding.ivTourIcon.setImageResource(s.iconRes)
            binding.ivTourIcon.setColorFilter(ContextCompat.getColor(context, s.iconTintRes))
            binding.tvTourTitle.setText(s.titleRes)
            binding.tvTourDesc.setText(s.descRes)

            val isLast = index == steps.lastIndex
            binding.btnTourNext.setText(if (isLast) R.string.tour_start else R.string.tour_next)
            binding.btnTourSkip.visibility = if (isLast) View.INVISIBLE else View.VISIBLE

            binding.dotsContainer.removeAllViews()
            steps.indices.forEach { i ->
                val active = i == index
                val dot = View(context).apply {
                    val w = ((if (active) 22 else 8) * density).toInt()
                    val h = (8 * density).toInt()
                    layoutParams = LinearLayout.LayoutParams(w, h).apply {
                        marginStart = (4 * density).toInt()
                        marginEnd = (4 * density).toInt()
                    }
                    background = GradientDrawable().apply {
                        cornerRadius = 999f
                        setColor(
                            ContextCompat.getColor(
                                context,
                                if (active) R.color.accent_violet_light else R.color.surface_highest
                            )
                        )
                    }
                }
                binding.dotsContainer.addView(dot)
            }
        }

        binding.btnTourSkip.setOnClickListener { dialog.dismiss() }
        binding.btnTourNext.attachSpringPress(scaleDown = 0.94f)
        binding.btnTourNext.setOnClickListener {
            if (index < steps.lastIndex) {
                index++
                renderStep()
            } else {
                dialog.dismiss()
            }
        }

        renderStep()
        dialog.show()
    }
}
