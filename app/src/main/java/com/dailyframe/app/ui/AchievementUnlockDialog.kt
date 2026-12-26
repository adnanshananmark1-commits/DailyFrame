package com.dailyframe.app.ui

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.Window
import android.view.animation.OvershootInterpolator
import com.dailyframe.app.R
import com.dailyframe.app.data.AchievementState
import com.dailyframe.app.databinding.DialogAchievementUnlockedBinding

object AchievementUnlockDialog {
    fun show(context: Context, state: AchievementState, onDismiss: () -> Unit = {}) {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val b = DialogAchievementUnlockedBinding.inflate(LayoutInflater.from(context))
        dialog.setContentView(b.root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(
            (context.resources.displayMetrics.widthPixels * 0.88).toInt(),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        val title = context.getString(state.def.titleRes)
        b.ivPopupBadgeIcon.setImageResource(state.def.iconRes)
        b.tvPopupBadgeTitle.text = title
        b.tvPopupBadgeDesc.setText(state.def.descRes)

        b.popupBadgeContainer.scaleX = 0.4f
        b.popupBadgeContainer.scaleY = 0.4f
        b.popupBadgeContainer.alpha = 0f
        b.popupBadgeContainer.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(420)
            .setInterpolator(OvershootInterpolator(1.6f))
            .start()

        b.btnPopupShare.setOnClickListener {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, context.getString(R.string.achievements_share_text, title))
            }
            runCatching { context.startActivity(Intent.createChooser(send, context.getString(R.string.achievements_share_btn))) }
        }

        b.btnPopupClose.setOnClickListener {
            dialog.dismiss()
        }
        dialog.setOnDismissListener { onDismiss() }
        dialog.show()
    }
}
