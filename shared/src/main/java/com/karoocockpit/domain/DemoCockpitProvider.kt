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
            isMetricElevation = true,
            isMetricTemperature = true,
            isSystemNightMode = isSystemNightMode,
            ftpWatts = 240,
            riderWeightKg = 72.0,
            maxHrBpm = 188,
            powerZones = demoPowerZones,
            heartRateZones = demoHrZones,
            power1sWatts = 214,
            isPower1sAvailable = true,
            power3sWatts = 208,
            isPowerAvailable = true,
            power5sWatts = 205,
            isPower5sAvailable = true,
            power10sWatts = 202,
            isPower10sAvailable = true,
            power30sWatts = 198,
            isPower30sAvailable = true,
            power20mWatts = 192,
            isPower20mAvailable = true,
            power1hrWatts = 185,
            isPower1hrAvailable = true,
            avgPowerWatts = 189,
            isAvgPowerAvailable = true,
            normalizedPowerWatts = 204,
            isNormalizedPowerAvailable = true,
            powerToWeightWkg = 2.89,
            percentFtp = 87.0,
            intensityFactor = 0.85,
            tss = 68.0,
            energyKj = 945.0,
            heartRateBpm = 142,
            isHeartRateAvailable = true,
            avgHrBpm = 138,
            isAvgHrAvailable = true,
            lapAvgHrBpm = 146,
            isLapAvgHrAvailable = true,
            percentMaxHr = 76.0,
            cadence1sRpm = 88,
            isCadence1sAvailable = true,
            cadence3sRpm = 87,
            isCadenceAvailable = true,
            cadence5sRpm = 87,
            isCadence5sAvailable = true,
            cadence10sRpm = 86,
            isCadence10sAvailable = true,
            avgCadenceRpm = 86,
            isAvgCadenceAvailable = true,
            lapAvgPowerWatts = 196,
            isLapAvgPowerAvailable = true,
            lapNpWatts = 211,
            isLapNpAvailable = true,
            speedMps = 9.28, // 33.4 km/h
            isSpeedAvailable = true,
            speed3sMps = 9.25, // 33.3 km/h
            isSpeed3sAvailable = true,
            speed5sMps = 9.22, // 33.2 km/h
            isSpeed5sAvailable = true,
            speed10sMps = 9.17, // 33.0 km/h
            isSpeed10sAvailable = true,
            avgSpeedMps = 8.75, // 31.5 km/h
            isAvgSpeedAvailable = true,
            distanceMeters = 42_600.0, // 42.6 km
            lapDistanceMeters = 4_850.0, // 4.85 km
            distanceToDestMeters = 18_400.0, // 18.4 km
            rideTimeMs = 4_875_000L, // 1:21:15
            elapsedTimeMs = 5_120_000L, // 1:25:20
            lapElapsedMs = 522_000L, // 08:42
            clockTimeText = "09:42",
            gradePercent = 6.4,
            elevationGainMeters = 745.0,
            altitudeMeters = 620.0,
            vamMetersPerHour = 890.0,
            batteryPercent = 82,
            temperatureCelsius = 21.0,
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
