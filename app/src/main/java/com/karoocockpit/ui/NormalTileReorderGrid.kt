package com.karoocockpit.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.karoocockpit.R
import com.karoocockpit.domain.PowerSmoothing
import com.karoocockpit.domain.ShortSmoothing
import com.karoocockpit.domain.TileMetric
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 3x2 tap-to-edit + long-press-drag-to-reorder tile grid matching Karoo's native field editor UX.
 */
class NormalTileReorderGrid(
    context: Context,
    private val onOrderChanged: (List<TileMetric>) -> Unit,
    private val onSlotTapped: (Int) -> Unit = {},
) : FrameLayout(context) {

    private val handler = Handler(Looper.getMainLooper())
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

    private var tiles: List<TileMetric> = emptyList()
    private var powerSmoothing: PowerSmoothing = PowerSmoothing.S3
    private var cadenceSmoothing: ShortSmoothing = ShortSmoothing.S3
    private var speedSmoothing: ShortSmoothing = ShortSmoothing.S0
    private var showSwappableBadges: Boolean = true
    private val slotViews = ArrayList<LinearLayout>(6)
    private var ghostView: LinearLayout? = null

    private var pressedIndex: Int = -1
    private var draggingIndex: Int = -1
    private var hoveredIndex: Int = -1
    private var downX: Float = 0f
    private var downY: Float = 0f
    private var lastX: Float = 0f
    private var lastY: Float = 0f

    private val longPressRunnable = Runnable {
        if (pressedIndex in tiles.indices) {
            beginDrag(pressedIndex, lastX, lastY)
        }
    }

    init {
        clipChildren = false
        clipToPadding = false
        layoutParams = LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT,
            dp(152),
        )
    }

    fun setTiles(
        newTiles: List<TileMetric>,
        smoothing: PowerSmoothing = PowerSmoothing.S3,
        cadSmoothing: ShortSmoothing = ShortSmoothing.S3,
        spdSmoothing: ShortSmoothing = ShortSmoothing.S0,
        showSwappable: Boolean = true,
    ) {
        if (draggingIndex >= 0) return
        tiles = newTiles.take(6)
        powerSmoothing = smoothing
        cadenceSmoothing = cadSmoothing
        speedSmoothing = spdSmoothing
        showSwappableBadges = showSwappable
        rebuildSlots()
    }

    private fun rebuildSlots() {
        removeAllViews()
        slotViews.clear()
        ghostView = null

        val rowsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }

        val gap = dp(6)
        for (row in 0 until 2) {
            val rowLayout = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
                    if (row == 1) topMargin = gap
                }
            }
            for (col in 0 until 3) {
                val idx = row * 3 + col
                val metric = tiles.getOrNull(idx)
                val cell = createTileView(metric, isDragged = false, isDropTarget = false).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                        if (col > 0) leftMargin = gap
                    }
                }
                slotViews.add(cell)
                rowLayout.addView(cell)
            }
            rowsContainer.addView(rowLayout)
        }

        addView(rowsContainer)
    }

    private fun createTileView(
        metric: TileMetric?,
        isDragged: Boolean,
        isDropTarget: Boolean,
    ): LinearLayout {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val pad = dp(4)
            setPadding(pad, pad, pad, pad)
            background = buildSlotBackground(isDragged = isDragged, isDropTarget = isDropTarget)
        }

        if (metric == null) return container

        container.addView(TextView(context).apply {
            text = "⋮⋮"
            setTextColor(Color.parseColor("#64748B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            gravity = Gravity.CENTER
        })

        container.addView(TextView(context).apply {
            text = metric.dynamicShortLabel(powerSmoothing, cadenceSmoothing, speedSmoothing)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(0, dp(2), 0, dp(2))
        })

        val isSwappable = showSwappableBadges && metric.primaryEquivalent != null
        container.addView(TextView(context).apply {
            text = context.getString(
                if (isSwappable) R.string.tile_badge_swappable else R.string.tile_badge_change,
            )
            setTextColor(if (isSwappable) Color.parseColor("#38BDF8") else Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        })

        return container
    }

    private fun buildSlotBackground(isDragged: Boolean, isDropTarget: Boolean): GradientDrawable {
        return GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            when {
                isDropTarget -> {
                    setColor(Color.parseColor("#132A3E"))
                    setStroke(dp(2), Color.parseColor("#38BDF8"))
                }
                isDragged -> {
                    setColor(Color.parseColor("#11161D"))
                    setStroke(dp(1), Color.parseColor("#334155"))
                }
                else -> {
                    setColor(Color.parseColor("#1E242E"))
                    setStroke(dp(1), Color.parseColor("#374151"))
                }
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (tiles.size < 6 || width <= 0 || height <= 0) return false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastX = event.x
                lastY = event.y
                pressedIndex = indexAt(event.x, event.y)
                if (pressedIndex in tiles.indices) {
                    handler.removeCallbacks(longPressRunnable)
                    handler.postDelayed(longPressRunnable, LONG_PRESS_MS)
                    return true
                }
                return false
            }

            MotionEvent.ACTION_MOVE -> {
                lastX = event.x
                lastY = event.y
                if (draggingIndex < 0) {
                    val dist = hypot((event.x - downX).toDouble(), (event.y - downY).toDouble())
                    if (dist > touchSlop) {
                        handler.removeCallbacks(longPressRunnable)
                        pressedIndex = -1
                        return false
                    }
                    return true
                }

                updateGhostPosition(event.x, event.y)
                val nextHover = indexAt(event.x, event.y)
                if (nextHover != hoveredIndex) {
                    hoveredIndex = nextHover
                    refreshSlotHighlights()
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longPressRunnable)
                if (draggingIndex >= 0) {
                    val fromIdx = draggingIndex
                    val toIdx = hoveredIndex
                    endDrag()
                    if (toIdx in tiles.indices && toIdx != fromIdx) {
                        val updated = tiles.toMutableList()
                        val tmp = updated[fromIdx]
                        updated[fromIdx] = updated[toIdx]
                        updated[toIdx] = tmp
                        tiles = updated
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        rebuildSlots()
                        onOrderChanged(updated)
                    } else {
                        rebuildSlots()
                    }
                } else if (pressedIndex in tiles.indices) {
                    val tapped = pressedIndex
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onSlotTapped(tapped)
                }
                pressedIndex = -1
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressRunnable)
                if (draggingIndex >= 0) {
                    endDrag()
                    rebuildSlots()
                }
                pressedIndex = -1
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun beginDrag(index: Int, x: Float, y: Float) {
        draggingIndex = index
        hoveredIndex = index
        parent?.requestDisallowInterceptTouchEvent(true)
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)

        val slotW = (width - dp(12)) / 3
        val slotH = (height - dp(6)) / 2
        val ghost = createTileView(tiles[index], isDragged = false, isDropTarget = true).apply {
            elevation = dp(10).toFloat()
            scaleX = 1.06f
            scaleY = 1.06f
            alpha = 0.95f
            layoutParams = LayoutParams(slotW, slotH)
        }
        ghostView = ghost
        addView(ghost)
        updateGhostPosition(x, y)
        refreshSlotHighlights()
    }

    private fun updateGhostPosition(x: Float, y: Float) {
        val ghost = ghostView ?: return
        val gw = ghost.layoutParams.width.toFloat()
        val gh = ghost.layoutParams.height.toFloat()
        ghost.x = (x - gw * 0.5f).coerceIn(-gw * 0.15f, width - gw * 0.85f)
        ghost.y = (y - gh * 0.5f).coerceIn(-gh * 0.15f, height - gh * 0.85f)
    }

    private fun refreshSlotHighlights() {
        slotViews.forEachIndexed { idx, view ->
            val isSource = idx == draggingIndex
            val isTarget = idx == hoveredIndex && idx != draggingIndex
            view.alpha = if (isSource) 0.30f else 1f
            view.background = buildSlotBackground(isDragged = isSource, isDropTarget = isTarget)
        }
    }

    private fun endDrag() {
        parent?.requestDisallowInterceptTouchEvent(false)
        ghostView?.let { removeView(it) }
        ghostView = null
        draggingIndex = -1
        hoveredIndex = -1
    }

    private fun indexAt(x: Float, y: Float): Int {
        if (width <= 0 || height <= 0) return -1
        val col = ((x / width.toFloat()) * 3f).toInt().coerceIn(0, 2)
        val row = ((y / height.toFloat()) * 2f).toInt().coerceIn(0, 1)
        return row * 3 + col
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).roundToInt()

    companion object {
        private const val LONG_PRESS_MS = 220L
    }
}
