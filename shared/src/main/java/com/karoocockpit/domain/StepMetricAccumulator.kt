package com.karoocockpit.domain

import kotlin.math.roundToInt

/**
 * Computes a time-weighted average metric (power in W or HR in bpm) for the active
 * workout step, freezing when paused or when the sensor drops out, and resetting on step changes.
 */
class StepMetricAccumulator {

    private var currentStepKey: String? = null
    private var weightedValueSeconds: Double = 0.0
    private var accumulatedSeconds: Double = 0.0
    private var lastSampleTimestampMs: Long = -1L
    private var lastAverage: Int? = null

    val currentAverage: Int?
        @Synchronized get() = lastAverage

    /**
     * Updates the tracked step key. Resets accumulated values if the step changed or [forceReset] is true.
     * @return true if a reset occurred.
     */
    @Synchronized
    fun updateStep(stepKey: String?, forceReset: Boolean = false): Boolean {
        if (!forceReset && stepKey == currentStepKey) return false
        currentStepKey = stepKey
        resetAccumulatedValues()
        return true
    }

    /**
     * Records a sample for the active step. Freezes without integrating time when [!isActive]
     * or when the sensor is unavailable.
     */
    @Synchronized
    fun onSample(
        value: Double?,
        isAvailable: Boolean,
        isActive: Boolean,
        nowMs: Long,
    ): Int? {
        if (!isActive || !isAvailable || value == null || !value.isFinite()) {
            lastSampleTimestampMs = -1L
            return lastAverage
        }

        val clamped = value.coerceAtLeast(0.0)
        if (accumulatedSeconds <= 0.0) {
            weightedValueSeconds = clamped
            accumulatedSeconds = 1.0
            lastSampleTimestampMs = nowMs
            lastAverage = clamped.roundToInt()
            return lastAverage
        }

        if (lastSampleTimestampMs < 0L) {
            // Resuming after pause or brief sensor dropout: add 1s weight without integrating pause gap
            weightedValueSeconds += clamped
            accumulatedSeconds += 1.0
            lastSampleTimestampMs = nowMs
            lastAverage = (weightedValueSeconds / accumulatedSeconds).roundToInt()
            return lastAverage
        }

        if (nowMs <= lastSampleTimestampMs) {
            return lastAverage
        }

        val dtSec = ((nowMs - lastSampleTimestampMs) / 1000.0).coerceIn(0.1, 10.0)
        weightedValueSeconds += clamped * dtSec
        accumulatedSeconds += dtSec
        lastSampleTimestampMs = nowMs
        lastAverage = (weightedValueSeconds / accumulatedSeconds).roundToInt()
        return lastAverage
    }

    @Synchronized
    fun reset() {
        currentStepKey = null
        resetAccumulatedValues()
    }

    private fun resetAccumulatedValues() {
        weightedValueSeconds = 0.0
        accumulatedSeconds = 0.0
        lastSampleTimestampMs = -1L
        lastAverage = null
    }
}
