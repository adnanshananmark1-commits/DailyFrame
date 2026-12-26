package com.dailyframe.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

/**
 * Draws a subtle dashed oval and eye-line crosshair so the user can align
 * their face consistently across daily photos.
 */
class FaceGuideView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density

    private val ovalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(150, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        pathEffect = DashPathEffect(floatArrayOf(10f * density, 7f * density), 0f)
    }

    private val guideLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(85, 34, 211, 238) // subtle cyan
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
        pathEffect = DashPathEffect(floatArrayOf(6f * density, 6f * density), 0f)
    }

    private val ovalRect = RectF()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val ovalWidth = w * 0.60f
        val ovalHeight = ovalWidth * 1.32f
        val clampedHeight = ovalHeight.coerceAtMost(h * 0.66f)
        val cx = w / 2f
        val cy = h * 0.43f

        ovalRect.set(
            cx - ovalWidth / 2f,
            cy - clampedHeight / 2f,
            cx + ovalWidth / 2f,
            cy + clampedHeight / 2f
        )

        // Subtle eye-line and vertical axis inside the oval
        val eyeLineY = ovalRect.top + clampedHeight * 0.40f
        canvas.drawLine(ovalRect.left + 12f * density, eyeLineY, ovalRect.right - 12f * density, eyeLineY, guideLinePaint)
        canvas.drawLine(cx, ovalRect.top + 14f * density, cx, ovalRect.bottom - 14f * density, guideLinePaint)

        // Outer face oval
        canvas.drawOval(ovalRect, ovalPaint)
    }
}
