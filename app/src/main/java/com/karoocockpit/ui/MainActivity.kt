package com.karoocockpit.ui

import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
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
import com.karoocockpit.domain.CockpitSettings
import com.karoocockpit.domain.DemoCockpitProvider
import com.karoocockpit.domain.DemoCockpitProvider.DemoScenario
import com.karoocockpit.domain.ThemePreference
import com.karoocockpit.render.CockpitRenderer
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Settings & Static Preview UI matching KarooGFCompanion's dark-card layout,
 * high-contrast typography, pill steppers, and bottom-left floating Back FAB.
 */
class MainActivity : ComponentActivity() {

    private lateinit var settingsStore: CockpitSettingsStore
    private lateinit var previewImage: ImageView
    private lateinit var scenarioValueText: TextView
    private lateinit var themeValueText: TextView
    private lateinit var powerTolText: TextView
    private lateinit var hrTolText: TextView
    private lateinit var cadTolText: TextView
    private lateinit var cadMinText: TextView
    private lateinit var cadMaxText: TextView

    private var selectedScenario: DemoScenario = DemoScenario.POWER_WORKOUT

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
        }
        previewFrame.addView(previewImage)
        previewCard.addView(previewFrame)
        root.addView(previewCard)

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
        renderAll(settingsStore.settings.value)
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
        val demoSnap = DemoCockpitProvider.buildSnapshot(
            scenario = selectedScenario,
            settings = settings,
            isSystemNightMode = sysNight,
        )
        previewImage.setImageBitmap(
            CockpitRenderer.renderFullPage(
                snapshot = demoSnap,
                widthPx = 420,
                heightPx = 700,
                isNightMode = previewNight,
            ),
        )

        scenarioValueText.text = when (selectedScenario) {
            DemoScenario.NORMAL_RIDE -> "Normal Ride"
            DemoScenario.POWER_WORKOUT -> "Power Workout"
            DemoScenario.HR_WORKOUT -> "HR Workout"
            DemoScenario.RAMP_WORKOUT -> "Ramp Warmup"
            DemoScenario.UNTIL_LAP -> "Until LAP"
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

    private fun dividerView(): View {
        return View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
            setBackgroundColor(Color.parseColor("#242933"))
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).roundToInt()
}
