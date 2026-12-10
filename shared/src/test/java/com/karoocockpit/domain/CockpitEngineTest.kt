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

    @Test
    fun `normal mode tap swap preserves home slot positions across multiple swaps`() {
        val settings = CockpitSettings()
        // Default home order: [LAP_AVG_POWER, CADENCE, HEART_RATE, LAP_NP, SPEED, LAP_TIME]
        assertEquals(
            listOf(
                TileMetric.LAP_AVG_POWER,
                TileMetric.CADENCE,
                TileMetric.HEART_RATE,
                TileMetric.LAP_NP,
                TileMetric.SPEED,
                TileMetric.LAP_TIME,
            ),
            CockpitEngine.resolveNormalDisplaySlots(settings, NormalPrimaryMetric.POWER),
        )

        // 1. Tap CADENCE (slot 1) -> dial=CADENCE, slot 1 temporarily holds POWER
        val afterCadTap = CockpitEngine.resolveTapOnNormalSlot(settings, NormalPrimaryMetric.POWER, slotIndex = 1)
        assertEquals(NormalPrimaryMetric.CADENCE, afterCadTap)
        assertEquals(
            listOf(
                TileMetric.LAP_AVG_POWER,
                TileMetric.POWER,
                TileMetric.HEART_RATE,
                TileMetric.LAP_NP,
                TileMetric.SPEED,
                TileMetric.LAP_TIME,
            ),
            CockpitEngine.resolveNormalDisplaySlots(settings, NormalPrimaryMetric.CADENCE),
        )

        // 2. Tap SPEED (slot 4) -> CADENCE returns to slot 1, POWER occupies slot 4
        val afterSpeedTap = CockpitEngine.resolveTapOnNormalSlot(settings, NormalPrimaryMetric.CADENCE, slotIndex = 4)
        assertEquals(NormalPrimaryMetric.SPEED, afterSpeedTap)
        assertEquals(
            listOf(
                TileMetric.LAP_AVG_POWER,
                TileMetric.CADENCE,
                TileMetric.HEART_RATE,
                TileMetric.LAP_NP,
                TileMetric.POWER,
                TileMetric.LAP_TIME,
            ),
            CockpitEngine.resolveNormalDisplaySlots(settings, NormalPrimaryMetric.SPEED),
        )

        // 3. Tap POWER (currently in slot 4) -> POWER returns to dial, SPEED returns to slot 4
        val afterPowerTap = CockpitEngine.resolveTapOnNormalSlot(settings, NormalPrimaryMetric.SPEED, slotIndex = 4)
        assertEquals(NormalPrimaryMetric.POWER, afterPowerTap)
        assertEquals(
            CockpitSettings.DEFAULT_NORMAL_TILE_ORDER,
            CockpitEngine.resolveNormalDisplaySlots(settings, NormalPrimaryMetric.POWER),
        )

        // Non-swappable tile (slot 0 = LAP AVG) returns null
        assertNull(CockpitEngine.resolveTapOnNormalSlot(settings, NormalPrimaryMetric.POWER, slotIndex = 0))
    }

    @Test
    fun `changing default primary swaps old primary into new primary slot without drifting other tiles`() {
        val initial = CockpitSettings()
        val updated = CockpitSettings.withDefaultNormalPrimary(initial, NormalPrimaryMetric.SPEED)
        assertEquals(NormalPrimaryMetric.SPEED, updated.defaultNormalPrimary)
        assertEquals(
            listOf(
                TileMetric.LAP_AVG_POWER,
                TileMetric.CADENCE,
                TileMetric.HEART_RATE,
                TileMetric.LAP_NP,
                TileMetric.POWER,
                TileMetric.LAP_TIME,
            ),
            updated.normalTileOrder,
        )
    }

    @Test
    fun `normal mode renders cadence speed and hr dials properly and workout mode ignores normal primary`() {
        val cadenceSnap = CockpitEngine.buildSnapshot(
            telemetry = baseTelemetry(),
            workout = RawWorkoutInput(workoutState = WorkoutPlayState.NONE),
            settings = CockpitSettings(),
            rampTracker = RampTracker(),
            activeNormalPrimary = NormalPrimaryMetric.CADENCE,
        )
        assertEquals(NormalPrimaryMetric.CADENCE, cadenceSnap.normalPrimaryMetric)
        assertEquals("3S CADENCE", cadenceSnap.dialLabel)
        assertEquals("87", cadenceSnap.dialValueText)
        assertEquals("rpm", cadenceSnap.dialUnitText)
        assertEquals("OPTIMAL 80-95", cadenceSnap.statusPillText)
        assertEquals("PWR 3S", cadenceSnap.tiles[1].title)

        val speedSnap = CockpitEngine.buildSnapshot(
            telemetry = baseTelemetry(),
            workout = RawWorkoutInput(workoutState = WorkoutPlayState.NONE),
            settings = CockpitSettings(),
            rampTracker = RampTracker(),
            activeNormalPrimary = NormalPrimaryMetric.SPEED,
        )
        assertEquals(NormalPrimaryMetric.SPEED, speedSnap.normalPrimaryMetric)
        assertEquals("SPEED", speedSnap.dialLabel)
        assertEquals("33.4", speedSnap.dialValueText)
        assertEquals("km/h", speedSnap.dialUnitText)
        assertEquals("TEMPO", speedSnap.statusPillText)
        assertEquals("PWR 3S", speedSnap.tiles[4].title)

        val hrSnap = CockpitEngine.buildSnapshot(
            telemetry = baseTelemetry(),
            workout = RawWorkoutInput(workoutState = WorkoutPlayState.NONE),
            settings = CockpitSettings(),
            rampTracker = RampTracker(),
            activeNormalPrimary = NormalPrimaryMetric.HEART_RATE,
        )
        assertEquals(NormalPrimaryMetric.HEART_RATE, hrSnap.normalPrimaryMetric)
        assertEquals("HEART RATE", hrSnap.dialLabel)
        assertEquals("142", hrSnap.dialValueText)
        assertEquals("bpm", hrSnap.dialUnitText)
        assertEquals("PWR 3S", hrSnap.tiles[2].title)

        // Workout mode must always ignore activeNormalPrimary and show workout target metric
        val workoutSnap = CockpitEngine.buildSnapshot(
            telemetry = baseTelemetry(),
            workout = RawWorkoutInput(
                workoutState = WorkoutPlayState.ACTIVE,
                currentStepZeroBased = 2,
                stepCount = 10,
                powerTarget = TypedTargetInput(targetValue = 220.0, minValue = 210.0, maxValue = 230.0),
            ),
            settings = CockpitSettings(defaultNormalPrimary = NormalPrimaryMetric.SPEED),
            rampTracker = RampTracker(),
            activeNormalPrimary = NormalPrimaryMetric.CADENCE,
        )
        assertEquals(CockpitMode.WORKOUT, workoutSnap.mode)
        assertEquals(PrimaryMetricType.POWER, workoutSnap.primaryMetric)
        assertEquals("3S POWER", workoutSnap.dialLabel)
    }

    @Test
    fun `tap to focus disabled returns null for swappable tiles`() {
        val disabled = CockpitSettings(tapToFocusEnabled = false)
        assertNull(CockpitEngine.resolveTapOnNormalSlot(disabled, NormalPrimaryMetric.POWER, slotIndex = 1))
    }

    @Test
    fun `power, cadence, and speed smoothing update dials and tiles independently of workout smoothing`() {
        val telemetry = baseTelemetry().copy(
            power1sWatts = 245,
            isPower1sAvailable = true,
            power5sWatts = 215,
            isPower5sAvailable = true,
            power10sWatts = 205,
            isPower10sAvailable = true,
            power30sWatts = 195,
            isPower30sAvailable = true,
            power20mWatts = 190,
            isPower20mAvailable = true,
            power1hrWatts = 182,
            isPower1hrAvailable = true,
            cadence1sRpm = 92,
            isCadence1sAvailable = true,
            cadence5sRpm = 89,
            isCadence5sAvailable = true,
            speed10sMps = 8.5,
            isSpeed10sAvailable = true,
        )
        val settings = CockpitSettings(
            powerSmoothing = PowerSmoothing.M20,
            workoutPowerSmoothing = PowerSmoothing.S0,
            cadenceSmoothing = ShortSmoothing.S5,
            speedSmoothing = ShortSmoothing.S10,
        )
        val normalSnap = CockpitEngine.buildSnapshot(
            telemetry = telemetry,
            workout = RawWorkoutInput(workoutState = WorkoutPlayState.NONE),
            settings = settings,
            rampTracker = RampTracker(),
        )
        assertEquals("20M POWER", normalSnap.dialLabel)
        assertEquals("190", normalSnap.dialValueText)
        assertEquals("CAD 5S", normalSnap.tiles[1].title)
        assertEquals("89", normalSnap.tiles[1].valueText)
        assertEquals("SPD 10S", normalSnap.tiles[4].title)

        // Swapping HR to dial puts PWR 20M into HR's slot
        val swappedSnap = CockpitEngine.buildSnapshot(
            telemetry = telemetry,
            workout = RawWorkoutInput(workoutState = WorkoutPlayState.NONE),
            settings = settings,
            rampTracker = RampTracker(),
            activeNormalPrimary = NormalPrimaryMetric.HEART_RATE,
        )
        assertEquals("PWR 20M", swappedSnap.tiles[2].title)
        assertEquals("190", swappedSnap.tiles[2].valueText)

        // Workout dial uses workoutPowerSmoothing (S0 -> POWER) independently of free-ride 20m smoothing
        val workoutSnap = CockpitEngine.buildSnapshot(
            telemetry = telemetry,
            workout = RawWorkoutInput(
                workoutState = WorkoutPlayState.ACTIVE,
                currentStepZeroBased = 1,
                stepCount = 6,
                powerTarget = TypedTargetInput(targetValue = 215.0, minValue = 205.0, maxValue = 225.0),
            ),
            settings = settings,
            rampTracker = RampTracker(),
        )
        assertEquals("POWER", workoutSnap.dialLabel)
        assertEquals("245", workoutSnap.dialValueText)
    }

    @Test
    fun `custom normal preset without lap fields renders distance, ride time, grade, and wkg`() {
        val telemetry = baseTelemetry().copy(
            avgPowerWatts = 192,
            isAvgPowerAvailable = true,
            distanceMeters = 42_600.0,
            rideTimeMs = 4_875_000L, // 1:21:15
            gradePercent = 7.2,
            powerToWeightWkg = 3.15,
            elevationGainMeters = 850.0,
            vamMetersPerHour = 920.0,
        )

        val freeRideSettings = CockpitSettings.withPreset(CockpitSettings(), CockpitPreset.FREE_RIDE)
        val freeSnap = CockpitEngine.buildSnapshot(
            telemetry = telemetry,
            workout = RawWorkoutInput(workoutState = WorkoutPlayState.NONE),
            settings = freeRideSettings,
            rampTracker = RampTracker(),
        )
        assertEquals(
            listOf("AVG PWR", "CAD 3S", "HR", "DIST", "SPEED", "TIME"),
            freeSnap.tiles.map { it.title },
        )
        assertEquals("192", freeSnap.tiles[0].valueText)
        assertEquals("42.6", freeSnap.tiles[3].valueText)
        assertEquals("1:21", freeSnap.tiles[5].valueText)
        assertEquals("15", freeSnap.tiles[5].valueSuffixText)

        val climbSettings = CockpitSettings.withPreset(CockpitSettings(), CockpitPreset.CLIMBING)
        val climbSnap = CockpitEngine.buildSnapshot(
            telemetry = telemetry,
            workout = RawWorkoutInput(workoutState = WorkoutPlayState.NONE),
            settings = climbSettings,
            rampTracker = RampTracker(),
        )
        assertEquals(
            listOf("W/KG", "GRADE", "HR", "VAM", "ASCENT", "CAD 3S"),
            climbSnap.tiles.map { it.title },
        )
        assertEquals("3.15", climbSnap.tiles[0].valueText)
        assertEquals("7.2%", climbSnap.tiles[1].valueText)
        assertNotNull(climbSnap.tiles[1].bgColor) // >= 6% colored grade
        assertEquals("920", climbSnap.tiles[3].valueText)
        assertEquals("850", climbSnap.tiles[4].valueText)
    }

    @Test
    fun `custom workout tile order renders chosen workout and telemetry metrics`() {
        val customWorkoutTiles = listOf(
            TileMetric.WORKOUT_STEP_AVG,
            TileMetric.POWER_30S,
            TileMetric.HEART_RATE,
            TileMetric.WORKOUT_REMAINING,
            TileMetric.TSS,
            TileMetric.CLOCK_TIME,
        )
        val telemetry = baseTelemetry().copy(
            power30sWatts = 222,
            isPower30sAvailable = true,
            tss = 54.4,
            clockTimeText = "10:15",
        )
        val snap = CockpitEngine.buildSnapshot(
            telemetry = telemetry,
            workout = RawWorkoutInput(
                workoutState = WorkoutPlayState.ACTIVE,
                currentStepZeroBased = 2,
                stepCount = 10,
                workoutRemainingMs = 1_800_000L,
                powerTarget = TypedTargetInput(targetValue = 225.0, minValue = 215.0, maxValue = 235.0),
            ),
            settings = CockpitSettings(workoutTileOrder = customWorkoutTiles),
            rampTracker = RampTracker(),
            stepAvgPowerWatts = 224,
        )
        assertEquals(
            listOf("STEP AVG", "PWR 30S", "HR", "WKT REM", "TSS", "CLOCK"),
            snap.tiles.map { it.title },
        )
        assertEquals("224", snap.tiles[0].valueText)
        assertEquals("222", snap.tiles[1].valueText)
        assertEquals("54", snap.tiles[4].valueText)
        assertEquals("10:15", snap.tiles[5].valueText)
    }

    @Test
    fun `normal home slot resolver filters out workout-only metrics and duplicates`() {
        val resolved = CockpitSettings.resolveNormalHomeSlots(
            defaultPrimary = NormalPrimaryMetric.POWER,
            configuredOrder = listOf(
                TileMetric.WORKOUT_STEP_AVG,
                TileMetric.POWER,
                TileMetric.DISTANCE,
                TileMetric.DISTANCE,
                TileMetric.GRADE,
            ),
        )
        assertEquals(6, resolved.size)
        assertTrue(resolved.none { it.workoutOnly })
        assertTrue(TileMetric.POWER !in resolved)
        assertEquals(TileMetric.DISTANCE, resolved[0])
        assertEquals(TileMetric.GRADE, resolved[1])
        assertEquals(6, resolved.toSet().size)
    }
}
