package com.karoocockpit.data

import android.content.Context
import com.karoocockpit.domain.CockpitSettings
import com.karoocockpit.domain.MetricZoneResolver
import com.karoocockpit.domain.ThemePreference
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
        val next = raw.copy(
            powerToleranceWatts = raw.powerToleranceWatts.coerceIn(5, 30),
            hrToleranceBpm = raw.hrToleranceBpm.coerceIn(2, 15),
            cadenceToleranceRpm = raw.cadenceToleranceRpm.coerceIn(2, 15),
            cadenceGreenMin = clampedMin,
            cadenceGreenMax = clampedMax,
        )
        prefs.edit()
            .putInt(KEY_POWER_TOL_W, next.powerToleranceWatts)
            .putInt(KEY_HR_TOL_BPM, next.hrToleranceBpm)
            .putInt(KEY_CADENCE_TOL_RPM, next.cadenceToleranceRpm)
            .putInt(KEY_CADENCE_MIN, next.cadenceGreenMin)
            .putInt(KEY_CADENCE_MAX, next.cadenceGreenMax)
            .putString(KEY_THEME, next.themePreference.name)
            .apply()
        _settings.value = next
    }

    private fun loadSettings(): CockpitSettings {
        val theme = prefs.getString(KEY_THEME, ThemePreference.AUTO.name)
            ?.let { runCatching { ThemePreference.valueOf(it) }.getOrNull() }
            ?: ThemePreference.AUTO
        val cadMin = prefs.getInt(KEY_CADENCE_MIN, MetricZoneResolver.DEFAULT_CADENCE_GREEN_MIN).coerceIn(50, 110)
        val cadMax = prefs.getInt(KEY_CADENCE_MAX, MetricZoneResolver.DEFAULT_CADENCE_GREEN_MAX).coerceIn(cadMin, 120)

        return CockpitSettings(
            powerToleranceWatts = prefs.getInt(KEY_POWER_TOL_W, 10).coerceIn(5, 30),
            hrToleranceBpm = prefs.getInt(KEY_HR_TOL_BPM, 5).coerceIn(2, 15),
            cadenceToleranceRpm = prefs.getInt(KEY_CADENCE_TOL_RPM, 5).coerceIn(2, 15),
            cadenceGreenMin = cadMin,
            cadenceGreenMax = cadMax,
            themePreference = theme,
        )
    }

    companion object {
        private const val PREFS_NAME = "karoo_cockpit_prefs"
        private const val KEY_POWER_TOL_W = "power_tolerance_w"
        private const val KEY_HR_TOL_BPM = "hr_tolerance_bpm"
        private const val KEY_CADENCE_TOL_RPM = "cadence_tolerance_rpm"
        private const val KEY_CADENCE_MIN = "cadence_green_min"
        private const val KEY_CADENCE_MAX = "cadence_green_max"
        private const val KEY_THEME = "theme_preference"

        @Volatile
        private var instance: CockpitSettingsStore? = null

        fun getInstance(context: Context): CockpitSettingsStore =
            instance ?: synchronized(this) {
                instance ?: CockpitSettingsStore(context).also { instance = it }
            }
    }
}
