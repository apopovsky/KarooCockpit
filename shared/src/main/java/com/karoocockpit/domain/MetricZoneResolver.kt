package com.karoocockpit.domain

/**
 * Resolves Hammerhead Karoo standard zone background colors for HR and Power (5- or 7-zone
 * profiles from UserProfile) and a configurable 3-color cadence guidance model.
 */
object MetricZoneResolver {

    data class ZoneVisualStyle(
        val bgColor: Int,
        val useDarkContent: Boolean,
    )

    // Hammerhead standard zone colors matching Dashboard & Karoo OS native data fields
    val ZONE_1_MINT = ZoneVisualStyle(0xFF7CF0B0.toInt(), useDarkContent = true)
    val ZONE_2_GREEN = ZoneVisualStyle(0xFF43B97F.toInt(), useDarkContent = true)
    val ZONE_3_YELLOW = ZoneVisualStyle(0xFFF6DF3F.toInt(), useDarkContent = true)
    val ZONE_4_CORAL = ZoneVisualStyle(0xFFEE8B62.toInt(), useDarkContent = true)
    val ZONE_5_ORANGE_RED = ZoneVisualStyle(0xFFEC542E.toInt(), useDarkContent = false)
    val ZONE_6_RED = ZoneVisualStyle(0xFFD62828.toInt(), useDarkContent = false)
    val ZONE_7_PURPLE = ZoneVisualStyle(0xFF9C1FB3.toInt(), useDarkContent = false)

    private val PALETTE_7_ZONES = listOf(
        ZONE_1_MINT,
        ZONE_2_GREEN,
        ZONE_3_YELLOW,
        ZONE_4_CORAL,
        ZONE_5_ORANGE_RED,
        ZONE_6_RED,
        ZONE_7_PURPLE,
    )

    private val PALETTE_5_ZONES = listOf(
        ZONE_1_MINT,
        ZONE_2_GREEN,
        ZONE_3_YELLOW,
        ZONE_4_CORAL,
        ZONE_6_RED,
    )

    /**
     * 7 equal-step speedometer palette progressing smoothly from Green to Red.
     */
    val SPEED_7_PALETTE = listOf(
        ZoneVisualStyle(0xFF22C55E.toInt(), useDarkContent = true),  // Emerald Green
        ZoneVisualStyle(0xFF7ED957.toInt(), useDarkContent = true),  // Fresh Lime
        ZoneVisualStyle(0xFFC8E635.toInt(), useDarkContent = true),  // Yellow-Green
        ZoneVisualStyle(0xFFF6DF3F.toInt(), useDarkContent = true),  // Yellow
        ZoneVisualStyle(0xFFF9A03F.toInt(), useDarkContent = true),  // Amber-Orange
        ZoneVisualStyle(0xFFF05A28.toInt(), useDarkContent = false), // Orange-Red
        ZoneVisualStyle(0xFFDC2626.toInt(), useDarkContent = false), // Crimson Red
    )

    fun resolveSpeedSegmentIndex(speedDisplay: Double, maxScale: Double): Int {
        val frac = (speedDisplay / maxScale.coerceAtLeast(1.0)).coerceIn(0.0, 0.9999)
        return (frac * SPEED_7_PALETTE.size).toInt().coerceIn(0, SPEED_7_PALETTE.lastIndex)
    }

    const val DEFAULT_CADENCE_GREEN_MIN = 80
    const val DEFAULT_CADENCE_GREEN_MAX = 95
    const val DEFAULT_CADENCE_AMBER_MARGIN = 10

    /**
     * Returns 1-based zone index in [1..zones.size], or null if [zones] is empty.
     */
    fun resolveZoneIndex(value: Int, zones: List<ZoneBound>): Int? {
        if (zones.isEmpty()) return null

        val exactIdx = zones.indexOfFirst { value in it.min..it.max }
        if (exactIdx >= 0) return exactIdx + 1

        if (value < zones.first().min) return 1
        if (value > zones.last().max) return zones.size

        val nextIdx = zones.indexOfFirst { value <= it.max }
        return if (nextIdx >= 0) nextIdx + 1 else zones.size
    }

    fun resolveHrOrPowerZoneStyle(
        value: Int?,
        isAvailable: Boolean,
        zones: List<ZoneBound>,
    ): ZoneVisualStyle? {
        if (!isAvailable || value == null || value <= 0 || zones.isEmpty()) return null
        val zoneIdx = resolveZoneIndex(value, zones) ?: return null
        val palette = if (zones.size <= 5) PALETTE_5_ZONES else PALETTE_7_ZONES
        return palette[(zoneIdx - 1).coerceIn(0, palette.lastIndex)]
    }

    /**
     * 3-color cadence guidance model:
     * - 0 rpm (coasting/stopped) or unavailable: null (neutral background)
     * - [greenMin..greenMax]: Green (optimal band)
     * - within [amberMargin] outside either edge: Yellow (moderately low/high)
     * - beyond [amberMargin] above 0: Red (very low/high)
     */
    fun resolveCadenceStyle(
        cadenceRpm: Int?,
        isAvailable: Boolean,
        greenMin: Int = DEFAULT_CADENCE_GREEN_MIN,
        greenMax: Int = DEFAULT_CADENCE_GREEN_MAX,
        amberMargin: Int = DEFAULT_CADENCE_AMBER_MARGIN,
    ): ZoneVisualStyle? {
        if (!isAvailable || cadenceRpm == null || cadenceRpm <= 0) return null
        val lowGreen = minOf(greenMin, greenMax)
        val highGreen = maxOf(greenMin, greenMax)
        val margin = amberMargin.coerceAtLeast(0)
        return when {
            cadenceRpm in lowGreen..highGreen -> ZONE_2_GREEN
            cadenceRpm in (lowGreen - margin) until lowGreen -> ZONE_3_YELLOW
            cadenceRpm in (highGreen + 1)..(highGreen + margin) -> ZONE_3_YELLOW
            else -> ZONE_6_RED
        }
    }

    /**
     * Climbing gradient color coding (matching Karoo OS climb grade bands):
     * - < 3.0%: neutral
     * - 3.0..5.9%: Green
     * - 6.0..8.9%: Yellow
     * - 9.0..11.9%: Orange-Red
     * - >= 12.0%: Red
     */
    fun resolveGradeStyle(gradePercent: Double?): ZoneVisualStyle? {
        if (gradePercent == null || !gradePercent.isFinite() || gradePercent < 3.0) return null
        return when {
            gradePercent < 6.0 -> ZONE_2_GREEN
            gradePercent < 9.0 -> ZONE_3_YELLOW
            gradePercent < 12.0 -> ZONE_5_ORANGE_RED
            else -> ZONE_6_RED
        }
    }

    fun resolveBatteryStyle(batteryPercent: Int?): ZoneVisualStyle? {
        if (batteryPercent == null) return null
        return when {
            batteryPercent <= 10 -> ZONE_6_RED
            batteryPercent <= 20 -> ZONE_3_YELLOW
            else -> null
        }
    }
}
