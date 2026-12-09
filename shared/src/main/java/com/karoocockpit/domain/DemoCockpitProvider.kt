package com.karoocockpit.domain

object DemoCockpitProvider {

    enum class DemoScenario(val label: String) {
        NORMAL_RIDE("Normal"),
        POWER_WORKOUT("Power"),
        HR_WORKOUT("HR"),
        RAMP_WORKOUT("Ramp"),
        UNTIL_LAP("Until LAP"),
    }

    private val demoPowerZones = listOf(
        ZoneBound(0, 132),
        ZoneBound(133, 180),
        ZoneBound(181, 216),
        ZoneBound(217, 252),
        ZoneBound(253, 288),
        ZoneBound(289, 360),
        ZoneBound(361, 9999),
    )

    private val demoHrZones = listOf(
        ZoneBound(0, 137),
        ZoneBound(138, 152),
        ZoneBound(153, 159),
        ZoneBound(160, 170),
        ZoneBound(171, 175),
        ZoneBound(176, 180),
        ZoneBound(181, 255),
    )

    fun buildSnapshot(
        scenario: DemoScenario,
        settings: CockpitSettings = CockpitSettings(),
        isSystemNightMode: Boolean = false,
        activeNormalPrimary: NormalPrimaryMetric? = null,
        swapTransition: SwapTransitionEffect? = null,
    ): CockpitSnapshot {
        val baseTelemetry = RawTelemetryInput(
            rideState = RideRecordingState.RECORDING,
            isMetricUnits = true,
            isSystemNightMode = isSystemNightMode,
            ftpWatts = 240,
            powerZones = demoPowerZones,
            heartRateZones = demoHrZones,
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
            speedMps = 9.28, // 33.4 km/h
            isSpeedAvailable = true,
            lapElapsedMs = 522_000L, // 08:42
        )

        val tracker = RampTracker()
        return when (scenario) {
            DemoScenario.NORMAL_RIDE -> CockpitEngine.buildSnapshot(
                telemetry = baseTelemetry,
                workout = RawWorkoutInput(workoutState = WorkoutPlayState.NONE),
                settings = settings,
                rampTracker = tracker,
                activeNormalPrimary = activeNormalPrimary,
                swapTransition = swapTransition,
            )

            DemoScenario.POWER_WORKOUT -> CockpitEngine.buildSnapshot(
                telemetry = baseTelemetry.copy(
                    power3sWatts = 229,
                    heartRateBpm = 161,
                    cadence3sRpm = 91,
                    lapNpWatts = 226,
                ),
                workout = RawWorkoutInput(
                    workoutState = WorkoutPlayState.ACTIVE,
                    currentStepZeroBased = 3,
                    stepCount = 18,
                    setRepeatCurrent = 1,
                    setRepeatTotal = 4,
                    stepRemainingMs = 348_000L,
                    stepInitialDurationMs = 600_000L,
                    workoutRemainingMs = 4_857_000L,
                    difficultyMultiplier = 1.0,
                    powerTarget = TypedTargetInput(targetValue = 226.0, minValue = 216.0, maxValue = 236.0),
                ),
                settings = settings,
                rampTracker = tracker,
                stepAvgPowerWatts = 224,
            )

            DemoScenario.HR_WORKOUT -> CockpitEngine.buildSnapshot(
                telemetry = baseTelemetry.copy(
                    power3sWatts = 189,
                    heartRateBpm = 147,
                    cadence3sRpm = 90,
                    speedMps = 8.72, // 31.4 km/h
                ),
                workout = RawWorkoutInput(
                    workoutState = WorkoutPlayState.ACTIVE,
                    currentStepZeroBased = 3,
                    stepCount = 9,
                    stepRemainingMs = 348_000L,
                    stepInitialDurationMs = 600_000L,
                    workoutRemainingMs = 2_400_000L,
                    heartRateTarget = TypedTargetInput(targetValue = 148.0, minValue = 145.0, maxValue = 152.0),
                ),
                settings = settings,
                rampTracker = tracker,
                stepAvgHrBpm = 144,
            )

            DemoScenario.RAMP_WORKOUT -> {
                val rampTarget = TypedTargetInput(targetValue = 186.0, minValue = 120.0, maxValue = 228.0)
                tracker.evaluate("step-0", PrimaryMetricType.POWER, TypedTargetInput(120.0, 120.0, 228.0))
                CockpitEngine.buildSnapshot(
                    telemetry = baseTelemetry.copy(power3sWatts = 188, heartRateBpm = 136, cadence3sRpm = 89),
                    workout = RawWorkoutInput(
                        workoutState = WorkoutPlayState.ACTIVE,
                        currentStepZeroBased = 0,
                        stepCount = 18,
                        stepRemainingMs = 240_000L,
                        stepInitialDurationMs = 540_000L,
                        workoutRemainingMs = 5_460_000L,
                        powerTarget = rampTarget,
                    ),
                    settings = settings,
                    rampTracker = tracker,
                    stepAvgPowerWatts = 152,
                )
            }

            DemoScenario.UNTIL_LAP -> CockpitEngine.buildSnapshot(
                telemetry = baseTelemetry.copy(power3sWatts = 74, heartRateBpm = 128, cadence3sRpm = 84),
                workout = RawWorkoutInput(
                    workoutState = WorkoutPlayState.ACTIVE,
                    currentStepZeroBased = 2,
                    stepCount = 18,
                    stepRemainingMs = -1L,
                    stepInitialDurationMs = null,
                    workoutRemainingMs = 4_918_000L,
                    powerTarget = null,
                ),
                settings = settings,
                rampTracker = tracker,
                stepAvgPowerWatts = 81,
            )
        }
    }
}
