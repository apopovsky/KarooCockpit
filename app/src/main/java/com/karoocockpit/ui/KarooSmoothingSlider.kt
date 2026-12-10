package com.karoocockpit.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Discrete stepped smoothing slider modeled after Hammerhead Karoo's native
 * Data Field smoothing control (pill track, stop dots, circular icon thumb,
 * tap or drag selection, and labels aligned directly beneath each stop).
 */
class KarooSmoothingSlider(
    context: Context,
) : View(context) {

    enum class ThumbIcon {
        POWER,
        CADENCE,
        SPEED,
    }

    private var labels: List<String> = emptyList()
    private var selectedIndex: Int = 0
    private var thumbIcon: ThumbIcon = ThumbIcon.POWER
    private var onIndexSelected: ((Int) -> Unit)? = null

    private var downX: Float = 0f
    private var downY: Float = 0f
    private var isDragging: Boolean = false

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#252B36")
        style = Paint.Style.FILL
    }
    private val trackStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#374151")
        style = Paint.Style.STROKE
        strokeWidth = dpF(1f)
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#64748B")
        style = Paint.Style.FILL
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        style = Paint.Style.FILL
    }
    private val thumbRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#7DD3FC")
        style = Paint.Style.STROKE
        strokeWidth = dpF(1.5f)
    }
    private val iconFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0B0D10")
        style = Paint.Style.FILL
    }
    private val iconStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0B0D10")
        style = Paint.Style.STROKE
        strokeWidth = dpF(2.1f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = spF(11.5f)
    }

    private val trackRect = RectF()
    private val iconPath = Path()
    private val arcRect = RectF()

    fun configure(
        stopLabels: List<String>,
        selectedIdx: Int,
        icon: ThumbIcon,
        onSelected: (Int) -> Unit,
    ) {
        val changed = labels != stopLabels || selectedIndex != selectedIdx || thumbIcon != icon
        labels = stopLabels
        selectedIndex = selectedIdx.coerceIn(0, (stopLabels.size - 1).coerceAtLeast(0))
        thumbIcon = icon
        onIndexSelected = onSelected
        if (changed) {
            invalidate()
        }
    }

    fun setSelectedIndex(idx: Int) {
        val clamped = idx.coerceIn(0, (labels.size - 1).coerceAtLeast(0))
        if (selectedIndex != clamped) {
            selectedIndex = clamped
            invalidate()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredH = dp(64)
        val w = resolveSize(dp(260), widthMeasureSpec)
        val h = resolveSize(desiredH, heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val count = labels.size
        if (count <= 0) return

        val thumbRadius = dpF(16f)
        val trackHeight = dpF(20f)
        val centerY = dpF(21f)
        val sidePad = thumbRadius + dpF(1f)
        val usableW = (width - sidePad * 2f).coerceAtLeast(1f)
        val stepW = if (count > 1) usableW / (count - 1).toFloat() else usableW
        labelPaint.textSize = when {
            count >= 7 && stepW < dpF(36f) -> spF(10f)
            count >= 7 -> spF(10.5f)
            else -> spF(11.5f)
        }

        // Pill track
        trackRect.set(
            sidePad - trackHeight * 0.55f,
            centerY - trackHeight * 0.5f,
            width - sidePad + trackHeight * 0.55f,
            centerY + trackHeight * 0.5f,
        )
        val cornerR = trackHeight * 0.5f
        canvas.drawRoundRect(trackRect, cornerR, cornerR, trackPaint)
        canvas.drawRoundRect(trackRect, cornerR, cornerR, trackStrokePaint)

        // Stop dots & labels
        val dotRadius = dpF(3.5f)
        val labelBaseline = centerY + thumbRadius + dpF(16f)
        for (i in 0 until count) {
            val cx = stopCenterX(i, count, sidePad, usableW)
            if (i != selectedIndex) {
                canvas.drawCircle(cx, centerY, dotRadius, dotPaint)
            }
            val isSelected = i == selectedIndex
            labelPaint.color = if (isSelected) Color.parseColor("#FACC15") else Color.parseColor("#9CA3AF")
            labelPaint.typeface = if (isSelected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            canvas.drawText(labels[i], cx, labelBaseline, labelPaint)
        }

        // Active circular thumb + vector icon
        val thumbX = stopCenterX(selectedIndex, count, sidePad, usableW)
        canvas.drawCircle(thumbX, centerY, thumbRadius, thumbPaint)
        canvas.drawCircle(thumbX, centerY, thumbRadius - dpF(0.75f), thumbRingPaint)
        drawThumbIcon(canvas, thumbX, centerY, thumbRadius * 0.52f)
    }

    private fun drawThumbIcon(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        when (thumbIcon) {
            ThumbIcon.POWER -> {
                iconPath.reset()
                iconPath.moveTo(cx + r * 0.15f, cy - r * 1.05f)
                iconPath.lineTo(cx - r * 0.62f, cy + r * 0.10f)
                iconPath.lineTo(cx - r * 0.02f, cy + r * 0.10f)
                iconPath.lineTo(cx - r * 0.18f, cy + r * 1.05f)
                iconPath.lineTo(cx + r * 0.62f, cy - r * 0.12f)
                iconPath.lineTo(cx + r * 0.02f, cy - r * 0.12f)
                iconPath.close()
                canvas.drawPath(iconPath, iconFillPaint)
            }

            ThumbIcon.CADENCE -> {
                // Circular cadence arrow
                arcRect.set(cx - r * 0.85f, cy - r * 0.85f, cx + r * 0.85f, cy + r * 0.85f)
                canvas.drawArc(arcRect, -55f, 290f, false, iconStrokePaint)
                // Arrowhead at top-right
                val ax = cx + r * 0.48f
                val ay = cy - r * 0.68f
                iconPath.reset()
                iconPath.moveTo(ax + r * 0.30f, ay - r * 0.08f)
                iconPath.lineTo(ax - r * 0.08f, ay - r * 0.25f)
                iconPath.lineTo(ax - r * 0.02f, ay + r * 0.24f)
                iconPath.close()
                canvas.drawPath(iconPath, iconFillPaint)
            }

            ThumbIcon.SPEED -> {
                // Speedometer gauge arc + needle
                arcRect.set(cx - r * 0.92f, cy - r * 0.72f, cx + r * 0.92f, cy + r * 1.12f)
                canvas.drawArc(arcRect, 195f, 150f, false, iconStrokePaint)
                canvas.drawLine(cx, cy + r * 0.35f, cx + r * 0.55f, cy - r * 0.32f, iconStrokePaint)
                canvas.drawCircle(cx, cy + r * 0.35f, r * 0.22f, iconFillPaint)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val count = labels.size
        if (count <= 0 || width <= 0) return false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                isDragging = false
                parent?.requestDisallowInterceptTouchEvent(true)
                selectFromX(event.x)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (!isDragging && abs(event.x - downX) > dpF(6f)) {
                    isDragging = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                selectFromX(event.x)
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                isDragging = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun selectFromX(x: Float) {
        val count = labels.size
        if (count <= 1) return
        val sidePad = dpF(17f)
        val usableW = (width - sidePad * 2f).coerceAtLeast(1f)
        val frac = ((x - sidePad) / usableW).coerceIn(0f, 1f)
        val nextIdx = (frac * (count - 1)).roundToInt().coerceIn(0, count - 1)
        if (nextIdx != selectedIndex) {
            selectedIndex = nextIdx
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            invalidate()
            onIndexSelected?.invoke(nextIdx)
        }
    }

    private fun stopCenterX(index: Int, count: Int, sidePad: Float, usableW: Float): Float {
        if (count <= 1) return width * 0.5f
        return sidePad + usableW * (index.toFloat() / (count - 1).toFloat())
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).roundToInt()

    private fun dpF(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    private fun spF(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)
}
