package com.karoocockpit.extension

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import android.widget.RemoteViews
import com.karoocockpit.R
import com.karoocockpit.data.CockpitRideRepository
import com.karoocockpit.data.CockpitSettingsStore
import com.karoocockpit.domain.CockpitSnapshot
import com.karoocockpit.domain.DemoCockpitProvider
import com.karoocockpit.domain.DemoCockpitProvider.DemoScenario
import com.karoocockpit.domain.ThemePreference
import com.karoocockpit.render.CockpitRenderer
import io.hammerhead.karooext.extension.DataTypeImpl
import io.hammerhead.karooext.internal.ViewEmitter
import io.hammerhead.karooext.models.UpdateGraphicConfig
import io.hammerhead.karooext.models.ViewConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Fullscreen-first graphical DataType for KarooCockpit supporting adaptive sizes,
 * Day/Night auto-switching via single-RemoteViews setIcon (API 31+), and static non-interactive previews.
 */
class CockpitDataType(extension: String) : DataTypeImpl(extension, TYPE_ID) {

    enum class LayoutMode {
        FULL_PAGE,
        HALF_PAGE,
        SINGLE_WIDE,
        SINGLE_COMPACT,
    }

    override fun startView(context: Context, config: ViewConfig, emitter: ViewEmitter) {
        emitter.onNext(UpdateGraphicConfig(showHeader = false))

        val layoutMode = resolveLayoutMode(config)
        val (targetW, targetH) = computeRenderDimensions(config.viewSize, layoutMode)
        val settingsStore = CockpitSettingsStore.getInstance(context)

        if (config.preview) {
            val demoSnap = DemoCockpitProvider.buildSnapshot(
                scenario = DemoScenario.POWER_WORKOUT,
                settings = settingsStore.settings.value,
            )
            emitter.updateView(
                buildRemoteViews(
                    context = context,
                    snapshot = demoSnap,
                    widthPx = targetW,
                    heightPx = targetH,
                    layoutMode = layoutMode,
                ),
            )
            return
        }

        val repo = CockpitRideRepository.getInstance(context)
        val viewScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        repo.onViewAttached()

        viewScope.launch {
            repo.snapshot.collect { snap ->
                emitter.updateView(
                    buildRemoteViews(
                        context = context,
                        snapshot = snap,
                        widthPx = targetW,
                        heightPx = targetH,
                        layoutMode = layoutMode,
                    ),
                )
            }
        }

        emitter.setCancellable {
            viewScope.cancel()
            repo.onViewDetached()
        }
    }

    private fun buildRemoteViews(
        context: Context,
        snapshot: CockpitSnapshot,
        widthPx: Int,
        heightPx: Int,
        layoutMode: LayoutMode,
    ): RemoteViews {
        return when (snapshot.themePreference) {
            ThemePreference.DARK -> singleThemeRemoteViews(context, snapshot, widthPx, heightPx, layoutMode, isNight = true)
            ThemePreference.LIGHT -> singleThemeRemoteViews(context, snapshot, widthPx, heightPx, layoutMode, isNight = false)
            ThemePreference.AUTO -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val rv = RemoteViews(context.packageName, R.layout.remote_cockpit)
                    val lightBmp = renderBitmap(snapshot, widthPx, heightPx, layoutMode, isNight = false)
                    val darkBmp = renderBitmap(snapshot, widthPx, heightPx, layoutMode, isNight = true)
                    rv.setIcon(
                        R.id.img_cockpit_canvas,
                        "setImageIcon",
                        Icon.createWithBitmap(lightBmp),
                        Icon.createWithBitmap(darkBmp),
                    )
                    rv
                } else {
                    val sysNight = when (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) {
                        Configuration.UI_MODE_NIGHT_YES -> true
                        Configuration.UI_MODE_NIGHT_NO -> false
                        else -> snapshot.isSystemNightMode
                    }
                    singleThemeRemoteViews(context, snapshot, widthPx, heightPx, layoutMode, isNight = sysNight)
                }
            }
        }
    }

    private fun singleThemeRemoteViews(
        context: Context,
        snapshot: CockpitSnapshot,
        widthPx: Int,
        heightPx: Int,
        layoutMode: LayoutMode,
        isNight: Boolean,
    ): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.remote_cockpit)
        rv.setImageViewBitmap(
            R.id.img_cockpit_canvas,
            renderBitmap(snapshot, widthPx, heightPx, layoutMode, isNight),
        )
        return rv
    }

    private fun renderBitmap(
        snapshot: CockpitSnapshot,
        widthPx: Int,
        heightPx: Int,
        layoutMode: LayoutMode,
        isNight: Boolean,
    ): Bitmap = when (layoutMode) {
        LayoutMode.FULL_PAGE -> CockpitRenderer.renderFullPage(snapshot, widthPx, heightPx, isNight)
        LayoutMode.HALF_PAGE -> CockpitRenderer.renderHalfPage(snapshot, widthPx, heightPx, isNight)
        LayoutMode.SINGLE_WIDE -> CockpitRenderer.renderSingleField(
            snapshot, widthPx, heightPx, isWideSlot = true, isNightMode = isNight,
        )
        LayoutMode.SINGLE_COMPACT -> CockpitRenderer.renderSingleField(
            snapshot, widthPx, heightPx, isWideSlot = false, isNightMode = isNight,
        )
    }

    companion object {
        const val TYPE_ID = "cockpit-main"

        fun resolveLayoutMode(config: ViewConfig): LayoutMode {
            val isFullWidth = config.gridSize.first > 35 ||
                (config.gridSize.first <= 0 && (config.viewSize.first >= 340 || config.viewSize.first <= 50))
            if (!isFullWidth) return LayoutMode.SINGLE_COMPACT

            val isFullHeight = (config.gridSize.second >= 45 || config.gridSize.second <= 0) &&
                (config.viewSize.second >= 480 || config.viewSize.second <= 50)
            if (isFullHeight) return LayoutMode.FULL_PAGE

            val hasEnoughPixelHeightForHalf = config.viewSize.second <= 50 || config.viewSize.second >= 220
            val isHalfHeight = hasEnoughPixelHeightForHalf &&
                ((config.gridSize.second in 20..44) || (config.viewSize.second in 220..479))
            if (isHalfHeight) return LayoutMode.HALF_PAGE

            return LayoutMode.SINGLE_WIDE
        }

        fun computeRenderDimensions(viewSize: Pair<Int, Int>, layoutMode: LayoutMode): Pair<Int, Int> {
            val (defaultW, defaultH) = when (layoutMode) {
                LayoutMode.FULL_PAGE -> 480 to 740
                LayoutMode.HALF_PAGE -> 480 to 350
                LayoutMode.SINGLE_WIDE -> 480 to 155
                LayoutMode.SINGLE_COMPACT -> 238 to 155
            }
            val rawW = if (viewSize.first > 50) viewSize.first else defaultW
            val rawH = if (viewSize.second > 50) viewSize.second else defaultH
            val scale = min(1.0f, min(420f / rawW.toFloat(), 700f / rawH.toFloat()))
            return Pair(
                (rawW * scale).roundToInt().coerceAtLeast(120),
                (rawH * scale).roundToInt().coerceAtLeast(70),
            )
        }
    }
}
