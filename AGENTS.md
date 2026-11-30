# KarooCockpit — Repository Guide

## Module Layout

- `:shared` — Pure domain models (`CockpitModels`), state engine (`CockpitEngine`), zone & target compliance resolvers (`MetricZoneResolver`, `TargetComplianceResolver`), step-level accumulators (`StepMetricAccumulator`), `DemoCockpitProvider`, `CockpitRenderer` (Android `Canvas` bitmap renderer), and JVM unit tests (`shared/src/test`).
- `:app` — `KarooCockpitExtensionService`, `CockpitDataType` (`cockpit-main`), `CockpitRideRepository` (KarooSystemService streams at <= 1 Hz), `CockpitSettingsStore`, `MainActivity` (on-device settings + static preview), and `app/manifest.json`.
- `:simulator` — Local Android emulator harness conditionally included in `settings.gradle.kts` when `../KarooExtensionSimulator` (or `KAROO_SIMULATOR_DIR`) is present. CI builds run cleanly without it.

## Key Commands

```powershell
# Unit tests + debug APK (matches CI)
.\gradlew.bat :shared:testDebugUnitTest :app:assembleDebug

# Local simulator (requires KarooExtensionSimulator)
.\run_simulator.cmd
```

## Karoo 3 Extension Conventions

- **Preview safety:** When `config.preview == true`, render a static non-interactive preview without click listeners or touch overlays so Karoo's Data Page Editor remains responsive.
- **IPC bitmap cap:** Scale rendered bitmaps to at most `420×700` px.
- **Day/Night RemoteViews:** On API 31+ (Karoo 3 runs Android 12), use a single `RemoteViews` with `setIcon(R.id.img_canvas, "setImageIcon", lightIcon, darkIcon)` for `ThemePreference.AUTO` — never the two-`RemoteViews` landscape/portrait constructor.
- **Release checklist:** Keep `versionCode` / `versionName` in `app/build.gradle.kts`, `EXTENSION_VERSION` in `KarooCockpitExtensionService.kt`, and `app/manifest.json` synchronized before tagging `vX.Y.Z`.
