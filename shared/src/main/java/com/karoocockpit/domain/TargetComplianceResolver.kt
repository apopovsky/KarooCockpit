package com.karoocockpit.domain

import kotlin.math.max

/**
 * Evaluates live or step-average workout outputs against prescribed target bands.
 */
object TargetComplianceResolver {

    enum class ComplianceSeverity {
        NEUTRAL,
        IN_RANGE,
        AMBER_LOW,
        AMBER_HIGH,
        RED_LOW,
        RED_HIGH,
    }

    data class TargetBand(
        val min: Double,
        val max: Double,
        val tolerance: Double,
        val ignoreLowBound: Boolean = false,
    )

    /**
     * Builds a [TargetBand] preferring an explicit [explicitMin..explicitMax] range when valid.
     * Falls back to [singleTarget ± tolerance] when only a point target is available.
     *
     * Amber bands always extend by 1x [tolerance] outside each bound, regardless of explicit range width.
     * For power recovery bands whose lower bound is <= 5 W (e.g. 1-96 W), 0 W is not penalized as LOW.
     */
    fun buildTargetBand(
        singleTarget: Double?,
        explicitMin: Double?,
        explicitMax: Double?,
        tolerance: Double,
        isPower: Boolean,
    ): TargetBand? {
        val safeTolerance = max(0.0, tolerance)
        if (
            explicitMin != null &&
            explicitMax != null &&
            explicitMin.isFinite() &&
            explicitMax.isFinite() &&
            explicitMax >= explicitMin &&
            explicitMax > 0.0
        ) {
            return TargetBand(
                min = explicitMin,
                max = explicitMax,
                tolerance = safeTolerance,
                ignoreLowBound = isPower && explicitMin <= 5.0,
            )
        }

        if (singleTarget != null && singleTarget.isFinite() && singleTarget > 0.0) {
            return TargetBand(
                min = max(0.0, singleTarget - safeTolerance),
                max = singleTarget + safeTolerance,
                tolerance = safeTolerance,
                ignoreLowBound = false,
            )
        }

        return null
    }

    fun evaluate(
        value: Double?,
        isAvailable: Boolean,
        band: TargetBand?,
    ): ComplianceSeverity {
        if (!isAvailable || value == null || !value.isFinite() || band == null) {
            return ComplianceSeverity.NEUTRAL
        }
        return when {
            value < band.min -> {
                if (band.ignoreLowBound) {
                    ComplianceSeverity.IN_RANGE
                } else if (value >= band.min - band.tolerance) {
                    ComplianceSeverity.AMBER_LOW
                } else {
                    ComplianceSeverity.RED_LOW
                }
            }
            value > band.max -> {
                if (value <= band.max + band.tolerance) {
                    ComplianceSeverity.AMBER_HIGH
                } else {
                    ComplianceSeverity.RED_HIGH
                }
            }
            else -> ComplianceSeverity.IN_RANGE
        }
    }
}
