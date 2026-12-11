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

enum class PowerSmoothing(
    val shortLabel: String,
    val dialLabel: String,
    val tileLabel: String,
) {
    S0("0s", "POWER", "PWR"),
    S3("3s", "3S POWER", "PWR 3S"),
    S5("5s", "5S POWER", "PWR 5S"),
    S10("10s", "10S POWER", "PWR 10S"),
    S30("30s", "30S POWER", "PWR 30S"),
    M20("20m", "20M POWER", "PWR 20M"),
    H1("1hr", "1HR POWER", "PWR 1HR"),
    ;

    fun toFixedTileMetric(): TileMetric = when (this) {
        S0 -> TileMetric.POWER_1S
        S3 -> TileMetric.POWER_3S
        S5 -> TileMetric.POWER_5S
        S10 -> TileMetric.POWER_10S
        S30 -> TileMetric.POWER_30S
        M20 -> TileMetric.POWER_20M
        H1 -> TileMetric.POWER_1HR
    }

    companion object {
        val WORKOUT_OPTIONS: List<PowerSmoothing> = listOf(S0, S3, S5, S10, S30)
    }
}

enum class ShortSmoothing(
    val shortLabel: String,
    val cadenceDialLabel: String,
    val cadenceTileLabel: String,
    val speedDialLabel: String,
    val speedTileLabel: String,
) {
    S0("0s", "CADENCE", "CAD", "SPEED", "SPEED"),
    S3("3s", "3S CADENCE", "CAD 3S", "3S SPEED", "SPD 3S"),
    S5("5s", "5S CADENCE", "CAD 5S", "5S SPEED", "SPD 5S"),
    S10("10s", "10S CADENCE", "CAD 10S", "10S SPEED", "SPD 10S"),
}

enum class TileCategory(val label: String) {
    POWER("Potencia"),
    HR_CADENCE("Pulso y Cadencia"),
    SPEED_DISTANCE("Velocidad y Distancia"),
    TIME("Tiempo"),
    CLIMBING("Subida y Terreno"),
    LAP("Vuelta (Lap)"),
    WORKOUT("Workout"),
    DEVICE("Dispositivo y Entorno"),
}

enum class NormalPrimaryMetric {
    POWER,
    HEART_RATE,
    CADENCE,
    SPEED,
}

enum class TileMetric(
    val category: TileCategory,
    val shortLabel: String,
    val displayName: String,
    val primaryEquivalent: NormalPrimaryMetric? = null,
    val workoutOnly: Boolean = false,
) {
    // Power
    POWER(TileCategory.POWER, "PWR", "Potencia (suavizado del dial)", primaryEquivalent = NormalPrimaryMetric.POWER),
    POWER_1S(TileCategory.POWER, "PWR", "Potencia 0s (instantánea)"),
    POWER_3S(TileCategory.POWER, "PWR 3S", "Potencia 3s"),
    POWER_5S(TileCategory.POWER, "PWR 5S", "Potencia 5s"),
    POWER_10S(TileCategory.POWER, "PWR 10S", "Potencia 10s"),
    POWER_30S(TileCategory.POWER, "PWR 30S", "Potencia 30s"),
    POWER_20M(TileCategory.POWER, "PWR 20M", "Potencia 20m"),
    POWER_1HR(TileCategory.POWER, "PWR 1HR", "Potencia 1hr"),
    AVG_POWER(TileCategory.POWER, "AVG PWR", "Potencia promedio (salida)"),
    NP(TileCategory.POWER, "NP", "Potencia normalizada (salida)"),
    W_PER_KG(TileCategory.POWER, "W/KG", "Vatios por kilo (W/kg)"),
    PERCENT_FTP(TileCategory.POWER, "% FTP", "Porcentaje de FTP (%FTP)"),
    IF(TileCategory.POWER, "IF", "Intensity Factor (IF)"),
    TSS(TileCategory.POWER, "TSS", "Training Stress Score (TSS)"),
    ENERGY_KJ(TileCategory.POWER, "ENERGY", "Trabajo total (kJ)"),

    // HR & Cadence
    HEART_RATE(TileCategory.HR_CADENCE, "HR", "Frecuencia cardíaca", primaryEquivalent = NormalPrimaryMetric.HEART_RATE),
    AVG_HR(TileCategory.HR_CADENCE, "AVG HR", "Pulso promedio (salida)"),
    PERCENT_MAX_HR(TileCategory.HR_CADENCE, "% MAX HR", "% Pulso máximo"),
    CADENCE(TileCategory.HR_CADENCE, "CAD 3S", "Cadencia 3s", primaryEquivalent = NormalPrimaryMetric.CADENCE),
    AVG_CADENCE(TileCategory.HR_CADENCE, "AVG CAD", "Cadencia promedio (salida)"),

    // Speed & Distance
    SPEED(TileCategory.SPEED_DISTANCE, "SPEED", "Velocidad actual", primaryEquivalent = NormalPrimaryMetric.SPEED),
    AVG_SPEED(TileCategory.SPEED_DISTANCE, "AVG SPD", "Velocidad promedio (salida)"),
    DISTANCE(TileCategory.SPEED_DISTANCE, "DIST", "Distancia recorrida"),
    DIST_REMAINING(TileCategory.SPEED_DISTANCE, "DIST REM", "Distancia restante (ruta)"),

    // Time
    RIDE_TIME(TileCategory.TIME, "TIME", "Tiempo en movimiento"),
    ELAPSED_TIME(TileCategory.TIME, "ELAPSED", "Tiempo transcurrido total"),
    CLOCK_TIME(TileCategory.TIME, "CLOCK", "Hora actual"),

    // Climbing & Terrain
    GRADE(TileCategory.CLIMBING, "GRADE", "Pendiente (%)"),
    ELEVATION_GAIN(TileCategory.CLIMBING, "ASCENT", "Desnivel positivo"),
    ALTITUDE(TileCategory.CLIMBING, "ELEV", "Altitud"),
    VAM(TileCategory.CLIMBING, "VAM", "Velocidad ascensional (VAM)"),

    // Lap
    LAP_AVG_POWER(TileCategory.LAP, "LAP AVG", "Potencia prom. vuelta"),
    LAP_NP(TileCategory.LAP, "LAP NP", "NP vuelta"),
    LAP_TIME(TileCategory.LAP, "LAP TIME", "Tiempo de vuelta"),
    LAP_AVG_HR(TileCategory.LAP, "LAP HR", "Pulso prom. vuelta"),
    LAP_DISTANCE(TileCategory.LAP, "LAP DIST", "Distancia de vuelta"),

    // Workout-only
    WORKOUT_STEP_AVG(TileCategory.WORKOUT, "STEP AVG", "Promedio del paso (Pot/HR)", workoutOnly = true),
    WORKOUT_REMAINING(TileCategory.WORKOUT, "WKT REM", "Tiempo restante workout", workoutOnly = true),

    // Device & Environment
    BATTERY(TileCategory.DEVICE, "BATTERY", "Batería Karoo (%)"),
    TEMPERATURE(TileCategory.DEVICE, "TEMP", "Temperatura"),
    ;

    fun dynamicShortLabel(
        powerSmoothing: PowerSmoothing = PowerSmoothing.S3,
        cadenceSmoothing: ShortSmoothing = ShortSmoothing.S3,
        speedSmoothing: ShortSmoothing = ShortSmoothing.S0,
    ): String = when (this) {
        POWER -> powerSmoothing.tileLabel
        CADENCE -> cadenceSmoothing.cadenceTileLabel
        SPEED -> speedSmoothing.speedTileLabel
        else -> shortLabel
    }

    fun dynamicShortLabel(settings: CockpitSettings): String =
        dynamicShortLabel(settings.powerSmoothing, settings.cadenceSmoothing, settings.speedSmoothing)

    fun fixedPowerSmoothing(): PowerSmoothing? = when (this) {
        POWER_1S -> PowerSmoothing.S0
        POWER_3S -> PowerSmoothing.S3
        POWER_5S -> PowerSmoothing.S5
        POWER_10S -> PowerSmoothing.S10
        POWER_30S -> PowerSmoothing.S30
        POWER_20M -> PowerSmoothing.M20
        POWER_1HR -> PowerSmoothing.H1
        else -> null
    }

    fun isLivePowerMetric(): Boolean = this == POWER || fixedPowerSmoothing() != null
}

enum class CockpitPreset(
    val displayName: String,
    val description: String,
    val primary: NormalPrimaryMetric,
    val tiles: List<TileMetric>,
) {
    CLASSIC_LAPS(
        displayName = "Clásico / Laps",
        description = "Potencia + métricas de vuelta (configuración original)",
        primary = NormalPrimaryMetric.POWER,
        tiles = listOf(
            TileMetric.LAP_AVG_POWER,
            TileMetric.CADENCE,
            TileMetric.HEART_RATE,
            TileMetric.LAP_NP,
            TileMetric.SPEED,
            TileMetric.LAP_TIME,
        ),
    ),
    FREE_RIDE(
        displayName = "Salida Libre",
        description = "Sin datos de lap: promedio, distancia y tiempo de salida",
        primary = NormalPrimaryMetric.POWER,
        tiles = listOf(
            TileMetric.AVG_POWER,
            TileMetric.CADENCE,
            TileMetric.HEART_RATE,
            TileMetric.DISTANCE,
            TileMetric.SPEED,
            TileMetric.RIDE_TIME,
        ),
    ),
    CLIMBING(
        displayName = "Escalada",
        description = "W/kg, pendiente, VAM y desnivel acumulado",
        primary = NormalPrimaryMetric.POWER,
        tiles = listOf(
            TileMetric.W_PER_KG,
            TileMetric.GRADE,
            TileMetric.HEART_RATE,
            TileMetric.VAM,
            TileMetric.ELEVATION_GAIN,
            TileMetric.CADENCE,
        ),
    ),
    INDOOR(
        displayName = "Indoor / Rodillo",
        description = "Sin GPS: W/kg, cadencia, pulso, NP, TSS y tiempo",
        primary = NormalPrimaryMetric.POWER,
        tiles = listOf(
            TileMetric.W_PER_KG,
            TileMetric.CADENCE,
            TileMetric.HEART_RATE,
            TileMetric.NP,
            TileMetric.TSS,
            TileMetric.RIDE_TIME,
        ),
    ),
    HR_ENDURANCE(
        displayName = "Sin Potenciómetro",
        description = "Dial de pulso con cadencia, pendiente, distancia y velocidad",
        primary = NormalPrimaryMetric.HEART_RATE,
        tiles = listOf(
            TileMetric.AVG_HR,
            TileMetric.CADENCE,
            TileMetric.GRADE,
            TileMetric.DISTANCE,
            TileMetric.SPEED,
            TileMetric.RIDE_TIME,
        ),
    ),
}

fun NormalPrimaryMetric.toTileMetric(): TileMetric = when (this) {
    NormalPrimaryMetric.POWER -> TileMetric.POWER
    NormalPrimaryMetric.HEART_RATE -> TileMetric.HEART_RATE
    NormalPrimaryMetric.CADENCE -> TileMetric.CADENCE
    NormalPrimaryMetric.SPEED -> TileMetric.SPEED
}

data class SwapTransitionEffect(
    val sourceSlotIndex: Int,
    val badgeLabel: String,
    val progress: Float,
)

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
    ROUTE,
    MOUNTAIN,
    BATTERY,
    THERMO,
}

data class CockpitSettings(
    val powerToleranceWatts: Int = 10,
    val hrToleranceBpm: Int = 5,
    val cadenceToleranceRpm: Int = 5,
    val cadenceGreenMin: Int = MetricZoneResolver.DEFAULT_CADENCE_GREEN_MIN,
    val cadenceGreenMax: Int = MetricZoneResolver.DEFAULT_CADENCE_GREEN_MAX,
    val themePreference: ThemePreference = ThemePreference.AUTO,
    val powerSmoothing: PowerSmoothing = PowerSmoothing.S3,
    val workoutPowerSmoothing: PowerSmoothing = PowerSmoothing.S3,
    val cadenceSmoothing: ShortSmoothing = ShortSmoothing.S3,
    val speedSmoothing: ShortSmoothing = ShortSmoothing.S0,
    val defaultNormalPrimary: NormalPrimaryMetric = NormalPrimaryMetric.POWER,
    val normalTileOrder: List<TileMetric> = DEFAULT_NORMAL_TILE_ORDER,
    val workoutTileOrder: List<TileMetric> = DEFAULT_WORKOUT_TILE_ORDER,
    val tapToFocusEnabled: Boolean = true,
) {
    companion object {
        val DEFAULT_NORMAL_TILE_ORDER: List<TileMetric> = CockpitPreset.CLASSIC_LAPS.tiles

        val DEFAULT_WORKOUT_TILE_ORDER: List<TileMetric> = listOf(
            TileMetric.WORKOUT_STEP_AVG,
            TileMetric.CADENCE,
            TileMetric.HEART_RATE,
            TileMetric.WORKOUT_REMAINING,
            TileMetric.LAP_NP,
            TileMetric.SPEED,
        )

        private val NORMAL_FALLBACK_POOL: List<TileMetric> = listOf(
            TileMetric.LAP_AVG_POWER,
            TileMetric.CADENCE,
            TileMetric.HEART_RATE,
            TileMetric.LAP_NP,
            TileMetric.SPEED,
            TileMetric.LAP_TIME,
            TileMetric.POWER,
            TileMetric.DISTANCE,
            TileMetric.RIDE_TIME,
        )

        /**
         * Returns the canonical 6 home tile slots for [defaultPrimary] in Normal mode,
         * preserving user order, excluding workout-only metrics and [defaultPrimary]'s
         * equivalent without duplicates, and padding from defaults only if fewer than 6 remain.
         */
        fun resolveNormalHomeSlots(
            defaultPrimary: NormalPrimaryMetric,
            configuredOrder: List<TileMetric>,
        ): List<TileMetric> {
            val primaryTile = defaultPrimary.toTileMetric()
            val result = ArrayList<TileMetric>(6)
            for (item in configuredOrder) {
                if (!item.workoutOnly && item != primaryTile && item !in result) {
                    result.add(item)
                    if (result.size == 6) return result
                }
            }
            for (fallback in NORMAL_FALLBACK_POOL) {
                if (!fallback.workoutOnly && fallback != primaryTile && fallback !in result) {
                    result.add(fallback)
                    if (result.size == 6) return result
                }
            }
            return result.take(6)
        }

        /**
         * Returns the canonical 6 tile slots for Workout mode, preserving user order
         * without duplicates and padding from [DEFAULT_WORKOUT_TILE_ORDER] if needed.
         */
        fun resolveWorkoutSlots(configuredOrder: List<TileMetric>): List<TileMetric> {
            val result = ArrayList<TileMetric>(6)
            for (item in configuredOrder) {
                if (item !in result) {
                    result.add(item)
                    if (result.size == 6) return result
                }
            }
            for (fallback in DEFAULT_WORKOUT_TILE_ORDER) {
                if (fallback !in result) {
                    result.add(fallback)
                    if (result.size == 6) return result
                }
            }
            return result.take(6)
        }

        /**
         * Updates [defaultNormalPrimary] while swapping the old default primary into the exact slot
         * previously occupied by [newPrimary] (if present), keeping all other tiles anchored in place.
         */
        fun withDefaultNormalPrimary(
            current: CockpitSettings,
            newPrimary: NormalPrimaryMetric,
        ): CockpitSettings {
            if (current.defaultNormalPrimary == newPrimary) return current
            val oldHomeSlots = resolveNormalHomeSlots(current.defaultNormalPrimary, current.normalTileOrder)
            val oldPrimaryTile = current.defaultNormalPrimary.toTileMetric()
            val newPrimaryTile = newPrimary.toTileMetric()
            val updatedOrder = oldHomeSlots.map { slot ->
                if (slot == newPrimaryTile) oldPrimaryTile else slot
            }
            return current.copy(
                defaultNormalPrimary = newPrimary,
                normalTileOrder = resolveNormalHomeSlots(newPrimary, updatedOrder),
            )
        }

        /**
         * Applies a Normal-mode preset (primary dial + 6 home tiles).
         */
        fun withPreset(current: CockpitSettings, preset: CockpitPreset): CockpitSettings {
            return current.copy(
                defaultNormalPrimary = preset.primary,
                normalTileOrder = resolveNormalHomeSlots(preset.primary, preset.tiles),
            )
        }
    }
}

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
    val isSwappable: Boolean = false,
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
    val isMetricElevation: Boolean = true,
    val isMetricTemperature: Boolean = true,
    val isSystemNightMode: Boolean = false,
    val ftpWatts: Int = 240,
    val riderWeightKg: Double? = null,
    val maxHrBpm: Int? = null,
    val powerZones: List<ZoneBound> = emptyList(),
    val heartRateZones: List<ZoneBound> = emptyList(),
    // Power streams (0s/instant, 3s, 5s, 10s, 30s, 20m, 1hr)
    val power1sWatts: Int? = null,
    val isPower1sAvailable: Boolean = false,
    val power3sWatts: Int? = null,
    val isPowerAvailable: Boolean = false,
    val power5sWatts: Int? = null,
    val isPower5sAvailable: Boolean = false,
    val power10sWatts: Int? = null,
    val isPower10sAvailable: Boolean = false,
    val power30sWatts: Int? = null,
    val isPower30sAvailable: Boolean = false,
    val power20mWatts: Int? = null,
    val isPower20mAvailable: Boolean = false,
    val power1hrWatts: Int? = null,
    val isPower1hrAvailable: Boolean = false,
    // Ride & Lap Power analytics
    val avgPowerWatts: Int? = null,
    val isAvgPowerAvailable: Boolean = false,
    val normalizedPowerWatts: Int? = null,
    val isNormalizedPowerAvailable: Boolean = false,
    val powerToWeightWkg: Double? = null,
    val percentFtp: Double? = null,
    val intensityFactor: Double? = null,
    val tss: Double? = null,
    val energyKj: Double? = null,
    val lapAvgPowerWatts: Int? = null,
    val isLapAvgPowerAvailable: Boolean = false,
    val lapNpWatts: Int? = null,
    val isLapNpAvailable: Boolean = false,
    // Heart rate
    val heartRateBpm: Int? = null,
    val isHeartRateAvailable: Boolean = false,
    val avgHrBpm: Int? = null,
    val isAvgHrAvailable: Boolean = false,
    val lapAvgHrBpm: Int? = null,
    val isLapAvgHrAvailable: Boolean = false,
    val percentMaxHr: Double? = null,
    // Cadence (0s/instant, 3s, 5s, 10s)
    val cadence1sRpm: Int? = null,
    val isCadence1sAvailable: Boolean = false,
    val cadence3sRpm: Int? = null,
    val isCadenceAvailable: Boolean = false,
    val cadence5sRpm: Int? = null,
    val isCadence5sAvailable: Boolean = false,
    val cadence10sRpm: Int? = null,
    val isCadence10sAvailable: Boolean = false,
    val avgCadenceRpm: Int? = null,
    val isAvgCadenceAvailable: Boolean = false,
    // Speed & Distance (0s/instant, 3s, 5s, 10s)
    val speedMps: Double? = null,
    val isSpeedAvailable: Boolean = false,
    val speed3sMps: Double? = null,
    val isSpeed3sAvailable: Boolean = false,
    val speed5sMps: Double? = null,
    val isSpeed5sAvailable: Boolean = false,
    val speed10sMps: Double? = null,
    val isSpeed10sAvailable: Boolean = false,
    val avgSpeedMps: Double? = null,
    val isAvgSpeedAvailable: Boolean = false,
    val distanceMeters: Double? = null,
    val lapDistanceMeters: Double? = null,
    val distanceToDestMeters: Double? = null,
    // Time
    val rideTimeMs: Long? = null,
    val elapsedTimeMs: Long? = null,
    val lapElapsedMs: Long? = null,
    val clockTimeText: String? = null,
    // Climbing & Terrain
    val gradePercent: Double? = null,
    val elevationGainMeters: Double? = null,
    val altitudeMeters: Double? = null,
    val vamMetersPerHour: Double? = null,
    // Device & Environment
    val batteryPercent: Int? = null,
    val temperatureCelsius: Double? = null,
) {
    /**
     * Resolves the active live power reading for [smoothing] with graceful fallback to 3s -> 1s
     * so missing smoothed streams never leave the dial blank when a power meter is connected.
     */
    fun resolvePowerFor(smoothing: PowerSmoothing): Pair<Int?, Boolean> {
        val primary = when (smoothing) {
            PowerSmoothing.S0 -> if (isPower1sAvailable && power1sWatts != null) power1sWatts to true else null
            PowerSmoothing.S3 -> if (isPowerAvailable && power3sWatts != null) power3sWatts to true else null
            PowerSmoothing.S5 -> if (isPower5sAvailable && power5sWatts != null) power5sWatts to true else null
            PowerSmoothing.S10 -> if (isPower10sAvailable && power10sWatts != null) power10sWatts to true else null
            PowerSmoothing.S30 -> if (isPower30sAvailable && power30sWatts != null) power30sWatts to true else null
            PowerSmoothing.M20 -> if (isPower20mAvailable && power20mWatts != null) power20mWatts to true else null
            PowerSmoothing.H1 -> if (isPower1hrAvailable && power1hrWatts != null) power1hrWatts to true else null
        }
        if (primary != null) return primary
        if (isPowerAvailable && power3sWatts != null) return power3sWatts to true
        if (isPower1sAvailable && power1sWatts != null) return power1sWatts to true
        return null to false
    }

    /**
     * Resolves the active live cadence reading for [smoothing] with graceful fallback to 3s -> instant.
     */
    fun resolveCadenceFor(smoothing: ShortSmoothing): Pair<Int?, Boolean> {
        val primary = when (smoothing) {
            ShortSmoothing.S0 -> if (isCadence1sAvailable && cadence1sRpm != null) cadence1sRpm to true else null
            ShortSmoothing.S3 -> if (isCadenceAvailable && cadence3sRpm != null) cadence3sRpm to true else null
            ShortSmoothing.S5 -> if (isCadence5sAvailable && cadence5sRpm != null) cadence5sRpm to true else null
            ShortSmoothing.S10 -> if (isCadence10sAvailable && cadence10sRpm != null) cadence10sRpm to true else null
        }
        if (primary != null) return primary
        if (isCadenceAvailable && cadence3sRpm != null) return cadence3sRpm to true
        if (isCadence1sAvailable && cadence1sRpm != null) return cadence1sRpm to true
        return null to false
    }

    /**
     * Resolves the active live speed reading for [smoothing] with graceful fallback to instant speed.
     */
    fun resolveSpeedFor(smoothing: ShortSmoothing): Pair<Double?, Boolean> {
        val primary = when (smoothing) {
            ShortSmoothing.S0 -> if (isSpeedAvailable && speedMps != null) speedMps to true else null
            ShortSmoothing.S3 -> if (isSpeed3sAvailable && speed3sMps != null) speed3sMps to true else null
            ShortSmoothing.S5 -> if (isSpeed5sAvailable && speed5sMps != null) speed5sMps to true else null
            ShortSmoothing.S10 -> if (isSpeed10sAvailable && speed10sMps != null) speed10sMps to true else null
        }
        if (primary != null) return primary
        if (isSpeedAvailable && speedMps != null) return speedMps to true
        return null to false
    }
}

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
    val normalPrimaryMetric: NormalPrimaryMetric = NormalPrimaryMetric.POWER,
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
    val normalHrZones: List<ZoneBound> = emptyList(),
    val cadenceGreenMin: Int = MetricZoneResolver.DEFAULT_CADENCE_GREEN_MIN,
    val cadenceGreenMax: Int = MetricZoneResolver.DEFAULT_CADENCE_GREEN_MAX,
    val ftpWatts: Int = 240,
    val needleAngleDeg: Float? = null,
    val tapToFocusEnabled: Boolean = true,
    val swapTransition: SwapTransitionEffect? = null,
    // 2 rows x 3 tiles
    val tiles: List<TileVisual> = emptyList(),
)
