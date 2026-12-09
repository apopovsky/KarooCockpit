package com.karoocockpit.data

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import com.karoocockpit.domain.CockpitEngine
import com.karoocockpit.domain.CockpitSnapshot
import com.karoocockpit.domain.NormalPrimaryMetric
import com.karoocockpit.domain.PrimaryMetricType
import com.karoocockpit.domain.RampTracker
import com.karoocockpit.domain.RawTelemetryInput
import com.karoocockpit.domain.RawWorkoutInput
import com.karoocockpit.domain.RideRecordingState
import com.karoocockpit.domain.StepMetricAccumulator
import com.karoocockpit.domain.SwapTransitionEffect
import com.karoocockpit.domain.TypedTargetInput
import com.karoocockpit.domain.WorkoutPlayState
import com.karoocockpit.domain.ZoneBound
import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.models.DataPoint
import io.hammerhead.karooext.models.DataType
import io.hammerhead.karooext.models.OnStreamState
import io.hammerhead.karooext.models.RideState
import io.hammerhead.karooext.models.StreamState
import io.hammerhead.karooext.models.UserProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber
import kotlin.math.roundToInt

/**
 * Live ride & workout repository backed by KarooSystemService.
 * Uses the hardware-verified typed workout streams (`WORKOUT_POWER_TARGET`,
 * `WORKOUT_HEART_RATE_TARGET`, `WORKOUT_CADENCE_TARGET`) with `WORKOUT_PRIMARY_TARGET`
 * as fallback, maintains step-level time-weighted averages, and emits <= 1 Hz snapshots.
 */
class CockpitRideRepository private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val settingsStore = CockpitSettingsStore.getInstance(appContext)
    private val stepPowerAccumulator = StepMetricAccumulator()
    private val stepHrAccumulator = StepMetricAccumulator()
    private val rampTracker = RampTracker()

    private var karooSystem: KarooSystemService? = null
    private val consumerIds = ArrayList<String>()
    private var activeViewCount = 0
    private var tickerJob: Job? = null

    @Volatile private var rideState: RideRecordingState = RideRecordingState.IDLE
    @Volatile private var isMetricUnits: Boolean = true
    @Volatile private var isSystemNightMode: Boolean = isContextNightMode()
    @Volatile private var ftpWatts: Int = 240
    @Volatile private var powerZones: List<ZoneBound> = emptyList()
    @Volatile private var heartRateZones: List<ZoneBound> = emptyList()

    // Core ride telemetry
    @Volatile private var power3sWatts: Int? = null
    @Volatile private var power3sAvailable: Boolean = false
    @Volatile private var power3sEverConnected: Boolean = false
    @Volatile private var power1sWatts: Int? = null
    @Volatile private var power1sAvailable: Boolean = false
    @Volatile private var power1sEverConnected: Boolean = false
    @Volatile private var heartRateBpm: Int? = null
    @Volatile private var hrAvailable: Boolean = false
    @Volatile private var cadence3sRpm: Int? = null
    @Volatile private var cadence3sAvailable: Boolean = false
    @Volatile private var cadence3sEverConnected: Boolean = false
    @Volatile private var cadence1sRpm: Int? = null
    @Volatile private var cadence1sAvailable: Boolean = false
    @Volatile private var cadence1sEverConnected: Boolean = false
    @Volatile private var lapAvgPowerWatts: Int? = null
    @Volatile private var lapAvgPowerAvailable: Boolean = false
    @Volatile private var lapNpWatts: Int? = null
    @Volatile private var lapNpAvailable: Boolean = false
    @Volatile private var speedMps: Double? = null
    @Volatile private var speedAvailable: Boolean = false
    @Volatile private var speedEverConnected: Boolean = false
    @Volatile private var lapElapsedMs: Long? = null

    // Native workout state
    @Volatile private var workoutState: WorkoutPlayState = WorkoutPlayState.NONE
    @Volatile private var currentStepZeroBased: Int? = null
    @Volatile private var stepCount: Int? = null
    @Volatile private var setRepeatCurrent: Int? = null
    @Volatile private var setRepeatTotal: Int? = null
    @Volatile private var stepRemainingMs: Long? = null
    @Volatile private var stepInitialDurationMs: Long? = null
    @Volatile private var workoutRemainingMs: Long? = null
    @Volatile private var workoutDifficulty: Double = 1.0
    @Volatile private var powerTarget: TypedTargetInput? = null
    @Volatile private var hrTarget: TypedTargetInput? = null
    @Volatile private var cadenceTarget: TypedTargetInput? = null
    @Volatile private var fallbackPrimaryType: PrimaryMetricType? = null
    @Volatile private var fallbackPrimaryTarget: TypedTargetInput? = null
    @Volatile private var lastWorkoutPrimaryMetric: PrimaryMetricType = PrimaryMetricType.POWER
    @Volatile private var activeNormalPrimary: NormalPrimaryMetric = settingsStore.settings.value.defaultNormalPrimary
    @Volatile private var lastDefaultNormalPrimary: NormalPrimaryMetric = settingsStore.settings.value.defaultNormalPrimary
    @Volatile private var swapTransition: SwapTransitionEffect? = null
    private var swapAnimJob: Job? = null

    @Volatile private var lastLoggedWorkoutSummary: String? = null
    @Volatile private var lastEmittedSnapshot: CockpitSnapshot? = null

    private val _snapshot = MutableSharedFlow<CockpitSnapshot>(replay = 1, extraBufferCapacity = 4)
    val snapshot: SharedFlow<CockpitSnapshot> = _snapshot.asSharedFlow()

    init {
        recomputeSnapshot(forceEmit = true)
        scope.launch {
            settingsStore.settings.collect { settings ->
                if (settings.defaultNormalPrimary != lastDefaultNormalPrimary) {
                    lastDefaultNormalPrimary = settings.defaultNormalPrimary
                    activeNormalPrimary = settings.defaultNormalPrimary
                    swapTransition = null
                }
                recomputeSnapshot(forceEmit = true)
            }
        }
    }

    /**
     * Handles a tile tap from the Karoo RemoteViews touch overlay.
     * Applies only in Normal Ride mode (never overrides Workout mode).
     */
    fun onTileTapped(slotIndex: Int) {
        if (workoutState != WorkoutPlayState.NONE) return
        val settings = settingsStore.settings.value
        val nextPrimary = CockpitEngine.resolveTapOnNormalSlot(
            settings = settings,
            activePrimary = activeNormalPrimary,
            slotIndex = slotIndex,
        ) ?: return
        if (nextPrimary == activeNormalPrimary) return

        activeNormalPrimary = nextPrimary
        val badgeLabel = CockpitEngine.normalDialLabel(nextPrimary)
        Timber.i("KarooCockpit tap-to-focus slot=$slotIndex -> $nextPrimary")

        swapAnimJob?.cancel()
        swapAnimJob = scope.launch {
            swapTransition = SwapTransitionEffect(
                sourceSlotIndex = slotIndex,
                badgeLabel = badgeLabel,
                progress = 0.45f,
            )
            recomputeSnapshot(forceEmit = true)
            delay(400L)
            swapTransition = null
            recomputeSnapshot(forceEmit = true)
            // Guarantee a clean repaint after Karoo OS's ~1 Hz RemoteViews throttle window
            // even when stationary or with no sensors changing.
            delay(800L)
            if (swapTransition == null) {
                recomputeSnapshot(forceEmit = true)
            }
        }
    }

    @Synchronized
    fun onViewAttached() {
        activeViewCount++
        if (activeViewCount == 1) {
            startKarooConnection()
            startTicker()
        }
        recomputeSnapshot()
    }

    @Synchronized
    fun onViewDetached() {
        activeViewCount = (activeViewCount - 1).coerceAtLeast(0)
        if (activeViewCount == 0) {
            stopTicker()
            stopKarooConnection()
        }
    }

    fun onConfigurationChanged(newConfig: Configuration) {
        isSystemNightMode = isContextNightMode(newConfig)
        recomputeSnapshot()
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                sampleStepAccumulators(System.currentTimeMillis())
                recomputeSnapshot()
                delay(1_000L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun startKarooConnection() {
        if (karooSystem != null) return
        val service = KarooSystemService(appContext)
        karooSystem = service
        service.connect { connected ->
            Timber.i("KarooCockpit connected=$connected")
            if (connected) {
                registerConsumers(service)
            }
        }
    }

    private fun stopKarooConnection() {
        val service = karooSystem ?: return
        consumerIds.forEach { id -> runCatching { service.removeConsumer(id) } }
        consumerIds.clear()
        runCatching { service.disconnect() }
        karooSystem = null
    }

    private fun registerConsumers(service: KarooSystemService) {
        consumerIds.forEach { id -> runCatching { service.removeConsumer(id) } }
        consumerIds.clear()

        consumerIds += service.addConsumer<UserProfile>(UserProfile.Params) { profile ->
            isMetricUnits = profile.preferredUnit.distance == UserProfile.PreferredUnit.UnitType.METRIC
            ftpWatts = profile.ftp.coerceAtLeast(100)
            powerZones = profile.powerZones.map { ZoneBound(it.min, it.max) }
            heartRateZones = profile.heartRateZones.map { ZoneBound(it.min, it.max) }
            recomputeSnapshot()
        }

        consumerIds += service.addConsumer<RideState> { state ->
            rideState = when (state) {
                is RideState.Idle -> {
                    resetWorkoutAccumulators()
                    RideRecordingState.IDLE
                }
                is RideState.Recording -> RideRecordingState.RECORDING
                is RideState.Paused -> RideRecordingState.PAUSED
            }
            recomputeSnapshot()
        }

        // Core ride streams
        subscribeStreamState(service, DataType.Type.SMOOTHED_3S_AVERAGE_POWER) { state ->
            when (state) {
                is StreamState.Streaming -> {
                    power3sEverConnected = true
                    power3sAvailable = true
                    val raw = state.dataPoint.values[DataType.Field.POWER] ?: state.dataPoint.singleValue
                    power3sWatts = raw?.takeIf { it.isFinite() }?.roundToInt()?.coerceAtLeast(0) ?: 0
                }
                is StreamState.Idle -> {
                    if (power3sEverConnected) {
                        power3sAvailable = true
                        power3sWatts = 0
                    } else {
                        power3sAvailable = false
                        power3sWatts = null
                    }
                }
                is StreamState.NotAvailable, is StreamState.Searching -> {
                    power3sEverConnected = false
                    power3sAvailable = false
                    power3sWatts = null
                }
            }
        }
        subscribeStreamState(service, DataType.Type.POWER) { state ->
            when (state) {
                is StreamState.Streaming -> {
                    power1sEverConnected = true
                    power1sAvailable = true
                    val raw = state.dataPoint.values[DataType.Field.POWER] ?: state.dataPoint.singleValue
                    power1sWatts = raw?.takeIf { it.isFinite() }?.roundToInt()?.coerceAtLeast(0) ?: 0
                }
                is StreamState.Idle -> {
                    if (power1sEverConnected) {
                        power1sAvailable = true
                        power1sWatts = 0
                    } else {
                        power1sAvailable = false
                        power1sWatts = null
                    }
                }
                is StreamState.NotAvailable, is StreamState.Searching -> {
                    power1sEverConnected = false
                    power1sAvailable = false
                    power1sWatts = null
                }
            }
        }
        subscribeStream(service, DataType.Type.HEART_RATE) { dp ->
            hrAvailable = dp != null
            heartRateBpm = dp?.let { (it.values[DataType.Field.HEART_RATE] ?: it.singleValue)?.takeIf { v -> v.isFinite() }?.roundToInt() }
        }
        subscribeStreamState(service, DataType.Type.SMOOTHED_3S_AVERAGE_CADENCE) { state ->
            when (state) {
                is StreamState.Streaming -> {
                    cadence3sEverConnected = true
                    cadence3sAvailable = true
                    val raw = state.dataPoint.values[DataType.Field.CADENCE] ?: state.dataPoint.singleValue
                    cadence3sRpm = raw?.takeIf { it.isFinite() }?.roundToInt()?.coerceAtLeast(0) ?: 0
                }
                is StreamState.Idle -> {
                    if (cadence3sEverConnected) {
                        cadence3sAvailable = true
                        cadence3sRpm = 0
                    } else {
                        cadence3sAvailable = false
                        cadence3sRpm = null
                    }
                }
                is StreamState.NotAvailable, is StreamState.Searching -> {
                    cadence3sEverConnected = false
                    cadence3sAvailable = false
                    cadence3sRpm = null
                }
            }
        }
        subscribeStreamState(service, DataType.Type.CADENCE) { state ->
            when (state) {
                is StreamState.Streaming -> {
                    cadence1sEverConnected = true
                    cadence1sAvailable = true
                    val raw = state.dataPoint.values[DataType.Field.CADENCE] ?: state.dataPoint.singleValue
                    cadence1sRpm = raw?.takeIf { it.isFinite() }?.roundToInt()?.coerceAtLeast(0) ?: 0
                }
                is StreamState.Idle -> {
                    if (cadence1sEverConnected) {
                        cadence1sAvailable = true
                        cadence1sRpm = 0
                    } else {
                        cadence1sAvailable = false
                        cadence1sRpm = null
                    }
                }
                is StreamState.NotAvailable, is StreamState.Searching -> {
                    cadence1sEverConnected = false
                    cadence1sAvailable = false
                    cadence1sRpm = null
                }
            }
        }
        subscribeStream(service, DataType.Type.POWER_LAP) { dp ->
            lapAvgPowerAvailable = dp != null
            lapAvgPowerWatts = dp?.let { (it.values[DataType.Field.POWER] ?: it.singleValue)?.takeIf { v -> v.isFinite() }?.roundToInt() }
        }
        subscribeStream(service, DataType.Type.NORMALIZED_POWER_LAP) { dp ->
            lapNpAvailable = dp != null
            lapNpWatts = dp?.let { (it.values[DataType.Field.POWER] ?: it.singleValue)?.takeIf { v -> v.isFinite() }?.roundToInt() }
        }
        subscribeStreamState(service, DataType.Type.SPEED) { state ->
            when (state) {
                is StreamState.Streaming -> {
                    speedEverConnected = true
                    speedAvailable = true
                    val raw = state.dataPoint.values[DataType.Field.SPEED] ?: state.dataPoint.singleValue
                    speedMps = raw?.takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0
                }
                is StreamState.Idle -> {
                    if (speedEverConnected) {
                        speedAvailable = true
                        speedMps = 0.0
                    } else {
                        speedAvailable = false
                        speedMps = null
                    }
                }
                is StreamState.NotAvailable, is StreamState.Searching -> {
                    speedEverConnected = false
                    speedAvailable = false
                    speedMps = null
                }
            }
        }
        subscribeStream(service, DataType.Type.ELAPSED_TIME_LAP) { dp ->
            lapElapsedMs = dp?.let { (it.values[DataType.Field.ELAPSED_TIME] ?: it.singleValue)?.takeIf { v -> v.isFinite() }?.toLong() }
        }

        // Native workout streams (verified on Karoo 3 OS 4.220)
        subscribeStream(service, DataType.Type.WORKOUT_INTERVAL_COUNT) { dp ->
            updateWorkoutStateFrom(dp)
            if (dp != null) {
                val nextStep = dp.values[DataType.Field.WORKOUT_CURRENT_STEP]?.roundToInt()
                val nextCount = dp.values[DataType.Field.WORKOUT_STEP_COUNT]?.roundToInt()
                if (nextStep != currentStepZeroBased) {
                    currentStepZeroBased = nextStep
                    onStepChanged(nextStep)
                }
                stepCount = nextCount
            }
        }
        subscribeStream(service, DataType.Type.WORKOUT_REMAINING_INTERVAL_DURATION) { dp ->
            updateWorkoutStateFrom(dp)
            val rem = dp?.values?.get(DataType.Field.WORKOUT_TIME_TO_STEP_FINISH)?.toLong()
            val prev = stepRemainingMs
            stepRemainingMs = rem
            if (rem != null && rem >= 0L) {
                val init = stepInitialDurationMs
                if (init == null || (prev != null && rem - prev >= 5_000L)) {
                    // Initial capture or step rewind detected
                    stepInitialDurationMs = rem
                    if (prev != null && rem - prev >= 5_000L) {
                        val key = "step-${currentStepZeroBased ?: -1}"
                        stepPowerAccumulator.updateStep(key, forceReset = true)
                        stepHrAccumulator.updateStep(key, forceReset = true)
                    }
                } else if (rem > init) {
                    stepInitialDurationMs = rem
                }
            } else if (rem != null && rem < 0L) {
                stepInitialDurationMs = null
            }
        }
        subscribeStream(service, DataType.Type.WORKOUT_REMAINING_TOTAL_DURATION) { dp ->
            updateWorkoutStateFrom(dp)
            workoutRemainingMs = dp?.values?.get(DataType.Field.WORKOUT_REMAINING_TIME)?.toLong()
        }
        subscribeStream(service, DataType.Type.WORKOUT_POWER_TARGET) { dp ->
            updateWorkoutStateFrom(dp)
            updateRepeatMetadataFrom(dp)
            powerTarget = parseTypedTarget(dp)
            if (powerTarget != null) lastWorkoutPrimaryMetric = PrimaryMetricType.POWER
        }
        subscribeStream(service, DataType.Type.WORKOUT_HEART_RATE_TARGET) { dp ->
            updateWorkoutStateFrom(dp)
            updateRepeatMetadataFrom(dp)
            hrTarget = parseTypedTarget(dp)
            if (hrTarget != null && powerTarget == null) {
                lastWorkoutPrimaryMetric = PrimaryMetricType.HEART_RATE
            }
        }
        subscribeStream(service, DataType.Type.WORKOUT_CADENCE_TARGET) { dp ->
            updateWorkoutStateFrom(dp)
            updateRepeatMetadataFrom(dp)
            cadenceTarget = parseTypedTarget(dp)
        }
        subscribeStream(service, DataType.Type.WORKOUT_PRIMARY_TARGET) { dp ->
            val parsed = parseTypedTarget(dp)
            fallbackPrimaryTarget = parsed
            val typeCode = dp?.values?.get(DataType.Field.WORKOUT_TARGET_TYPE)?.roundToInt()
            fallbackPrimaryType = when (typeCode) {
                1 -> PrimaryMetricType.HEART_RATE
                0 -> PrimaryMetricType.POWER
                else -> fallbackPrimaryType
            }
        }
    }

    private fun subscribeStreamState(
        service: KarooSystemService,
        dataTypeId: String,
        onState: (StreamState) -> Unit,
    ) {
        consumerIds += service.addConsumer<OnStreamState>(
            OnStreamState.StartStreaming(dataTypeId),
        ) { event ->
            onState(event.state)
        }
    }

    private fun subscribeStream(
        service: KarooSystemService,
        dataTypeId: String,
        onDataPoint: (DataPoint?) -> Unit,
    ) {
        subscribeStreamState(service, dataTypeId) { state ->
            val dp = (state as? StreamState.Streaming)?.dataPoint
            onDataPoint(dp)
        }
    }

    private fun updateWorkoutStateFrom(dp: DataPoint?) {
        val code = dp?.values?.get(DataType.Field.WORKOUT_STATE)?.roundToInt() ?: return
        val next = when (code) {
            1 -> WorkoutPlayState.ACTIVE
            2 -> WorkoutPlayState.LOADED_OR_PAUSED
            else -> WorkoutPlayState.NONE
        }
        if (next != workoutState) {
            workoutState = next
            if (next == WorkoutPlayState.NONE) {
                resetWorkoutAccumulators()
                currentStepZeroBased = null
                stepCount = null
                setRepeatCurrent = null
                setRepeatTotal = null
                stepRemainingMs = null
                stepInitialDurationMs = null
                workoutRemainingMs = null
                powerTarget = null
                hrTarget = null
                cadenceTarget = null
                fallbackPrimaryTarget = null
                lastWorkoutPrimaryMetric = PrimaryMetricType.POWER
            }
            recomputeSnapshot()
        }
    }

    private fun updateRepeatMetadataFrom(dp: DataPoint?) {
        if (dp == null) return
        val diff = dp.values[DataType.Field.WORKOUT_DIFFICULTY]
        if (diff != null && diff.isFinite() && diff > 0.0) {
            workoutDifficulty = diff
        }
        val repCur = dp.values[FIELD_SET_REPEAT_CURRENT]?.roundToInt()
        val repTot = dp.values[FIELD_SET_REPEAT_TOTAL]?.roundToInt()
        if (repCur != null && repTot != null && repTot > 0) {
            setRepeatCurrent = repCur
            setRepeatTotal = repTot
        } else if (workoutState == WorkoutPlayState.ACTIVE && !dp.values.containsKey(FIELD_SET_REPEAT_TOTAL)) {
            setRepeatCurrent = null
            setRepeatTotal = null
        }
    }

    private fun parseTypedTarget(dp: DataPoint?): TypedTargetInput? {
        if (dp == null) return null
        val v = dp.values[DataType.Field.WORKOUT_TARGET_VALUE]
        val min = dp.values[DataType.Field.WORKOUT_TARGET_MIN_VALUE]
        val max = dp.values[DataType.Field.WORKOUT_TARGET_MAX_VALUE]
        val diff = dp.values[DataType.Field.WORKOUT_DIFFICULTY] ?: workoutDifficulty
        if (v == null && min == null && max == null) return null
        return TypedTargetInput(
            targetValue = v,
            minValue = min,
            maxValue = max,
            difficultyMultiplier = diff,
        )
    }

    private fun onStepChanged(nextStep: Int?) {
        val key = "step-${nextStep ?: -1}"
        stepPowerAccumulator.updateStep(key, forceReset = true)
        stepHrAccumulator.updateStep(key, forceReset = true)
        stepInitialDurationMs = stepRemainingMs?.takeIf { it >= 0L }
        recomputeSnapshot()
    }

    private fun resetWorkoutAccumulators() {
        stepPowerAccumulator.reset()
        stepHrAccumulator.reset()
        rampTracker.reset()
    }

    private fun sampleStepAccumulators(nowMs: Long) {
        if (workoutState == WorkoutPlayState.NONE) return
        val active = rideState == RideRecordingState.RECORDING && workoutState == WorkoutPlayState.ACTIVE
        val key = "step-${currentStepZeroBased ?: -1}"
        stepPowerAccumulator.updateStep(key)
        stepHrAccumulator.updateStep(key)

        val livePower = if (power3sAvailable && power3sWatts != null) {
            power3sWatts
        } else if (power1sAvailable) {
            power1sWatts
        } else {
            null
        }
        stepPowerAccumulator.onSample(
            value = livePower?.toDouble(),
            isAvailable = livePower != null,
            isActive = active,
            nowMs = nowMs,
        )
        stepHrAccumulator.onSample(
            value = heartRateBpm?.toDouble(),
            isAvailable = hrAvailable && heartRateBpm != null,
            isActive = active,
            nowMs = nowMs,
        )
    }

    private fun recomputeSnapshot(forceEmit: Boolean = false) {
        val snap = buildCurrentSnapshot()
        if (!forceEmit && snap == lastEmittedSnapshot) return
        lastEmittedSnapshot = snap
        _snapshot.tryEmit(snap)

        val summary = "${snap.mode}/${snap.workoutState}/step=${snap.currentStepOneBased}/${snap.stepCount}/" +
            "${snap.primaryMetric}/${snap.targetKind}/${snap.targetRangeText}"
        if (summary != lastLoggedWorkoutSummary) {
            lastLoggedWorkoutSummary = summary
            Timber.i("Cockpit state -> $summary")
        }
    }

    private fun buildCurrentSnapshot(): CockpitSnapshot {
        val effectivePower = if (power3sAvailable && power3sWatts != null) {
            power3sWatts
        } else if (power1sAvailable && power1sWatts != null) {
            power1sWatts
        } else {
            null
        }
        val effectivePowerAvail = (power3sAvailable && power3sWatts != null) ||
            (power1sAvailable && power1sWatts != null)

        val effectiveCadence = if (cadence3sAvailable && cadence3sRpm != null) {
            cadence3sRpm
        } else if (cadence1sAvailable && cadence1sRpm != null) {
            cadence1sRpm
        } else {
            null
        }
        val effectiveCadenceAvail = (cadence3sAvailable && cadence3sRpm != null) ||
            (cadence1sAvailable && cadence1sRpm != null)

        val telemetry = RawTelemetryInput(
            rideState = rideState,
            isMetricUnits = isMetricUnits,
            isSystemNightMode = isSystemNightMode,
            ftpWatts = ftpWatts,
            powerZones = powerZones,
            heartRateZones = heartRateZones,
            power3sWatts = effectivePower,
            isPowerAvailable = effectivePowerAvail,
            heartRateBpm = heartRateBpm,
            isHeartRateAvailable = hrAvailable && heartRateBpm != null,
            cadence3sRpm = effectiveCadence,
            isCadenceAvailable = effectiveCadenceAvail,
            lapAvgPowerWatts = lapAvgPowerWatts,
            isLapAvgPowerAvailable = lapAvgPowerAvailable && lapAvgPowerWatts != null,
            lapNpWatts = lapNpWatts,
            isLapNpAvailable = lapNpAvailable && lapNpWatts != null,
            speedMps = speedMps,
            isSpeedAvailable = speedAvailable && speedMps != null,
            lapElapsedMs = lapElapsedMs,
        )

        val workout = RawWorkoutInput(
            workoutState = workoutState,
            currentStepZeroBased = currentStepZeroBased,
            stepCount = stepCount,
            setRepeatCurrent = setRepeatCurrent,
            setRepeatTotal = setRepeatTotal,
            stepRemainingMs = stepRemainingMs,
            stepInitialDurationMs = stepInitialDurationMs,
            workoutRemainingMs = workoutRemainingMs,
            difficultyMultiplier = workoutDifficulty,
            powerTarget = powerTarget,
            heartRateTarget = hrTarget,
            cadenceTarget = cadenceTarget,
            fallbackPrimaryTargetType = fallbackPrimaryType,
            fallbackPrimaryTarget = fallbackPrimaryTarget,
        )

        return CockpitEngine.buildSnapshot(
            telemetry = telemetry,
            workout = workout,
            settings = settingsStore.settings.value,
            rampTracker = rampTracker,
            lastWorkoutPrimaryMetric = lastWorkoutPrimaryMetric,
            stepAvgPowerWatts = stepPowerAccumulator.currentAverage,
            stepAvgHrBpm = stepHrAccumulator.currentAverage,
            activeNormalPrimary = activeNormalPrimary,
            swapTransition = swapTransition,
        )
    }

    private fun isContextNightMode(config: Configuration = appContext.resources.configuration): Boolean {
        return when (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) {
            Configuration.UI_MODE_NIGHT_YES -> true
            Configuration.UI_MODE_NIGHT_NO -> false
            else -> (appContext.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.nightMode ==
                UiModeManager.MODE_NIGHT_YES
        }
    }

    companion object {
        // Undocumented Karoo OS 4.220 repeat fields observed in Phase 0 hardware probe
        private const val FIELD_SET_REPEAT_CURRENT = "FIELD_WORKOUT_SET_REPEAT_CURRENT_ID"
        private const val FIELD_SET_REPEAT_TOTAL = "FIELD_WORKOUT_SET_REPEAT_TOTAL_ID"

        @Volatile
        private var instance: CockpitRideRepository? = null

        fun getInstance(context: Context): CockpitRideRepository =
            instance ?: synchronized(this) {
                instance ?: CockpitRideRepository(context.applicationContext).also { instance = it }
            }
    }
}
