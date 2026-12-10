package com.karoocockpit.domain

import java.util.Locale
import kotlin.math.roundToLong

object CockpitFormatter {

    fun formatDurationMs(ms: Long?): String {
        if (ms == null || ms < 0L) return "—"
        val totalSeconds = (ms / 1000.0).roundToLong().coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    /**
     * Formats duration for compact numeric tiles:
     * - >= 1h: ("H:MM", "ss") so the renderer can draw H:MM large and ss as a smaller subscript.
     * - < 1h: ("MM:SS", "")
     * - null or negative: ("—", "")
     */
    fun formatTileDurationParts(ms: Long?): Pair<String, String> {
        if (ms == null || ms < 0L) return "—" to ""
        val totalSeconds = (ms / 1000.0).roundToLong().coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d", hours, minutes) to String.format(Locale.US, "%02d", seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds) to ""
        }
    }

    fun formatSpeed(speedMps: Double?, isMetric: Boolean): Pair<String, String> {
        val unit = if (isMetric) "km/h" else "mph"
        if (speedMps == null || !speedMps.isFinite() || speedMps < 0.0) {
            return "—" to unit
        }
        val converted = if (isMetric) speedMps * 3.6 else speedMps * 2.23693629
        return String.format(Locale.US, "%.1f", converted) to unit
    }

    fun formatDistance(meters: Double?, isMetric: Boolean): Pair<String, String> {
        val unit = if (isMetric) "km" else "mi"
        if (meters == null || !meters.isFinite() || meters < 0.0) return "—" to unit
        val value = if (isMetric) meters / 1000.0 else meters / 1609.344
        val text = when {
            value >= 100.0 -> String.format(Locale.US, "%.0f", value)
            value >= 10.0 -> String.format(Locale.US, "%.1f", value)
            else -> String.format(Locale.US, "%.2f", value)
        }
        return text to unit
    }

    fun formatElevation(meters: Double?, isMetric: Boolean): Pair<String, String> {
        val unit = if (isMetric) "m" else "ft"
        if (meters == null || !meters.isFinite()) return "—" to unit
        val value = if (isMetric) meters else meters * 3.28084
        return String.format(Locale.US, "%.0f", value) to unit
    }

    fun formatGrade(gradePercent: Double?): String {
        if (gradePercent == null || !gradePercent.isFinite()) return "—"
        return String.format(Locale.US, "%.1f%%", gradePercent)
    }

    fun formatTemperature(celsius: Double?, isMetric: Boolean): String {
        if (celsius == null || !celsius.isFinite()) return "—"
        val value = if (isMetric) celsius else celsius * 9.0 / 5.0 + 32.0
        return String.format(Locale.US, "%.0f°", value)
    }

    fun formatWkg(wkg: Double?): String {
        if (wkg == null || !wkg.isFinite() || wkg < 0.0) return "—"
        return String.format(Locale.US, "%.2f", wkg)
    }

    fun formatIntensityFactor(ifValue: Double?): String {
        if (ifValue == null || !ifValue.isFinite() || ifValue < 0.0) return "—"
        return String.format(Locale.US, "%.2f", ifValue)
    }

    fun formatVam(vamMph: Double?, isMetric: Boolean): Pair<String, String> {
        val unit = if (isMetric) "m/h" else "ft/h"
        if (vamMph == null || !vamMph.isFinite()) return "—" to unit
        val value = if (isMetric) vamMph else vamMph * 3.28084
        return String.format(Locale.US, "%.0f", value.coerceAtLeast(0.0)) to unit
    }

    fun formatPowerZoneName(zoneIdx: Int, totalZones: Int): String {
        if (totalZones >= 7) {
            return when (zoneIdx) {
                1 -> "Z1 RECOVERY"
                2 -> "Z2 ENDURANCE"
                3 -> "Z3 TEMPO"
                4 -> "Z4 THRESHOLD"
                5 -> "Z5 VO2MAX"
                6 -> "Z6 ANAEROBIC"
                7 -> "Z7 NEURO"
                else -> "Z$zoneIdx"
            }
        }
        return when (zoneIdx) {
            1 -> "Z1 RECOVERY"
            2 -> "Z2 ENDURANCE"
            3 -> "Z3 TEMPO"
            4 -> "Z4 THRESHOLD"
            5 -> "Z5 VO2MAX"
            else -> "Z$zoneIdx"
        }
    }

    fun formatHrZoneName(zoneIdx: Int, totalZones: Int): String {
        return formatPowerZoneName(zoneIdx, totalZones)
    }
}
