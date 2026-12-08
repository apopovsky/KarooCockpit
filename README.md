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
  - Large semicircular **3s Power** dial (`3S POWER` above the arc for maximum readability) rendered against your device's **5- or 7-zone `UserProfile.powerZones`** with a central wattage readout and current zone badge (e.g., `Z3 TEMPO`).
  - **2 × 3 metric tile grid** (`LAP AVG`, `CAD 3S`, `HR`, `LAP NP`, `SPEED`, `LAP TIME`) with Karoo-native zone-colored backgrounds, automatic `LAP NP` fallback to `LAP AVG` until positive, and a configurable cadence guidance band.
- **Native Workout Mode**
  - **Top interval bar** with step counter (`STEP X / N`), optional repeat badge (e.g., `1/4`), large interval countdown (`INT REM`), and horizontal progress bar (automatically hidden on open / `Until LAP` steps).
  - **5-segment Target Dial** (red / amber / green / amber / red) that switches automatically between **Power** and **Heart Rate** based on the active step's primary target.
  - **Smart Target & Ramp Handling** — Uses explicit `[min, max]` ranges when provided or applies configurable `±` tolerances to single-value targets; keeps amber bands fixed at `1×` tolerance outside the target edges; tracks live ramps and workout difficulty scaling (`WORKOUT_DIFFICULTY`); avoids false `LOW` alerts at `0 W` on low-wattage recovery steps (`min <= 5 W`); distinguishes coasting (`0`) from disconnected sensors (`—`) with automatic 1s cadence fallback; and preserves the target and countdown cleanly on sensor drop.
  - **Adaptive Supporting Tiles** — Evaluates `STEP AVG` / `INT HR` against the step target, uses explicit cadence targets when present (falling back to your free-ride cadence band), formats ≥1 h durations (`WKT REM`, `LAP TIME`) as large `H:MM` with compact subscript `ss`, falls back `LAP NP` to `STEP AVG` until positive, and adapts the 6-tile grid depending on whether the step targets Power or Heart Rate (with or without a power meter).
- **Adaptive Layouts & Auto Day/Night Themes** — Optimized for a 1-field fullscreen page (`480×740`, capped at `420×700` IPC bitmap), with clean fallbacks for Half-Page, Single-Wide, and Single-Compact slots, non-interactive Data Page Editor previews, and native Day/Night switching (`Auto`, `Light`, `Dark`).
- **On-Device Settings & Static Preview** — Configure power/HR/cadence tolerances, free-ride cadence band (`80–95 rpm` default), and theme preference directly on the Karoo, with an interactive scenario previewer.

---

## Metric Grid Layout

| Mode | Row 1 | Row 2 |
| --- | --- | --- |
| **Free Ride** | `LAP AVG` · `CAD 3S` · `HR` | `LAP NP` · `SPEED` · `LAP TIME` |
| **Power Workout** | `STEP AVG` · `CAD 3S` · `HR` | `WKT REM` · `LAP NP` · `SPEED` |
| **HR Workout (with PM)** | `INT HR` · `CAD 3S` · `PWR 3S` | `WKT REM` · `LAP NP` · `SPEED` |
| **HR Workout (no PM)** | `INT HR` · `CAD 3S` · `SPEED` | `WKT REM` · `LAP NP` · `LAP TIME` |

---

## Installation on Hammerhead Karoo 3

### Option 1: Hammerhead Companion App / Karoo Extensions
1. Download the latest `KarooCockpit-v1.1.0-release.apk` from [GitHub Releases](https://github.com/apopovsky/KarooCockpit/releases/latest) (or install via the Extensions manifest URL: `https://github.com/apopovsky/KarooCockpit/releases/latest/download/manifest.json`).
2. On your Karoo 3, go to **Profiles → Pages → Add Field → Karoo Cockpit → Karoo Cockpit**.
3. Place it in a **1-field (fullscreen)** layout (recommended), or a **2-field (half screen)** layout.

### Option 2: Install via ADB
```powershell
adb install -r app\build\outputs\apk\debug\KarooCockpit-v1.1.0-debug.apk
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
adb install -r app\build\outputs\apk\debug\KarooCockpit-v1.1.0-debug.apk

# Build & run local simulator (requires sibling ../KarooExtensionSimulator or KAROO_SIMULATOR_DIR)
.\gradlew.bat :simulator:assembleDebug
.\run_simulator.cmd
```

---

## Roadmap (Iteration 2+)

- **W′ Balance** integration (via cross-extension SDK stream or broadcast).
- Configurable tile selection and ordering for Free Ride and Workout modes.

---

## License

Licensed under the [Apache License 2.0](LICENSE).

---

## Support

If you find this project useful, consider buying me a coffee!

[![Ko-fi](https://img.shields.io/badge/Ko--fi-Support%20me-FF5E5B?style=for-the-badge&logo=ko-fi&logoColor=white)](https://ko-fi.com/apopovsky)
[![Cafecito](https://img.shields.io/badge/Cafecito-Argentina-00A8E8?style=for-the-badge&logo=buymeacoffee&logoColor=white)](https://cafecito.app/apopovsky)
