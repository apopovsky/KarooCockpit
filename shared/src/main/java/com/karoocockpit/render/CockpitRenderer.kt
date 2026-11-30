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
import com.karoocockpit.domain.RideRecordingState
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

        val padX = w * 0.032f
        val topSafeY = h * 0.022f

        val dialTopY: Float
        val dialBottomY: Float
        if (snapshot.mode == CockpitMode.WORKOUT) {
            val headerBottomY = topSafeY + h * 0.105f
            drawWorkoutHeader(
                canvas = canvas,
                bounds = RectF(padX, topSafeY, w - padX, headerBottomY),
                snapshot = snapshot,
                p = p,
            )
            dialTopY = headerBottomY + h * 0.012f
            dialBottomY = h * 0.565f
        } else {
            dialTopY = topSafeY + h * 0.01f
            dialBottomY = h * 0.555f
        }

        drawDialSection(
            canvas = canvas,
            bounds = RectF(padX, dialTopY, w - padX, dialBottomY),
            snapshot = snapshot,
            p = p,
            compact = false,
        )

        val gridTop = dialBottomY + h * 0.016f
        val gridBottom = h - h * 0.018f
        drawTileGrid(
            canvas = canvas,
            bounds = RectF(padX, gridTop, w - padX, gridBottom),
            tiles = snapshot.tiles,
            columns = 3,
            rows = 2,
            p = p,
        )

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

        val padX = w * 0.03f
        val padY = h * 0.03f

        val dialTop: Float
        if (snapshot.mode == CockpitMode.WORKOUT) {
            val headerBottom = padY + h * 0.17f
            drawWorkoutHeader(canvas, RectF(padX, padY, w - padX, headerBottom), snapshot, p)
            dialTop = headerBottom + h * 0.02f
        } else {
            dialTop = padY
        }

        val dialBottom = h * 0.64f
        drawDialSection(
            canvas = canvas,
            bounds = RectF(padX, dialTop, w - padX, dialBottom),
            snapshot = snapshot,
            p = p,
            compact = true,
        )

        drawTileGrid(
            canvas = canvas,
            bounds = RectF(padX, dialBottom + h * 0.025f, w - padX, h - padY),
            tiles = snapshot.tiles.take(3),
            columns = 3,
            rows = 1,
            p = p,
        )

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
            typeface = boldSans
            textSize = (h * 0.34f).coerceIn(14f, 24f)
            color = p.textSecondary
        }

        val countdownText = when {
            snapshot.isOpenStep -> "UNTIL LAP"
            snapshot.stepRemainingMs != null -> formatDurationLabel(snapshot.stepRemainingMs)
            else -> "—"
        }
        val countdownPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldSans
            textSize = (h * 0.44f).coerceIn(18f, 30f)
            color = if (snapshot.isOpenStep) p.accentBlue else p.textPrimary
        }

        val baselineY = bounds.top + h * 0.50f
        canvas.drawText(stepText, bounds.left, baselineY, stepPaint)

        // Optional difficulty / repeat pill beside STEP X / N
        var badgeX = bounds.left + stepPaint.measureText(stepText) + w * 0.025f
        val badges = buildList {
            if (kotlin.math.abs(snapshot.workoutDifficultyMultiplier - 1.0) >= 0.005) {
                add("${(snapshot.workoutDifficultyMultiplier * 100.0).roundToInt()}%")
            }
            if (snapshot.setRepeatCurrent != null && snapshot.setRepeatTotal != null && snapshot.setRepeatTotal > 1) {
                add("${snapshot.setRepeatCurrent}/${snapshot.setRepeatTotal}")
            }
        }
        val countdownW = countdownPaint.measureText(countdownText)
        val badgeLimitX = bounds.right - countdownW - w * 0.03f
        badges.forEach { badge ->
            val bSize = stepPaint.textSize * 0.72f
            val bPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = boldSans
                textSize = bSize
                color = p.textPrimary
            }
            val bw = bPaint.measureText(badge) + bSize * 1.1f
            if (badgeX + bw <= badgeLimitX) {
                val rect = RectF(badgeX, baselineY - bSize * 1.18f, badgeX + bw, baselineY + bSize * 0.25f)
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.progressTrack }
                canvas.drawRoundRect(rect, rect.height() * 0.45f, rect.height() * 0.45f, bgPaint)
                canvas.drawText(badge, badgeX + bSize * 0.55f, baselineY - bSize * 0.1f, bPaint)
                badgeX += bw + w * 0.015f
            }
        }

        canvas.drawText(countdownText, bounds.right - countdownW, baselineY, countdownPaint)

        // Progress bar (solid for timed steps, dotted for open Until LAP steps, hidden if unknown)
        val barTop = bounds.bottom - (h * 0.18f).coerceIn(6f, 10f)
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

        // Top metric label ("3S POWER" / "HEART RATE")
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldSans
            textSize = (h * (if (compact) 0.09f else 0.068f)).coerceIn(12f, 20f)
            color = p.textSecondary
            letterSpacing = 0.05f
        }
        val labelY = bounds.top + labelPaint.textSize
        val labelW = labelPaint.measureText(snapshot.dialLabel)
        canvas.drawText(snapshot.dialLabel, bounds.centerX() - labelW * 0.5f, labelY, labelPaint)

        // Semicircular arc geometry
        val arcTopPad = labelY + h * 0.03f
        val arcBottomY = bounds.top + h * (if (compact) 0.72f else 0.69f)
        val maxRadiusByH = (arcBottomY - arcTopPad).coerceAtLeast(32f)
        val maxRadiusByW = w * (if (compact) 0.43f else 0.45f)
        val outerRadius = min(maxRadiusByW, maxRadiusByH)
        val strokeW = (outerRadius * 0.195f).coerceIn(12f, 34f)
        val midRadius = outerRadius - strokeW * 0.5f
        val cx = bounds.centerX()
        val cy = arcBottomY

        val arcOval = RectF(cx - midRadius, cy - midRadius, cx + midRadius, cy + midRadius)
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeCap = Paint.Cap.BUTT
            alpha = if (isPaused) 160 else 255
        }

        if (snapshot.mode == CockpitMode.NORMAL) {
            drawNormalPowerZoneArc(canvas, arcOval, snapshot, arcPaint, p)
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
                innerRadius = midRadius - strokeW * 0.64f,
                outerRadius = midRadius + strokeW * 0.72f,
                angleDeg = angleDeg,
                isPaused = isPaused,
                p = p,
            )
        }

        // Giant live reading centered inside/below arch
        val valueSize = (h * (if (compact) 0.31f else 0.275f)).coerceIn(34f, 96f)
        val unitSize = valueSize * 0.39f
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldSans
            textSize = valueSize
            color = if (snapshot.isPrimarySensorAvailable) p.textPrimary else p.textMuted
            if (isPaused) alpha = 195
        }
        val unitPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldSans
            textSize = unitSize
            color = p.textSecondary
            if (isPaused) alpha = 195
        }

        val unitStr = " ${snapshot.dialUnitText}"
        val numW = valuePaint.measureText(snapshot.dialValueText)
        val unitW = unitPaint.measureText(unitStr)
        val valueBaselineY = cy + h * (if (compact) 0.02f else 0.03f)
        val startX = cx - (numW + unitW) * 0.5f
        canvas.drawText(snapshot.dialValueText, startX, valueBaselineY, valuePaint)
        canvas.drawText(unitStr, startX + numW, valueBaselineY, unitPaint)

        // Target / sensor-unavailable line + status pill
        val infoTopY = valueBaselineY + h * 0.04f
        val rowBottomY = bounds.bottom
        val infoH = (rowBottomY - infoTopY).coerceAtLeast(18f)

        val targetLine = when {
            !snapshot.isPrimarySensorAvailable && snapshot.mode == CockpitMode.WORKOUT -> {
                val base = snapshot.targetRangeText
                val err = snapshot.sensorUnavailableLabel ?: "Sensor unavailable"
                if (base != null) "$base · $err" else err
            }
            snapshot.mode == CockpitMode.WORKOUT && snapshot.targetKind == TargetKind.NONE -> {
                "Open step"
            }
            else -> snapshot.targetRangeText
        }

        if (!targetLine.isNullOrBlank()) {
            val targetPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = boldSans
                textSize = (infoH * (if (snapshot.statusPillText != null) 0.36f else 0.50f)).coerceIn(13f, 26f)
                color = if (!snapshot.isPrimarySensorAvailable && snapshot.mode == CockpitMode.WORKOUT) {
                    p.alertText
                } else {
                    p.textPrimary
                }
            }
            val clipped = TextUtils.ellipsize(targetLine, targetPaint, w * 0.94f, TextUtils.TruncateAt.END).toString()
            val tw = targetPaint.measureText(clipped)
            val ty = infoTopY + targetPaint.textSize * 0.92f
            canvas.drawText(clipped, cx - tw * 0.5f, ty, targetPaint)

            if (!snapshot.statusPillText.isNullOrBlank() && !compact) {
                drawCenterStatusPill(
                    canvas = canvas,
                    cx = cx,
                    topY = ty + infoH * 0.10f,
                    bottomY = rowBottomY,
                    text = snapshot.statusPillText,
                    bgColor = snapshot.statusPillBgColor ?: p.progressTrack,
                    useDarkText = snapshot.statusPillUseDarkText,
                )
            }
        } else if (!snapshot.statusPillText.isNullOrBlank()) {
            drawCenterStatusPill(
                canvas = canvas,
                cx = cx,
                topY = infoTopY + infoH * 0.12f,
                bottomY = (infoTopY + infoH * 0.85f).coerceAtMost(rowBottomY),
                text = snapshot.statusPillText,
                bgColor = snapshot.statusPillBgColor ?: p.progressTrack,
                useDarkText = snapshot.statusPillUseDarkText,
            )
        }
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
    ) {
        val pillH = (bottomY - topY).coerceIn(18f, 38f)
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldSans
            textSize = (pillH * 0.54f).coerceIn(11f, 18f)
            color = if (useDarkText) 0xFF0A0B0D.toInt() else 0xFFFFFFFF.toInt()
        }
        val padH = textPaint.textSize * 0.95f
        val tw = textPaint.measureText(text)
        val pw = tw + padH * 2f
        val rect = RectF(cx - pw * 0.5f, topY, cx + pw * 0.5f, topY + pillH)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        val r = pillH * 0.34f
        canvas.drawRoundRect(rect, r, r, bgPaint)
        val baseline = rect.centerY() + textPaint.textSize * 0.36f
        canvas.drawText(text, cx - tw * 0.5f, baseline, textPaint)
    }

    private fun drawTileGrid(
        canvas: Canvas,
        bounds: RectF,
        tiles: List<TileVisual>,
        columns: Int,
        rows: Int,
        p: Palette,
    ) {
        if (tiles.isEmpty() || columns <= 0 || rows <= 0) return
        val gapX = bounds.width() * 0.022f
        val gapY = bounds.height() * 0.04f
        val tileW = (bounds.width() - gapX * (columns - 1)) / columns.toFloat()
        val tileH = (bounds.height() - gapY * (rows - 1)) / rows.toFloat()

        tiles.take(columns * rows).forEachIndexed { idx, tile ->
            val col = idx % columns
            val row = idx / columns
            val left = bounds.left + col * (tileW + gapX)
            val top = bounds.top + row * (tileH + gapY)
            drawTile(canvas, RectF(left, top, left + tileW, top + tileH), tile, p)
        }
    }

    private fun drawTile(
        canvas: Canvas,
        rect: RectF,
        tile: TileVisual,
        p: Palette,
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

        val hasColoredBg = tile.bgColor != null
        val titleColor = when {
            hasColoredBg && tile.useDarkContent -> 0xFF0F172A.toInt()
            hasColoredBg -> 0xFFFFFFFF.toInt()
            else -> p.textSecondary
        }
        val valueColor = when {
            hasColoredBg && tile.useDarkContent -> 0xFF0A0B0D.toInt()
            hasColoredBg -> 0xFFFFFFFF.toInt()
            tile.isMutedValue -> p.textMuted
            else -> p.textPrimary
        }
        val subtitleColor = when {
            hasColoredBg && tile.useDarkContent -> 0xFF111827.toInt()
            hasColoredBg -> 0xFFF3F4F6.toInt()
            else -> p.textSecondary
        }

        val cx = rect.centerX()
        val padX = w * 0.055f
        val maxContentW = w - padX * 2f

        // Centered bold tile header with icon (modeled after GfCompanionRenderer.drawMetricColumn)
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldSans
            textSize = (h * 0.17f).coerceIn(13f, 19f)
            color = titleColor
            textAlign = Paint.Align.LEFT
        }
        val iconColor = if (hasColoredBg) {
            titleColor
        } else {
            when (tile.icon) {
                TileIcon.HEART -> p.iconHr
                TileIcon.PEDALS -> p.iconCad
                TileIcon.LIGHTNING -> p.iconPower
                TileIcon.SPEED -> p.iconSpeed
                TileIcon.CLOCK -> p.iconClock
                TileIcon.WORKOUT -> p.iconWorkout
                TileIcon.NONE -> titleColor
            }
        }
        val hasIcon = tile.icon != TileIcon.NONE
        var iconSize = if (hasIcon) titlePaint.textSize * 1.05f else 0f
        var iconGap = if (hasIcon) (iconSize * 0.26f).coerceIn(3f, 6f) else 0f
        val rawTitleW = titlePaint.measureText(tile.title)
        val neededHeaderW = iconSize + iconGap + rawTitleW
        if (neededHeaderW > maxContentW && neededHeaderW > 0f) {
            val shrink = (maxContentW / neededHeaderW).coerceIn(0.72f, 1.0f)
            titlePaint.textSize = (titlePaint.textSize * shrink).coerceAtLeast(11.5f)
            iconSize = if (hasIcon) titlePaint.textSize * 1.05f else 0f
            iconGap = if (hasIcon) (iconSize * 0.24f).coerceIn(2.5f, 5f) else 0f
        }
        val availLabelW = (maxContentW - iconSize - iconGap).coerceAtLeast(24f)
        val clippedTitle = TextUtils.ellipsize(tile.title, titlePaint, availLabelW, TextUtils.TruncateAt.END).toString()
        val finalTitleW = titlePaint.measureText(clippedTitle)
        val totalHeaderW = iconSize + iconGap + finalTitleW
        val headerStartX = cx - totalHeaderW * 0.5f
        val titleCenterY = rect.top + h * 0.21f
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

        // Effective bottom caption: prefer explicit subtitle (e.g. Z3, IN RANGE), else unit (e.g. km/h on SPEED)
        val caption = when {
            tile.subtitleText.isNotBlank() -> tile.subtitleText
            tile.unitText.isNotBlank() -> tile.unitText
            else -> ""
        }

        // Giant Karoo-style condensed bold centered number (unitless for max legibility)
        var valueSize = (h * 0.44f).coerceIn(22f, 54f)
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
        val valCenterY = if (caption.isNotEmpty()) {
            rect.top + h * 0.58f
        } else {
            rect.top + h * 0.62f
        }
        val valBase = valCenterY - (valuePaint.descent() + valuePaint.ascent()) * 0.5f
        canvas.drawText(tile.valueText, cx, valBase, valuePaint)

        // Centered bold bottom caption
        if (caption.isNotEmpty()) {
            val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = boldSans
                textSize = (h * 0.155f).coerceIn(11.5f, 17f)
                color = subtitleColor
                textAlign = Paint.Align.CENTER
            }
            val subCenterY = rect.bottom - h * 0.13f
            val subBase = subCenterY - (subPaint.descent() + subPaint.ascent()) * 0.5f
            canvas.drawText(
                TextUtils.ellipsize(caption, subPaint, maxContentW, TextUtils.TruncateAt.END).toString(),
                cx,
                subBase,
                subPaint,
            )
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

            TileIcon.NONE -> Unit
        }
    }

    private fun formatDurationLabel(ms: Long?): String =
        com.karoocockpit.domain.CockpitFormatter.formatDurationMs(ms)
}
