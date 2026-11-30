package com.karoocockpit.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StepMetricAccumulatorTest {

    @Test
    fun `accumulates time-weighted average and freezes across pause without integrating gap`() {
        val acc = StepMetricAccumulator()
        assertTrue(acc.updateStep("step-0"))
        assertFalse(acc.updateStep("step-0"))

        assertEquals(200, acc.onSample(200.0, isAvailable = true, isActive = true, nowMs = 1_000L))
        // 3s later at 240 W -> (200*1 + 240*3) / 4 = 230
        assertEquals(230, acc.onSample(240.0, isAvailable = true, isActive = true, nowMs = 4_000L))

        // Pause for 60s -> frozen at 230
        assertEquals(230, acc.onSample(0.0, isAvailable = true, isActive = false, nowMs = 10_000L))
        assertEquals(230, acc.onSample(null, isAvailable = false, isActive = true, nowMs = 64_000L))

        // Resume at 230 W -> adds 1s weight cleanly -> stays 230
        assertEquals(230, acc.onSample(230.0, isAvailable = true, isActive = true, nowMs = 65_000L))

        // Step change resets average
        assertTrue(acc.updateStep("step-1"))
        assertNull(acc.currentAverage)
    }

    @Test
    fun `forceReset clears accumulated average even when step key stays identical`() {
        val acc = StepMetricAccumulator()
        acc.updateStep("step-3")
        acc.onSample(250.0, isAvailable = true, isActive = true, nowMs = 1_000L)
        assertEquals(250, acc.currentAverage)

        assertTrue(acc.updateStep("step-3", forceReset = true))
        assertNull(acc.currentAverage)
    }
}
