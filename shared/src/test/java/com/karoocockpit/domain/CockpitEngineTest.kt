package com.karoocockpit.domain

import com.karoocockpit.domain.TargetComplianceResolver.ComplianceSeverity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CockpitEngineTest {

    private val powerZones = listOf(
        ZoneBound(0, 132),
        ZoneBound(133, 180),
        ZoneBound(181, 216),
        ZoneBound(217, 252),
        ZoneBound(253, 288),
        ZoneBound(289, 360),
        ZoneBound(361, 9999),
    )

    private val hrZones = listOf(
        ZoneBound(0, 137),
        ZoneBound(138, 152),
        ZoneBound(153, 159),
        ZoneBound(160, 170),
        ZoneBound(171, 175),
        ZoneBound(176, 180),
        ZoneBound(181, 255),
    )

    private fun baseTelemetry() = RawTelemetryInput(
        rideState = RideRecordingState.RECORDING,
        isMetricUnits = true,
        ftpWatts = 240,
        powerZones = powerZones,
        heartRateZones = hrZones,
        power3sWatts = 208,
        isPowerAvailable = true,
        heartRateBpm = 142,
        isHeartRateAvailable = true,
        cadence3sRpm = 87,
        isCadenceAvailable = true,
        lapAvgPowerWatts = 196,
        isLapAvgPowerAvailable = true,
        lapNpWatts = 211,
        isLapNpAvailable = true,
        speedMps = 9.28,
        isSpeedAvailable = true,
        lapElapsedMs = 522_000L,
    )

    @Test
    fun `normal mode renders 6 fixed tiles and 7-zone dial`() {
        val snap = CockpitEngine.buildSnapshot(
            telemetry = baseTelemetry(),
            workout = RawWorkoutInput(workoutState = WorkoutPlayState.NONE),
            settings = CockpitSettings(),
            rampTracker = RampTracker(),
        )

        assertEquals(CockpitMode.NORMAL, snap.mode)
        assertEquals("208", snap.dialValueText)
        assertEquals("Z3 TEMPO", snap.statusPillText)
        assertNotNull(snap.needleAngleDeg)
        assertEquals(
            listOf("LAP AVG", "CAD 3S", "HR", "LAP NP", "SPEED", "LAP TIME"),
            snap.tiles.map { it.title },
        )
    }

    @Test
    fun `workout mode uses 1-based step index, pre-scaled targets, and step avg compliance`() {
        val snap = CockpitEngine.buildSnapshot(
            telemetry = baseTelemetry().copy(power3sWatts = 230),
            workout = RawWorkoutInput(
                workoutState = WorkoutPlayState.ACTIVE,
                currentStepZeroBased = 3,
                stepCount = 18,
                setRepeatCurrent = 1,
                setRepeatTotal = 4,
                stepRemainingMs = 597_000L,
                stepInitialDurationMs = 600_000L,
                workoutRemainingMs = 4_857_000L,
                difficultyMultiplier = 1.02,
                powerTarget = TypedTargetInput(targetValue = 230.52, minValue = 220.32, maxValue = 240.72),
                cadenceTarget = TypedTargetInput(targetValue = 90.0),
            ),
            settings = CockpitSettings(powerToleranceWatts = 10, cadenceToleranceRpm = 5),
            rampTracker = RampTracker(),
            stepAvgPowerWatts = 225,
        )

        assertEquals(CockpitMode.WORKOUT, snap.mode)
        assertEquals(4, snap.currentStepOneBased)
        assertEquals(18, snap.stepCount)
        assertEquals(1.02, snap.workoutDifficultyMultiplier, 0.001)
        assertEquals(TargetKind.STEADY_RANGE, snap.targetKind)
        assertEquals("220–241 W", snap.targetRangeText)
        assertEquals(ComplianceSeverity.IN_RANGE, snap.complianceSeverity)
        assertEquals("IN RANGE", snap.statusPillText)

        assertEquals(
            listOf("STEP AVG", "CAD 3S", "HR", "WKT REM", "LAP NP", "SPEED"),
            snap.tiles.map { it.title },
        )
        assertEquals("225", snap.tiles[0].valueText)
        assertEquals("IN RANGE", snap.tiles[0].subtitleText)
        assertEquals("85–95", snap.tiles[1].subtitleText)
    }

    @Test
    fun `ramp step detects ticking target value and keeps step avg tile neutral`() {
        val tracker = RampTracker()
        // First tick at 120 W
        CockpitEngine.buildSnapshot(
            telemetry = baseTelemetry().copy(power3sWatts = 122),
            workout = RawWorkoutInput(
                workoutState = WorkoutPlayState.ACTIVE,
                currentStepZeroBased = 0,
                stepCount = 18,
                powerTarget = TypedTargetInput(targetValue = 120.0, minValue = 120.0, maxValue = 228.0),
            ),
            settings = CockpitSettings(),
            rampTracker = tracker,
            stepAvgPowerWatts = 122,
        )
        // Later tick at 125.4 W while rider is at 140 W (above 125.4 + 10 = 135.4 W -> AMBER_HIGH)
        val snap = CockpitEngine.buildSnapshot(
            telemetry = baseTelemetry().copy(power3sWatts = 140),
            workout = RawWorkoutInput(
                workoutState = WorkoutPlayState.ACTIVE,
                currentStepZeroBased = 0,
                stepCount = 18,
                powerTarget = TypedTargetInput(targetValue = 125.4, minValue = 120.0, maxValue = 228.0),
            ),
            settings = CockpitSettings(powerToleranceWatts = 10),
            rampTracker = tracker,
            stepAvgPowerWatts = 132,
        )

        assertEquals(TargetKind.RAMP, snap.targetKind)
        assertEquals(ComplianceSeverity.AMBER_HIGH, snap.complianceSeverity)
        assertEquals("125 W · 120→228", snap.targetRangeText)
        assertNull(snap.tiles[0].bgColor)
        assertEquals("RAMP", snap.tiles[0].subtitleText)
    }

    @Test
    fun `recovery explicit band 1-96W treats 0W as in range and until lap as open step`() {
        val recSnap = CockpitEngine.buildSnapshot(
            telemetry = baseTelemetry().copy(power3sWatts = 0),
            workout = RawWorkoutInput(
                workoutState = WorkoutPlayState.ACTIVE,
                currentStepZeroBased = 1,
                stepCount = 18,
                stepRemainingMs = 300_000L,
                powerTarget = TypedTargetInput(targetValue = 97.92, minValue = 1.02, maxValue = 97.92),
            ),
            settings = CockpitSettings(),
            rampTracker = RampTracker(),
        )
        assertEquals(TargetKind.STEADY_RANGE, recSnap.targetKind)
        assertEquals(ComplianceSeverity.IN_RANGE, recSnap.complianceSeverity)

        val openSnap = CockpitEngine.buildSnapshot(
            telemetry = baseTelemetry().copy(power3sWatts = 74),
            workout = RawWorkoutInput(
                workoutState = WorkoutPlayState.ACTIVE,
                currentStepZeroBased = 2,
                stepCount = 18,
                stepRemainingMs = -1L,
                workoutRemainingMs = 4_918_000L,
                powerTarget = null,
            ),
            settings = CockpitSettings(),
            rampTracker = RampTracker(),
        )
        assertTrue(openSnap.isOpenStep)
        assertEquals(TargetKind.NONE, openSnap.targetKind)
        assertEquals("NO TARGET", openSnap.statusPillText)
    }

    @Test
    fun `hr workout swaps third tile from 3S POWER to SPEED when power sensor is absent`() {
        val hrWorkout = RawWorkoutInput(
            workoutState = WorkoutPlayState.ACTIVE,
            currentStepZeroBased = 3,
            stepCount = 9,
            stepRemainingMs = 348_000L,
            workoutRemainingMs = 2_400_000L,
            heartRateTarget = TypedTargetInput(targetValue = 148.0, minValue = 145.0, maxValue = 152.0),
        )

        val withPower = CockpitEngine.buildSnapshot(
            telemetry = baseTelemetry().copy(heartRateBpm = 147, power3sWatts = 189, isPowerAvailable = true),
            workout = hrWorkout,
            settings = CockpitSettings(),
            rampTracker = RampTracker(),
            stepAvgHrBpm = 144,
        )
        assertEquals(PrimaryMetricType.HEART_RATE, withPower.primaryMetric)
        assertEquals(
            listOf("INT HR", "CAD 3S", "PWR 3S", "WKT REM", "LAP NP", "SPEED"),
            withPower.tiles.map { it.title },
        )

        val withoutPower = CockpitEngine.buildSnapshot(
            telemetry = baseTelemetry().copy(
                heartRateBpm = 147,
                power3sWatts = null,
                isPowerAvailable = false,
                lapNpWatts = null,
                isLapNpAvailable = false,
            ),
            workout = hrWorkout,
            settings = CockpitSettings(),
            rampTracker = RampTracker(),
            stepAvgHrBpm = 144,
        )
        assertEquals(
            listOf("INT HR", "CAD 3S", "SPEED", "WKT REM", "LAP NP", "LAP TIME"),
            withoutPower.tiles.map { it.title },
        )
    }

    @Test
    fun `sensor dropout during power workout preserves power target and shows unavailable label`() {
        val snap = CockpitEngine.buildSnapshot(
            telemetry = baseTelemetry().copy(power3sWatts = null, isPowerAvailable = false),
            workout = RawWorkoutInput(
                workoutState = WorkoutPlayState.ACTIVE,
                currentStepZeroBased = 3,
                stepCount = 18,
                stepRemainingMs = 400_000L,
                powerTarget = TypedTargetInput(targetValue = 226.0, minValue = 216.0, maxValue = 236.0),
            ),
            settings = CockpitSettings(),
            rampTracker = RampTracker(),
        )

        assertEquals(PrimaryMetricType.POWER, snap.primaryMetric)
        assertEquals("—", snap.dialValueText)
        assertEquals("Power unavailable", snap.sensorUnavailableLabel)
        assertEquals("216–236 W", snap.targetRangeText)
        assertNull(snap.needleAngleDeg)
    }

    @Test
    fun `wkt rem formats hours as H_MM with small ss suffix and sub-hour as MM_SS`() {
        val longSnap = CockpitEngine.buildSnapshot(
            telemetry = baseTelemetry(),
            workout = RawWorkoutInput(
                workoutState = WorkoutPlayState.ACTIVE,
                currentStepZeroBased = 3,
                stepCount = 18,
                workoutRemainingMs = 4_857_000L, // 1:20:57
                powerTarget = TypedTargetInput(targetValue = 226.0, minValue = 216.0, maxValue = 236.0),
            ),
            settings = CockpitSettings(),
            rampTracker = RampTracker(),
        )
        val longWktRem = longSnap.tiles.first { it.title == "WKT REM" }
        assertEquals("1:20", longWktRem.valueText)
        assertEquals("57", longWktRem.valueSuffixText)

        val shortSnap = CockpitEngine.buildSnapshot(
            telemetry = baseTelemetry(),
            workout = RawWorkoutInput(
                workoutState = WorkoutPlayState.ACTIVE,
                currentStepZeroBased = 3,
                stepCount = 18,
                workoutRemainingMs = 2_412_000L, // 40:12
                powerTarget = TypedTargetInput(targetValue = 226.0, minValue = 216.0, maxValue = 236.0),
            ),
            settings = CockpitSettings(),
            rampTracker = RampTracker(),
        )
        val shortWktRem = shortSnap.tiles.first { it.title == "WKT REM" }
        assertEquals("40:12", shortWktRem.valueText)
        assertEquals("", shortWktRem.valueSuffixText)
    }

    @Test
    fun `coasting cadence renders 0 while disconnected cadence renders dash`() {
        val coasting = CockpitEngine.buildSnapshot(
            telemetry = baseTelemetry().copy(cadence3sRpm = 0, isCadenceAvailable = true),
            workout = RawWorkoutInput(workoutState = WorkoutPlayState.NONE),
            settings = CockpitSettings(),
            rampTracker = RampTracker(),
        )
        val coastingCad = coasting.tiles.first { it.title == "CAD 3S" }
        assertEquals("0", coastingCad.valueText)
        assertNull(coastingCad.bgColor)

        val disconnected = CockpitEngine.buildSnapshot(
            telemetry = baseTelemetry().copy(cadence3sRpm = null, isCadenceAvailable = false),
            workout = RawWorkoutInput(workoutState = WorkoutPlayState.NONE),
            settings = CockpitSettings(),
            rampTracker = RampTracker(),
        )
        val disconnectedCad = disconnected.tiles.first { it.title == "CAD 3S" }
        assertEquals("—", disconnectedCad.valueText)
    }

    @Test
    fun `workout lap np falls back to step avg until lap np is positive`() {
        val workout = RawWorkoutInput(
            workoutState = WorkoutPlayState.ACTIVE,
            currentStepZeroBased = 3,
            stepCount = 18,
            powerTarget = TypedTargetInput(targetValue = 226.0, minValue = 216.0, maxValue = 236.0),
        )

        val beforeNp = CockpitEngine.buildSnapshot(
            telemetry = baseTelemetry().copy(lapNpWatts = 0, isLapNpAvailable = true),
            workout = workout,
            settings = CockpitSettings(),
            rampTracker = RampTracker(),
            stepAvgPowerWatts = 224,
        )
        assertEquals("224", beforeNp.tiles.first { it.title == "LAP NP" }.valueText)

        val afterNp = CockpitEngine.buildSnapshot(
            telemetry = baseTelemetry().copy(lapNpWatts = 231, isLapNpAvailable = true),
            workout = workout,
            settings = CockpitSettings(),
            rampTracker = RampTracker(),
            stepAvgPowerWatts = 224,
        )
        assertEquals("231", afterNp.tiles.first { it.title == "LAP NP" }.valueText)
    }
}
