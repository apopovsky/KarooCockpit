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
import com.karoocockpit.data.CockpitSettingsStore
import com.karoocockpit.domain.CockpitEngine
import com.karoocockpit.domain.CockpitPreset
import com.karoocockpit.domain.CockpitSettings
import com.karoocockpit.domain.DemoCockpitProvider
import com.karoocockpit.domain.DemoCockpitProvider.DemoScenario
import com.karoocockpit.domain.NormalPrimaryMetric
import com.karoocockpit.domain.PowerSmoothing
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
    private lateinit var powerSmoothingText: TextView
    private lateinit var presetValueText: TextView
    private lateinit var presetDescText: TextView
    private lateinit var normalPrimaryText: TextView
    private lateinit var tapToFocusText: TextView
    private lateinit var tabNormalBtn: Button
    private lateinit var tabWorkoutBtn: Button
    private lateinit var gridHintText: TextView
    private lateinit var tileReorderGrid: NormalTileReorderGrid
    private lateinit var resetTilesBtn: Button
    private lateinit var themeValueText: TextView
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
            text = "KAROO COCKPIT"
            setTextColor(Color.parseColor("#14C23A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
            typeface = Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = "Pantalla principal para salidas libres y workouts nativos"
            setTextColor(Color.parseColor("#9CA3AF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(2), 0, dp(12))
        })

        // Static Preview Card
        val previewCard = createCardContainer()
        previewCard.addView(sectionHeader("VISTA PREVIA"))
        scenarioValueText = addStepperRow(
            parent = previewCard,
            title = "Escenario de vista previa",
            subtitle = "Cambia el modo para inspeccionar diales y tarjetas",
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
            text = "Tocá cualquier tarjeta con punto azul en la vista previa para probar el intercambio"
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
        normalCard.addView(sectionHeader("DIAL, PRESETS Y TARJETAS"))

        powerSmoothingText = addStepperRow(
            parent = normalCard,
            title = "Suavizado de potencia",
            subtitle = "Aplica al dial en salida libre y workout (1s, 3s, 5s, 10s, 30s)",
            onMinus = { cyclePowerSmoothing(-1) },
            onPlus = { cyclePowerSmoothing(+1) },
            minusLabel = "◀",
            plusLabel = "▶",
        )

        presetValueText = addStepperRow(
            parent = normalCard,
            title = "Preset rápido (Salida Libre)",
            subtitle = "Aplica dial + 6 tarjetas pensadas para cada tipo de salida",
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
            title = "Métrica principal por defecto",
            subtitle = "Solo aplica en salida libre; en workout siempre manda el objetivo del paso",
            onMinus = { cycleDefaultNormalPrimary(-1) },
            onPlus = { cycleDefaultNormalPrimary(+1) },
            minusLabel = "◀",
            plusLabel = "▶",
        )

        tapToFocusText = addStepperRow(
            parent = normalCard,
            title = "Intercambio táctil en pantalla",
            subtitle = "Toca Velocidad, Cadencia, HR o Potencia para subirla al dial (conservando su lugar)",
            onMinus = { settingsStore.update { it.copy(tapToFocusEnabled = !it.tapToFocusEnabled) } },
            onPlus = { settingsStore.update { it.copy(tapToFocusEnabled = !it.tapToFocusEnabled) } },
            minusLabel = "◀",
            plusLabel = "▶",
        )

        normalCard.addView(TextView(this).apply {
            text = "Personalizar las 6 tarjetas"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(10), 0, dp(4))
        })

        // 2-tab switcher: Salida Libre vs Workout
        val tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(38),
            ).apply { bottomMargin = dp(6) }
        }
        tabNormalBtn = Button(this).apply {
            text = "Salida Libre"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                rightMargin = dp(4)
            }
            setOnClickListener { selectGridTab(workout = false) }
        }
        tabWorkoutBtn = Button(this).apply {
            text = "Workout"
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
            text = "Tocá una tarjeta para cambiar su campo · Mantené presionada para arrastrar y reordenar"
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
            text = "Restaurar Salida Libre por defecto"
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
        configCard.addView(sectionHeader("CONFIGURACIÓN DE LA EXTENSIÓN"))

        themeValueText = addStepperRow(
            parent = configCard,
            title = "Tema de color",
            subtitle = "Auto sigue el modo Día/Noche configurado en Karoo OS",
            onMinus = { cycleTheme(-1) },
            onPlus = { cycleTheme(+1) },
            minusLabel = "◀",
            plusLabel = "▶",
        )

        powerTolText = addStepperRow(
            parent = configCard,
            title = "Tolerancia de potencia",
            subtitle = "Margen +/- cuando el paso define un valor único (ej. 225W)",
            onMinus = { settingsStore.update { it.copy(powerToleranceWatts = it.powerToleranceWatts - 5) } },
            onPlus = { settingsStore.update { it.copy(powerToleranceWatts = it.powerToleranceWatts + 5) } },
        )

        hrTolText = addStepperRow(
            parent = configCard,
            title = "Tolerancia de frecuencia cardíaca",
            subtitle = "Margen +/- en workouts guiados por pulso (bpm)",
            onMinus = { settingsStore.update { it.copy(hrToleranceBpm = it.hrToleranceBpm - 1) } },
            onPlus = { settingsStore.update { it.copy(hrToleranceBpm = it.hrToleranceBpm + 1) } },
        )

        cadTolText = addStepperRow(
            parent = configCard,
            title = "Tolerancia de cadencia target",
            subtitle = "Margen +/- cuando el workout prescribe cadencia objetivo",
            onMinus = { settingsStore.update { it.copy(cadenceToleranceRpm = it.cadenceToleranceRpm - 1) } },
            onPlus = { settingsStore.update { it.copy(cadenceToleranceRpm = it.cadenceToleranceRpm + 1) } },
        )

        cadMinText = addStepperRow(
            parent = configCard,
            title = "Cadencia libre óptima (mín.)",
            subtitle = "Límite inferior verde cuando no hay objetivo de cadencia",
            onMinus = { settingsStore.update { it.copy(cadenceGreenMin = it.cadenceGreenMin - 5) } },
            onPlus = { settingsStore.update { it.copy(cadenceGreenMin = it.cadenceGreenMin + 5) } },
        )

        cadMaxText = addStepperRow(
            parent = configCard,
            title = "Cadencia libre óptima (máx.)",
            subtitle = "Límite superior verde cuando no hay objetivo de cadencia",
            onMinus = { settingsStore.update { it.copy(cadenceGreenMax = it.cadenceGreenMax - 5) } },
            onPlus = { settingsStore.update { it.copy(cadenceGreenMax = it.cadenceGreenMax + 5) } },
            withDivider = false,
        )

        root.addView(configCard)

        // Setup Help Card
        val helpCard = createCardContainer().apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = dp(12)
        }
        helpCard.addView(sectionHeader("CÓMO AÑADIR A TUS PANTALLAS EN KAROO"))
        helpCard.addView(TextView(this).apply {
            text = "1. Ve a Perfiles → Páginas → Añadir Campo.\n" +
                "2. Selecciona Karoo Cockpit → \"Karoo Cockpit\" en página completa (1 campo).\n" +
                "3. Inicia una salida libre o carga cualquier workout nativo."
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

    private fun cyclePowerSmoothing(delta: Int) {
        val values = PowerSmoothing.entries
        settingsStore.update { s ->
            val nextIdx = (s.powerSmoothing.ordinal + delta + values.size) % values.size
            s.copy(powerSmoothing = values[nextIdx])
        }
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

        val modeTitle = if (editingWorkoutGrid) "Workout" else "Salida Libre"
        content.addView(TextView(this).apply {
            text = "Elegir campo · Slot ${slotIndex + 1} ($modeTitle)"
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
                    m != excludedPrimaryTile
            }
            if (metrics.isEmpty()) continue

            content.addView(TextView(this).apply {
                text = category.label.uppercase()
                setTextColor(Color.parseColor("#38BDF8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, dp(10), 0, dp(4))
            })

            for (metric in metrics) {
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
                    text = metric.dynamicShortLabel(settings.powerSmoothing)
                    setTextColor(if (isCurrent) Color.parseColor("#4ADE80") else Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    typeface = Typeface.DEFAULT_BOLD
                })
                leftCol.addView(TextView(this).apply {
                    text = metric.displayName
                    setTextColor(Color.parseColor("#9CA3AF"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                })
                row.addView(leftCol)

                val badgeText = when {
                    isCurrent -> "✓ Actual"
                    existingIdx >= 0 -> "⇄ Slot ${existingIdx + 1}"
                    !editingWorkoutGrid && metric.primaryEquivalent != null -> "● Táctil"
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
            text = "Cancelar"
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
        val badgeLabel = CockpitEngine.normalDialLabel(nextPrimary, settings.powerSmoothing)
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
            DemoScenario.NORMAL_RIDE -> "Normal Ride"
            DemoScenario.POWER_WORKOUT -> "Power Workout"
            DemoScenario.HR_WORKOUT -> "HR Workout"
            DemoScenario.RAMP_WORKOUT -> "Ramp Warmup"
            DemoScenario.UNTIL_LAP -> "Until LAP"
        }
        powerSmoothingText.text = "Potencia ${settings.powerSmoothing.shortLabel}"
        val activePreset = matchingPreset(settings)
        presetValueText.text = activePreset?.displayName ?: "Personalizado"
        presetDescText.text = activePreset?.description ?: "Configuración propia — usá ◀ ▶ para probar un preset"

        normalPrimaryText.text = when (settings.defaultNormalPrimary) {
            NormalPrimaryMetric.POWER -> "Potencia ${settings.powerSmoothing.shortLabel} (W)"
            NormalPrimaryMetric.HEART_RATE -> "Frec. Cardíaca (bpm)"
            NormalPrimaryMetric.CADENCE -> "Cadencia 3s (rpm)"
            NormalPrimaryMetric.SPEED -> "Velocidad (km/h)"
        }
        tapToFocusText.text = if (settings.tapToFocusEnabled) "Activado (Tap)" else "Desactivado"

        styleTabButton(tabNormalBtn, active = !editingWorkoutGrid)
        styleTabButton(tabWorkoutBtn, active = editingWorkoutGrid)
        if (editingWorkoutGrid) {
            tileReorderGrid.setTiles(
                newTiles = CockpitSettings.resolveWorkoutSlots(settings.workoutTileOrder),
                smoothing = settings.powerSmoothing,
                showSwappable = false,
            )
            resetTilesBtn.text = "Restaurar Workout por defecto"
        } else {
            tileReorderGrid.setTiles(
                newTiles = CockpitSettings.resolveNormalHomeSlots(settings.defaultNormalPrimary, settings.normalTileOrder),
                smoothing = settings.powerSmoothing,
                showSwappable = true,
            )
            resetTilesBtn.text = "Restaurar Salida Libre por defecto"
        }
        themeValueText.text = when (settings.themePreference) {
            ThemePreference.AUTO -> "Auto (Sistema)"
            ThemePreference.LIGHT -> "Claro (Día)"
            ThemePreference.DARK -> "Oscuro (Noche)"
        }
        powerTolText.text = "±${settings.powerToleranceWatts} W"
        hrTolText.text = "±${settings.hrToleranceBpm} bpm"
        cadTolText.text = "±${settings.cadenceToleranceRpm} rpm"
        cadMinText.text = "${settings.cadenceGreenMin} rpm"
        cadMaxText.text = "${settings.cadenceGreenMax} rpm"
    }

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
