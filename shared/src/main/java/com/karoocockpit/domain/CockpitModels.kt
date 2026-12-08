package com.karoocockpit.domain

import com.karoocockpit.domain.TargetComplianceResolver.ComplianceSeverity

enum class ThemePreference {
    AUTO,
    LIGHT,
    DARK,
}

enum class CockpitMode {
    NORMAL,
    WORKOUT,
}

enum class RideRecordingState {
    IDLE,
    RECORDING,
    PAUSED,
}

/**
 * Maps Karoo OS FIELD_WORKOUT_STATE_ID values observed on Karoo 3:
 * 0 -> NONE, 1 -> ACTIVE, 2 -> LOADED_OR_PAUSED.
 */
enum class WorkoutPlayState {
    NONE,
    ACTIVE,
    LOADED_OR_PAUSED,
}

enum class PrimaryMetricType {
    POWER,
    HEART_RATE,
}

enum class TargetKind {
    NONE,
    STEADY_SINGLE,
    STEADY_RANGE,
    RAMP,
}

enum class TileIcon {
    NONE,
    HEART,
    PEDALS,
    LIGHTNING,
    SPEED,
    CLOCK,
    WORKOUT,
}

data class CockpitSettings(
    val powerToleranceWatts: Int = 10,
    val hrToleranceBpm: Int = 5,
    val cadenceToleranceRpm: Int = 5,
    val cadenceGreenMin: Int = MetricZoneResolver.DEFAULT_CADENCE_GREEN_MIN,
    val cadenceGreenMax: Int = MetricZoneResolver.DEFAULT_CADENCE_GREEN_MAX,
    val themePreference: ThemePreference = ThemePreference.AUTO,
)

data class TileVisual(
    val title: String,
    val valueText: String,
    val valueSuffixText: String = "",
    val unitText: String = "",
    val subtitleText: String = "",
    val bgColor: Int? = null,
    val useDarkContent: Boolean = true,
    val isMutedValue: Boolean = false,
    val icon: TileIcon = TileIcon.NONE,
)

data class TypedTargetInput(
    val targetValue: Double? = null,
    val minValue: Double? = null,
    val maxValue: Double? = null,
    val difficultyMultiplier: Double = 1.0,
)

data class RawTelemetryInput(
    val rideState: RideRecordingState = RideRecordingState.IDLE,
    val isMetricUnits: Boolean = true,
    val isSystemNightMode: Boolean = false,
    val ftpWatts: Int = 240,
    val powerZones: List<ZoneBound> = emptyList(),
    val heartRateZones: List<ZoneBound> = emptyList(),
    val power3sWatts: Int? = null,
    val isPowerAvailable: Boolean = false,
    val heartRateBpm: Int? = null,
    val isHeartRateAvailable: Boolean = false,
    val cadence3sRpm: Int? = null,
    val isCadenceAvailable: Boolean = false,
    val lapAvgPowerWatts: Int? = null,
    val isLapAvgPowerAvailable: Boolean = false,
    val lapNpWatts: Int? = null,
    val isLapNpAvailable: Boolean = false,
    val speedMps: Double? = null,
    val isSpeedAvailable: Boolean = false,
    val lapElapsedMs: Long? = null,
)

data class RawWorkoutInput(
    val workoutState: WorkoutPlayState = WorkoutPlayState.NONE,
    val currentStepZeroBased: Int? = null,
    val stepCount: Int? = null,
    val setRepeatCurrent: Int? = null,
    val setRepeatTotal: Int? = null,
    val stepRemainingMs: Long? = null,
    val stepInitialDurationMs: Long? = null,
    val workoutRemainingMs: Long? = null,
    val difficultyMultiplier: Double = 1.0,
    val powerTarget: TypedTargetInput? = null,
    val heartRateTarget: TypedTargetInput? = null,
    val cadenceTarget: TypedTargetInput? = null,
    val fallbackPrimaryTargetType: PrimaryMetricType? = null,
    val fallbackPrimaryTarget: TypedTargetInput? = null,
)

data class CockpitSnapshot(
    val mode: CockpitMode = CockpitMode.NORMAL,
    val rideState: RideRecordingState = RideRecordingState.IDLE,
    val workoutState: WorkoutPlayState = WorkoutPlayState.NONE,
    val themePreference: ThemePreference = ThemePreference.AUTO,
    val isSystemNightMode: Boolean = false,
    val isMetricUnits: Boolean = true,
    // Workout header
    val currentStepOneBased: Int? = null,
    val stepCount: Int? = null,
    val setRepeatCurrent: Int? = null,
    val setRepeatTotal: Int? = null,
    val stepRemainingMs: Long? = null,
    val stepInitialDurationMs: Long? = null,
    val isOpenStep: Boolean = false,
    val workoutRemainingMs: Long? = null,
    val workoutDifficultyMultiplier: Double = 1.0,
    // Dial
    val primaryMetric: PrimaryMetricType = PrimaryMetricType.POWER,
    val dialLabel: String = "3S POWER",
    val dialValueText: String = "—",
    val dialUnitText: String = "W",
    val isPrimarySensorAvailable: Boolean = false,
    val sensorUnavailableLabel: String? = null,
    val targetKind: TargetKind = TargetKind.NONE,
    val targetRangeText: String? = null,
    val complianceSeverity: ComplianceSeverity = ComplianceSeverity.NEUTRAL,
    val statusPillText: String? = null,
    val statusPillBgColor: Int? = null,
    val statusPillUseDarkText: Boolean = true,
    val normalPowerZones: List<ZoneBound> = emptyList(),
    val ftpWatts: Int = 240,
    val needleAngleDeg: Float? = null,
    // 2 rows x 3 tiles
    val tiles: List<TileVisual> = emptyList(),
)
