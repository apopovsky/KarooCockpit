package com.karoocockpit.domain

import com.karoocockpit.domain.TargetComplianceResolver.ComplianceSeverity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TargetComplianceResolverTest {

    @Test
    fun `single power target 165W with 10W tolerance matches spec`() {
        val band = TargetComplianceResolver.buildTargetBand(
            singleTarget = 165.0,
            explicitMin = null,
            explicitMax = null,
            tolerance = 10.0,
            isPower = true,
        )
        assertNotNull(band)
        assertEquals(155.0, band!!.min, 0.001)
        assertEquals(175.0, band.max, 0.001)

        assertEquals(ComplianceSeverity.IN_RANGE, TargetComplianceResolver.evaluate(155.0, true, band))
        assertEquals(ComplianceSeverity.IN_RANGE, TargetComplianceResolver.evaluate(175.0, true, band))
        assertEquals(ComplianceSeverity.AMBER_LOW, TargetComplianceResolver.evaluate(145.0, true, band))
        assertEquals(ComplianceSeverity.AMBER_LOW, TargetComplianceResolver.evaluate(154.0, true, band))
        assertEquals(ComplianceSeverity.RED_LOW, TargetComplianceResolver.evaluate(144.0, true, band))
        assertEquals(ComplianceSeverity.AMBER_HIGH, TargetComplianceResolver.evaluate(176.0, true, band))
        assertEquals(ComplianceSeverity.AMBER_HIGH, TargetComplianceResolver.evaluate(185.0, true, band))
        assertEquals(ComplianceSeverity.RED_HIGH, TargetComplianceResolver.evaluate(186.0, true, band))
    }

    @Test
    fun `explicit recovery band 1-96W ignores 0W low bound and uses 10W amber above max`() {
        val band = TargetComplianceResolver.buildTargetBand(
            singleTarget = 48.0,
            explicitMin = 1.0,
            explicitMax = 96.0,
            tolerance = 10.0,
            isPower = true,
        )
        assertNotNull(band)
        assertEquals(ComplianceSeverity.IN_RANGE, TargetComplianceResolver.evaluate(0.0, true, band))
        assertEquals(ComplianceSeverity.IN_RANGE, TargetComplianceResolver.evaluate(96.0, true, band))
        assertEquals(ComplianceSeverity.AMBER_HIGH, TargetComplianceResolver.evaluate(97.0, true, band))
        assertEquals(ComplianceSeverity.AMBER_HIGH, TargetComplianceResolver.evaluate(106.0, true, band))
        assertEquals(ComplianceSeverity.RED_HIGH, TargetComplianceResolver.evaluate(107.0, true, band))
    }

    @Test
    fun `heart rate target uses 5 bpm tolerance and unavailable sensor stays neutral`() {
        val band = TargetComplianceResolver.buildTargetBand(
            singleTarget = 150.0,
            explicitMin = null,
            explicitMax = null,
            tolerance = 5.0,
            isPower = false,
        )
        assertEquals(ComplianceSeverity.IN_RANGE, TargetComplianceResolver.evaluate(145.0, true, band))
        assertEquals(ComplianceSeverity.AMBER_LOW, TargetComplianceResolver.evaluate(140.0, true, band))
        assertEquals(ComplianceSeverity.RED_LOW, TargetComplianceResolver.evaluate(139.0, true, band))
        assertEquals(ComplianceSeverity.NEUTRAL, TargetComplianceResolver.evaluate(150.0, false, band))
        assertNull(
            TargetComplianceResolver.buildTargetBand(
                singleTarget = 0.0,
                explicitMin = null,
                explicitMax = null,
                tolerance = 10.0,
                isPower = true,
            ),
        )
    }
}
