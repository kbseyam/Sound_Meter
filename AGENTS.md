# AGENTS.md — Sound Level Meter (Android)

Project-specific rules and architecture decisions for this repository. When this file defines a specific decision or guardrail, it takes precedence over any general or official skill.

## 1. Tech Stack & SDK Targets
- **Module structure:** Single-module Android app (`:app`), Kotlin + Jetpack Compose.
- **SDK:** `minSdk = 31` (Android 12+), `compileSdk = 37.2` (required for latest `material3` 1.6.0-alpha and Navigation 3 UI; also satisfies `edge-to-edge` 35+ and `navigation-event` 36+ requirements).
- **UI library:** **Material 3 Expressive** — target the latest available version: **`androidx.compose.material3:material3:1.6.0-alpha03`** (do not downgrade to stable `1.5.0` or add pre-API 31 fallbacks).
- **DI:** **Hilt** (`@Singleton` for app-wide observer & DataStore; `@ViewModelScoped` for audio session scope).
- **Navigation:** **Navigation 3** (`NavDisplay`, type-safe keys, Back Stack, Predictive Back).
- **Persistence:** **Preferences DataStore** (single file, single instance app-wide).
- **Scope:** Foreground-only sound level meter.

## 2. Installed Skills & Routing Rules
Always consult the matching installed skill before planning, editing, or auditing code in its domain:

### Custom General Skills
- **`grill-me`** — Invoke **before** writing code or choosing an approach whenever a decision has multiple valid options, version/API trade-offs, ambiguity, or is listed under **Pending Decisions**.
  - **Do NOT re-ask** decisions already locked in this `AGENTS.md` (e.g., `minSdk = 31`, `compileSdk = 37.2`, `material3:1.6.0-alpha03`, `Preferences DataStore`, `Package-by-Feature`, direct ViewModel functions, dual `StateFlow` stream).
  - **Ask before editing:** Pause and interview the user one concise choice set at a time, give a clear recommendation for each option, and wait for confirmation before applying changes.
  - **No silent defaults:** Never silently resolve an open choice or compatibility fork (e.g., stable vs. alpha library versions, optional dependencies, plugin approaches, or unresolved UX/DSP rules).
- **`material3-expressive`** — Any Compose UI, theme, dynamic color, typography, shape, motion, or Material 3 Expressive component work.
- **`arabic-rtl-compose`** — Any strings, localization, RTL layout, icon mirroring, BiDi isolation, `tnum`, or Arabic/LTR previews.

### Official Android Skills (`android/skills`)
| Skill | When to Invoke | Project-Specific Guardrail |
| :--- | :--- | :--- |
| **`navigation-3`** | Routes, `NavDisplay`, `entryProvider`, back stack, transitions, Predictive Back, modal-like Settings flow. | Single-module `:app` with **Hilt** (ignore Koin modular examples); keep `MeterViewModel` alive when Settings is open. |
| **`navigation-event`** | Only if custom non-Nav3 back gestures or swipe-progress interception are explicitly needed. | **Navigation 3 is in use:** prefer Nav 3's built-in back handling instead of adding manual low-level `NavigationEventDispatcher`s. Keep `enableOnBackInvokedCallback` enabled (never set `"false"`). |
| **`adaptive`** | Orientation changes, foldables/tablets, window resizing, letterboxing prevention, state preservation. | Do **not** force `NavigationSuiteScaffold` / bottom nav bar (v1 has 1 main screen + modal-like Settings). If multi-pane is ever requested, use Nav 3 `SceneStrategy` — never `ListDetailPaneScaffold` or `SupportingPaneScaffold`. |
| **`edge-to-edge`** | `MainActivity`, `enableEdgeToEdge()`, system bar icon contrast, insets for `HorizontalFloatingToolbar` and Settings lists. | Apply insets using **one** method only (no double padding; never pad parent containers). Keep status/nav bar icon lightness aligned with the app's **selected** `System / Dark / Light` theme, not only the device theme. |
| **`jetpack-compose-performance`** | Any `@Composable`, fast-path `Canvas`, animation, or list implementation/review. | **Critical:** Read the ~15–20 Hz `Snapshot` inside **Layout/Draw phase** (`Canvas` / `drawWithCache` / lambda providers) so `MeterScreen` does not recompose every tick. |
| **`anr-audit-and-fix`** | Auditing blocking calls or diagnosing ANR traces/dumps. | Focus audits on audio start/stop/teardown (`stop()` / thread `join()` in `onCleared()`), `DataStore` calls, and ensuring zero main-thread blocking. |
| **`android-permissions-security`** | `RECORD_AUDIO` request/check flows, denied/permanently-denied handling, manifest checks. | Follow 3-state runtime flow with **no infinite retry loops** and **no stale in-memory permission caching** — re-check `RECORD_AUDIO` on `ON_RESUME` and before starting capture. |
| **`android-intent-security`** | Any future `Intent`, `PendingIntent`, `BroadcastReceiver`, `ContentProvider`, or exported component. | v1 has no exported components, custom intents, or `LocalBroadcastManager` (use Kotlin `Flow`). Keep `android:exported="false"` except launcher activity. |
| **`r8-analyzer`** | Pre-release R8/ProGuard audits, Gradle optimization config, keep-rule bloat checks. | Audit/recommend only unless asked to edit. Check AGP version first (on AGP 9.3+, prefer `optimization { enable = true }` and `:app:analyzeReleaseR8Config`; on older AGP, ask before temporarily modifying `settings.gradle.kts`). |
| **`android-cli`** *(optional CLI tooling)* | If installed in the environment: docs lookup (`docs`), emulator/build/run workflows, APK/R8 inspection, and `android skills update --all`. | Optional for IDE-only sessions; when unavailable, fall back to official Android documentation (`developer.android.com` `.md` pages) and Gradle CLI. |

## 3. Package Structure (`Package-by-Feature`)
```text
app/src/main/java/<package>/
├── core/
│   ├── audio/          # AudioSource (interface + impl), DSP/Analyzer (pure Kotlin), SessionCoordinator (interface + impl) + RingBuffer
│   ├── settings/       # Models, SettingsRepository (interface + impl), Preferences DataStore, ObserveSettingsUseCase
│   ├── lifecycle/      # ProcessLifecycleOwner observer (@Singleton) exposing foreground/background Flow
│   └── ui/
│       ├── components/ # Thin reusable wrappers isolating experimental/alpha Material 3 Expressive APIs
│       └── theme/      # MaterialExpressiveTheme, Dynamic Color, semantic sound-level tokens, typography helpers
├── feature/
│   ├── meter/          # domain (UseCases) + ui (Screen, MeterViewModel, MeterUiState, Canvas gauge & graph)
│   └── settings/       # domain (UseCases) + ui (Screen, SettingsViewModel, SettingsUiState)
├── navigation/         # Navigation 3 (type-safe keys, Back Stack, settings-open/close signaling to MeterViewModel)
└── di/                 # Hilt modules
```

Keep `feature/meter` and `feature/settings` completely decoupled—neither may import from the other. Shared settings models, repository, DataStore, and `ObserveSettingsUseCase` live in `core/settings`.

## 4. Architecture Decisions (Locked)
- **MVVM without unified `Action` class:** Expose direct functions on ViewModels.
- **Interfaces at boundaries only:** Define interfaces for `SettingsRepository`, `AudioSource`, and `SessionCoordinator`. Keep `DSP / Analyzer` and all `UseCases` as concrete classes (no unnecessary `Impl` pairs).
- **Dual data stream for UI:**
  - **Slow path:** `StateFlow<MeterUiState>` for session stats (`Min / Avg / Max`), active session timer (~1 Hz), settings, error state, and pause state.
  - **Fast path:** Fixed immutable `Snapshot` via `StateFlow` (~15–20 Hz) driving the `Canvas` gauge, Peak Hold marker, and graph points (no shared mutable reads / locks from UI).
- **Audio Engine (`core/audio`):**
  - Strictly split into 3 parts: `AudioSource`, `DSP / Analyzer` (pure Kotlin), and `SessionCoordinator` + `RingBuffer`.
  - `AudioSource` runs its `AudioRecord` read loop on a **dedicated thread with `THREAD_PRIORITY_AUDIO`**, with safe start/stop and cleanup that never stalls the main thread (ANR-safe).
  - `DSP / Analyzer` executes **directly on that same dedicated audio thread** for each PCM batch (no Producer-Consumer queue).
  - `RingBuffer` is allocated once with a **fixed capacity for the maximum supported graph duration**; changing graph duration adjusts only the slice included in the `Snapshot` (no reallocation, no lost history).
  - **Calibration applied after `RingBuffer` at output time:** Store raw A-weighted values in `DSP` / `RingBuffer` so changing calibration mid-session updates all historical graph points, `Min / Avg / Max`, and `Peak Hold` uniformly without step jumps.
  - **Error handling:** Attempt **2 automatic retries** with a short delay on mic start/interruption failures before transitioning to a clear error state with a manual `Retry` action. Preserve session stats and graph points across interruptions without crashing, leaving a clean gap on resume.
  - **Settings delivery:** Flow from `ObserveSettingsUseCase` through `MeterViewModel` into the engine. The audio engine must never depend on `SettingsRepository` or `DataStore`.
- **Navigation, Lifecycle & Permissions:**
  - Settings screen opens in a modal-like flow on the Navigation 3 `Back Stack`, keeping `MeterViewModel` alive.
  - **Separate manual pause from automatic pause:** Manual `Pause` stays paused across settings/background round-trips until the user taps `Resume`. Automatic pauses (settings open, app backgrounded, missing permission) auto-resume with a short gap only if not manually paused.
  - **Split lifecycle triggers:** Navigation 3 notifies `MeterViewModel` on settings open/close; a `@Singleton` `ProcessLifecycleOwner` observer in `core/lifecycle` exposes app foreground/background state as a `Flow` consumed via a `UseCase` (configuration changes / rotation do NOT trigger background pause).
  - **Permission handling:** The UI layer checks and requests `RECORD_AUDIO` and pushes the freshly evaluated 3-state result (granted / denied / permanently denied) to `MeterViewModel` on launch, permission callback, and every `ON_RESUME` — do **not** cache permission grant state permanently in memory or loop requests on denial. Keep `SecurityException` handling inside `AudioSource` as a last line of defense.
  - **Process death:** Do **not** use `SavedStateHandle` for session data; start a fresh clean session on process death while settings persist in `Preferences DataStore`. Tie session lifetime to `MeterViewModel` (`@ViewModelScoped`) and release resources in `onCleared()`.

## 5. Feature Scope (v1)
### Included
- Live dB readout and gauge + time-series graph.
- `Min / Avg / Max` session stats, `Fast / Slow` response mode, calibration offset, graph duration, `Pause / Resume`, `Reset`, keep screen on.
- **Peak Hold indicator:** Stored raw before calibration, holds for ~2–3 seconds via monotonic clock, delivered on the fast path, cleared on `Reset`.
- **Session Timer:** Counts active running time only (pauses on manual or auto pause, cleared on `Reset`), updated on the slow path (~1 Hz).
- **Integer vs. Decimal display toggle:** Formatting only in `feature/meter/ui` (`64 dB` vs `64.2 dB`), stored in `Preferences DataStore`.
- **Theme mode selector (`System / Dark / Light`):** Stored in `Preferences DataStore`; Dynamic Color is always enabled with no toggle in settings or DataStore.
- **Reset calibration to `0 dB` button:** Resets calibration offset to `0f` (disabled when already `0`) and moves `ScrollFieldState` back to zero.
- **Haptic feedback:** Use `LocalHapticFeedback` on `Pause / Resume`, `Reset`, and calibration reset (no extra permissions).

### Explicitly Out of Scope (v1 — Do Not Add)
- Measurement history / Room database.
- `FFT / Spectrum` analysis.
- Background `Foreground Service`.
- Descriptive noise level labels, warning threshold line / threshold setting, `C-Weighting`, share summary.

## 6. Material 3 Expressive (`1.6.0-alpha03`) Rules & Mapping
- **Theme (`core/ui/theme`):**
  - Use `MaterialExpressiveTheme` with `MotionScheme.expressive()` and `MaterialTheme.motionScheme` (do **not** use deprecated `LocalMotionScheme`).
  - Use `dynamicDarkColorScheme(context)` / `dynamicLightColorScheme(context)` directly (no `Color.kt` fallback palettes, no `SDK_INT` checks).
  - Use `Typography(fontFamily = ...)` so standard and `*Emphasized` styles stay aligned.
  - Keep fixed sound-level semantic colors (quiet / moderate / loud) centralized in `core/ui/theme`, separate from dynamic surface roles.
- **Wrapper isolation (`core/ui/components`):** Wrap alpha/experimental APIs (`ScrollField`, `LoadingIndicator`, `ContainedLoadingIndicator`, `SegmentedListItem`, `SplitButtonLayout`, `HorizontalFloatingToolbar`) with narrowly scoped `@OptIn(ExperimentalMaterial3ExpressiveApi::class)` annotations where required.
- **Component mapping:**
  - **`feature/settings`:**
    - `ScrollField` (`rememberScrollFieldState`, `flingBehavior`, `selectionAnimationSpec`, plus localized `contentDescription` and `fieldAccessibilityDescription`) for **calibration offset** (e.g., `-20` to `+20 dB`) and **graph duration**.
    - `SegmentedListItem` (`ListItemDefaults.segmentedShapes`) for grouped settings cards.
    - `ButtonGroup` + `ToggleButton` variants (`Modifier.animateWidth`) for `Fast / Slow`, integer/decimal, and `System / Dark / Light`.
    - Updated `Switch` (supporting thumb dragging) for keep screen on.
  - **`feature/meter`:**
    - `HorizontalFloatingToolbar` at bottom grouping `Pause / Resume` (morphing `ToggleButton` synced with haptics), `Reset`, and Settings.
    - `LoadingIndicator` / `ContainedLoadingIndicator` with `MaterialShapes` during mic initialization / auto-retries, plus `MaterialShapes` for permission or error states.
  - **`navigation`:** `HorizontalSharedAxisNavigationTransitions` / `FadeThroughNavigationTransitions` with `NavDisplay` and Predictive Back.
- **`1.6.0-alpha03` API guardrails:**
  - Use `SplitButtonLayout` (not renamed `SplitButton`).
  - Use `SliderState`-based `Slider` if a slider is ever used (stateless overload deprecated).
  - Use `TextFieldState`-based `TextField` / `OutlinedTextField` if a text field is ever used (value/onValueChange deprecated).
  - Prefer `Shapes.full` / `Shapes.none` and `ShapeDefaults.Full` / `ShapeDefaults.None` where appropriate.
- **Motion & Canvas exception:** Keep `MotionScheme.expressive()` and `flingBehavior` on UI chrome, buttons, navigation, and `ScrollField`. Do **not** apply spring overshoot to the live dB gauge arc/needle or graph points—they must track true `Fast / Slow` response.
- **Typography & BiDi specifics:** Apply `fontFeatureSettings = "tnum"` to the live dB readout, `Min / Avg / Max`, `Peak Hold`, and Session Timer. Isolate signed calibration values (e.g., `-2.5 dB`), timers (`00:00`), and embedded Latin units (`dB`, `Fast / Slow`) per `arabic-rtl-compose`.

## 7. Pending Decisions (Confirm Before Implementing Affected Files)
- **App locales:** Confirm whether both English (`values`) and Arabic (`values-ar`) are included in v1.
- **Numeral style:** Confirm Western (`0-9`) vs. Eastern Arabic (`٠-٩`) digits alongside `dB`.
- **RTL Canvas direction:** Confirm whether the dB gauge arc and time-series graph remain physically LTR inside Arabic mode.
- **Audio DSP edge cases:** Sample rate, `A-Weighting` filter coefficients, exact `Fast / Slow` constants, `Peak Hold` duration (`2s` vs `3s`), and resume gap duration.
