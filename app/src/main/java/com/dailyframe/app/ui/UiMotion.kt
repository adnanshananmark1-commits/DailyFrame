package com.dailyframe.app.ui

import android.annotation.SuppressLint
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator

/**
 * Adds tactile Material 3 Expressive spring-bounce scale animation on touch
 * and light haptic feedback.
 */
@SuppressLint("ClickableViewAccessibility")
fun View.attachSpringPress(scaleDown: Float = 0.90f, haptic: Boolean = true) {
    setOnTouchListener { v, event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (haptic) {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                v.animate()
                    .scaleX(scaleDown)
                    .scaleY(scaleDown)
                    .setDuration(110)
                    .start()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                v.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(240)
                    .setInterpolator(OvershootInterpolator(2.2f))
                    .start()
            }
        }
        false
    }
}
