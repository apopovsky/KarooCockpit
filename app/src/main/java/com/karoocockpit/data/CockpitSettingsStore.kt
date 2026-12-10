package com.karoocockpit.data

import android.content.Context
import com.karoocockpit.domain.CockpitSettings
import com.karoocockpit.domain.MetricZoneResolver
import com.karoocockpit.domain.NormalPrimaryMetric
import com.karoocockpit.domain.PowerSmoothing
import com.karoocockpit.domain.ShortSmoothing
import com.karoocockpit.domain.ThemePreference
import com.karoocockpit.domain.TileMetric
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class CockpitSettingsStore private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<CockpitSettings> = _settings.asStateFlow()

    fun update(transform: (CockpitSettings) -> CockpitSettings) {
        val raw = transform(_settings.value)
        val clampedMin = raw.cadenceGreenMin.coerceIn(50, 110)
        val clampedMax = raw.cadenceGreenMax.coerceIn(clampedMin, 120)
        val normalizedNormalOrder = CockpitSettings.resolveNormalHomeSlots(
            defaultPrimary = raw.defaultNormalPrimary,
            configuredOrder = raw.normalTileOrder,
        )
        val normalizedWorkoutOrder = CockpitSettings.resolveWorkoutSlots(raw.workoutTileOrder)
        val clampedWorkoutSmoothing = if (raw.workoutPowerSmoothing in PowerSmoothing.WORKOUT_OPTIONS) {
            raw.workoutPowerSmoothing
        } else {
            PowerSmoothing.S3
        }
        val next = raw.copy(
            powerToleranceWatts = raw.powerToleranceWatts.coerceIn(5, 30),
            hrToleranceBpm = raw.hrToleranceBpm.coerceIn(2, 15),
            cadenceToleranceRpm = raw.cadenceToleranceRpm.coerceIn(2, 15),
            cadenceGreenMin = clampedMin,
            cadenceGreenMax = clampedMax,
            workoutPowerSmoothing = clampedWorkoutSmoothing,
            normalTileOrder = normalizedNormalOrder,
            workoutTileOrder = normalizedWorkoutOrder,
        )
        prefs.edit()
            .putInt(KEY_SCHEMA_VERSION, CURRENT_SCHEMA_VERSION)
            .putInt(KEY_POWER_TOL_W, next.powerToleranceWatts)
            .putInt(KEY_HR_TOL_BPM, next.hrToleranceBpm)
            .putInt(KEY_CADENCE_TOL_RPM, next.cadenceToleranceRpm)
            .putInt(KEY_CADENCE_MIN, next.cadenceGreenMin)
            .putInt(KEY_CADENCE_MAX, next.cadenceGreenMax)
            .putString(KEY_THEME, next.themePreference.name)
            .putString(KEY_POWER_SMOOTHING, next.powerSmoothing.name)
            .putString(KEY_WORKOUT_POWER_SMOOTHING, next.workoutPowerSmoothing.name)
            .putString(KEY_CADENCE_SMOOTHING, next.cadenceSmoothing.name)
            .putString(KEY_SPEED_SMOOTHING, next.speedSmoothing.name)
            .putString(KEY_DEFAULT_NORMAL_PRIMARY, next.defaultNormalPrimary.name)
            .putString(KEY_NORMAL_TILE_ORDER, next.normalTileOrder.joinToString(",") { it.name })
            .putString(KEY_WORKOUT_TILE_ORDER, next.workoutTileOrder.joinToString(",") { it.name })
            .putBoolean(KEY_TAP_TO_FOCUS, next.tapToFocusEnabled)
            .apply()
        _settings.value = next
    }

    private fun loadSettings(): CockpitSettings {
        val savedSchemaVersion = prefs.getInt(KEY_SCHEMA_VERSION, 1)
        val theme = prefs.getString(KEY_THEME, ThemePreference.AUTO.name)
            ?.let { runCatching { ThemePreference.valueOf(it) }.getOrNull() }
            ?: ThemePreference.AUTO
        val smoothing = parsePowerSmoothing(prefs.getString(KEY_POWER_SMOOTHING, PowerSmoothing.S3.name))
        val rawWorkoutSmoothing = prefs.getString(KEY_WORKOUT_POWER_SMOOTHING, null)
            ?.let { parsePowerSmoothing(it) }
            ?: if (smoothing in PowerSmoothing.WORKOUT_OPTIONS) smoothing else PowerSmoothing.S3
        val workoutSmoothing = if (rawWorkoutSmoothing in PowerSmoothing.WORKOUT_OPTIONS) {
            rawWorkoutSmoothing
        } else {
            PowerSmoothing.S3
        }
        val cadenceSmoothing = prefs.getString(KEY_CADENCE_SMOOTHING, ShortSmoothing.S3.name)
            ?.let { runCatching { ShortSmoothing.valueOf(it) }.getOrNull() }
            ?: ShortSmoothing.S3
        val speedSmoothing = prefs.getString(KEY_SPEED_SMOOTHING, ShortSmoothing.S0.name)
            ?.let { runCatching { ShortSmoothing.valueOf(it) }.getOrNull() }
            ?: ShortSmoothing.S0
        val cadMin = prefs.getInt(KEY_CADENCE_MIN, MetricZoneResolver.DEFAULT_CADENCE_GREEN_MIN).coerceIn(50, 110)
        val cadMax = prefs.getInt(KEY_CADENCE_MAX, MetricZoneResolver.DEFAULT_CADENCE_GREEN_MAX).coerceIn(cadMin, 120)
        val defaultPrimary = prefs.getString(KEY_DEFAULT_NORMAL_PRIMARY, NormalPrimaryMetric.POWER.name)
            ?.let { runCatching { NormalPrimaryMetric.valueOf(it) }.getOrNull() }
            ?: NormalPrimaryMetric.POWER
        val savedNormalOrder = prefs.getString(KEY_NORMAL_TILE_ORDER, null)
            ?.split(",")
            ?.mapNotNull { rawToken ->
                val token = rawToken.trim()
                // v1 stored the primary swappable power tile as "POWER_3S"; migrate to POWER.
                if (savedSchemaVersion < 2 && token == "POWER_3S") {
                    TileMetric.POWER
                } else {
                    runCatching { TileMetric.valueOf(token) }.getOrNull()
                }
            }
            ?: CockpitSettings.DEFAULT_NORMAL_TILE_ORDER
        val normalizedNormalOrder = CockpitSettings.resolveNormalHomeSlots(defaultPrimary, savedNormalOrder)

        val savedWorkoutOrder = prefs.getString(KEY_WORKOUT_TILE_ORDER, null)
            ?.split(",")
            ?.mapNotNull { token -> runCatching { TileMetric.valueOf(token.trim()) }.getOrNull() }
            ?: CockpitSettings.DEFAULT_WORKOUT_TILE_ORDER
        val normalizedWorkoutOrder = CockpitSettings.resolveWorkoutSlots(savedWorkoutOrder)

        return CockpitSettings(
            powerToleranceWatts = prefs.getInt(KEY_POWER_TOL_W, 10).coerceIn(5, 30),
            hrToleranceBpm = prefs.getInt(KEY_HR_TOL_BPM, 5).coerceIn(2, 15),
            cadenceToleranceRpm = prefs.getInt(KEY_CADENCE_TOL_RPM, 5).coerceIn(2, 15),
            cadenceGreenMin = cadMin,
            cadenceGreenMax = cadMax,
            themePreference = theme,
            powerSmoothing = smoothing,
            workoutPowerSmoothing = workoutSmoothing,
            cadenceSmoothing = cadenceSmoothing,
            speedSmoothing = speedSmoothing,
            defaultNormalPrimary = defaultPrimary,
            normalTileOrder = normalizedNormalOrder,
            workoutTileOrder = normalizedWorkoutOrder,
            tapToFocusEnabled = prefs.getBoolean(KEY_TAP_TO_FOCUS, true),
        )
    }

    private fun parsePowerSmoothing(raw: String?): PowerSmoothing {
        if (raw == "S1") return PowerSmoothing.S0
        return raw?.let { runCatching { PowerSmoothing.valueOf(it) }.getOrNull() } ?: PowerSmoothing.S3
    }

    companion object {
        private const val PREFS_NAME = "karoo_cockpit_prefs"
        private const val CURRENT_SCHEMA_VERSION = 3
        private const val KEY_SCHEMA_VERSION = "settings_schema_version"
        private const val KEY_POWER_TOL_W = "power_tolerance_w"
        private const val KEY_HR_TOL_BPM = "hr_tolerance_bpm"
        private const val KEY_CADENCE_TOL_RPM = "cadence_tolerance_rpm"
        private const val KEY_CADENCE_MIN = "cadence_green_min"
        private const val KEY_CADENCE_MAX = "cadence_green_max"
        private const val KEY_THEME = "theme_preference"
        private const val KEY_POWER_SMOOTHING = "power_smoothing"
        private const val KEY_WORKOUT_POWER_SMOOTHING = "workout_power_smoothing"
        private const val KEY_CADENCE_SMOOTHING = "cadence_smoothing"
        private const val KEY_SPEED_SMOOTHING = "speed_smoothing"
        private const val KEY_DEFAULT_NORMAL_PRIMARY = "default_normal_primary"
        private const val KEY_NORMAL_TILE_ORDER = "normal_tile_order"
        private const val KEY_WORKOUT_TILE_ORDER = "workout_tile_order"
        private const val KEY_TAP_TO_FOCUS = "tap_to_focus_enabled"

        @Volatile
        private var instance: CockpitSettingsStore? = null

        fun getInstance(context: Context): CockpitSettingsStore =
            instance ?: synchronized(this) {
                instance ?: CockpitSettingsStore(context.applicationContext).also { instance = it }
            }
    }
}
