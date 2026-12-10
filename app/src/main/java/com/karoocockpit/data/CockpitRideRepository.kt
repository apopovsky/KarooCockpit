package com.karoocockpit.data

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import com.karoocockpit.domain.CockpitEngine
import com.karoocockpit.domain.CockpitSettings
import com.karoocockpit.domain.CockpitSnapshot
import com.karoocockpit.domain.NormalPrimaryMetric
import com.karoocockpit.domain.PowerSmoothing
import com.karoocockpit.domain.PrimaryMetricType
import com.karoocockpit.domain.RampTracker
import com.karoocockpit.domain.RawTelemetryInput
import com.karoocockpit.domain.RawWorkoutInput
import com.karoocockpit.domain.RideRecordingState
import com.karoocockpit.domain.ShortSmoothing
import com.karoocockpit.domain.StepMetricAccumulator
import com.karoocockpit.domain.SwapTransitionEffect
import com.karoocockpit.domain.TileMetric
import com.karoocockpit.domain.TypedTargetInput
import com.karoocockpit.domain.WorkoutPlayState
import com.karoocockpit.domain.ZoneBound
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
    private var isKarooConnected = false
    private val consumerIds = ArrayList<String>()
    private val optionalConsumerIds = LinkedHashMap<String, String>()
    private var activeViewCount = 0
    private var tickerJob: Job? = null

    @Volatile private var rideState: RideRecordingState = RideRecordingState.IDLE
    @Volatile private var isMetricUnits: Boolean = true
    @Volatile private var isMetricElevation: Boolean = true
    @Volatile private var isMetricTemperature: Boolean = true
    @Volatile private var isSystemNightMode: Boolean = isContextNightMode()
    @Volatile private var ftpWatts: Int = 240
    @Volatile private var riderWeightKg: Double? = null
    @Volatile private var maxHrBpm: Int? = null
    @Volatile private var powerZones: List<ZoneBound> = emptyList()
    @Volatile private var heartRateZones: List<ZoneBound> = emptyList()

    // Core ride telemetry
    @Volatile private var power3sWatts: Int? = null
    @Volatile private var power3sAvailable: Boolean = false
    @Volatile private var power3sEverConnected: Boolean = false
    @Volatile private var power1sWatts: Int? = null
    @Volatile private var power1sAvailable: Boolean = false
    @Volatile private var power1sEverConnected: Boolean = false
    @Volatile private var power5sWatts: Int? = null
    @Volatile private var power5sAvailable: Boolean = false
    @Volatile private var power5sEverConnected: Boolean = false
    @Volatile private var power10sWatts: Int? = null
    @Volatile private var power10sAvailable: Boolean = false
    @Volatile private var power10sEverConnected: Boolean = false
    @Volatile private var power30sWatts: Int? = null
    @Volatile private var power30sAvailable: Boolean = false
    @Volatile private var power30sEverConnected: Boolean = false
    @Volatile private var power20mWatts: Int? = null
    @Volatile private var power20mAvailable: Boolean = false
    @Volatile private var power20mEverConnected: Boolean = false
    @Volatile private var power1hrWatts: Int? = null
    @Volatile private var power1hrAvailable: Boolean = false
    @Volatile private var power1hrEverConnected: Boolean = false
    @Volatile private var avgPowerWatts: Int? = null
    @Volatile private var avgPowerAvailable: Boolean = false
    @Volatile private var normalizedPowerWatts: Int? = null
    @Volatile private var normalizedPowerAvailable: Boolean = false
    @Volatile private var powerToWeightWkg: Double? = null
    @Volatile private var percentFtp: Double? = null
    @Volatile private var intensityFactor: Double? = null
    @Volatile private var tss: Double? = null
    @Volatile private var energyKj: Double? = null
    @Volatile private var heartRateBpm: Int? = null
    @Volatile private var hrAvailable: Boolean = false
    @Volatile private var avgHrBpm: Int? = null
    @Volatile private var avgHrAvailable: Boolean = false
    @Volatile private var lapAvgHrBpm: Int? = null
    @Volatile private var lapAvgHrAvailable: Boolean = false
    @Volatile private var percentMaxHr: Double? = null
    @Volatile private var cadence3sRpm: Int? = null
    @Volatile private var cadence3sAvailable: Boolean = false
    @Volatile private var cadence3sEverConnected: Boolean = false
    @Volatile private var cadence1sRpm: Int? = null
    @Volatile private var cadence1sAvailable: Boolean = false
    @Volatile private var cadence1sEverConnected: Boolean = false
    @Volatile private var cadence5sRpm: Int? = null
    @Volatile private var cadence5sAvailable: Boolean = false
    @Volatile private var cadence5sEverConnected: Boolean = false
    @Volatile private var cadence10sRpm: Int? = null
    @Volatile private var cadence10sAvailable: Boolean = false
    @Volatile private var cadence10sEverConnected: Boolean = false
    @Volatile private var avgCadenceRpm: Int? = null
    @Volatile private var avgCadenceAvailable: Boolean = false
    @Volatile private var lapAvgPowerWatts: Int? = null
    @Volatile private var lapAvgPowerAvailable: Boolean = false
    @Volatile private var lapNpWatts: Int? = null
    @Volatile private var lapNpAvailable: Boolean = false
    @Volatile private var speedMps: Double? = null
    @Volatile private var speedAvailable: Boolean = false
    @Volatile private var speedEverConnected: Boolean = false
    @Volatile private var speed3sMps: Double? = null
    @Volatile private var speed3sAvailable: Boolean = false
    @Volatile private var speed3sEverConnected: Boolean = false
    @Volatile private var speed5sMps: Double? = null
    @Volatile private var speed5sAvailable: Boolean = false
    @Volatile private var speed5sEverConnected: Boolean = false
    @Volatile private var speed10sMps: Double? = null
    @Volatile private var speed10sAvailable: Boolean = false
    @Volatile private var speed10sEverConnected: Boolean = false
    @Volatile private var avgSpeedMps: Double? = null
    @Volatile private var avgSpeedAvailable: Boolean = false
    @Volatile private var distanceMeters: Double? = null
    @Volatile private var lapDistanceMeters: Double? = null
    @Volatile private var distanceToDestMeters: Double? = null
    @Volatile private var rideTimeMs: Long? = null
    @Volatile private var elapsedTimeMs: Long? = null
    @Volatile private var lapElapsedMs: Long? = null
    @Volatile private var gradePercent: Double? = null
    @Volatile private var elevationGainMeters: Double? = null
    @Volatile private var altitudeMeters: Double? = null
    @Volatile private var vamMetersPerHour: Double? = null
    @Volatile private var batteryPercent: Int? = null
    @Volatile private var temperatureCelsius: Double? = null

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
                syncOptionalStreamsIfConnected(settings)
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
        val badgeLabel = CockpitEngine.normalDialLabel(nextPrimary, settings)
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
            isKarooConnected = connected
            if (connected) {
                registerConsumers(service)
            }
        }
    }

    private fun stopKarooConnection() {
        val service = karooSystem ?: return
        isKarooConnected = false
        synchronized(optionalConsumerIds) {
            optionalConsumerIds.values.forEach { id -> runCatching { service.removeConsumer(id) } }
            optionalConsumerIds.clear()
        }
        consumerIds.forEach { id -> runCatching { service.removeConsumer(id) } }
        consumerIds.clear()
        runCatching { service.disconnect() }
        karooSystem = null
    }

    private fun registerConsumers(service: KarooSystemService) {
        synchronized(optionalConsumerIds) {
            optionalConsumerIds.values.forEach { id -> runCatching { service.removeConsumer(id) } }
            optionalConsumerIds.clear()
        }
        consumerIds.forEach { id -> runCatching { service.removeConsumer(id) } }
        consumerIds.clear()

        consumerIds += service.addConsumer<UserProfile>(UserProfile.Params) { profile ->
            isMetricUnits = profile.preferredUnit.distance == UserProfile.PreferredUnit.UnitType.METRIC
            isMetricElevation = profile.preferredUnit.elevation == UserProfile.PreferredUnit.UnitType.METRIC
            isMetricTemperature = profile.preferredUnit.temperature == UserProfile.PreferredUnit.UnitType.METRIC
            ftpWatts = profile.ftp.coerceAtLeast(100)
            riderWeightKg = profile.weight.toDouble().takeIf { it.isFinite() && it > 20.0 }
            maxHrBpm = profile.maxHr.takeIf { it > 60 }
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

        syncOptionalStreams(service, settingsStore.settings.value)
    }

    private fun syncOptionalStreamsIfConnected(settings: CockpitSettings) {
        val service = karooSystem ?: return
        if (!isKarooConnected) return
        syncOptionalStreams(service, settings)
    }

    private fun requiredOptionalDataTypes(settings: CockpitSettings): Set<String> {
        val needed = LinkedHashSet<String>()
        for (smoothing in listOf(settings.powerSmoothing, settings.workoutPowerSmoothing)) {
            when (smoothing) {
                PowerSmoothing.S5 -> needed += DataType.Type.SMOOTHED_5S_AVERAGE_POWER
                PowerSmoothing.S10 -> needed += DataType.Type.SMOOTHED_10S_AVERAGE_POWER
                PowerSmoothing.S30 -> needed += DataType.Type.SMOOTHED_30S_AVERAGE_POWER
                PowerSmoothing.M20 -> needed += DataType.Type.SMOOTHED_20M_AVERAGE_POWER
                PowerSmoothing.H1 -> needed += DataType.Type.SMOOTHED_1HR_AVERAGE_POWER
                else -> Unit
            }
        }
        when (settings.cadenceSmoothing) {
            ShortSmoothing.S5 -> needed += DataType.Type.SMOOTHED_5S_AVERAGE_CADENCE
            ShortSmoothing.S10 -> needed += DataType.Type.SMOOTHED_10S_AVERAGE_CADENCE
            else -> Unit
        }
        when (settings.speedSmoothing) {
            ShortSmoothing.S3 -> needed += DataType.Type.SMOOTHED_3S_AVERAGE_SPEED
            ShortSmoothing.S5 -> needed += DataType.Type.SMOOTHED_5S_AVERAGE_SPEED
            ShortSmoothing.S10 -> needed += DataType.Type.SMOOTHED_10S_AVERAGE_SPEED
            else -> Unit
        }
        val allTiles = settings.normalTileOrder + settings.workoutTileOrder
        for (metric in allTiles) {
            when (metric) {
                TileMetric.POWER_5S -> needed += DataType.Type.SMOOTHED_5S_AVERAGE_POWER
                TileMetric.POWER_10S -> needed += DataType.Type.SMOOTHED_10S_AVERAGE_POWER
                TileMetric.POWER_30S -> needed += DataType.Type.SMOOTHED_30S_AVERAGE_POWER
                TileMetric.POWER_20M -> needed += DataType.Type.SMOOTHED_20M_AVERAGE_POWER
                TileMetric.POWER_1HR -> needed += DataType.Type.SMOOTHED_1HR_AVERAGE_POWER
                TileMetric.AVG_POWER -> needed += DataType.Type.AVERAGE_POWER
                TileMetric.NP -> needed += DataType.Type.NORMALIZED_POWER
                TileMetric.W_PER_KG -> needed += DataType.Type.POWER_TO_WEIGHT
                TileMetric.PERCENT_FTP -> needed += DataType.Type.PERCENT_MAX_FTP
                TileMetric.IF -> needed += DataType.Type.INTENSITY_FACTOR
                TileMetric.TSS -> needed += DataType.Type.TRAINING_STRESS_SCORE
                TileMetric.ENERGY_KJ -> needed += DataType.Type.ENERGY_OUTPUT
                TileMetric.AVG_HR -> needed += DataType.Type.AVERAGE_HR
                TileMetric.LAP_AVG_HR -> needed += DataType.Type.AVERAGE_LAP_HR
                TileMetric.PERCENT_MAX_HR -> needed += DataType.Type.PERCENT_MAX_HR
                TileMetric.AVG_CADENCE -> needed += DataType.Type.AVERAGE_CADENCE
                TileMetric.AVG_SPEED -> needed += DataType.Type.AVERAGE_SPEED
                TileMetric.DISTANCE -> needed += DataType.Type.DISTANCE
                TileMetric.LAP_DISTANCE -> needed += DataType.Type.DISTANCE_LAP
                TileMetric.DIST_REMAINING -> needed += DataType.Type.DISTANCE_TO_DESTINATION
                TileMetric.RIDE_TIME -> needed += DataType.Type.RIDE_TIME
                TileMetric.ELAPSED_TIME -> needed += DataType.Type.ELAPSED_TIME
                TileMetric.GRADE -> needed += DataType.Type.ELEVATION_GRADE
                TileMetric.ELEVATION_GAIN -> needed += DataType.Type.ELEVATION_GAIN
                TileMetric.ALTITUDE -> needed += DataType.Type.PRESSURE_ELEVATION_CORRECTION
                TileMetric.VAM -> needed += DataType.Type.AVERAGE_VERTICAL_SPEED_30S
                TileMetric.BATTERY -> needed += DataType.Type.BATTERY_PERCENT
                TileMetric.TEMPERATURE -> needed += DataType.Type.TEMPERATURE
                else -> Unit
            }
        }
        return needed
    }

    private fun syncOptionalStreams(service: KarooSystemService, settings: CockpitSettings) {
        val desired = requiredOptionalDataTypes(settings)
        synchronized(optionalConsumerIds) {
            val toRemove = optionalConsumerIds.keys.filter { it !in desired }
            for (typeId in toRemove) {
                optionalConsumerIds.remove(typeId)?.let { cid ->
                    runCatching { service.removeConsumer(cid) }
                }
            }
            for (typeId in desired) {
                if (typeId !in optionalConsumerIds) {
                    val cid = subscribeOptionalStream(service, typeId)
                    if (cid != null) {
                        optionalConsumerIds[typeId] = cid
                    }
                }
            }
        }
    }

    private fun subscribeOptionalStream(service: KarooSystemService, typeId: String): String? {
        return when (typeId) {
            DataType.Type.SMOOTHED_5S_AVERAGE_POWER -> addStreamStateConsumer(service, typeId) { state ->
                when (state) {
                    is StreamState.Streaming -> {
                        power5sEverConnected = true
                        power5sAvailable = true
                        val raw = state.dataPoint.values[DataType.Field.SMOOTHED_5S_AVERAGE_POWER]
                            ?: state.dataPoint.values[DataType.Field.POWER]
                            ?: state.dataPoint.singleValue
                        power5sWatts = raw?.takeIf { it.isFinite() }?.roundToInt()?.coerceAtLeast(0) ?: 0
                    }
                    is StreamState.Idle -> {
                        power5sAvailable = power5sEverConnected
                        power5sWatts = if (power5sEverConnected) 0 else null
                    }
                    is StreamState.NotAvailable, is StreamState.Searching -> {
                        power5sEverConnected = false
                        power5sAvailable = false
                        power5sWatts = null
                    }
                }
            }
            DataType.Type.SMOOTHED_10S_AVERAGE_POWER -> addStreamStateConsumer(service, typeId) { state ->
                when (state) {
                    is StreamState.Streaming -> {
                        power10sEverConnected = true
                        power10sAvailable = true
                        val raw = state.dataPoint.values[DataType.Field.SMOOTHED_10S_AVERAGE_POWER]
                            ?: state.dataPoint.values[DataType.Field.POWER]
                            ?: state.dataPoint.singleValue
                        power10sWatts = raw?.takeIf { it.isFinite() }?.roundToInt()?.coerceAtLeast(0) ?: 0
                    }
                    is StreamState.Idle -> {
                        power10sAvailable = power10sEverConnected
                        power10sWatts = if (power10sEverConnected) 0 else null
                    }
                    is StreamState.NotAvailable, is StreamState.Searching -> {
                        power10sEverConnected = false
                        power10sAvailable = false
                        power10sWatts = null
                    }
                }
            }
            DataType.Type.SMOOTHED_30S_AVERAGE_POWER -> addStreamStateConsumer(service, typeId) { state ->
                when (state) {
                    is StreamState.Streaming -> {
                        power30sEverConnected = true
                        power30sAvailable = true
                        val raw = state.dataPoint.values[DataType.Field.SMOOTHED_30S_AVERAGE_POWER]
                            ?: state.dataPoint.values[DataType.Field.POWER]
                            ?: state.dataPoint.singleValue
                        power30sWatts = raw?.takeIf { it.isFinite() }?.roundToInt()?.coerceAtLeast(0) ?: 0
                    }
                    is StreamState.Idle -> {
                        power30sAvailable = power30sEverConnected
                        power30sWatts = if (power30sEverConnected) 0 else null
                    }
                    is StreamState.NotAvailable, is StreamState.Searching -> {
                        power30sEverConnected = false
                        power30sAvailable = false
                        power30sWatts = null
                    }
                }
            }
            DataType.Type.SMOOTHED_20M_AVERAGE_POWER -> addStreamStateConsumer(service, typeId) { state ->
                when (state) {
                    is StreamState.Streaming -> {
                        power20mEverConnected = true
                        power20mAvailable = true
                        val raw = state.dataPoint.values[DataType.Field.POWER] ?: state.dataPoint.singleValue
                        power20mWatts = raw?.takeIf { it.isFinite() }?.roundToInt()?.coerceAtLeast(0) ?: 0
                    }
                    is StreamState.Idle -> {
                        power20mAvailable = power20mEverConnected
                        power20mWatts = if (power20mEverConnected) 0 else null
                    }
                    is StreamState.NotAvailable, is StreamState.Searching -> {
                        power20mEverConnected = false
                        power20mAvailable = false
                        power20mWatts = null
                    }
                }
            }
            DataType.Type.SMOOTHED_1HR_AVERAGE_POWER -> addStreamStateConsumer(service, typeId) { state ->
                when (state) {
                    is StreamState.Streaming -> {
                        power1hrEverConnected = true
                        power1hrAvailable = true
                        val raw = state.dataPoint.values[DataType.Field.POWER] ?: state.dataPoint.singleValue
                        power1hrWatts = raw?.takeIf { it.isFinite() }?.roundToInt()?.coerceAtLeast(0) ?: 0
                    }
                    is StreamState.Idle -> {
                        power1hrAvailable = power1hrEverConnected
                        power1hrWatts = if (power1hrEverConnected) 0 else null
                    }
                    is StreamState.NotAvailable, is StreamState.Searching -> {
                        power1hrEverConnected = false
                        power1hrAvailable = false
                        power1hrWatts = null
                    }
                }
            }
            DataType.Type.SMOOTHED_5S_AVERAGE_CADENCE -> addStreamStateConsumer(service, typeId) { state ->
                when (state) {
                    is StreamState.Streaming -> {
                        cadence5sEverConnected = true
                        cadence5sAvailable = true
                        val raw = state.dataPoint.values[DataType.Field.CADENCE] ?: state.dataPoint.singleValue
                        cadence5sRpm = raw?.takeIf { it.isFinite() }?.roundToInt()?.coerceAtLeast(0) ?: 0
                    }
                    is StreamState.Idle -> {
                        cadence5sAvailable = cadence5sEverConnected
                        cadence5sRpm = if (cadence5sEverConnected) 0 else null
                    }
                    is StreamState.NotAvailable, is StreamState.Searching -> {
                        cadence5sEverConnected = false
                        cadence5sAvailable = false
                        cadence5sRpm = null
                    }
                }
            }
            DataType.Type.SMOOTHED_10S_AVERAGE_CADENCE -> addStreamStateConsumer(service, typeId) { state ->
                when (state) {
                    is StreamState.Streaming -> {
                        cadence10sEverConnected = true
                        cadence10sAvailable = true
                        val raw = state.dataPoint.values[DataType.Field.CADENCE] ?: state.dataPoint.singleValue
                        cadence10sRpm = raw?.takeIf { it.isFinite() }?.roundToInt()?.coerceAtLeast(0) ?: 0
                    }
                    is StreamState.Idle -> {
                        cadence10sAvailable = cadence10sEverConnected
                        cadence10sRpm = if (cadence10sEverConnected) 0 else null
                    }
                    is StreamState.NotAvailable, is StreamState.Searching -> {
                        cadence10sEverConnected = false
                        cadence10sAvailable = false
                        cadence10sRpm = null
                    }
                }
            }
            DataType.Type.SMOOTHED_3S_AVERAGE_SPEED -> addStreamStateConsumer(service, typeId) { state ->
                when (state) {
                    is StreamState.Streaming -> {
                        speed3sEverConnected = true
                        speed3sAvailable = true
                        val raw = state.dataPoint.values[DataType.Field.SPEED] ?: state.dataPoint.singleValue
                        speed3sMps = raw?.takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0
                    }
                    is StreamState.Idle -> {
                        speed3sAvailable = speed3sEverConnected
                        speed3sMps = if (speed3sEverConnected) 0.0 else null
                    }
                    is StreamState.NotAvailable, is StreamState.Searching -> {
                        speed3sEverConnected = false
                        speed3sAvailable = false
                        speed3sMps = null
                    }
                }
            }
            DataType.Type.SMOOTHED_5S_AVERAGE_SPEED -> addStreamStateConsumer(service, typeId) { state ->
                when (state) {
                    is StreamState.Streaming -> {
                        speed5sEverConnected = true
                        speed5sAvailable = true
                        val raw = state.dataPoint.values[DataType.Field.SPEED] ?: state.dataPoint.singleValue
                        speed5sMps = raw?.takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0
                    }
                    is StreamState.Idle -> {
                        speed5sAvailable = speed5sEverConnected
                        speed5sMps = if (speed5sEverConnected) 0.0 else null
                    }
                    is StreamState.NotAvailable, is StreamState.Searching -> {
                        speed5sEverConnected = false
                        speed5sAvailable = false
                        speed5sMps = null
                    }
                }
            }
            DataType.Type.SMOOTHED_10S_AVERAGE_SPEED -> addStreamStateConsumer(service, typeId) { state ->
                when (state) {
                    is StreamState.Streaming -> {
                        speed10sEverConnected = true
                        speed10sAvailable = true
                        val raw = state.dataPoint.values[DataType.Field.SPEED] ?: state.dataPoint.singleValue
                        speed10sMps = raw?.takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0
                    }
                    is StreamState.Idle -> {
                        speed10sAvailable = speed10sEverConnected
                        speed10sMps = if (speed10sEverConnected) 0.0 else null
                    }
                    is StreamState.NotAvailable, is StreamState.Searching -> {
                        speed10sEverConnected = false
                        speed10sAvailable = false
                        speed10sMps = null
                    }
                }
            }
            DataType.Type.AVERAGE_POWER -> addDataPointConsumer(service, typeId) { dp ->
                avgPowerAvailable = dp != null
                avgPowerWatts = dp?.let { (it.values[DataType.Field.AVERAGE_POWER] ?: it.values[DataType.Field.POWER] ?: it.singleValue)?.takeIf { v -> v.isFinite() }?.roundToInt() }
            }
            DataType.Type.NORMALIZED_POWER -> addDataPointConsumer(service, typeId) { dp ->
                normalizedPowerAvailable = dp != null
                normalizedPowerWatts = dp?.let { (it.values[DataType.Field.NORMALIZED_POWER] ?: it.values[DataType.Field.POWER] ?: it.singleValue)?.takeIf { v -> v.isFinite() }?.roundToInt() }
            }
            DataType.Type.POWER_TO_WEIGHT -> addDataPointConsumer(service, typeId) { dp ->
                powerToWeightWkg = dp?.let { (it.values[DataType.Field.POWER_TO_WEIGHT] ?: it.singleValue)?.takeIf { v -> v.isFinite() && v >= 0.0 } }
            }
            DataType.Type.PERCENT_MAX_FTP -> addDataPointConsumer(service, typeId) { dp ->
                percentFtp = dp?.let { (it.values[DataType.Field.PERCENT_MAX_FTP] ?: it.singleValue)?.takeIf { v -> v.isFinite() && v >= 0.0 } }
            }
            DataType.Type.INTENSITY_FACTOR -> addDataPointConsumer(service, typeId) { dp ->
                intensityFactor = dp?.let { (it.values[DataType.Field.INTENSITY_FACTOR] ?: it.singleValue)?.takeIf { v -> v.isFinite() && v >= 0.0 } }
            }
            DataType.Type.TRAINING_STRESS_SCORE -> addDataPointConsumer(service, typeId) { dp ->
                tss = dp?.let { (it.values[DataType.Field.TRAINING_STRESS_SCORE] ?: it.singleValue)?.takeIf { v -> v.isFinite() && v >= 0.0 } }
            }
            DataType.Type.ENERGY_OUTPUT -> addDataPointConsumer(service, typeId) { dp ->
                energyKj = dp?.let { (it.values[DataType.Field.ENERGY_OUTPUT] ?: it.singleValue)?.takeIf { v -> v.isFinite() && v >= 0.0 } }
            }
            DataType.Type.AVERAGE_HR -> addDataPointConsumer(service, typeId) { dp ->
                avgHrAvailable = dp != null
                avgHrBpm = dp?.let { (it.values[DataType.Field.AVG_HR] ?: it.values[DataType.Field.HEART_RATE] ?: it.singleValue)?.takeIf { v -> v.isFinite() }?.roundToInt() }
            }
            DataType.Type.AVERAGE_LAP_HR -> addDataPointConsumer(service, typeId) { dp ->
                lapAvgHrAvailable = dp != null
                lapAvgHrBpm = dp?.let { (it.values[DataType.Field.AVG_HR] ?: it.values[DataType.Field.HEART_RATE] ?: it.singleValue)?.takeIf { v -> v.isFinite() }?.roundToInt() }
            }
            DataType.Type.PERCENT_MAX_HR -> addDataPointConsumer(service, typeId) { dp ->
                percentMaxHr = dp?.let { (it.values[DataType.Field.PERCENT_MAX_HR] ?: it.singleValue)?.takeIf { v -> v.isFinite() && v >= 0.0 } }
            }
            DataType.Type.AVERAGE_CADENCE -> addDataPointConsumer(service, typeId) { dp ->
                avgCadenceAvailable = dp != null
                avgCadenceRpm = dp?.let { (it.values[DataType.Field.AVERAGE_CADENCE] ?: it.values[DataType.Field.CADENCE] ?: it.singleValue)?.takeIf { v -> v.isFinite() }?.roundToInt() }
            }
            DataType.Type.AVERAGE_SPEED -> addDataPointConsumer(service, typeId) { dp ->
                avgSpeedAvailable = dp != null
                avgSpeedMps = dp?.let { (it.values[DataType.Field.AVERAGE_SPEED] ?: it.values[DataType.Field.SPEED] ?: it.singleValue)?.takeIf { v -> v.isFinite() && v >= 0.0 } }
            }
            DataType.Type.DISTANCE -> addDataPointConsumer(service, typeId) { dp ->
                distanceMeters = dp?.let { (it.values[DataType.Field.DISTANCE] ?: it.singleValue)?.takeIf { v -> v.isFinite() && v >= 0.0 } }
            }
            DataType.Type.DISTANCE_LAP -> addDataPointConsumer(service, typeId) { dp ->
                lapDistanceMeters = dp?.let { (it.values[DataType.Field.DISTANCE] ?: it.singleValue)?.takeIf { v -> v.isFinite() && v >= 0.0 } }
            }
            DataType.Type.DISTANCE_TO_DESTINATION -> addDataPointConsumer(service, typeId) { dp ->
                distanceToDestMeters = dp?.let { (it.values[DataType.Field.DISTANCE_TO_DESTINATION] ?: it.singleValue)?.takeIf { v -> v.isFinite() && v >= 0.0 } }
            }
            DataType.Type.RIDE_TIME -> addDataPointConsumer(service, typeId) { dp ->
                rideTimeMs = dp?.let { (it.values[DataType.Field.RIDE_TIME] ?: it.singleValue)?.takeIf { v -> v.isFinite() && v >= 0.0 }?.toLong() }
            }
            DataType.Type.ELAPSED_TIME -> addDataPointConsumer(service, typeId) { dp ->
                elapsedTimeMs = dp?.let { (it.values[DataType.Field.ELAPSED_TIME] ?: it.singleValue)?.takeIf { v -> v.isFinite() && v >= 0.0 }?.toLong() }
            }
            DataType.Type.ELEVATION_GRADE -> addDataPointConsumer(service, typeId) { dp ->
                gradePercent = dp?.let { (it.values[DataType.Field.ELEVATION_GRADE] ?: it.singleValue)?.takeIf { v -> v.isFinite() } }
            }
            DataType.Type.ELEVATION_GAIN -> addDataPointConsumer(service, typeId) { dp ->
                elevationGainMeters = dp?.let { (it.values[DataType.Field.ELEVATION_GAIN] ?: it.singleValue)?.takeIf { v -> v.isFinite() } }
            }
            DataType.Type.PRESSURE_ELEVATION_CORRECTION -> addDataPointConsumer(service, typeId) { dp ->
                altitudeMeters = dp?.let { (it.values[DataType.Field.PRESSURE_ELEVATION] ?: it.singleValue)?.takeIf { v -> v.isFinite() } }
            }
            DataType.Type.AVERAGE_VERTICAL_SPEED_30S -> addDataPointConsumer(service, typeId) { dp ->
                vamMetersPerHour = dp?.let { (it.values[DataType.Field.VERTICAL_SPEED] ?: it.singleValue)?.takeIf { v -> v.isFinite() } }
            }
            DataType.Type.BATTERY_PERCENT -> addDataPointConsumer(service, typeId) { dp ->
                batteryPercent = dp?.let { (it.values[DataType.Field.BATTERY_PERCENT] ?: it.singleValue)?.takeIf { v -> v.isFinite() }?.roundToInt()?.coerceIn(0, 100) }
            }
            DataType.Type.TEMPERATURE -> addDataPointConsumer(service, typeId) { dp ->
                temperatureCelsius = dp?.let { (it.values[DataType.Field.TEMPERATURE] ?: it.singleValue)?.takeIf { v -> v.isFinite() } }
            }
            else -> null
        }
    }

    private fun addStreamStateConsumer(
        service: KarooSystemService,
        dataTypeId: String,
        onState: (StreamState) -> Unit,
    ): String {
        return service.addConsumer<OnStreamState>(
            OnStreamState.StartStreaming(dataTypeId),
        ) { event ->
            onState(event.state)
        }
    }

    private fun addDataPointConsumer(
        service: KarooSystemService,
        dataTypeId: String,
        onDataPoint: (DataPoint?) -> Unit,
    ): String {
        return addStreamStateConsumer(service, dataTypeId) { state ->
            val dp = (state as? StreamState.Streaming)?.dataPoint
            onDataPoint(dp)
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

        val clockText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

        val telemetry = RawTelemetryInput(
            rideState = rideState,
            isMetricUnits = isMetricUnits,
            isMetricElevation = isMetricElevation,
            isMetricTemperature = isMetricTemperature,
            isSystemNightMode = isSystemNightMode,
            ftpWatts = ftpWatts,
            riderWeightKg = riderWeightKg,
            maxHrBpm = maxHrBpm,
            powerZones = powerZones,
            heartRateZones = heartRateZones,
            power1sWatts = power1sWatts,
            isPower1sAvailable = power1sAvailable && power1sWatts != null,
            power3sWatts = effectivePower,
            isPowerAvailable = effectivePowerAvail,
            power5sWatts = power5sWatts,
            isPower5sAvailable = power5sAvailable && power5sWatts != null,
            power10sWatts = power10sWatts,
            isPower10sAvailable = power10sAvailable && power10sWatts != null,
            power30sWatts = power30sWatts,
            isPower30sAvailable = power30sAvailable && power30sWatts != null,
            power20mWatts = power20mWatts,
            isPower20mAvailable = power20mAvailable && power20mWatts != null,
            power1hrWatts = power1hrWatts,
            isPower1hrAvailable = power1hrAvailable && power1hrWatts != null,
            avgPowerWatts = avgPowerWatts,
            isAvgPowerAvailable = avgPowerAvailable && avgPowerWatts != null,
            normalizedPowerWatts = normalizedPowerWatts,
            isNormalizedPowerAvailable = normalizedPowerAvailable && normalizedPowerWatts != null,
            powerToWeightWkg = powerToWeightWkg,
            percentFtp = percentFtp,
            intensityFactor = intensityFactor,
            tss = tss,
            energyKj = energyKj,
            heartRateBpm = heartRateBpm,
            isHeartRateAvailable = hrAvailable && heartRateBpm != null,
            avgHrBpm = avgHrBpm,
            isAvgHrAvailable = avgHrAvailable && avgHrBpm != null,
            lapAvgHrBpm = lapAvgHrBpm,
            isLapAvgHrAvailable = lapAvgHrAvailable && lapAvgHrBpm != null,
            percentMaxHr = percentMaxHr,
            cadence1sRpm = cadence1sRpm,
            isCadence1sAvailable = cadence1sAvailable && cadence1sRpm != null,
            cadence3sRpm = effectiveCadence,
            isCadenceAvailable = effectiveCadenceAvail,
            cadence5sRpm = cadence5sRpm,
            isCadence5sAvailable = cadence5sAvailable && cadence5sRpm != null,
            cadence10sRpm = cadence10sRpm,
            isCadence10sAvailable = cadence10sAvailable && cadence10sRpm != null,
            avgCadenceRpm = avgCadenceRpm,
            isAvgCadenceAvailable = avgCadenceAvailable && avgCadenceRpm != null,
            lapAvgPowerWatts = lapAvgPowerWatts,
            isLapAvgPowerAvailable = lapAvgPowerAvailable && lapAvgPowerWatts != null,
            lapNpWatts = lapNpWatts,
            isLapNpAvailable = lapNpAvailable && lapNpWatts != null,
            speedMps = speedMps,
            isSpeedAvailable = speedAvailable && speedMps != null,
            speed3sMps = speed3sMps,
            isSpeed3sAvailable = speed3sAvailable && speed3sMps != null,
            speed5sMps = speed5sMps,
            isSpeed5sAvailable = speed5sAvailable && speed5sMps != null,
            speed10sMps = speed10sMps,
            isSpeed10sAvailable = speed10sAvailable && speed10sMps != null,
            avgSpeedMps = avgSpeedMps,
            isAvgSpeedAvailable = avgSpeedAvailable && avgSpeedMps != null,
            distanceMeters = distanceMeters,
            lapDistanceMeters = lapDistanceMeters,
            distanceToDestMeters = distanceToDestMeters,
            rideTimeMs = rideTimeMs,
            elapsedTimeMs = elapsedTimeMs,
            lapElapsedMs = lapElapsedMs,
            clockTimeText = clockText,
            gradePercent = gradePercent,
            elevationGainMeters = elevationGainMeters,
            altitudeMeters = altitudeMeters,
            vamMetersPerHour = vamMetersPerHour,
            batteryPercent = batteryPercent,
            temperatureCelsius = temperatureCelsius,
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
