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
