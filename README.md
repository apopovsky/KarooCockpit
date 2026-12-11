<p align="center">
  <img src="assets/cockpit-icon.png" alt="Karoo Cockpit Icon" width="96" />
</p>

<h1 align="center">Karoo Cockpit</h1>

<p align="center">
  <strong>Fullscreen graphical cockpit for Hammerhead Karoo 3 — built for both free rides and native structured workouts.</strong><br/>
  Replace your main ride and workout page with a single 100% fullscreen data field (<code>cockpit-main</code>) while keeping the <strong>native Karoo OS workout player</strong> and drawer intact for every workout source (TrainerRoad, Intervals.icu, TrainingPeaks, or the Karoo library).
</p>

<p align="center">
  <img src="assets/screenshot-workout-dark.png" alt="Power Workout - Dark Mode" width="205" />
  &nbsp;&nbsp;
  <img src="assets/screenshot-workout-light.png" alt="Power Workout - Light Mode" width="205" />
  &nbsp;&nbsp;
  <img src="assets/screenshot-normal-dark.png" alt="Free Ride - 7-Zone Power Dial" width="205" />
  &nbsp;&nbsp;
  <img src="assets/screenshot-hr-workout.png" alt="Heart Rate Workout Mode" width="205" />
</p>

---

## Key Features

- **Automatic Mode Switching (Free Ride ↔ Native Workout)** — Automatically detects when a native Karoo workout starts and returns to Free Ride mode when it finishes or is dismissed.
- **Free Ride Mode**
  - Large semicircular dial supporting **Power** (`0s`, `3s`, `5s`, `10s`, `30s`, `20m`, `1hr` smoothing), **Heart Rate**, **Cadence** (`0s`, `3s`, `5s`, `10s`), or **Speed** (`0s`, `3s`, `5s`, `10s`), rendered against your device's **5- or 7-zone `UserProfile` zones** or dedicated cadence/speed scales.
  - **On-Ride Tap-to-Focus** — Tap any swappable tile (Power, HR, Cadence, or Speed) to promote it to the primary dial on the fly while preserving every metric's home slot.
  - **Quick Presets** — One-tap layouts tailored to your ride style: *Classic / Laps*, *Free Ride*, *Climbing*, *Indoor / Trainer*, and *No Power Meter*.
  - **Fully Customizable 2 × 3 Tile Grid** — Tap any slot to pick from **35+ native Karoo metrics** (Power & smoothed variants, Avg Power, NP, W/kg, %FTP, IF, TSS, kJ, HR, Avg HR, %Max HR, Cadence, Avg Cadence, Speed, Avg Speed, Distance, Distance Remaining, Ride/Elapsed/Clock Time, Grade %, Ascent, Altitude, VAM, Lap metrics, Battery, Temperature) and press-and-hold to drag-and-drop reorder.
- **Native Workout Mode**
  - **Top interval bar** with step counter (`STEP X / N`), optional repeat badge (e.g., `1/4`), large interval countdown (`INT REM`), and horizontal progress bar (automatically hidden on open / `Until LAP` steps).
  - **5-segment Target Dial** (red / amber / green / amber / red) that switches automatically between **Power** (with dedicated **Workout power smoothing** from `0s` to `30s`) and **Heart Rate** based on the active step's primary target.
  - **Smart Target & Ramp Handling** — Uses explicit `[min, max]` ranges when provided or applies configurable `±` tolerances to single-value targets; keeps amber bands fixed at `1×` tolerance outside the target edges; tracks live ramps and workout difficulty scaling (`WORKOUT_DIFFICULTY`); avoids false `LOW` alerts at `0 W` on low-wattage recovery steps (`min <= 5 W`); distinguishes coasting (`0`) from disconnected sensors (`—`) with automatic cadence fallback; and preserves the target and countdown cleanly on sensor drop.
  - **Customizable Workout Tiles** — Defaults to `STEP AVG`, `CAD`, `HR`, `WKT REM`, `LAP NP`, and `SPEED` (adapting automatically for HR-targeted steps with or without a power meter), and can be freely customized and reordered independently of Free Ride mode.
- **Adaptive Layouts & Auto Day/Night Themes** — Optimized for a 1-field fullscreen page (`480×740`, capped at `420×700` IPC bitmap), with clean fallbacks for Half-Page, Single-Wide, and Single-Compact slots, non-interactive Data Page Editor previews, and native Day/Night switching (`Auto`, `Light`, `Dark`).
- **Localized On-Device Settings & Interactive Preview** — English (default) and Spanish UI following Karoo OS language, Karoo-style discrete smoothing sliders, drag-and-drop tile editor, tolerance & cadence band controls, and a live scenario previewer with testable tap-to-focus.

---

## Default Metric Grid Layouts

All 6 tiles in both **Free Ride** and **Workout** modes can be customized and reordered directly on the Karoo.

| Mode / Preset | Row 1 | Row 2 |
| --- | --- | --- |
| **Free Ride (Classic / Laps)** | `LAP AVG` · `CAD 3S` · `HR` | `LAP NP` · `SPEED` · `LAP TIME` |
| **Free Ride (No Laps)** | `AVG PWR` · `CAD 3S` · `HR` | `DIST` · `SPEED` · `TIME` |
| **Free Ride (Climbing)** | `W/KG` · `GRADE` · `HR` | `VAM` · `ASCENT` · `CAD 3S` |
| **Free Ride (Indoor / Trainer)** | `W/KG` · `CAD 3S` · `HR` | `NP` · `TSS` · `TIME` |
| **Free Ride (No Power Meter)** | `AVG HR` · `CAD 3S` · `GRADE` | `DIST` · `SPEED` · `TIME` |
| **Power Workout (Default)** | `STEP AVG` · `CAD 3S` · `HR` | `WKT REM` · `LAP NP` · `SPEED` |
| **HR Workout (with PM)** | `INT HR` · `CAD 3S` · `PWR 3S` | `WKT REM` · `LAP NP` · `SPEED` |
| **HR Workout (no PM)** | `INT HR` · `CAD 3S` · `SPEED` | `WKT REM` · `LAP NP` · `LAP TIME` |

---

## Installation on Hammerhead Karoo 3

### Option 1: Hammerhead Companion App / Karoo Extensions
1. Download the latest `KarooCockpit-v1.3.0-release.apk` from [GitHub Releases](https://github.com/apopovsky/KarooCockpit/releases/latest) (or install via the Extensions manifest URL: `https://github.com/apopovsky/KarooCockpit/releases/latest/download/manifest.json`).
2. On your Karoo 3, go to **Profiles → Pages → Add Field → Karoo Cockpit → Karoo Cockpit**.
3. Place it in a **1-field (fullscreen)** layout (recommended), or a **2-field (half screen)** layout.

### Option 2: Install via ADB
```powershell
adb install -r app\build\outputs\apk\debug\KarooCockpit-v1.3.0-debug.apk
```

---

## Project Architecture

```text
KarooCockpit/
├── shared/                   # Pure Kotlin domain engine, zone/compliance resolvers, Canvas renderer & JVM tests
├── app/                      # KarooExtension service, KarooSystemService repository, DataType, Settings UI & manifest.json
├── assets/                   # Extension icon (cockpit-icon.png) and Karoo 3 release screenshots
├── simulator/                # Optional local Android emulator harness (conditionally included with KarooExtensionSimulator)
├── docs/                     # Iteration 1 specification and interface design documents
├── .github/workflows/ci.yml  # CI unit tests, debug APK build, and signed GitHub Release publisher
└── run_simulator.cmd         # One-command Windows launcher for Android emulator + simulator APK
```

See [`docs/ITERATION_1_SPEC.md`](docs/ITERATION_1_SPEC.md) and [`docs/KarooCockpit Interface Design.md`](docs/KarooCockpit%20Interface%20Design.md) for detailed design specifications.

---

## Build & Development

Requires **JDK 17**, an **Android SDK** (`sdk.dir` in `local.properties`), and GitHub Packages credentials (`gpr.user` / `gpr.key` or `USERNAME` / `TOKEN`) for `io.hammerhead:karoo-ext`.

```powershell
# Run JVM unit tests and assemble the debug APK
.\gradlew.bat :shared:testDebugUnitTest :app:assembleDebug

# Install debug build on a connected Karoo 3
adb install -r app\build\outputs\apk\debug\KarooCockpit-v1.3.0-debug.apk

# Build & run local simulator (requires sibling ../KarooExtensionSimulator or KAROO_SIMULATOR_DIR)
.\gradlew.bat :simulator:assembleDebug
.\run_simulator.cmd
```

---

## Roadmap

- **W′ Balance** integration (via cross-extension SDK stream or broadcast).

---

## License

Licensed under the [Apache License 2.0](LICENSE).

---

## Support

If you find this project useful, consider buying me a coffee!

[![Ko-fi](https://img.shields.io/badge/Ko--fi-Support%20me-FF5E5B?style=for-the-badge&logo=ko-fi&logoColor=white)](https://ko-fi.com/apopovsky)
[![Cafecito](https://img.shields.io/badge/Cafecito-Argentina-00A8E8?style=for-the-badge&logo=buymeacoffee&logoColor=white)](https://cafecito.app/apopovsky)
