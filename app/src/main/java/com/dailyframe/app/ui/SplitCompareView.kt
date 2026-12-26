package com.dailyframe.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.roundToInt

/**
 * Interactive vertical split-curtain comparison view showing Before vs After photos.
 */
class SplitCompareView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var beforeBitmap: Bitmap? = null
    private var afterBitmap: Bitmap? = null
    private var beforeLabel: String = "Before"
    private var afterLabel: String = "After"
    private var splitFraction = 0.5f

    private val density = resources.displayMetrics.density
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 2.5f * density
        setShadowLayer(6f * density, 0f, 0f, Color.argb(150, 0, 0, 0))
    }

    private val handleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(140, 114, 255) // expressive violet
        style = Paint.Style.FILL
        setShadowLayer(8f * density, 0f, 2f * density, Color.argb(180, 0, 0, 0))
    }

    private val handleStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
    }

    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(195, 20, 24, 36)
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 12f * density
        isFakeBoldText = true
    }

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    fun setImages(before: Bitmap?, after: Bitmap?, beforeText: String, afterText: String) {
        beforeBitmap = before
        afterBitmap = after
        beforeLabel = beforeText
        afterLabel = afterText
        invalidate()
    }

    fun setSplitFraction(fraction: Float) {
        splitFraction = fraction.coerceIn(0.05f, 0.95f)
        invalidate()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                if (width > 0) {
                    splitFraction = (event.x / width.toFloat()).coerceIn(0.05f, 0.95f)
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return

        canvas.drawColor(Color.rgb(20, 24, 36))

        val splitX = w * splitFraction

        // Draw "After" full width first
        afterBitmap?.let { bmp ->
            if (!bmp.isRecycled) drawCenterCrop(canvas, bmp, w, h)
        }

        // Clip left side for "Before"
        canvas.save()
        canvas.clipRect(0f, 0f, splitX, h.toFloat())
        beforeBitmap?.let { bmp ->
            if (!bmp.isRecycled) drawCenterCrop(canvas, bmp, w, h)
        }
        canvas.restore()

        // Vertical curtain divider line
        canvas.drawLine(splitX, 0f, splitX, h.toFloat(), linePaint)

        // Draggable circular handle
        val cy = h / 2f
        val r = 21f * density
        canvas.drawCircle(splitX, cy, r, handleFillPaint)
        canvas.drawCircle(splitX, cy, r, handleStrokePaint)

        // Left & right chevrons inside handle
        val arrowOffset = 6f * density
        val arrowH = 5f * density
        canvas.drawLine(splitX - arrowOffset, cy - arrowH, splitX - arrowOffset - 4f * density, cy, arrowPaint)
        canvas.drawLine(splitX - arrowOffset, cy + arrowH, splitX - arrowOffset - 4f * density, cy, arrowPaint)
        canvas.drawLine(splitX + arrowOffset, cy - arrowH, splitX + arrowOffset + 4f * density, cy, arrowPaint)
        canvas.drawLine(splitX + arrowOffset, cy + arrowH, splitX + arrowOffset + 4f * density, cy, arrowPaint)

        // Corner floating labels
        drawLabelPill(canvas, beforeLabel, 14f * density, 14f * density, alignRight = false, viewW = w.toFloat())
        drawLabelPill(canvas, afterLabel, w - 14f * density, 14f * density, alignRight = true, viewW = w.toFloat())
    }

    private fun drawLabelPill(
        canvas: Canvas,
        text: String,
        anchorX: Float,
        topY: Float,
        alignRight: Boolean,
        viewW: Float
    ) {
        val textW = labelPaint.measureText(text)
        val padH = 12f * density
        val pillW = textW + padH * 2
        val pillH = 28f * density
        val left = if (alignRight) (anchorX - pillW).coerceAtLeast(0f) else anchorX.coerceAtMost(viewW - pillW)
        val rect = RectF(left, topY, left + pillW, topY + pillH)
        canvas.drawRoundRect(rect, 999f, 999f, pillPaint)
        val textY = topY + pillH / 2f + 4f * density
        canvas.drawText(text, left + padH, textY, labelPaint)
    }

    private fun drawCenterCrop(canvas: Canvas, bmp: Bitmap, targetW: Int, targetH: Int) {
        val srcAspect = bmp.width.toFloat() / bmp.height.toFloat()
        val dstAspect = targetW.toFloat() / targetH.toFloat()
        val srcRect = if (srcAspect > dstAspect) {
            val cropW = (bmp.height * dstAspect).roundToInt()
            val left = (bmp.width - cropW) / 2
            Rect(left, 0, left + cropW, bmp.height)
        } else {
            val cropH = (bmp.width / dstAspect).roundToInt()
            val top = (bmp.height - cropH) / 2
            Rect(0, top, bmp.width, top + cropH)
        }
        canvas.drawBitmap(bmp, srcRect, Rect(0, 0, targetW, targetH), bitmapPaint)
    }
}
