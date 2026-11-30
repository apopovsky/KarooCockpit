package com.karoocockpit.simulator

import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.size
import com.itl.karoo.simulator.KarooSimulatorPlugin
import com.itl.karoo.simulator.SimulatorController
import com.itl.karoo.simulator.SimulatorRideState
import com.itl.karoo.simulator.SimulatorState
import com.karoocockpit.domain.CockpitEngine
import com.karoocockpit.domain.CockpitFormatter
import com.karoocockpit.domain.CockpitSettings
import com.karoocockpit.domain.CockpitSnapshot
import com.karoocockpit.domain.PrimaryMetricType
import com.karoocockpit.domain.RampTracker
import com.karoocockpit.domain.RawTelemetryInput
import com.karoocockpit.domain.RawWorkoutInput
import com.karoocockpit.domain.RideRecordingState
import com.karoocockpit.domain.StepMetricAccumulator
import com.karoocockpit.domain.ThemePreference
import com.karoocockpit.domain.TypedTargetInput
import com.karoocockpit.domain.WorkoutPlayState
import com.karoocockpit.domain.ZoneBound
import com.karoocockpit.render.CockpitRenderer
import kotlin.math.roundToInt

class CockpitSimulatorPlugin : KarooSimulatorPlugin {

    override val name: String = "Karoo Cockpit"

    private enum class SimMode(val label: String) {
        NORMAL("Normal Ride"),
        ANTELOPE_PWR("Antelope +2 (PWR)"),
        HR_WORKOUT("HR Workout"),
    }

    private data class SimStep(
        val label: String,
        val durationSec: Long, // -1 for Until LAP
        val isPower: Boolean,
        val minVal: Double?,
        val maxVal: Double?,
        val singleVal: Double?,
        val isRamp: Boolean = false,
        val repeatCurrent: Int? = null,
        val repeatTotal: Int? = null,
    )

    private val antelopeSteps = listOf(
        SimStep("Warmup Ramp", durationSec = 540L, isPower = true, minVal = 120.0, maxVal = 228.0, singleVal = 120.0, isRamp = true),
        SimStep("Recovery", durationSec = 300L, isPower = true, minVal = 1.0, maxVal = 96.0, singleVal = 96.0),
        SimStep("Until LAP", durationSec = -1L, isPower = true, minVal = null, maxVal = null, singleVal = null),
        SimStep("Threshold 1/4", durationSec = 600L, isPower = true, minVal = 216.0, maxVal = 236.0, singleVal = 226.0, repeatCurrent = 1, repeatTotal = 4),
        SimStep("Recovery", durationSec = 360L, isPower = true, minVal = 1.0, maxVal = 120.0, singleVal = 120.0),
    )

    private val hrSteps = listOf(
        SimStep("Z2 Warmup", durationSec = 300L, isPower = false, minVal = 125.0, maxVal = 135.0, singleVal = 130.0),
        SimStep("Tempo HR", durationSec = 600L, isPower = false, minVal = 145.0, maxVal = 152.0, singleVal = 148.0),
        SimStep("Easy Spin", durationSec = 240L, isPower = false, minVal = 120.0, maxVal = 132.0, singleVal = 126.0),
    )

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

    private var controllerRef: SimulatorController? = null
    private var simMode by mutableStateOf(SimMode.ANTELOPE_PWR)
    private var stepIndex by mutableIntStateOf(3) // Start on Threshold 1/4 for immediate vivid feedback
    private var stepElapsedSec by mutableLongStateOf(42L)
    private var difficultyScale by mutableDoubleStateOf(1.0)
    private var workoutPaused by mutableStateOf(false)
    private var cadenceTargetEnabled by mutableStateOf(false)

    private var isNightMode by mutableStateOf(true)
    private var forceHalfLayout by mutableStateOf(false)
    private var isPowerConnected by mutableStateOf(true)
    private var isHrConnected by mutableStateOf(true)
    private var isCadConnected by mutableStateOf(true)
    private var hrSliderBpm by mutableIntStateOf(148)

    private val stepPowerAcc = StepMetricAccumulator()
    private val stepHrAcc = StepMetricAccumulator()
    private val lapPowerAcc = StepMetricAccumulator()
    private val rampTracker = RampTracker()
    private var lastElapsedSec = 0L
    private var lastPowerWatts = 225.0
    private var lastRideState = SimulatorRideState.RECORDING
    private var skipNextPhysicsStep = false

    private var snapshotState by mutableStateOf(CockpitSnapshot())

    override fun onInit(context: Context) {
        lapPowerAcc.updateStep("lap-0")
        stepPowerAcc.updateStep("step-$stepIndex")
        stepHrAcc.updateStep("step-$stepIndex")
        rebuildSnapshot(SimulatorRideState.RECORDING, lastPowerWatts)
    }

    override fun onTick(elapsedSeconds: Long, powerWatts: Double, rideState: SimulatorRideState) {
        lastPowerWatts = powerWatts
        lastRideState = rideState

        if (skipNextPhysicsStep) {
            skipNextPhysicsStep = false
            lastElapsedSec = elapsedSeconds
            rebuildSnapshot(rideState, powerWatts)
            return
        }

        val dtSec = if (elapsedSeconds > lastElapsedSec) {
            (elapsedSeconds - lastElapsedSec).coerceAtMost(30L)
        } else {
            0L
        }
        lastElapsedSec = elapsedSeconds

        val activeSteps = activeStepList()
        if (
            simMode != SimMode.NORMAL &&
            activeSteps != null &&
            rideState == SimulatorRideState.RECORDING &&
            !workoutPaused &&
            dtSec > 0L
        ) {
            val curStep = activeSteps[stepIndex]
            if (curStep.durationSec > 0L) {
                stepElapsedSec += dtSec
                if (stepElapsedSec >= curStep.durationSec) {
                    if (stepIndex < activeSteps.lastIndex) {
                        jumpToStep(stepIndex + 1)
                    } else {
                        stepElapsedSec = curStep.durationSec
                    }
                }
            }
        }

        val simNowMs = System.currentTimeMillis() + elapsedSeconds * 1000L
        val recording = rideState == SimulatorRideState.RECORDING
        val workoutActive = recording && !workoutPaused && simMode != SimMode.NORMAL

        lapPowerAcc.onSample(
            value = if (isPowerConnected) powerWatts else null,
            isAvailable = isPowerConnected,
            isActive = recording,
            nowMs = simNowMs,
        )

        val effectiveHr = resolveSimHr(powerWatts)
        stepPowerAcc.onSample(
            value = if (isPowerConnected) powerWatts else null,
            isAvailable = isPowerConnected,
            isActive = workoutActive,
            nowMs = simNowMs,
        )
        stepHrAcc.onSample(
            value = if (isHrConnected) effectiveHr.toDouble() else null,
            isAvailable = isHrConnected,
            isActive = workoutActive,
            nowMs = simNowMs,
        )

        rebuildSnapshot(rideState, powerWatts)
    }

    override fun onReset() {
        lastElapsedSec = 0L
        stepElapsedSec = 0L
        workoutPaused = false
        lapPowerAcc.reset()
        lapPowerAcc.updateStep("lap-0")
        stepPowerAcc.reset()
        stepHrAcc.reset()
        rampTracker.reset()
        stepPowerAcc.updateStep("step-$stepIndex")
        stepHrAcc.updateStep("step-$stepIndex")
        rebuildSnapshot(SimulatorRideState.RECORDING, lastPowerWatts)
    }

    private fun activeStepList(): List<SimStep>? = when (simMode) {
        SimMode.NORMAL -> null
        SimMode.ANTELOPE_PWR -> antelopeSteps
        SimMode.HR_WORKOUT -> hrSteps
    }

    private fun jumpToStep(nextIdx: Int) {
        val steps = activeStepList() ?: return
        stepIndex = nextIdx.coerceIn(0, steps.lastIndex)
        stepElapsedSec = 0L
        val key = "step-$stepIndex"
        stepPowerAcc.updateStep(key, forceReset = true)
        stepHrAcc.updateStep(key, forceReset = true)
        rampTracker.reset()
    }

    private fun resolveSimHr(powerWatts: Double): Int {
        return if (simMode == SimMode.HR_WORKOUT) {
            hrSliderBpm
        } else {
            (118 + (powerWatts * 0.19).roundToInt()).coerceIn(90, 186)
        }
    }

    private fun refreshUiNow() {
        rebuildSnapshot(lastRideState, lastPowerWatts)
        skipNextPhysicsStep = true
        controllerRef?.triggerTick()
    }

    private fun rebuildSnapshot(rideState: SimulatorRideState, powerWatts: Double) {
        val simCad = if (isCadConnected && powerWatts > 5.0) {
            (72 + (powerWatts / 13.0).roundToInt()).coerceIn(60, 112)
        } else if (isCadConnected) {
            0
        } else {
            null
        }
        val simHr = if (isHrConnected) resolveSimHr(powerWatts) else null
        val livePower = if (isPowerConnected) powerWatts.roundToInt() else null
        val speedMps = if (rideState == SimulatorRideState.RECORDING && powerWatts > 5.0) {
            (5.5 + powerWatts / 55.0).coerceIn(4.0, 14.5)
        } else if (rideState == SimulatorRideState.RECORDING) {
            0.0
        } else {
            0.0
        }

        val telemetry = RawTelemetryInput(
            rideState = when (rideState) {
                SimulatorRideState.RECORDING -> RideRecordingState.RECORDING
                SimulatorRideState.PAUSED -> RideRecordingState.PAUSED
                SimulatorRideState.IDLE -> RideRecordingState.IDLE
            },
            isMetricUnits = true,
            isSystemNightMode = isNightMode,
            ftpWatts = 240,
            powerZones = powerZones,
            heartRateZones = hrZones,
            power3sWatts = livePower,
            isPowerAvailable = isPowerConnected,
            heartRateBpm = simHr,
            isHeartRateAvailable = isHrConnected,
            cadence3sRpm = simCad,
            isCadenceAvailable = isCadConnected,
            lapAvgPowerWatts = if (isPowerConnected) lapPowerAcc.currentAverage ?: livePower else null,
            isLapAvgPowerAvailable = isPowerConnected,
            lapNpWatts = if (isPowerConnected) ((lapPowerAcc.currentAverage ?: livePower ?: 0) * 1.04).roundToInt() else null,
            isLapNpAvailable = isPowerConnected,
            speedMps = speedMps,
            isSpeedAvailable = true,
            lapElapsedMs = lastElapsedSec * 1000L,
        )

        val steps = activeStepList()
        val workout = if (steps == null) {
            RawWorkoutInput(workoutState = WorkoutPlayState.NONE)
        } else {
            val step = steps[stepIndex]
            val remSec = if (step.durationSec < 0L) -1L else (step.durationSec - stepElapsedSec).coerceAtLeast(0L)
            val totalRemSec = steps.drop(stepIndex + 1).sumOf { if (it.durationSec > 0L) it.durationSec else 60L } +
                if (remSec > 0L) remSec else 0L

            val scaledMin = step.minVal?.let { if (step.isPower) it * difficultyScale else it }
            val scaledMax = step.maxVal?.let { if (step.isPower) it * difficultyScale else it }
            val scaledVal = if (step.isRamp && scaledMin != null && scaledMax != null && step.durationSec > 0L) {
                val frac = (stepElapsedSec.toDouble() / step.durationSec.toDouble()).coerceIn(0.0, 1.0)
                scaledMin + (scaledMax - scaledMin) * frac
            } else {
                step.singleVal?.let { if (step.isPower) it * difficultyScale else it }
            }

            val typedTarget = if (scaledVal != null || (scaledMin != null && scaledMax != null)) {
                TypedTargetInput(
                    targetValue = scaledVal,
                    minValue = scaledMin,
                    maxValue = scaledMax,
                    difficultyMultiplier = difficultyScale,
                )
            } else {
                null
            }

            RawWorkoutInput(
                workoutState = if (workoutPaused) WorkoutPlayState.LOADED_OR_PAUSED else WorkoutPlayState.ACTIVE,
                currentStepZeroBased = stepIndex,
                stepCount = steps.size,
                setRepeatCurrent = step.repeatCurrent,
                setRepeatTotal = step.repeatTotal,
                stepRemainingMs = if (remSec < 0L) -1L else remSec * 1000L,
                stepInitialDurationMs = if (step.durationSec > 0L) step.durationSec * 1000L else null,
                workoutRemainingMs = totalRemSec * 1000L,
                difficultyMultiplier = difficultyScale,
                powerTarget = if (step.isPower) typedTarget else null,
                heartRateTarget = if (!step.isPower) typedTarget else null,
                cadenceTarget = if (cadenceTargetEnabled && typedTarget != null) {
                    TypedTargetInput(targetValue = 90.0)
                } else {
                    null
                },
            )
        }

        val lastPrimary = if (simMode == SimMode.HR_WORKOUT) PrimaryMetricType.HEART_RATE else PrimaryMetricType.POWER
        snapshotState = CockpitEngine.buildSnapshot(
            telemetry = telemetry,
            workout = workout,
            settings = CockpitSettings(
                themePreference = if (isNightMode) ThemePreference.DARK else ThemePreference.LIGHT,
            ),
            rampTracker = rampTracker,
            lastWorkoutPrimaryMetric = lastPrimary,
            stepAvgPowerWatts = stepPowerAcc.currentAverage,
            stepAvgHrBpm = stepHrAcc.currentAverage,
        )
    }

    @Composable
    override fun GlanceFieldContent(state: SimulatorState, viewSizePx: Pair<Int, Int>) {
        val snap = snapshotState
        val isForcedHalf = forceHalfLayout && viewSizePx.second >= 500
        val wPx = if (isForcedHalf) 480 else viewSizePx.first
        val hPx = if (isForcedHalf) 350 else viewSizePx.second

        val widthDp = (wPx / 2f).dp
        val heightDp = (hPx / 2f).dp

        val bitmap = when {
            hPx >= 500 -> CockpitRenderer.renderFullPage(snap, wPx, hPx, isNightMode)
            hPx >= 220 && wPx >= 340 -> CockpitRenderer.renderHalfPage(snap, wPx, hPx, isNightMode)
            else -> CockpitRenderer.renderSingleField(
                snap, wPx, hPx, isWideSlot = wPx > 300, isNightMode = isNightMode,
            )
        }

        Box(modifier = GlanceModifier.size(widthDp, heightDp)) {
            Image(
                provider = ImageProvider(bitmap),
                contentDescription = "Karoo Cockpit",
                modifier = GlanceModifier.fillMaxSize(),
            )
        }
    }

    @Composable
    override fun ExtraControls(simulatorState: SimulatorState, controller: SimulatorController) {
        controllerRef = controller
        val steps = activeStepList()
        val curStepLabel = steps?.getOrNull(stepIndex)?.label ?: "Free Ride"

        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1A222B)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Header + Day/Night + Half Layout
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${simMode.label} • $curStepLabel",
                            fontSize = 14.sp,
                            color = Color.White,
                        )
                        Text(
                            text = "Target: ${snapshotState.targetRangeText ?: "Free Ride"} • Scale ${(difficultyScale * 100).roundToInt()}%",
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = {
                                isNightMode = !isNightMode
                                refreshUiNow()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp),
                        ) {
                            Text(if (isNightMode) "☀ Light" else "🌙 Dark", fontSize = 11.sp, color = Color.White)
                        }
                        OutlinedButton(
                            onClick = {
                                forceHalfLayout = !forceHalfLayout
                                refreshUiNow()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp),
                        ) {
                            Text(if (forceHalfLayout) "Full" else "Half", fontSize = 11.sp, color = Color.White)
                        }
                    }
                }

                // Mode selector
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SimMode.entries.forEach { mode ->
                        FilterChip(
                            selected = simMode == mode,
                            onClick = {
                                simMode = mode
                                workoutPaused = false
                                stepIndex = if (mode == SimMode.ANTELOPE_PWR) 3 else 1
                                stepElapsedSec = 0L
                                stepPowerAcc.reset()
                                stepHrAcc.reset()
                                rampTracker.reset()
                                refreshUiNow()
                            },
                            label = { Text(mode.label, fontSize = 11.sp) },
                        )
                    }
                }

                // Workout step & difficulty controls
                if (steps != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AssistChip(
                            onClick = {
                                jumpToStep((stepIndex - 1).coerceAtLeast(0))
                                refreshUiNow()
                            },
                            label = { Text("◀ Prev", fontSize = 11.sp) },
                        )
                        AssistChip(
                            onClick = {
                                jumpToStep((stepIndex + 1).coerceAtMost(steps.lastIndex))
                                refreshUiNow()
                            },
                            label = { Text("Next ▶", fontSize = 11.sp) },
                        )
                        AssistChip(
                            onClick = {
                                difficultyScale = (difficultyScale - 0.05).coerceAtLeast(0.50)
                                refreshUiNow()
                            },
                            label = { Text("-5%", fontSize = 11.sp) },
                        )
                        AssistChip(
                            onClick = {
                                difficultyScale = 1.0
                                refreshUiNow()
                            },
                            label = { Text("100%", fontSize = 11.sp) },
                        )
                        AssistChip(
                            onClick = {
                                difficultyScale = (difficultyScale + 0.05).coerceAtMost(1.50)
                                refreshUiNow()
                            },
                            label = { Text("+5%", fontSize = 11.sp) },
                        )
                        FilterChip(
                            selected = workoutPaused,
                            onClick = {
                                workoutPaused = !workoutPaused
                                refreshUiNow()
                            },
                            label = { Text(if (workoutPaused) "Wkt Paused" else "Pause Wkt", fontSize = 11.sp) },
                        )
                        FilterChip(
                            selected = cadenceTargetEnabled,
                            onClick = {
                                cadenceTargetEnabled = !cadenceTargetEnabled
                                refreshUiNow()
                            },
                            label = { Text(if (cadenceTargetEnabled) "Cad Tgt 90" else "Cad Free", fontSize = 11.sp) },
                        )
                    }
                }

                // HR slider when in HR Workout mode
                if (simMode == SimMode.HR_WORKOUT) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Simulated Heart Rate: $hrSliderBpm bpm",
                            fontSize = 12.sp,
                            color = Color(0xFFFACC15),
                        )
                        Slider(
                            value = hrSliderBpm.toFloat(),
                            onValueChange = {
                                hrSliderBpm = it.roundToInt()
                                refreshUiNow()
                            },
                            valueRange = 100f..185f,
                        )
                    }
                }

                // Sensor dropout toggles
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = isPowerConnected,
                        onClick = {
                            isPowerConnected = !isPowerConnected
                            controller.setSensorConnected(isPowerConnected)
                            refreshUiNow()
                        },
                        label = { Text(if (isPowerConnected) "PWR ON" else "PWR OFF", fontSize = 11.sp) },
                    )
                    FilterChip(
                        selected = isHrConnected,
                        onClick = {
                            isHrConnected = !isHrConnected
                            refreshUiNow()
                        },
                        label = { Text(if (isHrConnected) "HR ON" else "HR OFF", fontSize = 11.sp) },
                    )
                    FilterChip(
                        selected = isCadConnected,
                        onClick = {
                            isCadConnected = !isCadConnected
                            refreshUiNow()
                        },
                        label = { Text(if (isCadConnected) "CAD ON" else "CAD OFF", fontSize = 11.sp) },
                    )
                }
            }
        }
    }

    override fun getTelemetrySummary(): String {
        val snap = snapshotState
        val step = if (snap.currentStepOneBased != null && snap.stepCount != null) {
            "Step ${snap.currentStepOneBased}/${snap.stepCount}"
        } else {
            "Free"
        }
        val rem = CockpitFormatter.formatDurationMs(snap.stepRemainingMs)
        return "$step ($rem) | Target: ${snap.targetRangeText ?: "—"} | Status: ${snap.statusPillText ?: "—"}"
    }
}
