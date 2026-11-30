# KarooCockpit interface design

A single full-page Karoo 3 field for everyday rides and structured workouts. The semicircular dial carries over from Karoo GF Companion. Power zones guide free rides. Once a workout starts, the active step supplies the target and determines whether power or heart rate leads the screen.

**Normal ride**

![Normal ride](karoocockpit-images/normal-ride.png)

The 3-second power dial uses Karoo zones. Lap power, cadence and HR use full tile backgrounds. Speed, W′, lap time and lap distance start with neutral backgrounds.

**Power workout**

![Power workout](karoocockpit-images/power-workout.png)

Antelope +2. During the 5-minute recovery at 1–96 W, Next shows 10:00 and 216–236 W first, with Threshold below. Skip illustrates an in-field player control.

### One field in both modes

The workout adds a step countdown, a next-step preview and the full profile. The Antelope +2 plan comes from the supplied Karoo Dashboard example via TrainerRoad. Live readings in the mockups are illustrative.

## Heart rate workouts

When heart rate is the active primary target, show live bpm on the dial and average bpm for the step in the first tile. If the workout also prescribes power or cadence, the relevant supporting tile uses that target.

**Heart rate with power**

![Heart rate with power](karoocockpit-images/heart-rate-with-power.png)

Live HR is in range at 147 bpm, while the interval average of 144 bpm is still low. Power remains visible as a secondary readout.

**Heart rate without power**

![Heart rate without power](karoocockpit-images/heart-rate-without-power.png)

Speed takes the power tile when a watt source is unavailable. The HR target and the bpm chart stay in the same position. This example uses the dark theme.

### Sensor changes

A sensor dropout does not change the prescribed metric. If power is the target and watts disappear, keep the target visible, show “— W” with “Power unavailable,” and keep the timer and profile. If HR is the target and the HR source drops, apply the same rule to bpm. Connected trainer power counts as a watt source.

## Open steps and limited workout data

Antelope +2 has 90 minutes of timed work, five 10-minute Threshold efforts and untimed Until lap button spacers. Next looks past a spacer and shows the upcoming effort. The player preserves the wait when it supports that step.

**Waiting at a LAP spacer**

![Waiting at a LAP spacer](karoocockpit-images/lap-spacer.png)

The cursor holds at the end of the 5-minute recovery. Next still leads with 10:00 and 216–236 W. Continue is available when KarooCockpit owns that transition.

**Native workout without a matched plan**

![Native workout without a matched plan](karoocockpit-images/native-workout-without-plan.png)

Keep the live target, countdown and metrics that Karoo exposes. Without a known step duration, leave the progress bar hidden. Karoo still offers its own graph and controls.

### Transitions

For a selected but idle workout, show Ready and the first real step if available. During a pause, freeze the cursor and countdown. At the end, show Workout complete with the cursor at the finish if a plan is available. Return to normal mode when the workout is removed.

## Workout step list

Tap the Next card or the workout profile to open the same full-page list. It opens on the current step and shows recent and upcoming steps. Back returns to the cockpit at the current ride state.

**Antelope +2 step list**

![Antelope +2 step list](karoocockpit-images/workout-steps.png)

The second Threshold effort is active. Two visible steps are checked, one recovery was skipped, and the next recovery is upcoming. The example uses the dark theme.

### Browse the workout

Use the up and down buttons to browse the full sequence. Keep each repeat in order. Every timed row leads with its duration and target, followed by its name. Until LAP appears as a compact row between efforts without a countdown.

The list follows the active step on open. During manual browsing, preserve the visible rows while the workout continues. Back and the browsing buttons leave the workout clock unchanged.

### Read progress at a glance

A check means the step finished during this session. It does not measure time in target. A blue outline and the time remaining identify the active step. Skipped and upcoming steps have separate labels. An active LAP wait shows Until LAP in the active row.

Keep confirmed completions if the rider rewinds, with the active style taking priority. In native mode, mark completion only when the observed session data supports it. Earlier steps with unknown history get no check.

### Keep player controls separate

The Next card opens the list outside the dedicated Skip or Continue button. A chart tap opens the list. If a full plan is unavailable, keep the native workout view as the fallback.

[Karoo Cue Sheet+ list navigation](https://github.com/apopovsky/KarooCueSheetPlus)  ·  [Karoo workout drawer](https://support.hammerhead.io/hc/en-us/articles/18001019006363-Karoo-OS-Workouts)

## Display rules

### Targets and colors

Prefer the workout’s explicit lower and upper limits. A single power target uses a configurable tolerance, initially ±10 W. For example, 165 W becomes 155–175 W. For single-value HR and cadence targets, the proposed starting tolerances are ±5 bpm and ±5 rpm. Resolve percentages and ramps in the correct units and reflect native workout scaling when it is available.

Green includes both edges of the prescribed band. Amber covers up to one additional tolerance width outside either edge. Red starts beyond that. In the 155–175 W example, 145–154 and 176–185 W are amber, and lower or higher values are red. Keep LOW or HIGH with a directional marker in both severities. Use the same bands for live and step-average values on steady targets.

On a ramp, compare live output with the band at the current point. Compare the step average with the average prescribed band over the elapsed portion. Show a neutral tile until it has samples. On an open step with no target, present live data without a compliance color.

### Supporting tiles

Normal mode reads the current ride lap. Power and HR use Karoo profile zones. Cadence is green at 80–95 rpm, amber at 70–79 and 96–105, and red elsewhere above zero. A measured 0 rpm is neutral and a missing sensor shows “—”. Tile order and the cadence band are configurable before the ride.

Workout mode averages the active workout step, because a rider can also mark a manual lap. Use the primary metric’s average, live cadence and the remaining supporting metric as stable slots. For secondary metrics, prefer an explicit workout target. Otherwise use the cadence band or the Karoo HR or power zone, as applicable. Future configuration can replace a supporting tile while keeping the primary average visible.

Fill the entire metric tile with the zone or target color, as in GF Companion. Choose contrasting text in both themes. Keep the dial surface neutral so the arc and needle stay legible.

### Next step and full workout profile

Lead Next with the duration and primary target in the same large type. Place the step name below in smaller type. Detect spacers from structured plan metadata or a verified import convention. Timed recovery and meaningful open efforts stay in Next. The optional in-field Skip advances one step. When that lands on a spacer, Continue releases it.

Scale timed blocks by planned duration and draw ramps as slopes. Outline the active block and show position with a cursor. Draw untimed spacers as thin markers and count timed steps in the header. Use watts or bpm for a single-metric workout. For mixed workouts, use two lanes on the same time axis when space allows. Cadence stays in its tile.

## Integration and feasibility

### What the reference extensions provide

Karoo GF Companion already implements the visual language for the dial, step-average display, zone colors and next waypoint. Its target source is the loaded route. KarooCockpit uses the active workout step as its target source.

[Karoo GF Companion repository](https://github.com/apopovsky/KarooGFCompanion)  ·  [Zone and cadence rules](https://github.com/apopovsky/KarooGFCompanion/blob/main/shared/src/main/java/com/karoogfcompanion/domain/MetricZoneResolver.kt)

BetterIntervals imports the Intervals.icu plan, expands repetitions and owns the workout clock and jumps. Its chart draws ramps, zone colors and the current marker from the same plan. The inspected parser chooses power or HR per step and skips steps without a positive duration. KarooCockpit needs its own contract for simultaneous targets and open LAP spacers.

[Workout import](https://github.com/Dubadai/karoo-betterintervals/blob/43d2b9bab7472b9fab7bac6adabeb019e85f1a51/app/src/main/kotlin/com/daviddokakis/karoointerval/IntervalsIcu.kt)  ·  [Workout player](https://github.com/Dubadai/karoo-betterintervals/blob/43d2b9bab7472b9fab7bac6adabeb019e85f1a51/app/src/main/kotlin/com/daviddokakis/karoointerval/WorkoutSession.kt)  ·  [Profile renderer](https://github.com/Dubadai/karoo-betterintervals/blob/43d2b9bab7472b9fab7bac6adabeb019e85f1a51/app/src/main/kotlin/com/daviddokakis/karoointerval/ChartRenderer.kt)

### The native player and the complete plan

The public karoo-ext 1.1.9 contract exposes current step, count, remaining time, workout state, and current primary and secondary targets. The loaded plan’s identity and full sequence, native graph view, and dedicated skip command are outside this documented contract. Karoo OS provides its own next-target, graph and control fields.

[SDK 1.1.9 and minimum KOS](https://github.com/hammerheadnav/karoo-ext/releases/tag/1.1.9)  ·  [Workout types](https://github.com/hammerheadnav/karoo-ext/blob/1.1.9/lib/src/main/kotlin/io/hammerhead/karooext/models/DataType.kt#L897-L958)  ·  [Public effects](https://github.com/hammerheadnav/karoo-ext/blob/1.1.9/lib/src/main/kotlin/io/hammerhead/karooext/models/KarooEffect.kt)  ·  [Native field legend](https://support.hammerhead.io/hc/en-us/articles/35533240795419-Data-Fields-Legend)

Start with Karoo as the player. Match an explicitly selected or synced Intervals.icu plan to the native session before drawing a cursor. Compare count, known durations and target sequence, accounting for intensity scaling and repeat expansion. Fall back to the live native data if alignment is ambiguous. Advance through Karoo’s native workout control, on a companion page or a reserved host slot, or through the supported AXS action when available.

[Native workout controls](https://support.hammerhead.io/hc/en-us/articles/18001019006363-Karoo-OS-Workouts)  ·  [AXS Skip Workout Interval](https://support.hammerhead.io/hc/en-us/articles/25672636525979-Karoo-OS-Controlling-Karoo-with-SRAM-AXS-Controllers)

To offer Skip and Continue inside the full-page field with a supported command path, give KarooCockpit its own player. That player owns the plan, timer and interval changes. Use one workout player per ride. Karoo documents ordinary LAP as recording a lap without advancing its native workout. Check how the actual Intervals.icu import represents “Press lap” on the target device before offering a waiting prompt in native mode.

[Native LAP behavior](https://support.hammerhead.io/hc/en-us/articles/18001019006363-Karoo-OS-Workouts)  ·  [Intervals.icu workout builder](https://forum.intervals.icu/t/workout-builder/1163/1)

## W Prime and device validation

### An external metric inside the cockpit

The public SDK has no documented container for embedding the graphical view of another extension inside a field. Karoo itself can host W′ beside KarooCockpit as a separate native page slot if the page layout reserves room for it.

[SDK field view contract](https://github.com/hammerheadnav/karoo-ext/blob/1.1.9/lib/src/main/kotlin/io/hammerhead/karooext/extension/DataTypeImpl.kt)  ·  [Native field layout and workout controls](https://support.hammerhead.io/hc/en-us/articles/18001019006363-Karoo-OS-Workouts)

The W Prime extension publishes numeric W′ percent and kJ through startStream, and exposes its graphics separately. Probe whether a second extension can actually subscribe using DataType.dataTypeId("wprime-id", "wprime") or "wprime-kj" with OnStreamState.StartStreaming. Check with the W′ field visible, off-page and absent. If the host delivers the number, render it in KarooCockpit’s own tile. Verify that it matches the installed extension’s settings and only one runtime integrates W′.

[W Prime field IDs](https://github.com/apopovsky/WPrimeKarooExtension/blob/77f141cff9d2869d01d4e4f0b074ab122d40a1e0/app/src/main/res/xml/extension_info.xml)  ·  [Numeric and graphical outputs](https://github.com/apopovsky/WPrimeKarooExtension/blob/77f141cff9d2869d01d4e4f0b074ab122d40a1e0/app/src/main/kotlin/com/itl/wprimeext/extension/WPrimeDataTypeBase.kt)  ·  [SDK stream API](https://github.com/hammerheadnav/karoo-ext/blob/1.1.9/lib/src/main/kotlin/io/hammerhead/karooext/models/KarooEvent.kt#L97-L109)

If cross-extension streaming fails, keep the separate Karoo slot as the immediate option. For an integrated tile, the two apps can define an explicit read-only data contract from the existing W′ runtime. A list of arbitrary installed graphical extensions is outside the public field contract.

### Decisions to verify on Karoo 3

**Native workout data.** Load one power workout with a cadence target and one HR workout. Capture current step, remaining time, pause, start and finish, target units, scaling and manual lap behavior. Include a ramp, an explicit range, a single number and an imported LAP spacer.

**Matching and skip.** Confirm alignment through a native skip, repeated steps and pause. Verify the live-only fallback with a missing or mismatched plan. Check the native control and the AXS shortcut independently of the field.

**Step list.** Check both list entry points, paging, back navigation, live updates during browsing, and checked versus skipped steps through skip, rewind, pause, and mid-workout attachment.

**Layout and W′.** Validate daylight and night contrast, long names, 0 W, sensor loss and reacquisition, and full-page or reduced field size with a native sibling slot. Use the actual ViewConfig dimensions. Verify W′ values and lifecycle with the two extensions installed. The SDK limits graphical updates to 1 Hz.

[SDK view update limit](https://github.com/hammerheadnav/karoo-ext/blob/1.1.9/lib/src/main/kotlin/io/hammerhead/karooext/internal/Emitter.kt)
