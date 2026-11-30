package com.karoocockpit.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MetricZoneResolverTest {

    private val sevenZones = listOf(
        ZoneBound(0, 137),
        ZoneBound(138, 187),
        ZoneBound(188, 225),
        ZoneBound(226, 262),
        ZoneBound(263, 300),
        ZoneBound(301, 375),
        ZoneBound(376, 999),
    )

    private val fiveZones = listOf(
        ZoneBound(0, 120),
        ZoneBound(121, 145),
        ZoneBound(146, 165),
        ZoneBound(166, 180),
        ZoneBound(181, 210),
    )

    @Test
    fun `7-zone power style resolves boundaries and clamps above max`() {
        assertEquals(1, MetricZoneResolver.resolveZoneIndex(90, sevenZones))
        assertEquals(
            MetricZoneResolver.ZONE_3_YELLOW,
            MetricZoneResolver.resolveHrOrPowerZoneStyle(208, isAvailable = true, sevenZones),
        )
        assertEquals(
            MetricZoneResolver.ZONE_7_PURPLE,
            MetricZoneResolver.resolveHrOrPowerZoneStyle(1200, isAvailable = true, sevenZones),
        )
    }

    @Test
    fun `5-zone hr style maps zone 5 to red and returns null when unavailable`() {
        assertEquals(
            MetricZoneResolver.ZONE_6_RED,
            MetricZoneResolver.resolveHrOrPowerZoneStyle(190, isAvailable = true, fiveZones),
        )
        assertNull(MetricZoneResolver.resolveHrOrPowerZoneStyle(150, isAvailable = false, fiveZones))
        assertNull(MetricZoneResolver.resolveHrOrPowerZoneStyle(0, isAvailable = true, fiveZones))
    }

    @Test
    fun `cadence style handles zero, default band, and custom band`() {
        assertNull(MetricZoneResolver.resolveCadenceStyle(0, isAvailable = true))
        assertNull(MetricZoneResolver.resolveCadenceStyle(88, isAvailable = false))
        assertEquals(
            MetricZoneResolver.ZONE_2_GREEN,
            MetricZoneResolver.resolveCadenceStyle(87, isAvailable = true),
        )
        assertEquals(
            MetricZoneResolver.ZONE_3_YELLOW,
            MetricZoneResolver.resolveCadenceStyle(75, isAvailable = true),
        )
        assertEquals(
            MetricZoneResolver.ZONE_3_YELLOW,
            MetricZoneResolver.resolveCadenceStyle(100, isAvailable = true),
        )
        assertEquals(
            MetricZoneResolver.ZONE_6_RED,
            MetricZoneResolver.resolveCadenceStyle(65, isAvailable = true),
        )
        assertEquals(
            MetricZoneResolver.ZONE_2_GREEN,
            MetricZoneResolver.resolveCadenceStyle(
                cadenceRpm = 92,
                isAvailable = true,
                greenMin = 90,
                greenMax = 100,
                amberMargin = 5,
            ),
        )
    }
}
