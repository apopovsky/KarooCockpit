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
    ): CockpitSnapshot {
        val isNight = when (settings.themePreference) {
            ThemePreference.DARK -> true
            ThemePreference.LIGHT -> false
            ThemePreference.AUTO -> telemetry.isSystemNightMode
        }

        if (workout.workoutState == WorkoutPlayState.NONE) {
            rampTracker.reset()
            return buildNormalSnapshot(telemetry, settings, isNight)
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

    private fun buildNormalSnapshot(
        telemetry: RawTelemetryInput,
        settings: CockpitSettings,
        isNight: Boolean,
    ): CockpitSnapshot {
        val zones = resolveEffectivePowerZones(telemetry.powerZones, telemetry.ftpWatts)
        val power = telemetry.power3sWatts
        val hasPower = telemetry.isPowerAvailable && power != null
        val zoneIdx = if (hasPower && power > 0) {
            MetricZoneResolver.resolveZoneIndex(power, zones)
        } else {
            null
        }
        val zoneStyle = MetricZoneResolver.resolveHrOrPowerZoneStyle(power, hasPower, zones)

        val maxZoneMin = zones.lastOrNull()?.min?.toDouble() ?: (telemetry.ftpWatts * 1.5)
        val maxScaleWatts = max(telemetry.ftpWatts * 1.55, maxZoneMin * 1.15).coerceAtLeast(250.0)
        val needleAngle = if (hasPower) {
            val fraction = (power.coerceAtLeast(0).toDouble() / maxScaleWatts).coerceIn(0.0, 1.0)
            (180.0 + fraction * 180.0).toFloat().coerceIn(182f, 358f)
        } else {
            null
        }

        val pillText = if (zoneIdx != null) {
            CockpitFormatter.formatPowerZoneName(zoneIdx, zones.size)
        } else if (!hasPower) {
            "NO SENSOR"
        } else {
            "COASTING"
        }

        val hasLiveLapNp = telemetry.isLapNpAvailable && (telemetry.lapNpWatts ?: 0) > 0
        val effectiveLapNpWatts = when {
            hasLiveLapNp -> telemetry.lapNpWatts
            telemetry.isLapAvgPowerAvailable && telemetry.lapAvgPowerWatts != null -> telemetry.lapAvgPowerWatts
            else -> null
        }

        val tiles = listOf(
            buildPowerZoneTile(
                title = "LAP AVG",
                watts = telemetry.lapAvgPowerWatts,
                isAvailable = telemetry.isLapAvgPowerAvailable,
                zones = zones,
            ),
            buildFreeCadenceTile(telemetry, settings),
            buildHrZoneTile(
                title = "HR",
                hrBpm = telemetry.heartRateBpm,
                isAvailable = telemetry.isHeartRateAvailable,
                hrZones = telemetry.heartRateZones,
            ),
            buildPowerZoneTile(
                title = "LAP NP",
                watts = effectiveLapNpWatts,
                isAvailable = effectiveLapNpWatts != null,
                zones = zones,
            ),
            buildSpeedTile(telemetry),
            buildLapTimeTile(telemetry),
        )

        return CockpitSnapshot(
            mode = CockpitMode.NORMAL,
            rideState = telemetry.rideState,
            workoutState = WorkoutPlayState.NONE,
            themePreference = settings.themePreference,
            isSystemNightMode = telemetry.isSystemNightMode,
            isMetricUnits = telemetry.isMetricUnits,
            primaryMetric = PrimaryMetricType.POWER,
            dialLabel = "3S POWER",
            dialValueText = if (hasPower) power.toString() else "—",
            dialUnitText = "W",
            isPrimarySensorAvailable = hasPower,
            sensorUnavailableLabel = if (hasPower) null else "Power unavailable",
            targetKind = TargetKind.NONE,
            statusPillText = pillText,
            statusPillBgColor = zoneStyle?.bgColor ?: neutralPillBg(isNight),
            statusPillUseDarkText = zoneStyle?.useDarkContent ?: !isNight,
            normalPowerZones = zones,
            ftpWatts = telemetry.ftpWatts,
            needleAngleDeg = needleAngle,
            tiles = tiles,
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

        val livePrimaryValue = if (isPowerPrimary) telemetry.power3sWatts else telemetry.heartRateBpm
        val isPrimaryAvailable = if (isPowerPrimary) {
            telemetry.isPowerAvailable && telemetry.power3sWatts != null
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

        // Tile 1: Step average for primary metric
        val stepAvgTile = buildStepAvgTile(
            isPowerPrimary = isPowerPrimary,
            stepAvgValue = if (isPowerPrimary) stepAvgPowerWatts else stepAvgHrBpm,
            targetKind = targetKind,
            band = band,
        )

        // Tile 2: 3s Cadence (explicit cadence target if present, else free cadence band)
        val cadenceTile = buildWorkoutCadenceTile(telemetry, cadenceTarget, settings)

        // Tile 3 & Tile 6: Secondary metric + Speed/LapTime fallback when HR workout has no watt source
        val canShowPowerSecondary = telemetry.isPowerAvailable && telemetry.power3sWatts != null
        val thirdTile: TileVisual
        val sixthTile: TileVisual
        if (isPowerPrimary) {
            thirdTile = buildHrZoneTile(
                title = "HR",
                hrBpm = telemetry.heartRateBpm,
                isAvailable = telemetry.isHeartRateAvailable,
                hrZones = telemetry.heartRateZones,
            )
            sixthTile = buildSpeedTile(telemetry)
        } else if (canShowPowerSecondary) {
            thirdTile = buildPowerZoneTile(
                title = "PWR 3S",
                watts = telemetry.power3sWatts,
                isAvailable = true,
                zones = powerZones,
            )
            sixthTile = buildSpeedTile(telemetry)
        } else {
            thirdTile = buildSpeedTile(telemetry)
            sixthTile = buildLapTimeTile(telemetry)
        }

        val hasLiveLapNp = telemetry.isLapNpAvailable && (telemetry.lapNpWatts ?: 0) > 0
        val effectiveLapNpWatts = when {
            hasLiveLapNp -> telemetry.lapNpWatts
            stepAvgPowerWatts != null -> stepAvgPowerWatts
            else -> null
        }

        val (wktRemMain, wktRemSec) = CockpitFormatter.formatTileDurationParts(workout.workoutRemainingMs)
        val tiles = listOf(
            stepAvgTile,
            cadenceTile,
            thirdTile,
            TileVisual(
                title = "WKT REM",
                valueText = wktRemMain,
                valueSuffixText = wktRemSec,
                bgColor = null,
                isMutedValue = workout.workoutRemainingMs == null,
                icon = TileIcon.WORKOUT,
            ),
            buildPowerZoneTile(
                title = "LAP NP",
                watts = effectiveLapNpWatts,
                isAvailable = effectiveLapNpWatts != null,
                zones = powerZones,
            ),
            sixthTile,
        )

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
            dialLabel = if (isPowerPrimary) "3S POWER" else "HEART RATE",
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
        val rpm = telemetry.cadence3sRpm
        val available = telemetry.isCadenceAvailable && rpm != null
        if (!available) {
            return TileVisual(
                title = "CAD 3S",
                valueText = "—",
                unitText = "rpm",
                subtitleText = bandText,
                isMutedValue = true,
                icon = TileIcon.PEDALS,
            )
        }
        if (rpm <= 0) {
            return TileVisual(title = "CAD 3S", valueText = "0", unitText = "rpm", subtitleText = bandText, icon = TileIcon.PEDALS)
        }
        val severity = TargetComplianceResolver.evaluate(rpm.toDouble(), true, band)
        val (bg, darkText, _) = styleForSeverity(severity)
        return TileVisual(
            title = "CAD 3S",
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
        val rpm = telemetry.cadence3sRpm
        val available = telemetry.isCadenceAvailable && rpm != null
        val bandLabel = "${settings.cadenceGreenMin}–${settings.cadenceGreenMax}"
        if (!available) {
            return TileVisual(
                title = "CAD 3S",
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
            title = "CAD 3S",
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

    private fun buildSpeedTile(telemetry: RawTelemetryInput): TileVisual {
        val (valueText, unit) = CockpitFormatter.formatSpeed(
            speedMps = if (telemetry.isSpeedAvailable) telemetry.speedMps else null,
            isMetric = telemetry.isMetricUnits,
        )
        return TileVisual(
            title = "SPEED",
            valueText = valueText,
            unitText = unit,
            isMutedValue = !telemetry.isSpeedAvailable || telemetry.speedMps == null,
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
