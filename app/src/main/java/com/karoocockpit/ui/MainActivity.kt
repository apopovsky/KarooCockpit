package com.karoocockpit.ui

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.karoocockpit.R
import com.karoocockpit.data.CockpitSettingsStore
import com.karoocockpit.domain.CockpitEngine
import com.karoocockpit.domain.CockpitPreset
import com.karoocockpit.domain.CockpitSettings
import com.karoocockpit.domain.DemoCockpitProvider
import com.karoocockpit.domain.DemoCockpitProvider.DemoScenario
import com.karoocockpit.domain.NormalPrimaryMetric
import com.karoocockpit.domain.PowerSmoothing
import com.karoocockpit.domain.ShortSmoothing
import com.karoocockpit.domain.SwapTransitionEffect
import com.karoocockpit.domain.ThemePreference
import com.karoocockpit.domain.TileCategory
import com.karoocockpit.domain.TileMetric
import com.karoocockpit.domain.toTileMetric
import com.karoocockpit.render.CockpitRenderer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Settings & Static Preview UI matching KarooGFCompanion's dark-card layout,
 * high-contrast typography, pill steppers, and bottom-left floating Back FAB.
 */
class MainActivity : ComponentActivity() {

    private lateinit var settingsStore: CockpitSettingsStore
    private lateinit var previewImage: ImageView
    private lateinit var previewHintText: TextView
    private lateinit var scenarioValueText: TextView
    private lateinit var presetValueText: TextView
    private lateinit var presetDescText: TextView
    private lateinit var normalPrimaryText: TextView
    private lateinit var primarySmoothingContainer: LinearLayout
    private lateinit var primarySmoothingSlider: KarooSmoothingSlider
    private lateinit var tapToFocusText: TextView
    private lateinit var tabNormalBtn: Button
    private lateinit var tabWorkoutBtn: Button
    private lateinit var gridHintText: TextView
    private lateinit var tileReorderGrid: NormalTileReorderGrid
    private lateinit var resetTilesBtn: Button
    private lateinit var themeValueText: TextView
    private lateinit var workoutPowerSmoothingSlider: KarooSmoothingSlider
    private lateinit var powerTolText: TextView
    private lateinit var hrTolText: TextView
    private lateinit var cadTolText: TextView
    private lateinit var cadMinText: TextView
    private lateinit var cadMaxText: TextView

    private var selectedScenario: DemoScenario = DemoScenario.NORMAL_RIDE
    private var editingWorkoutGrid: Boolean = false
    private var previewActivePrimary: NormalPrimaryMetric? = null
    private var previewSwapEffect: SwapTransitionEffect? = null
    private var previewAnimJob: Job? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settingsStore = CockpitSettingsStore.getInstance(this)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0B0D10"))
            isFillViewport = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(14)
            setPadding(pad, dp(16), pad, dp(76))
        }
        scroll.addView(root)

        // Header
        root.addView(TextView(this).apply {
            text = getString(R.string.settings_title)
            setTextColor(Color.parseColor("#14C23A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
            typeface = Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = getString(R.string.settings_subtitle)
            setTextColor(Color.parseColor("#9CA3AF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(2), 0, dp(12))
        })

        // Static Preview Card
        val previewCard = createCardContainer()
        previewCard.addView(sectionHeader(getString(R.string.section_preview)))
        scenarioValueText = addStepperRow(
            parent = previewCard,
            title = getString(R.string.preview_scenario_title),
            subtitle = getString(R.string.preview_scenario_subtitle),
            onMinus = { cycleScenario(-1) },
            onPlus = { cycleScenario(+1) },
            minusLabel = "◀",
            plusLabel = "▶",
            withDivider = false,
        )

        val previewFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                dp(180),
                dp(300),
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(4)
                bottomMargin = dp(4)
            }
            setPadding(dp(2), dp(2), dp(2), dp(2))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0B0D10"))
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), Color.parseColor("#2A303B"))
            }
        }
        previewImage = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setOnTouchListener { v, event ->
                if (event.actionMasked == MotionEvent.ACTION_UP &&
                    selectedScenario == DemoScenario.NORMAL_RIDE &&
                    v.width > 0 && v.height > 0
                ) {
                    val normY = event.y / v.height.toFloat()
                    if (normY >= 0.467f) {
                        val col = ((event.x / v.width.toFloat()) * 3f).toInt().coerceIn(0, 2)
                        val row = (((normY - 0.467f) / 0.533f) * 2f).toInt().coerceIn(0, 1)
                        onPreviewTileTapped(row * 3 + col)
                    }
                }
                true
            }
        }
        previewFrame.addView(previewImage)
        previewCard.addView(previewFrame)
        previewHintText = TextView(this).apply {
            text = getString(R.string.preview_tap_hint)
            setTextColor(Color.parseColor("#9CA3AF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
        }
        previewCard.addView(previewHintText)
        root.addView(previewCard)

        // Dial, Presets & Customizable Tiles Card
        val normalCard = createCardContainer().apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = dp(12)
        }
        normalCard.addView(sectionHeader(getString(R.string.section_normal_mode)))

        presetValueText = addStepperRow(
            parent = normalCard,
            title = getString(R.string.preset_title),
            subtitle = getString(R.string.preset_subtitle),
            onMinus = { cyclePreset(-1) },
            onPlus = { cyclePreset(+1) },
            minusLabel = "◀",
            plusLabel = "▶",
            withDivider = false,
        )
        presetDescText = TextView(this).apply {
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(8))
        }
        normalCard.addView(presetDescText)
        normalCard.addView(dividerView())

        normalPrimaryText = addStepperRow(
            parent = normalCard,
            title = getString(R.string.normal_primary_title),
            subtitle = getString(R.string.normal_primary_subtitle),
            onMinus = { cycleDefaultNormalPrimary(-1) },
            onPlus = { cycleDefaultNormalPrimary(+1) },
            minusLabel = "◀",
            plusLabel = "▶",
            withDivider = false,
        )

        primarySmoothingContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(2), 0, dp(8))
            addView(TextView(context).apply {
                text = getString(R.string.smoothing_label)
                setTextColor(Color.parseColor("#94A3B8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(2), 0, 0, dp(2))
            })
            primarySmoothingSlider = KarooSmoothingSlider(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                )
            }
            addView(primarySmoothingSlider)
        }
        normalCard.addView(primarySmoothingContainer)
        normalCard.addView(dividerView())

        tapToFocusText = addStepperRow(
            parent = normalCard,
            title = getString(R.string.tap_to_focus_title),
            subtitle = getString(R.string.tap_to_focus_subtitle),
            onMinus = { settingsStore.update { it.copy(tapToFocusEnabled = !it.tapToFocusEnabled) } },
            onPlus = { settingsStore.update { it.copy(tapToFocusEnabled = !it.tapToFocusEnabled) } },
            minusLabel = "◀",
            plusLabel = "▶",
        )

        normalCard.addView(TextView(this).apply {
            text = getString(R.string.tile_customize_title)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(10), 0, dp(4))
        })

        // 2-tab switcher: Free Ride vs Workout
        val tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(38),
            ).apply { bottomMargin = dp(6) }
        }
        tabNormalBtn = Button(this).apply {
            text = getString(R.string.tab_free_ride)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                rightMargin = dp(4)
            }
            setOnClickListener { selectGridTab(workout = false) }
        }
        tabWorkoutBtn = Button(this).apply {
            text = getString(R.string.tab_workout)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                leftMargin = dp(4)
            }
            setOnClickListener { selectGridTab(workout = true) }
        }
        tabRow.addView(tabNormalBtn)
        tabRow.addView(tabWorkoutBtn)
        normalCard.addView(tabRow)

        gridHintText = TextView(this).apply {
            text = getString(R.string.tile_grid_hint)
            setTextColor(Color.parseColor("#9CA3AF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(0, 0, 0, dp(8))
        }
        normalCard.addView(gridHintText)

        tileReorderGrid = NormalTileReorderGrid(
            context = this,
            onOrderChanged = { newOrder ->
                if (editingWorkoutGrid) {
                    settingsStore.update { it.copy(workoutTileOrder = newOrder) }
                } else {
                    settingsStore.update { it.copy(normalTileOrder = newOrder) }
                }
            },
            onSlotTapped = { slotIndex ->
                showMetricPickerDialog(slotIndex)
            },
        )
        normalCard.addView(tileReorderGrid)

        resetTilesBtn = Button(this).apply {
            text = getString(R.string.btn_reset_normal)
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(36),
            ).apply { topMargin = dp(8) }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E242E"))
                cornerRadius = dp(8).toFloat()
                setStroke(dp(1), Color.parseColor("#374151"))
            }
            setOnClickListener {
                if (editingWorkoutGrid) {
                    settingsStore.update { it.copy(workoutTileOrder = CockpitSettings.DEFAULT_WORKOUT_TILE_ORDER) }
                } else {
                    settingsStore.update { s ->
                        s.copy(
                            normalTileOrder = CockpitSettings.resolveNormalHomeSlots(
                                s.defaultNormalPrimary,
                                CockpitSettings.DEFAULT_NORMAL_TILE_ORDER,
                            ),
                        )
                    }
                }
            }
        }
        normalCard.addView(resetTilesBtn)
        root.addView(normalCard)

        // Extension Settings Card
        val configCard = createCardContainer().apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = dp(12)
        }
        configCard.addView(sectionHeader(getString(R.string.section_extension_settings)))

        themeValueText = addStepperRow(
            parent = configCard,
            title = getString(R.string.theme_title),
            subtitle = getString(R.string.theme_subtitle),
            onMinus = { cycleTheme(-1) },
            onPlus = { cycleTheme(+1) },
            minusLabel = "◀",
            plusLabel = "▶",
        )

        val workoutSmoothingRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, dp(8))
            addView(TextView(context).apply {
                text = getString(R.string.workout_power_smoothing_title)
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.DEFAULT_BOLD
            })
            addView(TextView(context).apply {
                text = getString(R.string.workout_power_smoothing_subtitle)
                setTextColor(Color.parseColor("#9CA3AF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, dp(2), 0, dp(6))
            })
            workoutPowerSmoothingSlider = KarooSmoothingSlider(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                )
            }
            addView(workoutPowerSmoothingSlider)
        }
        configCard.addView(workoutSmoothingRow)
        configCard.addView(dividerView())

        powerTolText = addStepperRow(
            parent = configCard,
            title = getString(R.string.power_tol_title),
            subtitle = getString(R.string.power_tol_subtitle),
            onMinus = { settingsStore.update { it.copy(powerToleranceWatts = it.powerToleranceWatts - 5) } },
            onPlus = { settingsStore.update { it.copy(powerToleranceWatts = it.powerToleranceWatts + 5) } },
        )

        hrTolText = addStepperRow(
            parent = configCard,
            title = getString(R.string.hr_tol_title),
            subtitle = getString(R.string.hr_tol_subtitle),
            onMinus = { settingsStore.update { it.copy(hrToleranceBpm = it.hrToleranceBpm - 1) } },
            onPlus = { settingsStore.update { it.copy(hrToleranceBpm = it.hrToleranceBpm + 1) } },
        )

        cadTolText = addStepperRow(
            parent = configCard,
            title = getString(R.string.cad_tol_title),
            subtitle = getString(R.string.cad_tol_subtitle),
            onMinus = { settingsStore.update { it.copy(cadenceToleranceRpm = it.cadenceToleranceRpm - 1) } },
            onPlus = { settingsStore.update { it.copy(cadenceToleranceRpm = it.cadenceToleranceRpm + 1) } },
        )

        cadMinText = addStepperRow(
            parent = configCard,
            title = getString(R.string.cad_min_title),
            subtitle = getString(R.string.cad_min_subtitle),
            onMinus = { settingsStore.update { it.copy(cadenceGreenMin = it.cadenceGreenMin - 5) } },
            onPlus = { settingsStore.update { it.copy(cadenceGreenMin = it.cadenceGreenMin + 5) } },
        )

        cadMaxText = addStepperRow(
            parent = configCard,
            title = getString(R.string.cad_max_title),
            subtitle = getString(R.string.cad_max_subtitle),
            onMinus = { settingsStore.update { it.copy(cadenceGreenMax = it.cadenceGreenMax - 5) } },
            onPlus = { settingsStore.update { it.copy(cadenceGreenMax = it.cadenceGreenMax + 5) } },
            withDivider = false,
        )

        root.addView(configCard)

        // Setup Help Card
        val helpCard = createCardContainer().apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = dp(12)
        }
        helpCard.addView(sectionHeader(getString(R.string.section_setup_help)))
        helpCard.addView(TextView(this).apply {
            text = getString(R.string.setup_help_body)
            setTextColor(Color.parseColor("#D1D5DB"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, dp(6), 0, 0)
        })
        root.addView(helpCard)

        // Root container + Bottom-Left Floating Back FAB (exact KarooGFCompanion pattern)
        val container = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#0B0D10"))
        }
        container.addView(
            scroll,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )

        val backFab = FrameLayout(this).apply {
            val fabW = dp(52)
            val fabH = dp(50)
            layoutParams = FrameLayout.LayoutParams(fabW, fabH).apply {
                gravity = Gravity.BOTTOM or Gravity.START
                bottomMargin = dp(12)
                leftMargin = 0
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                val r = dp(25).toFloat()
                cornerRadii = floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f)
                setStroke(dp(1), Color.parseColor("#38BDF8"))
            }
            isClickable = true
            isFocusable = true
            elevation = dp(8).toFloat()

            addView(TextView(context).apply {
                text = "←"
                setTextColor(Color.parseColor("#14C23A"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ).apply { rightMargin = dp(4) }
            })
            setOnClickListener { finish() }
        }
        container.addView(backFab)
        setContentView(container)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                settingsStore.settings.collect { settings ->
                    renderAll(settings)
                }
            }
        }
    }

    private fun cycleScenario(delta: Int) {
        val values = DemoScenario.entries
        val nextIdx = (selectedScenario.ordinal + delta + values.size) % values.size
        selectedScenario = values[nextIdx]
        previewSwapEffect = null
        previewAnimJob?.cancel()
        renderAll(settingsStore.settings.value)
    }

    private fun matchingPreset(settings: CockpitSettings): CockpitPreset? {
        val slots = CockpitSettings.resolveNormalHomeSlots(settings.defaultNormalPrimary, settings.normalTileOrder)
        return CockpitPreset.entries.firstOrNull { preset ->
            preset.primary == settings.defaultNormalPrimary &&
                CockpitSettings.resolveNormalHomeSlots(preset.primary, preset.tiles) == slots
        }
    }

    private fun cyclePreset(delta: Int) {
        val presets = CockpitPreset.entries
        settingsStore.update { s ->
            val current = matchingPreset(s)
            val nextIdx = if (current == null) {
                if (delta >= 0) 0 else presets.lastIndex
            } else {
                (current.ordinal + delta + presets.size) % presets.size
            }
            val nextPreset = presets[nextIdx]
            previewActivePrimary = nextPreset.primary
            previewSwapEffect = null
            CockpitSettings.withPreset(s, nextPreset)
        }
    }

    private fun selectGridTab(workout: Boolean) {
        if (editingWorkoutGrid == workout) return
        editingWorkoutGrid = workout
        if (workout && selectedScenario == DemoScenario.NORMAL_RIDE) {
            selectedScenario = DemoScenario.POWER_WORKOUT
        } else if (!workout && selectedScenario != DemoScenario.NORMAL_RIDE) {
            selectedScenario = DemoScenario.NORMAL_RIDE
        }
        renderAll(settingsStore.settings.value)
    }

    private fun showMetricPickerDialog(slotIndex: Int) {
        val settings = settingsStore.settings.value
        val currentSlots = if (editingWorkoutGrid) {
            CockpitSettings.resolveWorkoutSlots(settings.workoutTileOrder)
        } else {
            CockpitSettings.resolveNormalHomeSlots(settings.defaultNormalPrimary, settings.normalTileOrder)
        }
        val currentMetric = currentSlots.getOrNull(slotIndex) ?: return
        val excludedPrimaryTile = if (!editingWorkoutGrid) settings.defaultNormalPrimary.toTileMetric() else null

        val categories = TileCategory.entries.filter { cat ->
            editingWorkoutGrid || cat != TileCategory.WORKOUT
        }

        val dialogScroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0F1319"))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(12)
            setPadding(pad, dp(10), pad, dp(14))
        }
        dialogScroll.addView(content)

        val modeTitle = getString(if (editingWorkoutGrid) R.string.tab_workout else R.string.tab_free_ride)
        content.addView(TextView(this).apply {
            text = getString(R.string.picker_title, slotIndex + 1, modeTitle)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(8))
        })

        var dialog: AlertDialog? = null

        for (category in categories) {
            val metrics = TileMetric.entries.filter { m ->
                m.category == category &&
                    (editingWorkoutGrid || !m.workoutOnly) &&
                    m != excludedPrimaryTile &&
                    !m.isLivePowerMetric()
            }
            val includePowerCard = category == TileCategory.POWER
            if (!includePowerCard && metrics.isEmpty()) continue

            content.addView(TextView(this).apply {
                text = localizedCategoryLabel(category).uppercase()
                setTextColor(Color.parseColor("#38BDF8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, dp(10), 0, dp(4))
            })

            if (includePowerCard) {
                content.addView(
                    buildPowerSmoothingPickerCard(
                        slotIndex = slotIndex,
                        settings = settings,
                        currentSlots = currentSlots,
                        currentMetric = currentMetric,
                        onApplied = { dialog?.dismiss() },
                    ),
                )
            }

            for (metric in metrics) {
                if (metric == TileMetric.CADENCE) {
                    content.addView(
                        buildShortSmoothingPickerCard(
                            slotIndex = slotIndex,
                            metric = TileMetric.CADENCE,
                            initialSmoothing = settings.cadenceSmoothing,
                            icon = KarooSmoothingSlider.ThumbIcon.CADENCE,
                            currentSlots = currentSlots,
                            currentMetric = currentMetric,
                            onApply = { chosenSmoothing ->
                                settingsStore.update { it.copy(cadenceSmoothing = chosenSmoothing) }
                                applySlotMetricChange(slotIndex, TileMetric.CADENCE)
                                dialog?.dismiss()
                            },
                        ),
                    )
                    continue
                }
                if (metric == TileMetric.SPEED) {
                    content.addView(
                        buildShortSmoothingPickerCard(
                            slotIndex = slotIndex,
                            metric = TileMetric.SPEED,
                            initialSmoothing = settings.speedSmoothing,
                            icon = KarooSmoothingSlider.ThumbIcon.SPEED,
                            currentSlots = currentSlots,
                            currentMetric = currentMetric,
                            onApply = { chosenSmoothing ->
                                settingsStore.update { it.copy(speedSmoothing = chosenSmoothing) }
                                applySlotMetricChange(slotIndex, TileMetric.SPEED)
                                dialog?.dismiss()
                            },
                        ),
                    )
                    continue
                }

                val existingIdx = currentSlots.indexOf(metric)
                val isCurrent = metric == currentMetric
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ).apply { bottomMargin = dp(5) }
                    val padH = dp(10)
                    val padV = dp(9)
                    setPadding(padH, padV, padH, padV)
                    background = GradientDrawable().apply {
                        cornerRadius = dp(8).toFloat()
                        if (isCurrent) {
                            setColor(Color.parseColor("#132F21"))
                            setStroke(dp(1), Color.parseColor("#14C23A"))
                        } else {
                            setColor(Color.parseColor("#1B212C"))
                            setStroke(dp(1), Color.parseColor("#2E3746"))
                        }
                    }
                    isClickable = true
                    setOnClickListener {
                        applySlotMetricChange(slotIndex, metric)
                        dialog?.dismiss()
                    }
                }

                val leftCol = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                leftCol.addView(TextView(this).apply {
                    text = metric.dynamicShortLabel(settings)
                    setTextColor(if (isCurrent) Color.parseColor("#4ADE80") else Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    typeface = Typeface.DEFAULT_BOLD
                })
                leftCol.addView(TextView(this).apply {
                    text = localizedMetricName(metric)
                    setTextColor(Color.parseColor("#9CA3AF"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                })
                row.addView(leftCol)

                val badgeText = when {
                    isCurrent -> getString(R.string.picker_badge_current)
                    existingIdx >= 0 -> getString(R.string.picker_badge_swap_slot, existingIdx + 1)
                    !editingWorkoutGrid && metric.primaryEquivalent != null -> getString(R.string.tile_badge_swappable)
                    else -> ""
                }
                if (badgeText.isNotEmpty()) {
                    row.addView(TextView(this).apply {
                        text = badgeText
                        setTextColor(
                            when {
                                isCurrent -> Color.parseColor("#4ADE80")
                                existingIdx >= 0 -> Color.parseColor("#FACC15")
                                else -> Color.parseColor("#38BDF8")
                            },
                        )
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                        typeface = Typeface.DEFAULT_BOLD
                        setPadding(dp(8), 0, 0, 0)
                    })
                }
                content.addView(row)
            }
        }

        val cancelBtn = Button(this).apply {
            text = getString(R.string.btn_cancel)
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(40),
            ).apply { topMargin = dp(10) }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E242E"))
                cornerRadius = dp(8).toFloat()
                setStroke(dp(1), Color.parseColor("#374151"))
            }
            setOnClickListener { dialog?.dismiss() }
        }
        content.addView(cancelBtn)

        dialog = AlertDialog.Builder(this)
            .setView(dialogScroll)
            .create()
        dialog.show()
    }

    private fun buildPowerSmoothingPickerCard(
        slotIndex: Int,
        settings: CockpitSettings,
        currentSlots: List<TileMetric>,
        currentMetric: TileMetric,
        onApplied: () -> Unit,
    ): View {
        val useSwappablePower = !editingWorkoutGrid && settings.defaultNormalPrimary != NormalPrimaryMetric.POWER
        var selectedSmoothing = currentMetric.fixedPowerSmoothing() ?: settings.powerSmoothing

        fun resolvedTargetMetric(smoothing: PowerSmoothing): TileMetric =
            if (useSwappablePower) TileMetric.POWER else smoothing.toFixedTileMetric()

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = dp(6) }
            val padH = dp(10)
            val padV = dp(9)
            setPadding(padH, padV, padH, dp(6))
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
        }
        val leftCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleView = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val descView = TextView(this).apply {
            setTextColor(Color.parseColor("#9CA3AF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        }
        leftCol.addView(titleView)
        leftCol.addView(descView)
        headerRow.addView(leftCol)

        val badgeView = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(6), 0, dp(8), 0)
        }
        headerRow.addView(badgeView)

        val selectBtn = Button(this).apply {
            text = getString(R.string.picker_select_btn)
            setTextColor(Color.parseColor("#0B0D10"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#14C23A"))
                cornerRadius = dp(8).toFloat()
            }
        }
        headerRow.addView(selectBtn)
        card.addView(headerRow)

        val slider = KarooSmoothingSlider(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(4) }
        }
        card.addView(slider)

        fun refreshCard() {
            val targetMetric = resolvedTargetMetric(selectedSmoothing)
            val isCurrent = targetMetric == currentMetric
            val existingIdx = currentSlots.indexOf(targetMetric)
            card.background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                if (isCurrent) {
                    setColor(Color.parseColor("#132F21"))
                    setStroke(dp(1), Color.parseColor("#14C23A"))
                } else {
                    setColor(Color.parseColor("#1B212C"))
                    setStroke(dp(1), Color.parseColor("#2E3746"))
                }
            }
            titleView.text = selectedSmoothing.tileLabel
            titleView.setTextColor(if (isCurrent) Color.parseColor("#4ADE80") else Color.WHITE)
            descView.text = if (selectedSmoothing == PowerSmoothing.S0) {
                getString(R.string.smoothing_desc_instant)
            } else {
                getString(R.string.smoothing_desc_rolling, selectedSmoothing.shortLabel)
            }
            val badgeText = when {
                isCurrent -> getString(R.string.picker_badge_current)
                existingIdx >= 0 -> getString(R.string.picker_badge_swap_slot, existingIdx + 1)
                useSwappablePower -> getString(R.string.tile_badge_swappable)
                else -> ""
            }
            badgeView.text = badgeText
            badgeView.visibility = if (badgeText.isNotEmpty()) View.VISIBLE else View.GONE
            badgeView.setTextColor(
                when {
                    isCurrent -> Color.parseColor("#4ADE80")
                    existingIdx >= 0 -> Color.parseColor("#FACC15")
                    else -> Color.parseColor("#38BDF8")
                },
            )
        }

        val applyAction = {
            if (useSwappablePower) {
                settingsStore.update { it.copy(powerSmoothing = selectedSmoothing) }
                applySlotMetricChange(slotIndex, TileMetric.POWER)
            } else {
                applySlotMetricChange(slotIndex, selectedSmoothing.toFixedTileMetric())
            }
            onApplied()
        }
        headerRow.setOnClickListener { applyAction() }
        selectBtn.setOnClickListener { applyAction() }

        slider.configure(
            stopLabels = PowerSmoothing.entries.map { it.shortLabel },
            selectedIdx = selectedSmoothing.ordinal,
            icon = KarooSmoothingSlider.ThumbIcon.POWER,
        ) { idx ->
            selectedSmoothing = PowerSmoothing.entries.getOrNull(idx) ?: return@configure
            refreshCard()
        }
        refreshCard()
        return card
    }

    private fun buildShortSmoothingPickerCard(
        slotIndex: Int,
        metric: TileMetric,
        initialSmoothing: ShortSmoothing,
        icon: KarooSmoothingSlider.ThumbIcon,
        currentSlots: List<TileMetric>,
        currentMetric: TileMetric,
        onApply: (ShortSmoothing) -> Unit,
    ): View {
        var selectedSmoothing = initialSmoothing
        val isCurrent = metric == currentMetric
        val existingIdx = currentSlots.indexOf(metric)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = dp(6) }
            val padH = dp(10)
            val padV = dp(9)
            setPadding(padH, padV, padH, dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                if (isCurrent) {
                    setColor(Color.parseColor("#132F21"))
                    setStroke(dp(1), Color.parseColor("#14C23A"))
                } else {
                    setColor(Color.parseColor("#1B212C"))
                    setStroke(dp(1), Color.parseColor("#2E3746"))
                }
            }
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
        }
        val leftCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleView = TextView(this).apply {
            setTextColor(if (isCurrent) Color.parseColor("#4ADE80") else Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val descView = TextView(this).apply {
            setTextColor(Color.parseColor("#9CA3AF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        }
        leftCol.addView(titleView)
        leftCol.addView(descView)
        headerRow.addView(leftCol)

        val badgeText = when {
            isCurrent -> getString(R.string.picker_badge_current)
            existingIdx >= 0 -> getString(R.string.picker_badge_swap_slot, existingIdx + 1)
            !editingWorkoutGrid && metric.primaryEquivalent != null -> getString(R.string.tile_badge_swappable)
            else -> ""
        }
        if (badgeText.isNotEmpty()) {
            headerRow.addView(TextView(this).apply {
                text = badgeText
                setTextColor(
                    when {
                        isCurrent -> Color.parseColor("#4ADE80")
                        existingIdx >= 0 -> Color.parseColor("#FACC15")
                        else -> Color.parseColor("#38BDF8")
                    },
                )
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(6), 0, dp(8), 0)
            })
        }

        val selectBtn = Button(this).apply {
            text = getString(R.string.picker_select_btn)
            setTextColor(Color.parseColor("#0B0D10"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#14C23A"))
                cornerRadius = dp(8).toFloat()
            }
        }
        headerRow.addView(selectBtn)
        card.addView(headerRow)

        val slider = KarooSmoothingSlider(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(4) }
        }
        card.addView(slider)

        fun refreshLabels() {
            titleView.text = if (metric == TileMetric.CADENCE) {
                selectedSmoothing.cadenceTileLabel
            } else {
                selectedSmoothing.speedTileLabel
            }
            descView.text = if (selectedSmoothing == ShortSmoothing.S0) {
                getString(R.string.smoothing_desc_instant)
            } else {
                getString(R.string.smoothing_desc_rolling, selectedSmoothing.shortLabel)
            }
        }

        headerRow.setOnClickListener { onApply(selectedSmoothing) }
        selectBtn.setOnClickListener { onApply(selectedSmoothing) }

        slider.configure(
            stopLabels = ShortSmoothing.entries.map { it.shortLabel },
            selectedIdx = selectedSmoothing.ordinal,
            icon = icon,
        ) { idx ->
            selectedSmoothing = ShortSmoothing.entries.getOrNull(idx) ?: return@configure
            refreshLabels()
        }
        refreshLabels()
        return card
    }

    private fun applySlotMetricChange(slotIndex: Int, chosen: TileMetric) {
        if (editingWorkoutGrid) {
            settingsStore.update { s ->
                val slots = CockpitSettings.resolveWorkoutSlots(s.workoutTileOrder).toMutableList()
                val existingIdx = slots.indexOf(chosen)
                if (existingIdx >= 0 && existingIdx != slotIndex) {
                    val prev = slots[slotIndex]
                    slots[slotIndex] = chosen
                    slots[existingIdx] = prev
                } else {
                    slots[slotIndex] = chosen
                }
                s.copy(workoutTileOrder = slots)
            }
        } else {
            settingsStore.update { s ->
                val slots = CockpitSettings.resolveNormalHomeSlots(s.defaultNormalPrimary, s.normalTileOrder).toMutableList()
                val existingIdx = slots.indexOf(chosen)
                if (existingIdx >= 0 && existingIdx != slotIndex) {
                    val prev = slots[slotIndex]
                    slots[slotIndex] = chosen
                    slots[existingIdx] = prev
                } else {
                    slots[slotIndex] = chosen
                }
                s.copy(normalTileOrder = slots)
            }
        }
    }

    private fun cycleDefaultNormalPrimary(delta: Int) {
        val values = NormalPrimaryMetric.entries
        settingsStore.update { s ->
            val nextIdx = (s.defaultNormalPrimary.ordinal + delta + values.size) % values.size
            val nextPrimary = values[nextIdx]
            previewActivePrimary = nextPrimary
            previewSwapEffect = null
            CockpitSettings.withDefaultNormalPrimary(s, nextPrimary)
        }
    }

    private fun onPreviewTileTapped(slotIndex: Int) {
        val settings = settingsStore.settings.value
        val currentActive = previewActivePrimary ?: settings.defaultNormalPrimary
        val nextPrimary = CockpitEngine.resolveTapOnNormalSlot(
            settings = settings,
            activePrimary = currentActive,
            slotIndex = slotIndex,
        ) ?: return
        if (nextPrimary == currentActive) return

        previewActivePrimary = nextPrimary
        val badgeLabel = CockpitEngine.normalDialLabel(nextPrimary, settings)
        previewAnimJob?.cancel()
        previewAnimJob = lifecycleScope.launch {
            val frames = floatArrayOf(0.20f, 0.52f, 0.84f)
            for (progress in frames) {
                previewSwapEffect = SwapTransitionEffect(
                    sourceSlotIndex = slotIndex,
                    badgeLabel = badgeLabel,
                    progress = progress,
                )
                renderAll(settingsStore.settings.value)
                delay(75L)
            }
            previewSwapEffect = null
            renderAll(settingsStore.settings.value)
        }
    }

    private fun cycleTheme(delta: Int) {
        val values = ThemePreference.entries
        settingsStore.update { s ->
            val nextIdx = (s.themePreference.ordinal + delta + values.size) % values.size
            s.copy(themePreference = values[nextIdx])
        }
    }

    private fun renderAll(settings: CockpitSettings) {
        val sysNight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val previewNight = when (settings.themePreference) {
            ThemePreference.DARK -> true
            ThemePreference.LIGHT -> false
            ThemePreference.AUTO -> sysNight
        }
        val activePrimary = previewActivePrimary ?: settings.defaultNormalPrimary
        val demoSnap = DemoCockpitProvider.buildSnapshot(
            scenario = selectedScenario,
            settings = settings,
            isSystemNightMode = sysNight,
            activeNormalPrimary = activePrimary,
            swapTransition = previewSwapEffect,
        )
        previewImage.setImageBitmap(
            CockpitRenderer.renderFullPage(
                snapshot = demoSnap,
                widthPx = 420,
                heightPx = 700,
                isNightMode = previewNight,
            ),
        )

        previewHintText.visibility = if (selectedScenario == DemoScenario.NORMAL_RIDE && settings.tapToFocusEnabled) {
            View.VISIBLE
        } else {
            View.GONE
        }

        scenarioValueText.text = when (selectedScenario) {
            DemoScenario.NORMAL_RIDE -> getString(R.string.scenario_normal_ride)
            DemoScenario.POWER_WORKOUT -> getString(R.string.scenario_power_workout)
            DemoScenario.HR_WORKOUT -> getString(R.string.scenario_hr_workout)
            DemoScenario.RAMP_WORKOUT -> getString(R.string.scenario_ramp_workout)
            DemoScenario.UNTIL_LAP -> getString(R.string.scenario_until_lap)
        }

        val activePreset = matchingPreset(settings)
        presetValueText.text = if (activePreset != null) {
            localizedPresetName(activePreset)
        } else {
            getString(R.string.preset_custom)
        }
        presetDescText.text = if (activePreset != null) {
            localizedPresetDesc(activePreset)
        } else {
            getString(R.string.preset_custom_desc)
        }

        normalPrimaryText.text = when (settings.defaultNormalPrimary) {
            NormalPrimaryMetric.POWER -> if (settings.powerSmoothing == PowerSmoothing.S0) {
                getString(R.string.primary_power_instant)
            } else {
                getString(R.string.primary_power_smoothed, settings.powerSmoothing.shortLabel)
            }
            NormalPrimaryMetric.HEART_RATE -> getString(R.string.primary_heart_rate)
            NormalPrimaryMetric.CADENCE -> if (settings.cadenceSmoothing == ShortSmoothing.S0) {
                getString(R.string.primary_cadence_instant)
            } else {
                getString(R.string.primary_cadence_smoothed, settings.cadenceSmoothing.shortLabel)
            }
            NormalPrimaryMetric.SPEED -> if (settings.speedSmoothing == ShortSmoothing.S0) {
                getString(R.string.primary_speed_instant)
            } else {
                getString(R.string.primary_speed_smoothed, settings.speedSmoothing.shortLabel)
            }
        }

        when (settings.defaultNormalPrimary) {
            NormalPrimaryMetric.POWER -> {
                primarySmoothingContainer.visibility = View.VISIBLE
                primarySmoothingSlider.configure(
                    stopLabels = PowerSmoothing.entries.map { it.shortLabel },
                    selectedIdx = settings.powerSmoothing.ordinal,
                    icon = KarooSmoothingSlider.ThumbIcon.POWER,
                ) { idx ->
                    val chosen = PowerSmoothing.entries.getOrNull(idx) ?: return@configure
                    settingsStore.update { it.copy(powerSmoothing = chosen) }
                }
            }
            NormalPrimaryMetric.CADENCE -> {
                primarySmoothingContainer.visibility = View.VISIBLE
                primarySmoothingSlider.configure(
                    stopLabels = ShortSmoothing.entries.map { it.shortLabel },
                    selectedIdx = settings.cadenceSmoothing.ordinal,
                    icon = KarooSmoothingSlider.ThumbIcon.CADENCE,
                ) { idx ->
                    val chosen = ShortSmoothing.entries.getOrNull(idx) ?: return@configure
                    settingsStore.update { it.copy(cadenceSmoothing = chosen) }
                }
            }
            NormalPrimaryMetric.SPEED -> {
                primarySmoothingContainer.visibility = View.VISIBLE
                primarySmoothingSlider.configure(
                    stopLabels = ShortSmoothing.entries.map { it.shortLabel },
                    selectedIdx = settings.speedSmoothing.ordinal,
                    icon = KarooSmoothingSlider.ThumbIcon.SPEED,
                ) { idx ->
                    val chosen = ShortSmoothing.entries.getOrNull(idx) ?: return@configure
                    settingsStore.update { it.copy(speedSmoothing = chosen) }
                }
            }
            NormalPrimaryMetric.HEART_RATE -> {
                primarySmoothingContainer.visibility = View.GONE
            }
        }

        tapToFocusText.text = getString(
            if (settings.tapToFocusEnabled) R.string.tap_to_focus_enabled else R.string.tap_to_focus_disabled,
        )

        styleTabButton(tabNormalBtn, active = !editingWorkoutGrid)
        styleTabButton(tabWorkoutBtn, active = editingWorkoutGrid)
        if (editingWorkoutGrid) {
            tileReorderGrid.setTiles(
                newTiles = CockpitSettings.resolveWorkoutSlots(settings.workoutTileOrder),
                smoothing = settings.powerSmoothing,
                cadSmoothing = settings.cadenceSmoothing,
                spdSmoothing = settings.speedSmoothing,
                showSwappable = false,
            )
            resetTilesBtn.text = getString(R.string.btn_reset_workout)
        } else {
            tileReorderGrid.setTiles(
                newTiles = CockpitSettings.resolveNormalHomeSlots(settings.defaultNormalPrimary, settings.normalTileOrder),
                smoothing = settings.powerSmoothing,
                cadSmoothing = settings.cadenceSmoothing,
                spdSmoothing = settings.speedSmoothing,
                showSwappable = true,
            )
            resetTilesBtn.text = getString(R.string.btn_reset_normal)
        }

        themeValueText.text = when (settings.themePreference) {
            ThemePreference.AUTO -> getString(R.string.theme_auto)
            ThemePreference.LIGHT -> getString(R.string.theme_light)
            ThemePreference.DARK -> getString(R.string.theme_dark)
        }
        val workoutSmoothIdx = PowerSmoothing.WORKOUT_OPTIONS.indexOf(settings.workoutPowerSmoothing).coerceAtLeast(0)
        workoutPowerSmoothingSlider.configure(
            stopLabels = PowerSmoothing.WORKOUT_OPTIONS.map { it.shortLabel },
            selectedIdx = workoutSmoothIdx,
            icon = KarooSmoothingSlider.ThumbIcon.POWER,
        ) { idx ->
            val chosen = PowerSmoothing.WORKOUT_OPTIONS.getOrNull(idx) ?: return@configure
            settingsStore.update { it.copy(workoutPowerSmoothing = chosen) }
        }
        powerTolText.text = "±${settings.powerToleranceWatts} W"
        hrTolText.text = "±${settings.hrToleranceBpm} bpm"
        cadTolText.text = "±${settings.cadenceToleranceRpm} rpm"
        cadMinText.text = "${settings.cadenceGreenMin} rpm"
        cadMaxText.text = "${settings.cadenceGreenMax} rpm"
    }

    private fun localizedPresetName(preset: CockpitPreset): String = getString(
        when (preset) {
            CockpitPreset.CLASSIC_LAPS -> R.string.preset_classic_name
            CockpitPreset.FREE_RIDE -> R.string.preset_free_ride_name
            CockpitPreset.CLIMBING -> R.string.preset_climbing_name
            CockpitPreset.INDOOR -> R.string.preset_indoor_name
            CockpitPreset.HR_ENDURANCE -> R.string.preset_hr_endurance_name
        },
    )

    private fun localizedPresetDesc(preset: CockpitPreset): String = getString(
        when (preset) {
            CockpitPreset.CLASSIC_LAPS -> R.string.preset_classic_desc
            CockpitPreset.FREE_RIDE -> R.string.preset_free_ride_desc
            CockpitPreset.CLIMBING -> R.string.preset_climbing_desc
            CockpitPreset.INDOOR -> R.string.preset_indoor_desc
            CockpitPreset.HR_ENDURANCE -> R.string.preset_hr_endurance_desc
        },
    )

    private fun localizedCategoryLabel(category: TileCategory): String = getString(
        when (category) {
            TileCategory.POWER -> R.string.cat_power
            TileCategory.HR_CADENCE -> R.string.cat_hr_cadence
            TileCategory.SPEED_DISTANCE -> R.string.cat_speed_distance
            TileCategory.TIME -> R.string.cat_time
            TileCategory.CLIMBING -> R.string.cat_climbing
            TileCategory.LAP -> R.string.cat_lap
            TileCategory.WORKOUT -> R.string.cat_workout
            TileCategory.DEVICE -> R.string.cat_device
        },
    )

    private fun localizedMetricName(metric: TileMetric): String = getString(
        when (metric) {
            TileMetric.POWER -> R.string.metric_power
            TileMetric.POWER_1S -> R.string.metric_power_1s
            TileMetric.POWER_3S -> R.string.metric_power_3s
            TileMetric.POWER_5S -> R.string.metric_power_5s
            TileMetric.POWER_10S -> R.string.metric_power_10s
            TileMetric.POWER_30S -> R.string.metric_power_30s
            TileMetric.POWER_20M -> R.string.metric_power_20m
            TileMetric.POWER_1HR -> R.string.metric_power_1hr
            TileMetric.AVG_POWER -> R.string.metric_avg_power
            TileMetric.NP -> R.string.metric_np
            TileMetric.W_PER_KG -> R.string.metric_w_per_kg
            TileMetric.PERCENT_FTP -> R.string.metric_percent_ftp
            TileMetric.IF -> R.string.metric_if
            TileMetric.TSS -> R.string.metric_tss
            TileMetric.ENERGY_KJ -> R.string.metric_energy_kj
            TileMetric.HEART_RATE -> R.string.metric_heart_rate
            TileMetric.AVG_HR -> R.string.metric_avg_hr
            TileMetric.PERCENT_MAX_HR -> R.string.metric_percent_max_hr
            TileMetric.CADENCE -> R.string.metric_cadence
            TileMetric.AVG_CADENCE -> R.string.metric_avg_cadence
            TileMetric.SPEED -> R.string.metric_speed
            TileMetric.AVG_SPEED -> R.string.metric_avg_speed
            TileMetric.DISTANCE -> R.string.metric_distance
            TileMetric.DIST_REMAINING -> R.string.metric_dist_remaining
            TileMetric.RIDE_TIME -> R.string.metric_ride_time
            TileMetric.ELAPSED_TIME -> R.string.metric_elapsed_time
            TileMetric.CLOCK_TIME -> R.string.metric_clock_time
            TileMetric.GRADE -> R.string.metric_grade
            TileMetric.ELEVATION_GAIN -> R.string.metric_elevation_gain
            TileMetric.ALTITUDE -> R.string.metric_altitude
            TileMetric.VAM -> R.string.metric_vam
            TileMetric.LAP_AVG_POWER -> R.string.metric_lap_avg_power
            TileMetric.LAP_NP -> R.string.metric_lap_np
            TileMetric.LAP_TIME -> R.string.metric_lap_time
            TileMetric.LAP_AVG_HR -> R.string.metric_lap_avg_hr
            TileMetric.LAP_DISTANCE -> R.string.metric_lap_distance
            TileMetric.WORKOUT_STEP_AVG -> R.string.metric_workout_step_avg
            TileMetric.WORKOUT_REMAINING -> R.string.metric_workout_remaining
            TileMetric.BATTERY -> R.string.metric_battery
            TileMetric.TEMPERATURE -> R.string.metric_temperature
        },
    )

    private fun createCardContainer(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
            val pad = dp(14)
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#161A20"))
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.parseColor("#2A303B"))
            }
        }
    }

    private fun sectionHeader(title: String): TextView {
        return TextView(this).apply {
            text = title
            setTextColor(Color.parseColor("#38BDF8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
        }
    }

    private fun addStepperRow(
        parent: LinearLayout,
        title: String,
        subtitle: String,
        onMinus: () -> Unit,
        onPlus: () -> Unit,
        minusLabel: String = "−",
        plusLabel: String = "+",
        withDivider: Boolean = true,
    ): TextView {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, dp(10))
        }
        row.addView(TextView(this).apply {
            text = title
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
        })
        row.addView(TextView(this).apply {
            text = subtitle
            setTextColor(Color.parseColor("#9CA3AF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(2), 0, dp(8))
        })

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val btnMinus = pillButton(minusLabel, onMinus)
        val valView = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#FACC15"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val btnPlus = pillButton(plusLabel, onPlus)

        controls.addView(btnMinus)
        controls.addView(valView)
        controls.addView(btnPlus)
        row.addView(controls)
        parent.addView(row)
        if (withDivider) {
            parent.addView(dividerView())
        }
        return valView
    }

    private fun pillButton(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(dp(64), dp(42))
            setPadding(0, 0, 0, 0)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#252B36"))
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), Color.parseColor("#4B5563"))
            }
            setOnClickListener { onClick() }
        }
    }

    private fun styleTabButton(button: Button, active: Boolean) {
        button.setTextColor(if (active) Color.parseColor("#0B0D10") else Color.parseColor("#CBD5E1"))
        button.background = GradientDrawable().apply {
            cornerRadius = dp(8).toFloat()
            if (active) {
                setColor(Color.parseColor("#38BDF8"))
            } else {
                setColor(Color.parseColor("#1E242E"))
                setStroke(dp(1), Color.parseColor("#374151"))
            }
        }
    }

    private fun dividerView(): View {
        return View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
            setBackgroundColor(Color.parseColor("#242933"))
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).roundToInt()
}
