# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

An Android app (Kotlin + Jetpack Compose, Material3) that **simulates** a Metasploit Pro / Armitage-style penetration-testing console for cybersecurity education. There is **no real network exploitation** — every "exploit", session, console command, and AI response is mocked in-memory. Treat all the offensive-security strings as canned educational content, not live tooling.

## Build / Test commands

There is **no Gradle wrapper** in this repo (`gradlew` is absent). The intended workflow is Android Studio (see `README.md`): Open the project, let it sync, and run on an emulator/device. If a `gradle` is on PATH, the equivalents are:

- Build debug APK: `gradle :app:assembleDebug`
- Unit tests (Robolectric, JVM): `gradle :app:testDebugUnitTest`
- Single test class: `gradle :app:testDebugUnitTest --tests "com.example.GreetingScreenshotTest"`
- Record/verify screenshots (Roborazzi): add `-Proborazzi.test.record=true` (record) or `-Proborazzi.test.verify=true` (verify) to the unit-test task.

Notes:
- **`.env` is required to build.** The Secrets Gradle plugin reads `GEMINI_API_KEY` from `.env` (falling back to `.env.example`) and exposes it as `BuildConfig.GEMINI_API_KEY`. Copy `.env.example` to `.env` and set the key. (Runtime AI is now on-device via AICore — this key is no longer used at runtime, but the build still expects the file.)
- **On-device AI requires AICore.** Real `Gemma 4 (E2B)` inference only runs on devices enrolled in the **AICore Developer Preview** with a supported NPU (Galaxy S25/S26). On any other device the app falls back to offline templates — no crash. The `com.google.mlkit:genai-prompt` library forces **`minSdk 26`**.
- The default `release` build type signs with a `release` keystore expecting `KEYSTORE_PATH` / `STORE_PASSWORD` / `KEY_PASSWORD` env vars. For local debug builds without that keystore, follow README step 5 (remove the `debugConfig` signingConfig line) or just use the `debug` build type.
- `minSdk 26`, `targetSdk`/`compileSdk 36`, Java 11.

## Architecture

The app is a **single-Activity, no-navigation-library** Compose app. Everything routes through one screen switcher driven by an enum.

- **`MainActivity.kt`** — `MainCyberLabNavigator` is the whole shell: a left icon rail that flips a `currentTab: ActiveScreenTab` enum, and a `when (currentTab)` block that renders one of the 8 screens. There is no NavHost; "navigation" is just enum state. This composable also owns the AI co-pilot drawer state and the `triggerAiQuery` helper, and wires every screen's callbacks to `MsfRepository` functions.

- **`data/MsfRepository.kt`** — a **singleton `object`** that is the single source of truth for all app state. It holds everything in `MutableStateFlow`s (workspaces, sessions, modules, listeners, consoles, tasks, server config) exposed as read-only `StateFlow`s. Screens collect these via `collectAsStateWithLifecycle()` in `MainActivity`. All mutations go through repository functions that replace the flow's `.value` with a new immutable copy. There is **no ViewModel layer and no persistence** (Room is on the classpath but unused) — state lives only for the process lifetime and is re-seeded by `initializeDefaultData()` on construction.

  Key simulated behaviors live here:
  - `executeSimulatedExploit` — fake exploit chain; succeeds only if the target host has a vulnerability whose `exploitModule` matches the module path; creates an `ActiveSession`.
  - `executeSessionCommand` — Meterpreter command emulator (`sysinfo`, `getuid`, `ps`, `hashdump`, `screenshot`, `pivoting`); some commands have side effects (e.g. `hashdump` auto-adds evidence + credentials).
  - `executeConsoleCommand` — msfconsole emulator with module context (`use`/`set`/`show options`/`exploit`/`search`/`sessions`/`db_nmap`), tracking `activeModulePath` and `currentPrompt` per console instance.
  - `importNmapScan` — keyword-sniffs the input text to inject canned hosts; it does not parse real Nmap XML.

- **`data/MsfModels.kt`** — all data classes and enums (`Workspace`, `Host`, `Vulnerability`, `MetasploitModule`, `ActiveSession`, `ConsoleLine`, etc.). Console output is modeled as `List<ConsoleLine>` where each line has a `ConsoleLineType` (INFO/SUCCESS/ERROR/INPUT/SYSTEM) used for terminal coloring.

- **`data/GemmaRepository.kt`** — singleton for **on-device GenAI** via the ML Kit GenAI **Prompt API** (`com.google.mlkit:genai-prompt`), which is backed by **Android AICore** and runs the system-managed model on the device **NPU**. On AICore-Developer-Preview-enrolled Galaxy S25/S26 devices the `PREVIEW` model is the **Gemma 4 (E2B)** build — selected via `Generation.getClient(generationConfig { modelConfig { releaseStage = PREVIEW; preference = FULL } })`. `generateContent(prompt, useOnDeviceModel)` returns a `Flow<String>` that emits progressively-accumulated text streamed from `generateContentStream`. Call `GemmaRepository.initialize(context)` once (done in `MainActivity.onCreate`) to supply an application context to AICore. **Graceful fallback:** if `checkStatus()` is `UNAVAILABLE`, AICore throws (e.g. `FEATURE_NOT_FOUND` on non-enrolled devices), or `useOnDeviceModel` is false, it emits keyword-matched **offline educational templates** instead, prefixed with a `_[Falling back…]_` banner. Offline prompts use structured prefixes (`module:`, `host:`, `os:`, `ports:`, `console:`). There is no longer any cloud/REST path — the old `GEMINI_API_KEY` is unused at runtime (still read by the Secrets plugin only because the build references `BuildConfig`).

  **Model picker + download:** the repo probes the four AICore variants (PREVIEW/STABLE × FULL/FAST) via `checkStatus()` and exposes `modelOptions` (each with a `FeatureStatus`), `selectedModelId`, and `downloadState` (`ModelDownloadState`: Idle/Downloading(bytes)/Completed/Failed) as `StateFlow`s. `refreshAvailableModels()` re-scans (no download), `selectModel(id)` switches the active variant, and `downloadModel(id)` streams `download(): Flow<DownloadStatus>` into `downloadState`. The AI panel UI lists downloaded variants (selectable) and downloadable ones (with a Download button + live progress); on completion the variant is auto-selected.

- **`ui/screens/`** — one Composable per `ActiveScreenTab`. They are stateless w.r.t. app data: they receive collected state + callbacks as params from `MainCyberLabNavigator`.

- **`ui/theme/`** — Material3 dark theme. `Color.kt` defines named colors (e.g. `ElegantDarkGreen`) referenced directly in screens.

### Data-flow pattern to follow

When adding a feature: add state as a `MutableStateFlow` in `MsfRepository`, expose a read-only `StateFlow`, add mutation function(s) that emit new immutable copies, collect the flow in `MainCyberLabNavigator`, and pass value + lambda callbacks down to the screen. Do not introduce a ViewModel or NavHost unless intentionally changing the architecture — the codebase deliberately centralizes everything in the repository singleton.

## Testing

Tests use **Robolectric** + **Roborazzi** for JVM-side Compose screenshot tests (`GraphicsMode.NATIVE`, Pixel8 qualifiers, sdk 36). `GreetingScreenshotTest` renders `MainCyberLabNavigator` and captures `src/test/screenshots/greeting.png`. The other `Example*Test` files are template stubs.
