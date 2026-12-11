package com.karoocockpit.domain

import com.karoocockpit.domain.TargetComplianceResolver.ComplianceSeverity
import com.karoocockpit.domain.TargetComplianceResolver.TargetBand
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Tracks live target progression within a workout step so ramps (which Karoo OS emits
 * with fixed MIN/MAX endpoints and a ticking TARGET_VALUE, without RAMP_TYPE) are
 * distinguished from steady ranges.
 */
class RampTracker {

    private var trackedStepKey: String? = null
    private var trackedMetric: PrimaryMetricType? = null
    private var firstValue: Double? = null
    private var lastValue: Double? = null
    private var detectedRamp: Boolean = false

    @Synchronized
    fun evaluate(
        stepKey: String,
        metric: PrimaryMetricType,
        target: TypedTargetInput?,
    ): Boolean {
        if (stepKey != trackedStepKey || metric != trackedMetric) {
            trackedStepKey = stepKey
            trackedMetric = metric
            firstValue = null
            lastValue = null
            detectedRamp = false
        }

        if (target == null) return false
        val min = target.minValue
        val max = target.maxValue
        val value = target.targetValue
        val hasSpan = min != null && max != null && min.isFinite() && max.isFinite() && max > min

        if (!hasSpan || value == null || !value.isFinite()) {
            return false
        }

        if (firstValue == null) {
            firstValue = value
            lastValue = value
            val isPowerRampStart = metric == PrimaryMetricType.POWER &&
                min > 5.0 &&
                (max - min) >= 25.0 &&
                abs(value - min) <= 1.0
            if (isPowerRampStart) {
                detectedRamp = true
            }
            return detectedRamp
        }

        if (abs(value - firstValue!!) >= 0.15) {
            detectedRamp = true
        }
        lastValue = value
        return detectedRamp
    }

    @Synchronized
    fun reset() {
        trackedStepKey = null
        trackedMetric = null
        firstValue = null
        lastValue = null
        detectedRamp = false
    }
}

object CockpitEngine {

    // Palette constants matching CockpitRenderer compliance/status pills
    private const val COLOR_GREEN = 0xFF34C77B.toInt()
    private const val COLOR_AMBER = 0xFFF2C94C.toInt()
    private const val COLOR_RED = 0xFFEB5757.toInt()
    private const val COLOR_NEUTRAL_PILL_LIGHT = 0xFFE2E8F0.toInt()
    private const val COLOR_NEUTRAL_PILL_DARK = 0xFF1E293B.toInt()

    fun buildSnapshot(
        telemetry: RawTelemetryInput,
        workout: RawWorkoutInput,
        settings: CockpitSettings,
        rampTracker: RampTracker,
        lastWorkoutPrimaryMetric: PrimaryMetricType = PrimaryMetricType.POWER,
        stepAvgPowerWatts: Int? = null,
        stepAvgHrBpm: Int? = null,
        activeNormalPrimary: NormalPrimaryMetric? = null,
        swapTransition: SwapTransitionEffect? = null,
    ): CockpitSnapshot {
        val isNight = when (settings.themePreference) {
            ThemePreference.DARK -> true
            ThemePreference.LIGHT -> false
            ThemePreference.AUTO -> telemetry.isSystemNightMode
        }

        if (workout.workoutState == WorkoutPlayState.NONE) {
            rampTracker.reset()
            return buildNormalSnapshot(
                telemetry = telemetry,
                settings = settings,
                isNight = isNight,
                activePrimary = activeNormalPrimary ?: settings.defaultNormalPrimary,
                swapTransition = swapTransition,
            )
        }

        return buildWorkoutSnapshot(
            telemetry = telemetry,
            workout = workout,
            settings = settings,
            rampTracker = rampTracker,
            lastWorkoutPrimaryMetric = lastWorkoutPrimaryMetric,
            stepAvgPowerWatts = stepAvgPowerWatts,
            stepAvgHrBpm = stepAvgHrBpm,
            isNight = isNight,
        )
    }

    /**
     * Resolves the 6 displayed tile metrics in Normal mode while keeping every metric anchored
     * to its canonical home slot:
     * - If [activePrimary] == [settings.defaultNormalPrimary], each slot shows its home metric.
     * - Otherwise, only the slot whose home metric is [activePrimary] temporarily displays
     *   [settings.defaultNormalPrimary], while all other 5 slots remain in their home positions.
     */
    fun resolveNormalDisplaySlots(
        settings: CockpitSettings,
        activePrimary: NormalPrimaryMetric,
    ): List<TileMetric> {
        val defaultPrimary = settings.defaultNormalPrimary
        val homeSlots = CockpitSettings.resolveNormalHomeSlots(defaultPrimary, settings.normalTileOrder)
        if (activePrimary == defaultPrimary) return homeSlots
        val defaultTile = defaultPrimary.toTileMetric()
        return homeSlots.map { homeMetric ->
            if (homeMetric.primaryEquivalent == activePrimary) defaultTile else homeMetric
        }
    }

    /**
     * Returns the new [NormalPrimaryMetric] after tapping tile [slotIndex] in Normal mode,
     * or null if the tapped tile is not swappable or out of range.
     */
    fun resolveTapOnNormalSlot(
        settings: CockpitSettings,
        activePrimary: NormalPrimaryMetric,
        slotIndex: Int,
    ): NormalPrimaryMetric? {
        if (!settings.tapToFocusEnabled) return null
        val displayed = resolveNormalDisplaySlots(settings, activePrimary)
        val tappedMetric = displayed.getOrNull(slotIndex) ?: return null
        return tappedMetric.primaryEquivalent
    }

    fun normalDialLabel(
        metric: NormalPrimaryMetric,
        powerSmoothing: PowerSmoothing = PowerSmoothing.S3,
        cadenceSmoothing: ShortSmoothing = ShortSmoothing.S3,
        speedSmoothing: ShortSmoothing = ShortSmoothing.S0,
    ): String = when (metric) {
        NormalPrimaryMetric.POWER -> powerSmoothing.dialLabel
        NormalPrimaryMetric.HEART_RATE -> "HEART RATE"
        NormalPrimaryMetric.CADENCE -> cadenceSmoothing.cadenceDialLabel
        NormalPrimaryMetric.SPEED -> speedSmoothing.speedDialLabel
    }

    fun normalDialLabel(
        metric: NormalPrimaryMetric,
        settings: CockpitSettings,
    ): String = normalDialLabel(
        metric = metric,
        powerSmoothing = settings.powerSmoothing,
        cadenceSmoothing = settings.cadenceSmoothing,
        speedSmoothing = settings.speedSmoothing,
    )

    private fun buildNormalSnapshot(
        telemetry: RawTelemetryInput,
        settings: CockpitSettings,
        isNight: Boolean,
        activePrimary: NormalPrimaryMetric,
        swapTransition: SwapTransitionEffect?,
    ): CockpitSnapshot {
        val powerZones = resolveEffectivePowerZones(telemetry.powerZones, telemetry.ftpWatts)
        val hrZones = resolveEffectiveHrZones(telemetry.heartRateZones)

        val dialLabel = normalDialLabel(activePrimary, settings)
        val dialValueText: String
        val dialUnitText: String
        val isPrimaryAvailable: Boolean
        val sensorUnavailableLabel: String?
        val pillText: String
        val pillBgColor: Int
        val pillUseDarkText: Boolean
        val needleAngle: Float?

        when (activePrimary) {
            NormalPrimaryMetric.POWER -> {
                val (power, hasPower) = telemetry.resolvePowerFor(settings.powerSmoothing)
                val zoneIdx = if (hasPower && power != null && power > 0) {
                    MetricZoneResolver.resolveZoneIndex(power, powerZones)
                } else {
                    null
                }
                val zoneStyle = MetricZoneResolver.resolveHrOrPowerZoneStyle(power, hasPower, powerZones)
                val maxZoneMin = powerZones.lastOrNull()?.min?.toDouble() ?: (telemetry.ftpWatts * 1.5)
                val maxScaleWatts = max(telemetry.ftpWatts * 1.55, maxZoneMin * 1.15).coerceAtLeast(250.0)
                needleAngle = if (hasPower && power != null) {
                    val fraction = (power.coerceAtLeast(0).toDouble() / maxScaleWatts).coerceIn(0.0, 1.0)
                    (180.0 + fraction * 180.0).toFloat().coerceIn(182f, 358f)
                } else {
                    null
                }
                dialValueText = if (hasPower && power != null) power.toString() else "—"
                dialUnitText = "W"
                isPrimaryAvailable = hasPower
                sensorUnavailableLabel = if (hasPower) null else "Power unavailable"
                pillText = when {
                    zoneIdx != null -> CockpitFormatter.formatPowerZoneName(zoneIdx, powerZones.size)
                    !hasPower -> "NO SENSOR"
                    else -> "COASTING"
                }
                pillBgColor = zoneStyle?.bgColor ?: neutralPillBg(isNight)
                pillUseDarkText = zoneStyle?.useDarkContent ?: !isNight
            }

            NormalPrimaryMetric.HEART_RATE -> {
                val hr = telemetry.heartRateBpm
                val hasHr = telemetry.isHeartRateAvailable && hr != null
                val zoneIdx = if (hasHr && hr > 0) {
                    MetricZoneResolver.resolveZoneIndex(hr, hrZones)
                } else {
                    null
                }
                val zoneStyle = MetricZoneResolver.resolveHrOrPowerZoneStyle(hr, hasHr, hrZones)
                val minScaleHr = (hrZones.firstOrNull()?.max?.minus(45) ?: 60).coerceIn(45, 110).toDouble()
                val maxZoneMin = hrZones.lastOrNull()?.min?.toDouble() ?: 180.0
                val maxScaleHr = max(maxZoneMin * 1.08, minScaleHr + 60.0)
                needleAngle = if (hasHr && hr > 0) {
                    val fraction = ((hr.toDouble() - minScaleHr) / (maxScaleHr - minScaleHr)).coerceIn(0.0, 1.0)
                    (180.0 + fraction * 180.0).toFloat().coerceIn(182f, 358f)
                } else {
                    null
                }
                dialValueText = if (hasHr) hr.toString() else "—"
                dialUnitText = "bpm"
                isPrimaryAvailable = hasHr
                sensorUnavailableLabel = if (hasHr) null else "HR unavailable"
                pillText = when {
                    zoneIdx != null -> CockpitFormatter.formatHrZoneName(zoneIdx, hrZones.size)
                    !hasHr -> "NO SENSOR"
                    else -> "IDLE"
                }
                pillBgColor = zoneStyle?.bgColor ?: neutralPillBg(isNight)
                pillUseDarkText = zoneStyle?.useDarkContent ?: !isNight
            }

            NormalPrimaryMetric.CADENCE -> {
                val (cad, cadAvail) = telemetry.resolveCadenceFor(settings.cadenceSmoothing)
                val hasCad = cadAvail && cad != null
                val lowGreen = minOf(settings.cadenceGreenMin, settings.cadenceGreenMax)
                val highGreen = maxOf(settings.cadenceGreenMin, settings.cadenceGreenMax)
                val margin = MetricZoneResolver.DEFAULT_CADENCE_AMBER_MARGIN
                val cadStyle = MetricZoneResolver.resolveCadenceStyle(
                    cadenceRpm = cad,
                    isAvailable = hasCad,
                    greenMin = lowGreen,
                    greenMax = highGreen,
                )
                val minScale = (lowGreen - margin * 2.5).coerceAtLeast(30.0)
                val maxScale = (highGreen + margin * 2.5).coerceAtLeast(minScale + 40.0)
                needleAngle = if (hasCad) {
                    if (cad <= 0) {
                        182f
                    } else {
                        val fraction = ((cad.toDouble() - minScale) / (maxScale - minScale)).coerceIn(0.0, 1.0)
                        (180.0 + fraction * 180.0).toFloat().coerceIn(182f, 358f)
                    }
                } else {
                    null
                }
                dialValueText = if (hasCad) cad.toString() else "—"
                dialUnitText = "rpm"
                isPrimaryAvailable = hasCad
                sensorUnavailableLabel = if (hasCad) null else "Cadence unavailable"
                pillText = when {
                    !hasCad -> "NO SENSOR"
                    cad <= 0 -> "COASTING"
                    cad in lowGreen..highGreen -> "OPTIMAL $lowGreen-$highGreen"
                    cad < lowGreen -> "LOW CADENCE"
                    else -> "HIGH CADENCE"
                }
                pillBgColor = cadStyle?.bgColor ?: neutralPillBg(isNight)
                pillUseDarkText = cadStyle?.useDarkContent ?: !isNight
            }

            NormalPrimaryMetric.SPEED -> {
                val (speedMps, speedAvail) = telemetry.resolveSpeedFor(settings.speedSmoothing)
                val hasSpeed = speedAvail && speedMps != null && speedMps.isFinite() && speedMps >= 0.0
                val (speedValStr, speedUnit) = CockpitFormatter.formatSpeed(if (hasSpeed) speedMps else null, telemetry.isMetricUnits)
                val speedDisplay = if (hasSpeed) {
                    if (telemetry.isMetricUnits) speedMps * 3.6 else speedMps * 2.23693629
                } else {
                    0.0
                }
                // 7 equal segments: 8 km/h each (0..56 km/h) or 5 mph each (0..35 mph)
                val maxScale = if (telemetry.isMetricUnits) 56.0 else 35.0
                needleAngle = if (hasSpeed) {
                    val fraction = (speedDisplay / maxScale).coerceIn(0.0, 1.0)
                    (180.0 + fraction * 180.0).toFloat().coerceIn(182f, 358f)
                } else {
                    null
                }
                dialValueText = speedValStr
                dialUnitText = speedUnit
                isPrimaryAvailable = hasSpeed
                sensorUnavailableLabel = if (hasSpeed) null else "Speed unavailable"
                when {
                    !hasSpeed -> {
                        pillText = "NO SENSOR"
                        pillBgColor = neutralPillBg(isNight)
                        pillUseDarkText = !isNight
                    }
                    speedDisplay < 1.0 -> {
                        pillText = "STOPPED"
                        pillBgColor = neutralPillBg(isNight)
                        pillUseDarkText = !isNight
                    }
                    else -> {
                        val segIdx = MetricZoneResolver.resolveSpeedSegmentIndex(speedDisplay, maxScale)
                        val segStyle = MetricZoneResolver.SPEED_7_PALETTE[segIdx]
                        pillText = when (segIdx) {
                            0, 1 -> "EASY"
                            2 -> "CRUISE"
                            3, 4 -> "TEMPO"
                            5 -> "FAST"
                            else -> "SPRINT"
                        }
                        pillBgColor = segStyle.bgColor
                        pillUseDarkText = segStyle.useDarkContent
                    }
                }
            }
        }

        val displaySlots = resolveNormalDisplaySlots(settings, activePrimary)
        val tiles = displaySlots.map { slotMetric ->
            buildTileVisual(
                metric = slotMetric,
                telemetry = telemetry,
                settings = settings,
                powerZones = powerZones,
                hrZones = hrZones,
                workoutCtx = null,
            ).copy(isSwappable = slotMetric.primaryEquivalent != null)
        }

        return CockpitSnapshot(
            mode = CockpitMode.NORMAL,
            rideState = telemetry.rideState,
            workoutState = WorkoutPlayState.NONE,
            themePreference = settings.themePreference,
            isSystemNightMode = telemetry.isSystemNightMode,
            isMetricUnits = telemetry.isMetricUnits,
            primaryMetric = if (activePrimary == NormalPrimaryMetric.HEART_RATE) {
                PrimaryMetricType.HEART_RATE
            } else {
                PrimaryMetricType.POWER
            },
            normalPrimaryMetric = activePrimary,
            dialLabel = dialLabel,
            dialValueText = dialValueText,
            dialUnitText = dialUnitText,
            isPrimarySensorAvailable = isPrimaryAvailable,
            sensorUnavailableLabel = sensorUnavailableLabel,
            targetKind = TargetKind.NONE,
            statusPillText = pillText,
            statusPillBgColor = pillBgColor,
            statusPillUseDarkText = pillUseDarkText,
            normalPowerZones = powerZones,
            normalHrZones = hrZones,
            cadenceGreenMin = settings.cadenceGreenMin,
            cadenceGreenMax = settings.cadenceGreenMax,
            ftpWatts = telemetry.ftpWatts,
            needleAngleDeg = needleAngle,
            tapToFocusEnabled = settings.tapToFocusEnabled,
            swapTransition = swapTransition,
            tiles = tiles,
        )
    }

    private fun resolveEffectiveHrZones(zones: List<ZoneBound>): List<ZoneBound> {
        if (zones.isNotEmpty()) return zones
        return listOf(
            ZoneBound(0, 120),
            ZoneBound(121, 140),
            ZoneBound(141, 155),
            ZoneBound(156, 170),
            ZoneBound(171, 220),
        )
    }

    private fun buildWorkoutSnapshot(
        telemetry: RawTelemetryInput,
        workout: RawWorkoutInput,
        settings: CockpitSettings,
        rampTracker: RampTracker,
        lastWorkoutPrimaryMetric: PrimaryMetricType,
        stepAvgPowerWatts: Int?,
        stepAvgHrBpm: Int?,
        isNight: Boolean,
    ): CockpitSnapshot {
        val powerTarget = workout.powerTarget?.takeIf { hasAnyTargetValue(it) }
        val hrTarget = workout.heartRateTarget?.takeIf { hasAnyTargetValue(it) }
        val cadenceTarget = workout.cadenceTarget?.takeIf { hasAnyTargetValue(it) }

        val (primaryMetric, activeTarget) = when {
            powerTarget != null -> PrimaryMetricType.POWER to powerTarget
            hrTarget != null -> PrimaryMetricType.HEART_RATE to hrTarget
            workout.fallbackPrimaryTarget != null && hasAnyTargetValue(workout.fallbackPrimaryTarget) -> {
                (workout.fallbackPrimaryTargetType ?: lastWorkoutPrimaryMetric) to workout.fallbackPrimaryTarget
            }
            else -> lastWorkoutPrimaryMetric to null
        }

        val isPowerPrimary = primaryMetric == PrimaryMetricType.POWER
        val tolerance = if (isPowerPrimary) {
            settings.powerToleranceWatts.toDouble()
        } else {
            settings.hrToleranceBpm.toDouble()
        }
        val unitStr = if (isPowerPrimary) "W" else "bpm"
        val stepKey = "step-${workout.currentStepZeroBased ?: -1}"

        val isRamp = rampTracker.evaluate(stepKey, primaryMetric, activeTarget)
        val (targetKind, band, targetRangeText) = resolveTargetKindAndBand(
            target = activeTarget,
            isPower = isPowerPrimary,
            isRamp = isRamp,
            tolerance = tolerance,
            unit = unitStr,
        )

        val (resolvedPower, resolvedPowerAvail) = telemetry.resolvePowerFor(settings.workoutPowerSmoothing)
        val livePrimaryValue = if (isPowerPrimary) resolvedPower else telemetry.heartRateBpm
        val isPrimaryAvailable = if (isPowerPrimary) {
            resolvedPowerAvail && resolvedPower != null
        } else {
            telemetry.isHeartRateAvailable && telemetry.heartRateBpm != null
        }

        val severity = TargetComplianceResolver.evaluate(
            value = livePrimaryValue?.toDouble(),
            isAvailable = isPrimaryAvailable,
            band = band,
        )
        val needleAngle = computeWorkoutNeedleAngle(
            value = livePrimaryValue?.toDouble(),
            isAvailable = isPrimaryAvailable,
            band = band,
        )

        val (pillText, pillBg, pillDarkText) = resolveWorkoutStatusPill(
            workoutState = workout.workoutState,
            rideState = telemetry.rideState,
            targetKind = targetKind,
            isPrimaryAvailable = isPrimaryAvailable,
            severity = severity,
            isNight = isNight,
        )

        val isOpenStep = workout.stepRemainingMs != null && workout.stepRemainingMs < 0L
        val stepOneBased = workout.currentStepZeroBased?.let { it + 1 }
        val powerZones = resolveEffectivePowerZones(telemetry.powerZones, telemetry.ftpWatts)
        val hrZones = resolveEffectiveHrZones(telemetry.heartRateZones)

        val workoutCtx = WorkoutTileContext(
            isPowerPrimary = isPowerPrimary,
            stepAvgValue = if (isPowerPrimary) stepAvgPowerWatts else stepAvgHrBpm,
            stepAvgPowerWatts = stepAvgPowerWatts,
            targetKind = targetKind,
            band = band,
            cadenceTarget = cadenceTarget,
            workoutRemainingMs = workout.workoutRemainingMs,
        )

        val configuredWorkoutSlots = CockpitSettings.resolveWorkoutSlots(settings.workoutTileOrder)
        val canShowPowerSecondary = resolvedPowerAvail && resolvedPower != null
        val effectiveWorkoutSlots = if (configuredWorkoutSlots == CockpitSettings.DEFAULT_WORKOUT_TILE_ORDER && !isPowerPrimary) {
            if (canShowPowerSecondary) {
                listOf(
                    TileMetric.WORKOUT_STEP_AVG,
                    TileMetric.CADENCE,
                    TileMetric.POWER,
                    TileMetric.WORKOUT_REMAINING,
                    TileMetric.LAP_NP,
                    TileMetric.SPEED,
                )
            } else {
                listOf(
                    TileMetric.WORKOUT_STEP_AVG,
                    TileMetric.CADENCE,
                    TileMetric.SPEED,
                    TileMetric.WORKOUT_REMAINING,
                    TileMetric.LAP_NP,
                    TileMetric.LAP_TIME,
                )
            }
        } else {
            configuredWorkoutSlots
        }

        val tiles = effectiveWorkoutSlots.map { slotMetric ->
            buildTileVisual(
                metric = slotMetric,
                telemetry = telemetry,
                settings = settings,
                powerZones = powerZones,
                hrZones = hrZones,
                workoutCtx = workoutCtx,
            )
        }

        return CockpitSnapshot(
            mode = CockpitMode.WORKOUT,
            rideState = telemetry.rideState,
            workoutState = workout.workoutState,
            themePreference = settings.themePreference,
            isSystemNightMode = telemetry.isSystemNightMode,
            isMetricUnits = telemetry.isMetricUnits,
            currentStepOneBased = stepOneBased,
            stepCount = workout.stepCount,
            setRepeatCurrent = workout.setRepeatCurrent,
            setRepeatTotal = workout.setRepeatTotal,
            stepRemainingMs = workout.stepRemainingMs,
            stepInitialDurationMs = workout.stepInitialDurationMs,
            isOpenStep = isOpenStep,
            workoutRemainingMs = workout.workoutRemainingMs,
            workoutDifficultyMultiplier = workout.difficultyMultiplier,
            primaryMetric = primaryMetric,
            dialLabel = if (isPowerPrimary) settings.workoutPowerSmoothing.dialLabel else "HEART RATE",
            dialValueText = if (isPrimaryAvailable) livePrimaryValue.toString() else "—",
            dialUnitText = unitStr,
            isPrimarySensorAvailable = isPrimaryAvailable,
            sensorUnavailableLabel = when {
                isPrimaryAvailable -> null
                isPowerPrimary -> "Power unavailable"
                else -> "HR unavailable"
            },
            targetKind = targetKind,
            targetRangeText = targetRangeText,
            complianceSeverity = severity,
            statusPillText = pillText,
            statusPillBgColor = pillBg,
            statusPillUseDarkText = pillDarkText,
            normalPowerZones = powerZones,
            ftpWatts = telemetry.ftpWatts,
            needleAngleDeg = needleAngle,
            tiles = tiles,
        )
    }

    private fun resolveTargetKindAndBand(
        target: TypedTargetInput?,
        isPower: Boolean,
        isRamp: Boolean,
        tolerance: Double,
        unit: String,
    ): Triple<TargetKind, TargetBand?, String?> {
        if (target == null) return Triple(TargetKind.NONE, null, null)
        val minVal = target.minValue?.takeIf { it.isFinite() && it >= 0.0 }
        val maxVal = target.maxValue?.takeIf { it.isFinite() && it > 0.0 }
        val singleVal = target.targetValue?.takeIf { it.isFinite() && it > 0.0 }

        if (isRamp && singleVal != null && minVal != null && maxVal != null && maxVal > minVal) {
            val rampBand = TargetComplianceResolver.buildTargetBand(
                singleTarget = singleVal,
                explicitMin = null,
                explicitMax = null,
                tolerance = tolerance,
                isPower = isPower,
            )
            val label = "${singleVal.roundToInt()} $unit · ${minVal.roundToInt()}→${maxVal.roundToInt()}"
            return Triple(TargetKind.RAMP, rampBand, label)
        }

        if (minVal != null && maxVal != null && maxVal > minVal) {
            val rangeBand = TargetComplianceResolver.buildTargetBand(
                singleTarget = singleVal,
                explicitMin = minVal,
                explicitMax = maxVal,
                tolerance = tolerance,
                isPower = isPower,
            )
            val label = "${minVal.roundToInt()}–${maxVal.roundToInt()} $unit"
            return Triple(TargetKind.STEADY_RANGE, rangeBand, label)
        }

        if (singleVal != null) {
            val pointBand = TargetComplianceResolver.buildTargetBand(
                singleTarget = singleVal,
                explicitMin = null,
                explicitMax = null,
                tolerance = tolerance,
                isPower = isPower,
            ) ?: return Triple(TargetKind.NONE, null, null)
            val label = "${pointBand.min.roundToInt()}–${pointBand.max.roundToInt()} $unit"
            return Triple(TargetKind.STEADY_SINGLE, pointBand, label)
        }

        return Triple(TargetKind.NONE, null, null)
    }

    private fun computeWorkoutNeedleAngle(
        value: Double?,
        isAvailable: Boolean,
        band: TargetBand?,
    ): Float? {
        if (!isAvailable || value == null || !value.isFinite() || band == null) return null
        if (band.ignoreLowBound && value < band.min) return 248f

        val t = max(band.tolerance, 1.0)
        val angle = when {
            value < band.min - t -> {
                val frac = ((value - (band.min - 2.0 * t)) / t).coerceIn(0.0, 1.0)
                180.0 + frac * 36.0
            }
            value < band.min -> {
                val frac = ((value - (band.min - t)) / t).coerceIn(0.0, 1.0)
                216.0 + frac * 32.0
            }
            value <= band.max -> {
                val span = max(band.max - band.min, 1e-6)
                val frac = ((value - band.min) / span).coerceIn(0.0, 1.0)
                248.0 + frac * 44.0
            }
            value <= band.max + t -> {
                val frac = ((value - band.max) / t).coerceIn(0.0, 1.0)
                292.0 + frac * 32.0
            }
            else -> {
                val frac = ((value - (band.max + t)) / t).coerceIn(0.0, 1.0)
                324.0 + frac * 36.0
            }
        }
        return angle.toFloat().coerceIn(182f, 358f)
    }

    private fun resolveWorkoutStatusPill(
        workoutState: WorkoutPlayState,
        rideState: RideRecordingState,
        targetKind: TargetKind,
        isPrimaryAvailable: Boolean,
        severity: ComplianceSeverity,
        isNight: Boolean,
    ): Triple<String?, Int, Boolean> {
        if (workoutState == WorkoutPlayState.LOADED_OR_PAUSED || rideState == RideRecordingState.PAUSED) {
            val label = if (rideState == RideRecordingState.PAUSED) "PAUSED" else "READY / PAUSED"
            return Triple(label, neutralPillBg(isNight), !isNight)
        }
        if (targetKind == TargetKind.NONE) {
            return Triple("NO TARGET", neutralPillBg(isNight), !isNight)
        }
        if (!isPrimaryAvailable) {
            return Triple("NO SENSOR", neutralPillBg(isNight), !isNight)
        }
        return when (severity) {
            ComplianceSeverity.IN_RANGE -> Triple("IN RANGE", COLOR_GREEN, true)
            ComplianceSeverity.AMBER_LOW -> Triple("▼ LOW", COLOR_AMBER, true)
            ComplianceSeverity.AMBER_HIGH -> Triple("▲ HIGH", COLOR_AMBER, true)
            ComplianceSeverity.RED_LOW -> Triple("▼ LOW", COLOR_RED, false)
            ComplianceSeverity.RED_HIGH -> Triple("▲ HIGH", COLOR_RED, false)
            ComplianceSeverity.NEUTRAL -> Triple(null, neutralPillBg(isNight), !isNight)
        }
    }

    private data class WorkoutTileContext(
        val isPowerPrimary: Boolean,
        val stepAvgValue: Int?,
        val stepAvgPowerWatts: Int?,
        val targetKind: TargetKind,
        val band: TargetBand?,
        val cadenceTarget: TypedTargetInput?,
        val workoutRemainingMs: Long?,
    )

    private fun buildTileVisual(
        metric: TileMetric,
        telemetry: RawTelemetryInput,
        settings: CockpitSettings,
        powerZones: List<ZoneBound>,
        hrZones: List<ZoneBound>,
        workoutCtx: WorkoutTileContext?,
    ): TileVisual {
        val effectivePowerSmoothing = if (workoutCtx != null) settings.workoutPowerSmoothing else settings.powerSmoothing
        val (livePower, hasLivePower) = telemetry.resolvePowerFor(effectivePowerSmoothing)
        val hasLiveLapNp = telemetry.isLapNpAvailable && (telemetry.lapNpWatts ?: 0) > 0
        val effectiveLapNpWatts = when {
            hasLiveLapNp -> telemetry.lapNpWatts
            workoutCtx?.stepAvgPowerWatts != null -> workoutCtx.stepAvgPowerWatts
            workoutCtx == null && telemetry.isLapAvgPowerAvailable && telemetry.lapAvgPowerWatts != null ->
                telemetry.lapAvgPowerWatts
            else -> null
        }

        return when (metric) {
            TileMetric.POWER -> buildPowerZoneTile(
                title = effectivePowerSmoothing.tileLabel,
                watts = livePower,
                isAvailable = hasLivePower,
                zones = powerZones,
            )
            TileMetric.POWER_1S -> buildPowerZoneTile(
                title = PowerSmoothing.S0.tileLabel,
                watts = telemetry.power1sWatts,
                isAvailable = telemetry.isPower1sAvailable,
                zones = powerZones,
            )
            TileMetric.POWER_3S -> buildPowerZoneTile(
                title = PowerSmoothing.S3.tileLabel,
                watts = telemetry.power3sWatts,
                isAvailable = telemetry.isPowerAvailable,
                zones = powerZones,
            )
            TileMetric.POWER_5S -> buildPowerZoneTile(
                title = PowerSmoothing.S5.tileLabel,
                watts = telemetry.power5sWatts,
                isAvailable = telemetry.isPower5sAvailable,
                zones = powerZones,
            )
            TileMetric.POWER_10S -> buildPowerZoneTile(
                title = PowerSmoothing.S10.tileLabel,
                watts = telemetry.power10sWatts,
                isAvailable = telemetry.isPower10sAvailable,
                zones = powerZones,
            )
            TileMetric.POWER_30S -> buildPowerZoneTile(
                title = PowerSmoothing.S30.tileLabel,
                watts = telemetry.power30sWatts,
                isAvailable = telemetry.isPower30sAvailable,
                zones = powerZones,
            )
            TileMetric.POWER_20M -> buildPowerZoneTile(
                title = PowerSmoothing.M20.tileLabel,
                watts = telemetry.power20mWatts,
                isAvailable = telemetry.isPower20mAvailable,
                zones = powerZones,
            )
            TileMetric.POWER_1HR -> buildPowerZoneTile(
                title = PowerSmoothing.H1.tileLabel,
                watts = telemetry.power1hrWatts,
                isAvailable = telemetry.isPower1hrAvailable,
                zones = powerZones,
            )
            TileMetric.AVG_POWER -> buildPowerZoneTile(
                title = "AVG PWR",
                watts = telemetry.avgPowerWatts,
                isAvailable = telemetry.isAvgPowerAvailable,
                zones = powerZones,
            )
            TileMetric.NP -> buildPowerZoneTile(
                title = "NP",
                watts = telemetry.normalizedPowerWatts,
                isAvailable = telemetry.isNormalizedPowerAvailable,
                zones = powerZones,
            )
            TileMetric.W_PER_KG -> {
                val wkg = telemetry.powerToWeightWkg ?: run {
                    val w = telemetry.riderWeightKg?.takeIf { it > 20.0 }
                    if (hasLivePower && livePower != null && w != null) livePower.toDouble() / w else null
                }
                TileVisual(
                    title = "W/KG",
                    valueText = CockpitFormatter.formatWkg(wkg),
                    unitText = "W/kg",
                    isMutedValue = wkg == null,
                    icon = TileIcon.LIGHTNING,
                )
            }
            TileMetric.PERCENT_FTP -> {
                val pct = telemetry.percentFtp?.takeIf { it.isFinite() && it >= 0.0 } ?: run {
                    if (hasLivePower && livePower != null && telemetry.ftpWatts > 0) {
                        livePower * 100.0 / telemetry.ftpWatts
                    } else {
                        null
                    }
                }
                val pctInt = pct?.roundToInt()
                val equivWatts = pct?.let { (it / 100.0 * telemetry.ftpWatts).roundToInt() }
                val style = MetricZoneResolver.resolveHrOrPowerZoneStyle(equivWatts, equivWatts != null, powerZones)
                TileVisual(
                    title = "% FTP",
                    valueText = pctInt?.let { "$it%" } ?: "—",
                    bgColor = style?.bgColor,
                    useDarkContent = style?.useDarkContent ?: true,
                    isMutedValue = pctInt == null,
                    icon = TileIcon.LIGHTNING,
                )
            }
            TileMetric.IF -> TileVisual(
                title = "IF",
                valueText = CockpitFormatter.formatIntensityFactor(telemetry.intensityFactor),
                isMutedValue = telemetry.intensityFactor == null,
                icon = TileIcon.LIGHTNING,
            )
            TileMetric.TSS -> {
                val tssInt = telemetry.tss?.takeIf { it.isFinite() && it >= 0.0 }?.roundToInt()
                TileVisual(
                    title = "TSS",
                    valueText = tssInt?.toString() ?: "—",
                    isMutedValue = tssInt == null,
                    icon = TileIcon.LIGHTNING,
                )
            }
            TileMetric.ENERGY_KJ -> {
                val kjInt = telemetry.energyKj?.takeIf { it.isFinite() && it >= 0.0 }?.roundToInt()
                TileVisual(
                    title = "ENERGY",
                    valueText = kjInt?.toString() ?: "—",
                    unitText = "kJ",
                    isMutedValue = kjInt == null,
                    icon = TileIcon.LIGHTNING,
                )
            }
            TileMetric.HEART_RATE -> buildHrZoneTile(
                title = "HR",
                hrBpm = telemetry.heartRateBpm,
                isAvailable = telemetry.isHeartRateAvailable,
                hrZones = hrZones,
            )
            TileMetric.AVG_HR -> buildHrZoneTile(
                title = "AVG HR",
                hrBpm = telemetry.avgHrBpm,
                isAvailable = telemetry.isAvgHrAvailable,
                hrZones = hrZones,
            )
            TileMetric.PERCENT_MAX_HR -> {
                val pct = telemetry.percentMaxHr?.takeIf { it.isFinite() && it >= 0.0 } ?: run {
                    val maxHr = telemetry.maxHrBpm?.takeIf { it > 60 }
                    if (telemetry.isHeartRateAvailable && telemetry.heartRateBpm != null && maxHr != null) {
                        telemetry.heartRateBpm * 100.0 / maxHr
                    } else {
                        null
                    }
                }
                val pctInt = pct?.roundToInt()
                TileVisual(
                    title = "% MAX HR",
                    valueText = pctInt?.let { "$it%" } ?: "—",
                    isMutedValue = pctInt == null,
                    icon = TileIcon.HEART,
                )
            }
            TileMetric.CADENCE -> {
                if (workoutCtx != null) {
                    buildWorkoutCadenceTile(telemetry, workoutCtx.cadenceTarget, settings)
                } else {
                    buildFreeCadenceTile(telemetry, settings)
                }
            }
            TileMetric.AVG_CADENCE -> {
                val avgCad = telemetry.avgCadenceRpm?.takeIf { telemetry.isAvgCadenceAvailable && it >= 0 }
                TileVisual(
                    title = "AVG CAD",
                    valueText = avgCad?.toString() ?: "—",
                    unitText = "rpm",
                    isMutedValue = avgCad == null,
                    icon = TileIcon.PEDALS,
                )
            }
            TileMetric.SPEED -> buildSpeedTile(telemetry, settings)
            TileMetric.AVG_SPEED -> {
                val (valStr, unit) = CockpitFormatter.formatSpeed(
                    speedMps = if (telemetry.isAvgSpeedAvailable) telemetry.avgSpeedMps else null,
                    isMetric = telemetry.isMetricUnits,
                )
                TileVisual(
                    title = "AVG SPD",
                    valueText = valStr,
                    unitText = unit,
                    isMutedValue = !telemetry.isAvgSpeedAvailable || telemetry.avgSpeedMps == null,
                    icon = TileIcon.SPEED,
                )
            }
            TileMetric.DISTANCE -> {
                val (valStr, unit) = CockpitFormatter.formatDistance(telemetry.distanceMeters, telemetry.isMetricUnits)
                TileVisual(
                    title = "DIST",
                    valueText = valStr,
                    unitText = unit,
                    isMutedValue = telemetry.distanceMeters == null,
                    icon = TileIcon.ROUTE,
                )
            }
            TileMetric.DIST_REMAINING -> {
                val (valStr, unit) = CockpitFormatter.formatDistance(telemetry.distanceToDestMeters, telemetry.isMetricUnits)
                TileVisual(
                    title = "DIST REM",
                    valueText = valStr,
                    unitText = unit,
                    isMutedValue = telemetry.distanceToDestMeters == null,
                    icon = TileIcon.ROUTE,
                )
            }
            TileMetric.RIDE_TIME -> buildDurationTile("TIME", telemetry.rideTimeMs)
            TileMetric.ELAPSED_TIME -> buildDurationTile("ELAPSED", telemetry.elapsedTimeMs)
            TileMetric.CLOCK_TIME -> TileVisual(
                title = "CLOCK",
                valueText = telemetry.clockTimeText ?: "—",
                isMutedValue = telemetry.clockTimeText == null,
                icon = TileIcon.CLOCK,
            )
            TileMetric.GRADE -> {
                val style = MetricZoneResolver.resolveGradeStyle(telemetry.gradePercent)
                TileVisual(
                    title = "GRADE",
                    valueText = CockpitFormatter.formatGrade(telemetry.gradePercent),
                    bgColor = style?.bgColor,
                    useDarkContent = style?.useDarkContent ?: true,
                    isMutedValue = telemetry.gradePercent == null,
                    icon = TileIcon.MOUNTAIN,
                )
            }
            TileMetric.ELEVATION_GAIN -> {
                val (valStr, unit) = CockpitFormatter.formatElevation(telemetry.elevationGainMeters, telemetry.isMetricElevation)
                TileVisual(
                    title = "ASCENT",
                    valueText = valStr,
                    unitText = unit,
                    isMutedValue = telemetry.elevationGainMeters == null,
                    icon = TileIcon.MOUNTAIN,
                )
            }
            TileMetric.ALTITUDE -> {
                val (valStr, unit) = CockpitFormatter.formatElevation(telemetry.altitudeMeters, telemetry.isMetricElevation)
                TileVisual(
                    title = "ELEV",
                    valueText = valStr,
                    unitText = unit,
                    isMutedValue = telemetry.altitudeMeters == null,
                    icon = TileIcon.MOUNTAIN,
                )
            }
            TileMetric.VAM -> {
                val (valStr, unit) = CockpitFormatter.formatVam(telemetry.vamMetersPerHour, telemetry.isMetricElevation)
                TileVisual(
                    title = "VAM",
                    valueText = valStr,
                    unitText = unit,
                    isMutedValue = telemetry.vamMetersPerHour == null,
                    icon = TileIcon.MOUNTAIN,
                )
            }
            TileMetric.LAP_AVG_POWER -> buildPowerZoneTile(
                title = "LAP AVG",
                watts = telemetry.lapAvgPowerWatts,
                isAvailable = telemetry.isLapAvgPowerAvailable,
                zones = powerZones,
            )
            TileMetric.LAP_NP -> buildPowerZoneTile(
                title = "LAP NP",
                watts = effectiveLapNpWatts,
                isAvailable = effectiveLapNpWatts != null,
                zones = powerZones,
            )
            TileMetric.LAP_TIME -> buildLapTimeTile(telemetry)
            TileMetric.LAP_AVG_HR -> buildHrZoneTile(
                title = "LAP HR",
                hrBpm = telemetry.lapAvgHrBpm,
                isAvailable = telemetry.isLapAvgHrAvailable,
                hrZones = hrZones,
            )
            TileMetric.LAP_DISTANCE -> {
                val (valStr, unit) = CockpitFormatter.formatDistance(telemetry.lapDistanceMeters, telemetry.isMetricUnits)
                TileVisual(
                    title = "LAP DIST",
                    valueText = valStr,
                    unitText = unit,
                    isMutedValue = telemetry.lapDistanceMeters == null,
                    icon = TileIcon.ROUTE,
                )
            }
            TileMetric.WORKOUT_STEP_AVG -> {
                if (workoutCtx != null) {
                    buildStepAvgTile(
                        isPowerPrimary = workoutCtx.isPowerPrimary,
                        stepAvgValue = workoutCtx.stepAvgValue,
                        targetKind = workoutCtx.targetKind,
                        band = workoutCtx.band,
                    )
                } else {
                    TileVisual(title = "STEP AVG", valueText = "—", isMutedValue = true, icon = TileIcon.LIGHTNING)
                }
            }
            TileMetric.WORKOUT_REMAINING -> {
                val remMs = workoutCtx?.workoutRemainingMs
                val (wktRemMain, wktRemSec) = CockpitFormatter.formatTileDurationParts(remMs)
                TileVisual(
                    title = "WKT REM",
                    valueText = wktRemMain,
                    valueSuffixText = wktRemSec,
                    isMutedValue = remMs == null,
                    icon = TileIcon.WORKOUT,
                )
            }
            TileMetric.BATTERY -> {
                val pct = telemetry.batteryPercent?.coerceIn(0, 100)
                val style = MetricZoneResolver.resolveBatteryStyle(pct)
                TileVisual(
                    title = "BATTERY",
                    valueText = pct?.let { "$it%" } ?: "—",
                    bgColor = style?.bgColor,
                    useDarkContent = style?.useDarkContent ?: true,
                    isMutedValue = pct == null,
                    icon = TileIcon.BATTERY,
                )
            }
            TileMetric.TEMPERATURE -> TileVisual(
                title = "TEMP",
                valueText = CockpitFormatter.formatTemperature(telemetry.temperatureCelsius, telemetry.isMetricTemperature),
                isMutedValue = telemetry.temperatureCelsius == null,
                icon = TileIcon.THERMO,
            )
        }
    }

    private fun buildDurationTile(title: String, ms: Long?): TileVisual {
        val (main, sec) = CockpitFormatter.formatTileDurationParts(ms)
        return TileVisual(
            title = title,
            valueText = main,
            valueSuffixText = sec,
            isMutedValue = ms == null,
            icon = TileIcon.CLOCK,
        )
    }

    private fun buildStepAvgTile(
        isPowerPrimary: Boolean,
        stepAvgValue: Int?,
        targetKind: TargetKind,
        band: TargetBand?,
    ): TileVisual {
        val title = if (isPowerPrimary) "STEP AVG" else "INT HR"
        val unit = if (isPowerPrimary) "W" else "bpm"
        val icon = if (isPowerPrimary) TileIcon.LIGHTNING else TileIcon.HEART
        if (stepAvgValue == null) {
            return TileVisual(title = title, valueText = "—", unitText = unit, isMutedValue = true, icon = icon)
        }
        if (targetKind == TargetKind.NONE || targetKind == TargetKind.RAMP || band == null) {
            val subtitle = if (targetKind == TargetKind.RAMP) "RAMP" else ""
            return TileVisual(title = title, valueText = stepAvgValue.toString(), unitText = unit, subtitleText = subtitle, icon = icon)
        }
        val severity = TargetComplianceResolver.evaluate(stepAvgValue.toDouble(), true, band)
        val (bg, darkText, subtitle) = styleForSeverity(severity)
        return TileVisual(
            title = title,
            valueText = stepAvgValue.toString(),
            unitText = unit,
            subtitleText = subtitle,
            bgColor = bg,
            useDarkContent = darkText,
            icon = icon,
        )
    }

    private fun buildWorkoutCadenceTile(
        telemetry: RawTelemetryInput,
        cadenceTarget: TypedTargetInput?,
        settings: CockpitSettings,
    ): TileVisual {
        if (cadenceTarget == null) {
            return buildFreeCadenceTile(telemetry, settings)
        }
        val band = TargetComplianceResolver.buildTargetBand(
            singleTarget = cadenceTarget.targetValue,
            explicitMin = cadenceTarget.minValue,
            explicitMax = cadenceTarget.maxValue,
            tolerance = settings.cadenceToleranceRpm.toDouble(),
            isPower = false,
        ) ?: return buildFreeCadenceTile(telemetry, settings)

        val bandText = "${band.min.roundToInt()}–${band.max.roundToInt()}"
        val cadTitle = settings.cadenceSmoothing.cadenceTileLabel
        val (rpm, cadAvail) = telemetry.resolveCadenceFor(settings.cadenceSmoothing)
        val available = cadAvail && rpm != null
        if (!available) {
            return TileVisual(
                title = cadTitle,
                valueText = "—",
                unitText = "rpm",
                subtitleText = bandText,
                isMutedValue = true,
                icon = TileIcon.PEDALS,
            )
        }
        if (rpm <= 0) {
            return TileVisual(title = cadTitle, valueText = "0", unitText = "rpm", subtitleText = bandText, icon = TileIcon.PEDALS)
        }
        val severity = TargetComplianceResolver.evaluate(rpm.toDouble(), true, band)
        val (bg, darkText, _) = styleForSeverity(severity)
        return TileVisual(
            title = cadTitle,
            valueText = rpm.toString(),
            unitText = "rpm",
            subtitleText = bandText,
            bgColor = bg,
            useDarkContent = darkText,
            icon = TileIcon.PEDALS,
        )
    }

    private fun buildFreeCadenceTile(
        telemetry: RawTelemetryInput,
        settings: CockpitSettings,
    ): TileVisual {
        val cadTitle = settings.cadenceSmoothing.cadenceTileLabel
        val (rpm, cadAvail) = telemetry.resolveCadenceFor(settings.cadenceSmoothing)
        val available = cadAvail && rpm != null
        val bandLabel = "${settings.cadenceGreenMin}–${settings.cadenceGreenMax}"
        if (!available) {
            return TileVisual(
                title = cadTitle,
                valueText = "—",
                unitText = "rpm",
                subtitleText = bandLabel,
                isMutedValue = true,
                icon = TileIcon.PEDALS,
            )
        }
        val style = MetricZoneResolver.resolveCadenceStyle(
            cadenceRpm = rpm,
            isAvailable = true,
            greenMin = settings.cadenceGreenMin,
            greenMax = settings.cadenceGreenMax,
        )
        val subtitle = when {
            rpm <= 0 -> bandLabel
            rpm in settings.cadenceGreenMin..settings.cadenceGreenMax -> "IN RANGE"
            rpm < settings.cadenceGreenMin -> "▼ LOW"
            else -> "▲ HIGH"
        }
        return TileVisual(
            title = cadTitle,
            valueText = rpm.toString(),
            unitText = "rpm",
            subtitleText = subtitle,
            bgColor = style?.bgColor,
            useDarkContent = style?.useDarkContent ?: true,
            icon = TileIcon.PEDALS,
        )
    }

    private fun buildPowerZoneTile(
        title: String,
        watts: Int?,
        isAvailable: Boolean,
        zones: List<ZoneBound>,
    ): TileVisual {
        if (!isAvailable || watts == null) {
            return TileVisual(title = title, valueText = "—", unitText = "W", isMutedValue = true, icon = TileIcon.LIGHTNING)
        }
        val zoneIdx = if (watts > 0) MetricZoneResolver.resolveZoneIndex(watts, zones) else null
        val style = MetricZoneResolver.resolveHrOrPowerZoneStyle(watts, true, zones)
        return TileVisual(
            title = title,
            valueText = watts.toString(),
            unitText = "W",
            subtitleText = zoneIdx?.let { "Z$it" } ?: "",
            bgColor = style?.bgColor,
            useDarkContent = style?.useDarkContent ?: true,
            icon = TileIcon.LIGHTNING,
        )
    }

    private fun buildHrZoneTile(
        title: String,
        hrBpm: Int?,
        isAvailable: Boolean,
        hrZones: List<ZoneBound>,
    ): TileVisual {
        if (!isAvailable || hrBpm == null) {
            return TileVisual(title = title, valueText = "—", unitText = "bpm", isMutedValue = true, icon = TileIcon.HEART)
        }
        val zoneIdx = if (hrBpm > 0) MetricZoneResolver.resolveZoneIndex(hrBpm, hrZones) else null
        val style = MetricZoneResolver.resolveHrOrPowerZoneStyle(hrBpm, true, hrZones)
        return TileVisual(
            title = title,
            valueText = hrBpm.toString(),
            unitText = "bpm",
            subtitleText = zoneIdx?.let { "Z$it" } ?: "",
            bgColor = style?.bgColor,
            useDarkContent = style?.useDarkContent ?: true,
            icon = TileIcon.HEART,
        )
    }

    private fun buildSpeedTile(telemetry: RawTelemetryInput, settings: CockpitSettings): TileVisual {
        val (speedMps, speedAvail) = telemetry.resolveSpeedFor(settings.speedSmoothing)
        val (valueText, unit) = CockpitFormatter.formatSpeed(
            speedMps = if (speedAvail) speedMps else null,
            isMetric = telemetry.isMetricUnits,
        )
        return TileVisual(
            title = settings.speedSmoothing.speedTileLabel,
            valueText = valueText,
            unitText = unit,
            isMutedValue = !speedAvail || speedMps == null,
            icon = TileIcon.SPEED,
        )
    }

    private fun buildLapTimeTile(telemetry: RawTelemetryInput): TileVisual {
        val (lapMain, lapSec) = CockpitFormatter.formatTileDurationParts(telemetry.lapElapsedMs)
        return TileVisual(
            title = "LAP TIME",
            valueText = lapMain,
            valueSuffixText = lapSec,
            isMutedValue = telemetry.lapElapsedMs == null,
            icon = TileIcon.CLOCK,
        )
    }

    private fun styleForSeverity(severity: ComplianceSeverity): Triple<Int?, Boolean, String> {
        return when (severity) {
            ComplianceSeverity.IN_RANGE -> Triple(COLOR_GREEN, true, "IN RANGE")
            ComplianceSeverity.AMBER_LOW -> Triple(COLOR_AMBER, true, "▼ LOW")
            ComplianceSeverity.AMBER_HIGH -> Triple(COLOR_AMBER, true, "▲ HIGH")
            ComplianceSeverity.RED_LOW -> Triple(COLOR_RED, false, "▼ LOW")
            ComplianceSeverity.RED_HIGH -> Triple(COLOR_RED, false, "▲ HIGH")
            ComplianceSeverity.NEUTRAL -> Triple(null, true, "")
        }
    }

    private fun hasAnyTargetValue(target: TypedTargetInput): Boolean {
        val v = target.targetValue
        val min = target.minValue
        val max = target.maxValue
        return (v != null && v.isFinite() && v > 0.0) ||
            (min != null && max != null && min.isFinite() && max.isFinite() && max > 0.0)
    }

    private fun resolveEffectivePowerZones(zones: List<ZoneBound>, ftpWatts: Int): List<ZoneBound> {
        if (zones.isNotEmpty()) return zones
        val ftp = ftpWatts.coerceAtLeast(100)
        return listOf(
            ZoneBound(0, (ftp * 0.55).roundToInt()),
            ZoneBound((ftp * 0.55).roundToInt() + 1, (ftp * 0.75).roundToInt()),
            ZoneBound((ftp * 0.75).roundToInt() + 1, (ftp * 0.90).roundToInt()),
            ZoneBound((ftp * 0.90).roundToInt() + 1, (ftp * 1.05).roundToInt()),
            ZoneBound((ftp * 1.05).roundToInt() + 1, (ftp * 1.20).roundToInt()),
            ZoneBound((ftp * 1.20).roundToInt() + 1, (ftp * 1.50).roundToInt()),
            ZoneBound((ftp * 1.50).roundToInt() + 1, 9999),
        )
    }

    private fun neutralPillBg(isNight: Boolean): Int =
        if (isNight) COLOR_NEUTRAL_PILL_DARK else COLOR_NEUTRAL_PILL_LIGHT
}
