package com.karoocockpit.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import com.karoocockpit.domain.CockpitMode
import com.karoocockpit.domain.CockpitSnapshot
import com.karoocockpit.domain.MetricZoneResolver
import com.karoocockpit.domain.NormalPrimaryMetric
import com.karoocockpit.domain.RideRecordingState
import com.karoocockpit.domain.SwapTransitionEffect
import com.karoocockpit.domain.TargetKind
import com.karoocockpit.domain.TileIcon
import com.karoocockpit.domain.TileVisual
import com.karoocockpit.domain.WorkoutPlayState
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure Android Canvas/Bitmap renderer for KarooCockpit across Light and Dark themes
 * and all Karoo page sizes (Full Page, Half Page, Single Wide, Single Compact).
 */
object CockpitRenderer {

    private data class Palette(
        val bg: Int,
        val cardBg: Int,
        val cardBorder: Int,
        val textPrimary: Int,
        val textSecondary: Int,
        val textMuted: Int,
        val needleFill: Int,
        val needleOutline: Int,
        val targetRed: Int,
        val targetAmber: Int,
        val targetGreen: Int,
        val arcNeutral: Int,
        val progressTrack: Int,
        val progressFill: Int,
        val accentBlue: Int,
        val alertText: Int,
        val iconHr: Int,
        val iconCad: Int,
        val iconPower: Int,
        val iconSpeed: Int,
        val iconClock: Int,
        val iconWorkout: Int,
        val isNight: Boolean,
    )

    private val LIGHT_PALETTE = Palette(
        bg = 0xFFF8FAFC.toInt(),
        cardBg = 0xFFFFFFFF.toInt(),
        cardBorder = 0xFFD1D5DB.toInt(),
        textPrimary = 0xFF0F172A.toInt(),
        textSecondary = 0xFF334155.toInt(),
        textMuted = 0xFF64748B.toInt(),
        needleFill = 0xFF0F172A.toInt(),
        needleOutline = 0xFFFFFFFF.toInt(),
        targetRed = 0xFFEB5757.toInt(),
        targetAmber = 0xFFF2C94C.toInt(),
        targetGreen = 0xFF34C77B.toInt(),
        arcNeutral = 0xFFCBD5E1.toInt(),
        progressTrack = 0xFFE2E8F0.toInt(),
        progressFill = 0xFF0284C7.toInt(),
        accentBlue = 0xFF0284C7.toInt(),
        alertText = 0xFFDC2626.toInt(),
        iconHr = 0xFFDC2626.toInt(),
        iconCad = 0xFF0284C7.toInt(),
        iconPower = 0xFFD97706.toInt(),
        iconSpeed = 0xFF16A34A.toInt(),
        iconClock = 0xFF475569.toInt(),
        iconWorkout = 0xFF7C3AED.toInt(),
        isNight = false,
    )

    private val DARK_PALETTE = Palette(
        bg = 0xFF090D12.toInt(),
        cardBg = 0xFF111827.toInt(),
        cardBorder = 0xFF374151.toInt(),
        textPrimary = 0xFFF8FAFC.toInt(),
        textSecondary = 0xFFCBD5E1.toInt(),
        textMuted = 0xFF94A3B8.toInt(),
        needleFill = 0xFFF8FAFC.toInt(),
        needleOutline = 0xFF090D12.toInt(),
        targetRed = 0xFFEB5757.toInt(),
        targetAmber = 0xFFF2C94C.toInt(),
        targetGreen = 0xFF34C77B.toInt(),
        arcNeutral = 0xFF2D3748.toInt(),
        progressTrack = 0xFF1F2937.toInt(),
        progressFill = 0xFF38BDF8.toInt(),
        accentBlue = 0xFF38BDF8.toInt(),
        alertText = 0xFFF87171.toInt(),
        iconHr = 0xFFEF4444.toInt(),
        iconCad = 0xFF38BDF8.toInt(),
        iconPower = 0xFFFACC15.toInt(),
        iconSpeed = 0xFF4ADE80.toInt(),
        iconClock = 0xFFCBD5E1.toInt(),
        iconWorkout = 0xFFA78BFA.toInt(),
        isNight = true,
    )

    private val boldSans = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    private val condensedBold = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    private val regularSans = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)

    fun renderFullPage(
        snapshot: CockpitSnapshot,
        widthPx: Int,
        heightPx: Int,
        isNightMode: Boolean,
    ): Bitmap {
        val w = widthPx.coerceAtLeast(120)
        val h = heightPx.coerceAtLeast(120)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val p = if (isNightMode) DARK_PALETTE else LIGHT_PALETTE
        canvas.drawColor(p.bg)

        val padX = w * 0.020f
        val topSafeY = h * 0.014f

        val dialTopY: Float
        val dialBottomY: Float
        if (snapshot.mode == CockpitMode.WORKOUT) {
            val headerBottomY = topSafeY + h * 0.110f
            drawWorkoutHeader(
                canvas = canvas,
                bounds = RectF(padX, topSafeY, w - padX, headerBottomY),
                snapshot = snapshot,
                p = p,
            )
            dialTopY = headerBottomY + h * 0.010f
            dialBottomY = h * 0.525f
        } else {
            dialTopY = topSafeY + h * 0.015f
            dialBottomY = h * 0.455f
        }

        val dialBounds = RectF(padX, dialTopY, w - padX, dialBottomY)
        drawDialSection(
            canvas = canvas,
            bounds = dialBounds,
            snapshot = snapshot,
            p = p,
            compact = false,
        )

        val gridTop = dialBottomY + h * 0.012f
        val gridBottom = h - h * 0.012f
        val gridBounds = RectF(padX, gridTop, w - padX, gridBottom)
        drawTileGrid(
            canvas = canvas,
            bounds = gridBounds,
            tiles = snapshot.tiles,
            columns = 3,
            rows = 2,
            p = p,
            showSwappableHint = snapshot.mode == CockpitMode.NORMAL && snapshot.tapToFocusEnabled,
            swapTransition = snapshot.swapTransition,
        )

        snapshot.swapTransition?.let { fx ->
            drawSwapFlightOverlay(
                canvas = canvas,
                dialBounds = dialBounds,
                gridBounds = gridBounds,
                columns = 3,
                rows = 2,
                fx = fx,
                p = p,
            )
        }

        return bmp
    }

    fun renderHalfPage(
        snapshot: CockpitSnapshot,
        widthPx: Int,
        heightPx: Int,
        isNightMode: Boolean,
    ): Bitmap {
        val w = widthPx.coerceAtLeast(120)
        val h = heightPx.coerceAtLeast(100)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val p = if (isNightMode) DARK_PALETTE else LIGHT_PALETTE
        canvas.drawColor(p.bg)

        val padX = w * 0.020f
        val padY = h * 0.022f

        val dialTop: Float
        if (snapshot.mode == CockpitMode.WORKOUT) {
            val headerBottom = padY + h * 0.18f
            drawWorkoutHeader(canvas, RectF(padX, padY, w - padX, headerBottom), snapshot, p)
            dialTop = headerBottom + h * 0.018f
        } else {
            dialTop = padY
        }

        val dialBottom = h * 0.61f
        val dialBounds = RectF(padX, dialTop, w - padX, dialBottom)
        drawDialSection(
            canvas = canvas,
            bounds = dialBounds,
            snapshot = snapshot,
            p = p,
            compact = true,
        )

        val gridBounds = RectF(padX, dialBottom + h * 0.020f, w - padX, h - padY)
        drawTileGrid(
            canvas = canvas,
            bounds = gridBounds,
            tiles = snapshot.tiles.take(3),
            columns = 3,
            rows = 1,
            p = p,
            showSwappableHint = snapshot.mode == CockpitMode.NORMAL && snapshot.tapToFocusEnabled,
            swapTransition = snapshot.swapTransition,
        )

        snapshot.swapTransition?.let { fx ->
            drawSwapFlightOverlay(
                canvas = canvas,
                dialBounds = dialBounds,
                gridBounds = gridBounds,
                columns = 3,
                rows = 1,
                fx = fx,
                p = p,
            )
        }

        return bmp
    }

    fun renderSingleField(
        snapshot: CockpitSnapshot,
        widthPx: Int,
        heightPx: Int,
        isWideSlot: Boolean,
        isNightMode: Boolean,
    ): Bitmap {
        val w = widthPx.coerceAtLeast(100)
        val h = heightPx.coerceAtLeast(60)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val p = if (isNightMode) DARK_PALETTE else LIGHT_PALETTE
        canvas.drawColor(p.bg)

        val padX = w * 0.05f
        val padY = h * 0.08f
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldSans
            textSize = (h * 0.145f).coerceIn(10f, 18f)
            color = p.textMuted
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldSans
            textSize = (h * 0.42f).coerceIn(22f, 54f)
            color = if (snapshot.isPrimarySensorAvailable) p.textPrimary else p.textMuted
        }
        val unitPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldSans
            textSize = valuePaint.textSize * 0.44f
            color = p.textSecondary
        }

        val topText = if (snapshot.mode == CockpitMode.WORKOUT) {
            val stepStr = if (snapshot.currentStepOneBased != null && snapshot.stepCount != null) {
                "STEP ${snapshot.currentStepOneBased}/${snapshot.stepCount}"
            } else {
                "WORKOUT"
            }
            val remStr = if (snapshot.isOpenStep) "UNTIL LAP" else formatDurationLabel(snapshot.stepRemainingMs)
            "$stepStr · $remStr"
        } else {
            snapshot.dialLabel
        }
        canvas.drawText(
            TextUtils.ellipsize(topText, labelPaint, w - padX * 2f, TextUtils.TruncateAt.END).toString(),
            padX,
            padY + labelPaint.textSize,
            labelPaint,
        )

        val valY = h * 0.68f
        val valW = valuePaint.measureText(snapshot.dialValueText)
        canvas.drawText(snapshot.dialValueText, padX, valY, valuePaint)
        canvas.drawText(" ${snapshot.dialUnitText}", padX + valW, valY, unitPaint)

        val pillText = if (snapshot.mode == CockpitMode.WORKOUT && snapshot.targetRangeText != null) {
            snapshot.targetRangeText
        } else {
            snapshot.statusPillText
        }
        if (!pillText.isNullOrBlank()) {
            val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = boldSans
                textSize = (h * 0.15f).coerceIn(10f, 18f)
                color = p.textSecondary
            }
            if (isWideSlot) {
                val tw = subPaint.measureText(pillText)
                canvas.drawText(pillText, (w - padX - tw).coerceAtLeast(padX), valY, subPaint)
            } else {
                canvas.drawText(
                    TextUtils.ellipsize(pillText, subPaint, w - padX * 2f, TextUtils.TruncateAt.END).toString(),
                    padX,
                    h - padY,
                    subPaint,
                )
            }
        }
        return bmp
    }

    private fun drawWorkoutHeader(
        canvas: Canvas,
        bounds: RectF,
        snapshot: CockpitSnapshot,
        p: Palette,
    ) {
        val h = bounds.height()
        val w = bounds.width()

        val stepText = if (snapshot.currentStepOneBased != null && snapshot.stepCount != null) {
            "STEP ${snapshot.currentStepOneBased} / ${snapshot.stepCount}"
        } else {
            "WORKOUT"
        }
        val stepPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = condensedBold
            textSize = (h * 0.42f).coerceIn(18f, 34f)
            color = p.textPrimary
        }

        val countdownText = when {
            snapshot.isOpenStep -> "UNTIL LAP"
            snapshot.stepRemainingMs != null -> formatDurationLabel(snapshot.stepRemainingMs)
            else -> "—"
        }
        val countdownPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldSans
            textSize = (h * (if (snapshot.isOpenStep) 0.38f else 0.56f)).coerceIn(20f, 46f)
            color = if (snapshot.isOpenStep) p.accentBlue else p.textPrimary
        }
        val maxCountdownW = w * 0.42f
        while (countdownPaint.textSize > 18f && countdownPaint.measureText(countdownText) > maxCountdownW) {
            countdownPaint.textSize -= 1.5f
        }

        val barH = (h * 0.14f).coerceIn(7f, 11f)
        val barTop = bounds.bottom - barH
        val textAreaCenterY = (bounds.top + barTop) * 0.5f

        val countdownW = countdownPaint.measureText(countdownText)
        val countdownBaseY = textAreaCenterY - (countdownPaint.descent() + countdownPaint.ascent()) * 0.5f
        val stepBaseY = textAreaCenterY - (stepPaint.descent() + stepPaint.ascent()) * 0.5f

        canvas.drawText(stepText, bounds.left, stepBaseY, stepPaint)

        // Optional difficulty / repeat pill beside STEP X / N
        var badgeX = bounds.left + stepPaint.measureText(stepText) + w * 0.024f
        val badges = buildList {
            if (kotlin.math.abs(snapshot.workoutDifficultyMultiplier - 1.0) >= 0.005) {
                add("${(snapshot.workoutDifficultyMultiplier * 100.0).roundToInt()}%")
            }
            if (snapshot.setRepeatCurrent != null && snapshot.setRepeatTotal != null && snapshot.setRepeatTotal > 1) {
                add("${snapshot.setRepeatCurrent}/${snapshot.setRepeatTotal}")
            }
        }
        val badgeLimitX = bounds.right - countdownW - w * 0.025f
        badges.forEach { badge ->
            val bSize = (stepPaint.textSize * 0.68f).coerceIn(13f, 22f)
            val bPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = boldSans
                textSize = bSize
                color = p.textPrimary
            }
            val padH = bSize * 0.62f
            val bw = bPaint.measureText(badge) + padH * 2f
            val pillH = bSize * 1.48f
            if (badgeX + bw <= badgeLimitX) {
                val rect = RectF(
                    badgeX,
                    textAreaCenterY - pillH * 0.5f,
                    badgeX + bw,
                    textAreaCenterY + pillH * 0.5f,
                )
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.progressTrack }
                canvas.drawRoundRect(rect, pillH * 0.5f, pillH * 0.5f, bgPaint)
                val bBase = textAreaCenterY - (bPaint.descent() + bPaint.ascent()) * 0.5f
                canvas.drawText(badge, badgeX + padH, bBase, bPaint)
                badgeX += bw + w * 0.015f
            }
        }

        canvas.drawText(countdownText, bounds.right - countdownW, countdownBaseY, countdownPaint)

        // Progress bar (solid for timed steps, dotted for open Until LAP steps, hidden if unknown)
        val barBottom = bounds.bottom
        val barRect = RectF(bounds.left, barTop, bounds.right, barBottom)

        if (snapshot.isOpenStep) {
            val dotRadius = (barBottom - barTop) * 0.45f
            val cy = barRect.centerY()
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.arcNeutral }
            var x = bounds.left + dotRadius
            val spacing = dotRadius * 3.4f
            while (x <= bounds.right - dotRadius) {
                canvas.drawCircle(x, cy, dotRadius, dotPaint)
                x += spacing
            }
        } else {
            val initial = snapshot.stepInitialDurationMs
            val rem = snapshot.stepRemainingMs
            if (initial != null && initial > 0L && rem != null && rem >= 0L) {
                val progress = ((initial - rem).toDouble() / initial.toDouble()).toFloat().coerceIn(0f, 1f)
                val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.progressTrack }
                val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.progressFill }
                val r = barRect.height() * 0.5f
                canvas.drawRoundRect(barRect, r, r, trackPaint)
                if (progress > 0.01f) {
                    val fillRight = (bounds.left + bounds.width() * progress).coerceAtLeast(bounds.left + barRect.height())
                    canvas.drawRoundRect(RectF(bounds.left, barTop, fillRight, barBottom), r, r, fillPaint)
                }
            }
        }
    }

    private fun drawDialSection(
        canvas: Canvas,
        bounds: RectF,
        snapshot: CockpitSnapshot,
        p: Palette,
        compact: Boolean,
    ) {
        val w = bounds.width()
        val h = bounds.height()
        val isPaused = snapshot.rideState == RideRecordingState.PAUSED ||
            snapshot.workoutState == WorkoutPlayState.LOADED_OR_PAUSED
        val cx = bounds.centerX()

        // In full-page mode, reserve headroom above the arc for the external metric title
        // ("3S POWER" / "HEART RATE") so the inner arch has room for a larger primary number.
        val titlePaint = if (!compact) {
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = boldSans
                textSize = (h * 0.105f).coerceIn(17f, 28f)
                color = p.textPrimary
                letterSpacing = 0.06f
            }
        } else {
            null
        }
        val titleReserve = if (titlePaint != null) {
            (titlePaint.descent() - titlePaint.ascent()) + h * 0.025f
        } else {
            0f
        }

        val needleHeadroom = (h * (if (compact) 0.055f else 0.045f)).coerceIn(6f, 12f)
        val arcTopPad = bounds.top + titleReserve + needleHeadroom
        val arcBottomY = bounds.bottom - h * (if (compact) 0.035f else 0.032f)
        val maxRadiusByH = (arcBottomY - arcTopPad).coerceAtLeast(36f)
        val maxRadiusByW = w * (if (compact) 0.45f else 0.475f)
        val outerRadius = min(maxRadiusByW, maxRadiusByH)
        val strokeW = (outerRadius * 0.185f).coerceIn(12f, 34f)
        val midRadius = outerRadius - strokeW * 0.5f
        val innerRadius = (outerRadius - strokeW).coerceAtLeast(24f)
        val cy = arcBottomY

        if (titlePaint != null) {
            val needleTopY = cy - outerRadius - strokeW * 0.22f
            val titleCenterY = (bounds.top + needleTopY) * 0.5f
            val titleBaselineY = titleCenterY - (titlePaint.descent() + titlePaint.ascent()) * 0.5f
            val titleW = titlePaint.measureText(snapshot.dialLabel)
            canvas.drawText(snapshot.dialLabel, cx - titleW * 0.5f, titleBaselineY, titlePaint)
        }

        val arcOval = RectF(cx - midRadius, cy - midRadius, cx + midRadius, cy + midRadius)
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeCap = Paint.Cap.BUTT
            alpha = if (isPaused) 160 else 255
        }

        if (snapshot.mode == CockpitMode.NORMAL) {
            when (snapshot.normalPrimaryMetric) {
                NormalPrimaryMetric.POWER -> drawNormalPowerZoneArc(canvas, arcOval, snapshot, arcPaint, p)
                NormalPrimaryMetric.HEART_RATE -> drawNormalHrZoneArc(canvas, arcOval, snapshot, arcPaint, p)
                NormalPrimaryMetric.CADENCE -> drawNormalCadenceArc(canvas, arcOval, snapshot, arcPaint, p)
                NormalPrimaryMetric.SPEED -> drawNormalSpeedArc(canvas, arcOval, arcPaint)
            }
        } else if (snapshot.targetKind != TargetKind.NONE) {
            val gap = 1.5f
            drawArcZone(canvas, arcOval, 180f, 36f - gap, p.targetRed, arcPaint)
            drawArcZone(canvas, arcOval, 216f, 32f - gap, p.targetAmber, arcPaint)
            drawArcZone(canvas, arcOval, 248f, 44f - gap, p.targetGreen, arcPaint)
            drawArcZone(canvas, arcOval, 292f, 32f - gap, p.targetAmber, arcPaint)
            drawArcZone(canvas, arcOval, 324f, 36f, p.targetRed, arcPaint)
        } else {
            drawArcZone(canvas, arcOval, 180f, 180f, p.arcNeutral, arcPaint)
        }

        // Tapered needle
        val angleDeg = snapshot.needleAngleDeg
        if (angleDeg != null && (snapshot.mode == CockpitMode.NORMAL || snapshot.targetKind != TargetKind.NONE)) {
            drawGaugeNeedle(
                canvas = canvas,
                cx = cx,
                cy = cy,
                innerRadius = midRadius - strokeW * 0.62f,
                outerRadius = midRadius + strokeW * 0.70f,
                angleDeg = angleDeg,
                isPaused = isPaused,
                p = p,
            )
        }

        // 1. Metric label inside the arch only in compact (half-page) mode
        val pillTopY: Float
        if (compact) {
            val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = boldSans
                textSize = (innerRadius * 0.165f).coerceIn(11f, 20f)
                color = p.textPrimary
                letterSpacing = 0.04f
            }
            val labelTopY = cy - innerRadius * 0.86f
            val labelBaselineY = labelTopY - labelPaint.ascent()
            val labelW = labelPaint.measureText(snapshot.dialLabel)
            canvas.drawText(snapshot.dialLabel, cx - labelW * 0.5f, labelBaselineY, labelPaint)
            pillTopY = labelBaselineY + innerRadius * 0.06f
        } else {
            pillTopY = cy - innerRadius * 0.84f
        }

        // 2. Compact colored target/status pill inside the upper arch
        val pillInfo = resolveDialPillInfo(snapshot, isPaused, p)
        var contentTopForValue = pillTopY
        if (pillInfo != null) {
            val pillH = (innerRadius * (if (compact) 0.25f else 0.24f)).coerceIn(20f, 38f)
            val pillBottomY = pillTopY + pillH
            val maxPillW = innerRadius * (if (compact) 1.32f else 1.38f)
            drawCenterStatusPill(
                canvas = canvas,
                cx = cx,
                topY = pillTopY,
                bottomY = pillBottomY,
                text = pillInfo.text,
                bgColor = pillInfo.bgColor,
                useDarkText = pillInfo.useDarkText,
                maxWidth = maxPillW,
            )
            contentTopForValue = pillBottomY + innerRadius * 0.045f
        }

        // 3. Giant live reading tucked cleanly at the base of the arch
        val valueBaselineY = cy + innerRadius * (if (compact) 0.02f else -0.01f)
        val availValueH = (valueBaselineY - contentTopForValue).coerceAtLeast(24f)
        // Digit cap height is ~0.72 * textSize; fit both vertical clearance and inner arch width
        val maxValSizeByH = availValueH / 0.72f
        var valueSize = min(maxValSizeByH, innerRadius * (if (compact) 0.68f else 0.84f)).coerceIn(32f, 132f)

        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldSans
            color = if (snapshot.isPrimarySensorAvailable) p.textPrimary else p.textMuted
            if (isPaused) alpha = 195
        }
        val unitPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldSans
            color = p.textSecondary
            if (isPaused) alpha = 195
        }

        val unitStr = snapshot.dialUnitText
        val maxTotalW = innerRadius * (if (compact) 1.72f else 1.78f)
        val unitScale = if (compact) 0.42f else 0.38f
        while (valueSize > 26f) {
            valuePaint.textSize = valueSize
            unitPaint.textSize = valueSize * unitScale
            val gap = valueSize * 0.055f
            val totalW = valuePaint.measureText(snapshot.dialValueText) + gap + unitPaint.measureText(unitStr)
            if (totalW <= maxTotalW) break
            valueSize -= 2f
        }

        val numW = valuePaint.measureText(snapshot.dialValueText)
        val unitW = unitPaint.measureText(unitStr)
        val unitGap = valueSize * 0.055f
        val startX = cx - (numW + unitGap + unitW) * 0.5f
        canvas.drawText(snapshot.dialValueText, startX, valueBaselineY, valuePaint)
        canvas.drawText(unitStr, startX + numW + unitGap, valueBaselineY, unitPaint)
    }

    private data class DialPillInfo(
        val text: String,
        val bgColor: Int,
        val useDarkText: Boolean,
    )

    private fun resolveDialPillInfo(
        snapshot: CockpitSnapshot,
        isPaused: Boolean,
        p: Palette,
    ): DialPillInfo? {
        if (snapshot.mode == CockpitMode.WORKOUT) {
            if (!snapshot.isPrimarySensorAvailable) {
                val err = snapshot.sensorUnavailableLabel ?: "NO SENSOR"
                return DialPillInfo(err.uppercase(), p.alertText, useDarkText = false)
            }
            if (isPaused) {
                val label = snapshot.statusPillText ?: "PAUSED"
                return DialPillInfo(label, p.progressTrack, useDarkText = !p.isNight)
            }
            if (snapshot.targetKind == TargetKind.NONE) {
                return DialPillInfo("OPEN STEP", p.progressTrack, useDarkText = !p.isNight)
            }
            val rawRange = snapshot.targetRangeText
            if (!rawRange.isNullOrBlank()) {
                val compactRange = rawRange
                    .replace(" W", "")
                    .replace(" bpm", "")
                    .trim()
                return DialPillInfo(
                    text = compactRange,
                    bgColor = snapshot.statusPillBgColor ?: p.progressTrack,
                    useDarkText = snapshot.statusPillUseDarkText,
                )
            }
        }
        val statusText = snapshot.statusPillText
        if (!statusText.isNullOrBlank()) {
            return DialPillInfo(
                text = statusText,
                bgColor = snapshot.statusPillBgColor ?: p.progressTrack,
                useDarkText = snapshot.statusPillUseDarkText,
            )
        }
        return null
    }

    private fun drawNormalPowerZoneArc(
        canvas: Canvas,
        oval: RectF,
        snapshot: CockpitSnapshot,
        paint: Paint,
        p: Palette,
    ) {
        val zones = snapshot.normalPowerZones
        if (zones.isEmpty()) {
            drawArcZone(canvas, oval, 180f, 180f, p.arcNeutral, paint)
            return
        }
        val maxZoneMin = zones.lastOrNull()?.min?.toDouble() ?: (snapshot.ftpWatts * 1.5)
        val maxScale = max(snapshot.ftpWatts * 1.55, maxZoneMin * 1.15).coerceAtLeast(250.0)
        val palette = if (zones.size <= 5) {
            listOf(
                MetricZoneResolver.ZONE_1_MINT,
                MetricZoneResolver.ZONE_2_GREEN,
                MetricZoneResolver.ZONE_3_YELLOW,
                MetricZoneResolver.ZONE_4_CORAL,
                MetricZoneResolver.ZONE_6_RED,
            )
        } else {
            listOf(
                MetricZoneResolver.ZONE_1_MINT,
                MetricZoneResolver.ZONE_2_GREEN,
                MetricZoneResolver.ZONE_3_YELLOW,
                MetricZoneResolver.ZONE_4_CORAL,
                MetricZoneResolver.ZONE_5_ORANGE_RED,
                MetricZoneResolver.ZONE_6_RED,
                MetricZoneResolver.ZONE_7_PURPLE,
            )
        }

        val gap = 1.4f
        zones.forEachIndexed { idx, zone ->
            val zStart = if (idx == 0) 0.0 else zone.min.toDouble()
            val zEnd = if (idx == zones.lastIndex) maxScale else zone.max.toDouble().coerceAtMost(maxScale)
            if (zEnd <= zStart) return@forEachIndexed

            val startDeg = 180f + (zStart / maxScale).toFloat().coerceIn(0f, 1f) * 180f
            val endDeg = 180f + (zEnd / maxScale).toFloat().coerceIn(0f, 1f) * 180f
            val sweep = (endDeg - startDeg - if (idx < zones.lastIndex) gap else 0f).coerceAtLeast(2f)
            val color = palette[idx.coerceIn(0, palette.lastIndex)].bgColor
            drawArcZone(canvas, oval, startDeg, sweep, color, paint)
        }
    }

    private fun drawNormalHrZoneArc(
        canvas: Canvas,
        oval: RectF,
        snapshot: CockpitSnapshot,
        paint: Paint,
        p: Palette,
    ) {
        val zones = snapshot.normalHrZones
        if (zones.isEmpty()) {
            drawArcZone(canvas, oval, 180f, 180f, p.arcNeutral, paint)
            return
        }
        val minScale = (zones.firstOrNull()?.max?.minus(45) ?: 60).coerceIn(45, 110).toDouble()
        val maxZoneMin = zones.lastOrNull()?.min?.toDouble() ?: 180.0
        val maxScale = max(maxZoneMin * 1.08, minScale + 60.0)
        val span = (maxScale - minScale).coerceAtLeast(1.0)
        val palette = if (zones.size <= 5) {
            listOf(
                MetricZoneResolver.ZONE_1_MINT,
                MetricZoneResolver.ZONE_2_GREEN,
                MetricZoneResolver.ZONE_3_YELLOW,
                MetricZoneResolver.ZONE_4_CORAL,
                MetricZoneResolver.ZONE_6_RED,
            )
        } else {
            listOf(
                MetricZoneResolver.ZONE_1_MINT,
                MetricZoneResolver.ZONE_2_GREEN,
                MetricZoneResolver.ZONE_3_YELLOW,
                MetricZoneResolver.ZONE_4_CORAL,
                MetricZoneResolver.ZONE_5_ORANGE_RED,
                MetricZoneResolver.ZONE_6_RED,
                MetricZoneResolver.ZONE_7_PURPLE,
            )
        }

        val gap = 1.4f
        zones.forEachIndexed { idx, zone ->
            val zStart = if (idx == 0) minScale else zone.min.toDouble().coerceAtLeast(minScale)
            val zEnd = if (idx == zones.lastIndex) maxScale else zone.max.toDouble().coerceAtMost(maxScale)
            if (zEnd <= zStart) return@forEachIndexed

            val startDeg = 180f + ((zStart - minScale) / span).toFloat().coerceIn(0f, 1f) * 180f
            val endDeg = 180f + ((zEnd - minScale) / span).toFloat().coerceIn(0f, 1f) * 180f
            val sweep = (endDeg - startDeg - if (idx < zones.lastIndex) gap else 0f).coerceAtLeast(2f)
            val color = palette[idx.coerceIn(0, palette.lastIndex)].bgColor
            drawArcZone(canvas, oval, startDeg, sweep, color, paint)
        }
    }

    private fun drawNormalCadenceArc(
        canvas: Canvas,
        oval: RectF,
        snapshot: CockpitSnapshot,
        paint: Paint,
        p: Palette,
    ) {
        val lowGreen = minOf(snapshot.cadenceGreenMin, snapshot.cadenceGreenMax).toDouble()
        val highGreen = maxOf(snapshot.cadenceGreenMin, snapshot.cadenceGreenMax).toDouble()
        val margin = MetricZoneResolver.DEFAULT_CADENCE_AMBER_MARGIN.toDouble()
        val minScale = (lowGreen - margin * 2.5).coerceAtLeast(30.0)
        val maxScale = (highGreen + margin * 2.5).coerceAtLeast(minScale + 40.0)
        val span = (maxScale - minScale).coerceAtLeast(1.0)

        val segments = listOf(
            Triple(minScale, (lowGreen - margin).coerceAtLeast(minScale), p.targetRed),
            Triple((lowGreen - margin).coerceAtLeast(minScale), lowGreen, p.targetAmber),
            Triple(lowGreen, highGreen, p.targetGreen),
            Triple(highGreen, (highGreen + margin).coerceAtMost(maxScale), p.targetAmber),
            Triple((highGreen + margin).coerceAtMost(maxScale), maxScale, p.targetRed),
        )
        val gap = 1.5f
        segments.forEachIndexed { idx, (s, e, color) ->
            if (e <= s) return@forEachIndexed
            val startDeg = 180f + ((s - minScale) / span).toFloat().coerceIn(0f, 1f) * 180f
            val endDeg = 180f + ((e - minScale) / span).toFloat().coerceIn(0f, 1f) * 180f
            val sweep = (endDeg - startDeg - if (idx < segments.lastIndex) gap else 0f).coerceAtLeast(2f)
            drawArcZone(canvas, oval, startDeg, sweep, color, paint)
        }
    }

    private fun drawNormalSpeedArc(
        canvas: Canvas,
        oval: RectF,
        paint: Paint,
    ) {
        val palette = MetricZoneResolver.SPEED_7_PALETTE
        val count = palette.size
        val stepDeg = 180f / count.toFloat()
        val gap = 1.5f
        palette.forEachIndexed { idx, style ->
            val startDeg = 180f + idx * stepDeg
            val sweep = (stepDeg - if (idx < count - 1) gap else 0f).coerceAtLeast(2f)
            drawArcZone(canvas, oval, startDeg, sweep, style.bgColor, paint)
        }
    }

    private fun drawArcZone(
        canvas: Canvas,
        oval: RectF,
        startDeg: Float,
        sweepDeg: Float,
        color: Int,
        paint: Paint,
    ) {
        paint.color = color
        canvas.drawArc(oval, startDeg, sweepDeg, false, paint)
    }

    private fun drawGaugeNeedle(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        innerRadius: Float,
        outerRadius: Float,
        angleDeg: Float,
        isPaused: Boolean,
        p: Palette,
    ) {
        val rad = Math.toRadians(angleDeg.toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()
        val perpX = -sinA
        val perpY = cosA

        val innerX = cx + innerRadius * cosA
        val innerY = cy + innerRadius * sinA
        val outerX = cx + outerRadius * cosA
        val outerY = cy + outerRadius * sinA

        val halfBaseInner = max(2.2f, (outerRadius - innerRadius) * 0.045f)
        val halfBaseOuter = max(4.2f, (outerRadius - innerRadius) * 0.095f)

        val path = Path().apply {
            moveTo(innerX - perpX * halfBaseInner, innerY - perpY * halfBaseInner)
            lineTo(outerX - perpX * halfBaseOuter, outerY - perpY * halfBaseOuter)
            lineTo(outerX + perpX * halfBaseOuter, outerY + perpY * halfBaseOuter)
            lineTo(innerX + perpX * halfBaseInner, innerY + perpY * halfBaseInner)
            close()
        }

        val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = p.needleOutline
            alpha = if (isPaused) 170 else 255
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = p.needleFill
            alpha = if (isPaused) 170 else 255
        }
        canvas.drawPath(path, outlinePaint)
        canvas.drawPath(path, fillPaint)
    }

    private fun drawCenterStatusPill(
        canvas: Canvas,
        cx: Float,
        topY: Float,
        bottomY: Float,
        text: String,
        bgColor: Int,
        useDarkText: Boolean,
        maxWidth: Float = Float.MAX_VALUE,
    ) {
        val pillH = (bottomY - topY).coerceIn(18f, 38f)
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldSans
            textSize = (pillH * 0.64f).coerceIn(12f, 24f)
            color = if (useDarkText) 0xFF0A0B0D.toInt() else 0xFFFFFFFF.toInt()
        }
        var padH = textPaint.textSize * 0.85f
        while (textPaint.textSize > 11f && textPaint.measureText(text) + padH * 2f > maxWidth) {
            textPaint.textSize -= 1f
            padH = textPaint.textSize * 0.75f
        }
        val clipped = if (maxWidth.isFinite()) {
            TextUtils.ellipsize(text, textPaint, (maxWidth - padH * 2f).coerceAtLeast(24f), TextUtils.TruncateAt.END).toString()
        } else {
            text
        }
        val tw = textPaint.measureText(clipped)
        val pw = (tw + padH * 2f).coerceAtMost(maxWidth)
        val rect = RectF(cx - pw * 0.5f, topY, cx + pw * 0.5f, topY + pillH)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        val r = pillH * 0.5f
        canvas.drawRoundRect(rect, r, r, bgPaint)
        val baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) * 0.5f
        canvas.drawText(clipped, cx - tw * 0.5f, baseline, textPaint)
    }

    private fun drawTileGrid(
        canvas: Canvas,
        bounds: RectF,
        tiles: List<TileVisual>,
        columns: Int,
        rows: Int,
        p: Palette,
        showSwappableHint: Boolean = false,
        swapTransition: SwapTransitionEffect? = null,
    ) {
        if (tiles.isEmpty() || columns <= 0 || rows <= 0) return
        val gapX = bounds.width() * 0.016f
        val gapY = bounds.height() * 0.022f
        val tileW = (bounds.width() - gapX * (columns - 1)) / columns.toFloat()
        val tileH = (bounds.height() - gapY * (rows - 1)) / rows.toFloat()

        tiles.take(columns * rows).forEachIndexed { idx, tile ->
            val col = idx % columns
            val row = idx / columns
            val left = bounds.left + col * (tileW + gapX)
            val top = bounds.top + row * (tileH + gapY)
            val rect = RectF(left, top, left + tileW, top + tileH)
            val pulseAlpha = if (swapTransition != null && swapTransition.sourceSlotIndex == idx) {
                (1f - swapTransition.progress).coerceIn(0f, 1f)
            } else {
                0f
            }
            drawTile(
                canvas = canvas,
                rect = rect,
                tile = tile,
                p = p,
                showSwappableHint = showSwappableHint && tile.isSwappable,
                swapPulseStrength = pulseAlpha,
            )
        }
    }

    private fun drawSwapFlightOverlay(
        canvas: Canvas,
        dialBounds: RectF,
        gridBounds: RectF,
        columns: Int,
        rows: Int,
        fx: SwapTransitionEffect,
        p: Palette,
    ) {
        val totalSlots = columns * rows
        if (fx.sourceSlotIndex !in 0 until totalSlots) return
        val t = fx.progress.coerceIn(0f, 1f)
        // Ease-out cubic for snappy lift into the dial
        val eased = 1f - (1f - t) * (1f - t) * (1f - t)

        val gapX = gridBounds.width() * 0.016f
        val gapY = gridBounds.height() * 0.022f
        val tileW = (gridBounds.width() - gapX * (columns - 1)) / columns.toFloat()
        val tileH = (gridBounds.height() - gapY * (rows - 1)) / rows.toFloat()
        val col = fx.sourceSlotIndex % columns
        val row = fx.sourceSlotIndex / columns
        val startX = gridBounds.left + col * (tileW + gapX) + tileW * 0.5f
        val startY = gridBounds.top + row * (tileH + gapY) + tileH * 0.5f
        val endX = dialBounds.centerX()
        val endY = dialBounds.centerY()

        val curX = startX + (endX - startX) * eased
        val curY = startY + (endY - startY) * eased
        val alpha = ((1f - t * 0.85f).coerceIn(0f, 1f) * 255f).roundToInt()
        if (alpha <= 8) return

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldSans
            textSize = (dialBounds.height() * 0.085f).coerceIn(14f, 22f)
            color = 0xFF090D12.toInt()
            this.alpha = alpha
        }
        val tw = textPaint.measureText(fx.badgeLabel)
        val padH = textPaint.textSize * 0.85f
        val pillH = textPaint.textSize * 1.65f
        val pillW = tw + padH * 2f
        val pillRect = RectF(curX - pillW * 0.5f, curY - pillH * 0.5f, curX + pillW * 0.5f, curY + pillH * 0.5f)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.accentBlue
            this.alpha = alpha
        }
        canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, bgPaint)
        val baseline = pillRect.centerY() - (textPaint.descent() + textPaint.ascent()) * 0.5f
        canvas.drawText(fx.badgeLabel, curX - tw * 0.5f, baseline, textPaint)
    }

    private fun drawTile(
        canvas: Canvas,
        rect: RectF,
        tile: TileVisual,
        p: Palette,
        showSwappableHint: Boolean = false,
        swapPulseStrength: Float = 0f,
    ) {
        val w = rect.width()
        val h = rect.height()
        val radius = min(w, h) * 0.12f

        val bgColor = tile.bgColor ?: p.cardBg
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = bgColor
        }
        canvas.drawRoundRect(rect, radius, radius, fillPaint)

        if (tile.bgColor == null) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.6f
                color = p.cardBorder
            }
            canvas.drawRoundRect(rect, radius, radius, borderPaint)
        }

        if (swapPulseStrength > 0.02f) {
            val pulsePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 4.5f
                color = p.accentBlue
                alpha = (swapPulseStrength * 255f).roundToInt().coerceIn(0, 255)
            }
            val inset = 2.2f
            canvas.drawRoundRect(
                RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset),
                radius,
                radius,
                pulsePaint,
            )
        }

        if (showSwappableHint) {
            val dotRadius = (min(w, h) * 0.032f).coerceIn(2.6f, 4.5f)
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = when {
                    tile.bgColor != null && tile.useDarkContent -> 0x660A0B0D
                    tile.bgColor != null -> 0x88FFFFFF.toInt()
                    else -> p.accentBlue
                }
            }
            canvas.drawCircle(
                rect.right - dotRadius * 2.5f,
                rect.top + dotRadius * 2.5f,
                dotRadius,
                dotPaint,
            )
        }

        val hasColoredBg = tile.bgColor != null
        val titleColor = when {
            hasColoredBg && tile.useDarkContent -> 0xFF0A0B0D.toInt()
            hasColoredBg -> 0xFFFFFFFF.toInt()
            else -> p.textPrimary
        }
        val valueColor = when {
            hasColoredBg && tile.useDarkContent -> 0xFF0A0B0D.toInt()
            hasColoredBg -> 0xFFFFFFFF.toInt()
            tile.isMutedValue -> p.textMuted
            else -> p.textPrimary
        }

        val cx = rect.centerX()
        val padX = w * 0.045f
        val maxContentW = w - padX * 2f

        // Large high-contrast tile header with icon
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = condensedBold
            textSize = (h * 0.215f).coerceIn(14f, 25f)
            color = titleColor
            textAlign = Paint.Align.LEFT
        }
        val iconColor = titleColor
        val hasIcon = tile.icon != TileIcon.NONE
        var iconSize = if (hasIcon) titlePaint.textSize * 1.12f else 0f
        var iconGap = if (hasIcon) (iconSize * 0.24f).coerceIn(3f, 6f) else 0f
        val rawTitleW = titlePaint.measureText(tile.title)
        val neededHeaderW = iconSize + iconGap + rawTitleW
        if (neededHeaderW > maxContentW && neededHeaderW > 0f) {
            val shrink = (maxContentW / neededHeaderW).coerceIn(0.68f, 1.0f)
            titlePaint.textSize = (titlePaint.textSize * shrink).coerceAtLeast(12f)
            iconSize = if (hasIcon) titlePaint.textSize * 1.12f else 0f
            iconGap = if (hasIcon) (iconSize * 0.22f).coerceIn(2.5f, 5f) else 0f
        }
        val availLabelW = (maxContentW - iconSize - iconGap).coerceAtLeast(24f)
        val clippedTitle = TextUtils.ellipsize(tile.title, titlePaint, availLabelW, TextUtils.TruncateAt.END).toString()
        val finalTitleW = titlePaint.measureText(clippedTitle)
        val totalHeaderW = iconSize + iconGap + finalTitleW
        val headerStartX = cx - totalHeaderW * 0.5f
        val titleCenterY = rect.top + h * 0.20f
        if (hasIcon) {
            drawTileIcon(
                canvas = canvas,
                cx = headerStartX + iconSize * 0.5f,
                cy = titleCenterY,
                size = iconSize,
                icon = tile.icon,
                color = iconColor,
            )
        }
        val titleBase = titleCenterY - (titlePaint.descent() + titlePaint.ascent()) * 0.5f
        canvas.drawText(clippedTitle, headerStartX + iconSize + iconGap, titleBase, titlePaint)

        // Giant centered number filling the lower card area (no units, no zone/IN RANGE caption)
        var valueSize = (h * 0.64f).coerceIn(26f, 92f)
        val valCenterY = rect.top + h * 0.64f
        if (tile.valueSuffixText.isNotEmpty()) {
            val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = condensedBold
                color = valueColor
                textAlign = Paint.Align.LEFT
            }
            val suffixPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = condensedBold
                color = if (hasColoredBg) valueColor else p.textSecondary
                alpha = if (hasColoredBg) 215 else 235
                textAlign = Paint.Align.LEFT
            }
            while (valueSize > 18f) {
                valuePaint.textSize = valueSize
                suffixPaint.textSize = valueSize * 0.50f
                val gap = valueSize * 0.04f
                val totalW = valuePaint.measureText(tile.valueText) + gap + suffixPaint.measureText(tile.valueSuffixText)
                if (totalW <= maxContentW) break
                valueSize -= 1.5f
            }
            val mainW = valuePaint.measureText(tile.valueText)
            val suffixW = suffixPaint.measureText(tile.valueSuffixText)
            val gap = valueSize * 0.04f
            val startX = cx - (mainW + gap + suffixW) * 0.5f
            val valBase = valCenterY - (valuePaint.descent() + valuePaint.ascent()) * 0.5f
            canvas.drawText(tile.valueText, startX, valBase, valuePaint)
            canvas.drawText(tile.valueSuffixText, startX + mainW + gap, valBase, suffixPaint)
        } else {
            val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = condensedBold
                color = valueColor
                textAlign = Paint.Align.CENTER
            }
            while (valueSize > 18f) {
                valuePaint.textSize = valueSize
                if (valuePaint.measureText(tile.valueText) <= maxContentW) break
                valueSize -= 1.5f
            }
            val valBase = valCenterY - (valuePaint.descent() + valuePaint.ascent()) * 0.5f
            canvas.drawText(tile.valueText, cx, valBase, valuePaint)
        }
    }

    private fun drawTileIcon(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        icon: TileIcon,
        color: Int,
    ) {
        val l = cx - size * 0.5f
        val t = cy - size * 0.5f
        val s = size

        when (icon) {
            TileIcon.HEART -> {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    this.color = color
                }
                val path = Path().apply {
                    moveTo(cx, t + s * 0.90f)
                    cubicTo(
                        l + s * 0.06f, t + s * 0.62f,
                        l + s * 0.02f, t + s * 0.24f,
                        l + s * 0.27f, t + s * 0.14f,
                    )
                    cubicTo(
                        l + s * 0.40f, t + s * 0.09f,
                        cx - s * 0.02f, t + s * 0.19f,
                        cx, t + s * 0.30f,
                    )
                    cubicTo(
                        cx + s * 0.02f, t + s * 0.19f,
                        l + s * 0.60f, t + s * 0.09f,
                        l + s * 0.73f, t + s * 0.14f,
                    )
                    cubicTo(
                        l + s * 0.98f, t + s * 0.24f,
                        l + s * 0.94f, t + s * 0.62f,
                        cx, t + s * 0.90f,
                    )
                    close()
                }
                canvas.drawPath(path, paint)
            }

            TileIcon.PEDALS -> {
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(1.5f, s * 0.11f)
                    strokeCap = Paint.Cap.ROUND
                    this.color = color
                }
                val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    this.color = color
                }
                val ringR = s * 0.22f
                val topPedalX = l + s * 0.26f
                val topPedalY = t + s * 0.17f
                val botPedalX = l + s * 0.74f
                val botPedalY = t + s * 0.83f

                canvas.drawCircle(cx, cy, ringR, strokePaint)

                val dx = botPedalX - cx
                val dy = botPedalY - cy
                val len = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
                val ux = dx / len
                val uy = dy / len
                canvas.drawLine(cx - ux * ringR, cy - uy * ringR, topPedalX, topPedalY, strokePaint)
                canvas.drawLine(cx + ux * ringR, cy + uy * ringR, botPedalX, botPedalY, strokePaint)

                val pedalHalfW = s * 0.23f
                val pedalHalfH = max(1.1f, s * 0.085f)
                val pedalR = pedalHalfH * 0.45f
                canvas.drawRoundRect(
                    RectF(topPedalX - pedalHalfW, topPedalY - pedalHalfH, topPedalX + pedalHalfW, topPedalY + pedalHalfH),
                    pedalR,
                    pedalR,
                    fillPaint,
                )
                canvas.drawRoundRect(
                    RectF(botPedalX - pedalHalfW, botPedalY - pedalHalfH, botPedalX + pedalHalfW, botPedalY + pedalHalfH),
                    pedalR,
                    pedalR,
                    fillPaint,
                )
            }

            TileIcon.LIGHTNING -> {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    this.color = color
                }
                val path = Path().apply {
                    moveTo(l + s * 0.58f, t + s * 0.04f)
                    lineTo(l + s * 0.18f, t + s * 0.54f)
                    lineTo(l + s * 0.47f, t + s * 0.54f)
                    lineTo(l + s * 0.38f, t + s * 0.96f)
                    lineTo(l + s * 0.82f, t + s * 0.44f)
                    lineTo(l + s * 0.53f, t + s * 0.44f)
                    close()
                }
                canvas.drawPath(path, paint)
            }

            TileIcon.SPEED -> {
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(1.6f, s * 0.12f)
                    strokeCap = Paint.Cap.ROUND
                    this.color = color
                }
                val r = s * 0.38f
                val arcOval = RectF(cx - r, cy - r * 0.72f, cx + r, cy + r * 1.28f)
                canvas.drawArc(arcOval, 195f, 150f, false, strokePaint)
                canvas.drawLine(cx, cy + r * 0.26f, cx + r * 0.56f, cy - r * 0.32f, strokePaint)
            }

            TileIcon.CLOCK -> {
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(1.5f, s * 0.11f)
                    strokeCap = Paint.Cap.ROUND
                    this.color = color
                }
                val r = s * 0.36f
                canvas.drawCircle(cx, cy + s * 0.04f, r, strokePaint)
                canvas.drawLine(cx, cy + s * 0.04f, cx, cy - r * 0.52f, strokePaint)
                canvas.drawLine(cx, cy + s * 0.04f, cx + r * 0.48f, cy + s * 0.04f, strokePaint)
            }

            TileIcon.WORKOUT -> {
                val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    this.color = color
                }
                val barH = max(1.8f, s * 0.14f)
                canvas.drawRect(l + s * 0.24f, cy - barH * 0.5f, l + s * 0.76f, cy + barH * 0.5f, fillPaint)
                val plateW = max(2.2f, s * 0.15f)
                val plateH = s * 0.58f
                val plateR = plateW * 0.35f
                canvas.drawRoundRect(
                    RectF(l + s * 0.10f, cy - plateH * 0.5f, l + s * 0.10f + plateW, cy + plateH * 0.5f),
                    plateR,
                    plateR,
                    fillPaint,
                )
                canvas.drawRoundRect(
                    RectF(l + s * 0.90f - plateW, cy - plateH * 0.5f, l + s * 0.90f, cy + plateH * 0.5f),
                    plateR,
                    plateR,
                    fillPaint,
                )
            }

            TileIcon.ROUTE -> {
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(1.5f, s * 0.11f)
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    this.color = color
                }
                val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    this.color = color
                }
                val dotR = max(1.6f, s * 0.12f)
                canvas.drawCircle(l + s * 0.22f, t + s * 0.24f, dotR, fillPaint)
                canvas.drawCircle(l + s * 0.78f, t + s * 0.76f, dotR, fillPaint)
                val path = Path().apply {
                    moveTo(l + s * 0.32f, t + s * 0.24f)
                    lineTo(l + s * 0.68f, t + s * 0.24f)
                    cubicTo(l + s * 0.84f, t + s * 0.24f, l + s * 0.84f, t + s * 0.50f, l + s * 0.60f, t + s * 0.50f)
                    lineTo(l + s * 0.36f, t + s * 0.50f)
                    cubicTo(l + s * 0.16f, t + s * 0.50f, l + s * 0.16f, t + s * 0.76f, l + s * 0.42f, t + s * 0.76f)
                    lineTo(l + s * 0.68f, t + s * 0.76f)
                }
                canvas.drawPath(path, strokePaint)
            }

            TileIcon.MOUNTAIN -> {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    this.color = color
                }
                val path = Path().apply {
                    moveTo(l + s * 0.08f, t + s * 0.84f)
                    lineTo(l + s * 0.42f, t + s * 0.20f)
                    lineTo(l + s * 0.60f, t + s * 0.54f)
                    lineTo(l + s * 0.72f, t + s * 0.36f)
                    lineTo(l + s * 0.94f, t + s * 0.84f)
                    close()
                }
                canvas.drawPath(path, paint)
            }

            TileIcon.BATTERY -> {
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(1.4f, s * 0.10f)
                    this.color = color
                }
                val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    this.color = color
                }
                val body = RectF(l + s * 0.10f, t + s * 0.28f, l + s * 0.82f, t + s * 0.74f)
                canvas.drawRoundRect(body, s * 0.08f, s * 0.08f, strokePaint)
                canvas.drawRoundRect(
                    RectF(l + s * 0.84f, t + s * 0.41f, l + s * 0.93f, t + s * 0.61f),
                    s * 0.04f,
                    s * 0.04f,
                    fillPaint,
                )
                canvas.drawRect(l + s * 0.19f, t + s * 0.37f, l + s * 0.64f, t + s * 0.65f, fillPaint)
            }

            TileIcon.THERMO -> {
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(1.4f, s * 0.10f)
                    strokeCap = Paint.Cap.ROUND
                    this.color = color
                }
                val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    this.color = color
                }
                val bulbR = s * 0.20f
                val bulbCy = t + s * 0.72f
                canvas.drawCircle(cx, bulbCy, bulbR, fillPaint)
                canvas.drawLine(cx, bulbCy - bulbR * 0.6f, cx, t + s * 0.14f, strokePaint)
                canvas.drawLine(cx + s * 0.16f, t + s * 0.26f, cx + s * 0.28f, t + s * 0.26f, strokePaint)
                canvas.drawLine(cx + s * 0.16f, t + s * 0.42f, cx + s * 0.28f, t + s * 0.42f, strokePaint)
            }

            TileIcon.NONE -> Unit
        }
    }

    private fun formatDurationLabel(ms: Long?): String =
        com.karoocockpit.domain.CockpitFormatter.formatDurationMs(ms)
}
