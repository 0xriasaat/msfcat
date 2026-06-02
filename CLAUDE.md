# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

An Android app (Kotlin + Jetpack Compose, Material3) — a Metasploit Pro / Armitage-style
penetration-testing console for cybersecurity education. It is a **real client for a live
Metasploit Framework RPC service (`msfrpcd`)**: workspaces, hosts, sessions, consoles,
modules, jobs/listeners and payload generation are all driven over RPC against a server the
operator controls. (Earlier versions of this app were fully in-memory mocks; that has been
replaced — see git history. A few app-only concepts remain local, noted below.)

On-device AI is real too: it runs **Gemma 4 (E2B)** on the device NPU via Android AICore.

## Build / Test commands

A Gradle wrapper **is** present (`gradlew.bat` / `gradlew`, Gradle 9.3.1 for AGP 9.1.1). Use it,
or open in Android Studio.

- Build debug APK: `./gradlew :app:assembleDebug` (Windows: `.\gradlew.bat :app:assembleDebug`)
- Install on a connected device: `adb install -r app/build/outputs/apk/debug/app-debug.apk`
- Unit tests (Robolectric, JVM): `./gradlew :app:testDebugUnitTest`
- Single test class: `./gradlew :app:testDebugUnitTest --tests "com.example.GreetingScreenshotTest"`
- Record/verify screenshots (Roborazzi): add `-Proborazzi.test.record=true` / `-Proborazzi.test.verify=true`.

Notes:
- **`.env` is required to build.** The Secrets Gradle plugin reads `GEMINI_API_KEY` from `.env`
  (falling back to `.env.example`) and exposes it as `BuildConfig.GEMINI_API_KEY`. The key is
  **unused at runtime** (AI is on-device via AICore) — the build just references `BuildConfig`,
  so the file must exist. Copy `.env.example` to `.env`.
- **On-device AI requires AICore.** Real `Gemma 4 (E2B)` inference only runs on devices enrolled
  in the **AICore Developer Preview** with a supported NPU (Galaxy S25/S26). Elsewhere the AI panel
  emits a short "unavailable" message instead (no crash, no offline templates). `genai-prompt`
  forces **`minSdk 26`**. AICore models cap `maxOutputTokens` at **256**.
- Signing: the `debug` build type signs with `debug.keystore` (`debugConfig`, store/key pass
  `android`); generate it with keytool if missing. The `release` type expects `KEYSTORE_PATH` /
  `STORE_PASSWORD` / `KEY_PASSWORD` env vars.
- `minSdk 26`, `targetSdk`/`compileSdk 36`, Java 11.

## Connecting to msfrpcd

On the **RPC Tunnel** tab (inside the Workspaces screen) set host, port (default `55553`), SSL
(default on — msfrpcd uses a self-signed cert, which the client trusts), and the **MSFRPC Token**
field as `user:pass` (e.g. `msf:yourpass`; a bare value defaults the username to `msf`). The
live connection and RPC-derived state live **only for the process lifetime** — relaunching drops
the session, so you reconnect. **But the connection details (host/port/SSL/token) are persisted**
in `EncryptedSharedPreferences` and prefilled on launch (see `initPersistence`), so you don't
retype them. The host/token fields also expose Android Autofill hints (Google Password Manager /
Samsung Pass), though that's best-effort on Compose 1.7 and the encrypted prefs are the reliable path.

## Architecture

Single-Activity, **no navigation library**. Everything routes through one enum-driven screen switcher.

- **`MainActivity.kt`** — `MainCyberLabNavigator` is the shell: a left icon rail flips a
  `currentTab: ActiveScreenTab` enum (`DASHBOARD`, `AI_DASHBOARD`, `NETWORK_TOPOLOGY`, `MODULES`,
  `LISTENERS`, `AUTOMATION`, `TERMINALS`, `SESSIONS` — 8 tabs), and a `when (currentTab)` block renders the
  matching screen. The AI co-pilot is a **floating panel/drawer**, not a tab. This composable
  collects every `MsfRepository`/`GemmaRepository` flow via `collectAsStateWithLifecycle()` and
  wires each screen's callbacks back to repository functions. Suspend repo calls run in a
  `rememberCoroutineScope()`.

- **`data/MsfRpcClient.kt`** — low-level `msfrpcd` client. Transport is HTTP POST of a
  MessagePack-encoded array `[method, token?, args...]` to `/api/1.0/` (Jackson +
  `org.msgpack:jackson-dataformat-msgpack`). `login(user, pass)` stores the auth token; `call(method,
  vararg args)` auto-injects it. Trust-all TLS when `useSsl`. Companion helpers `stringOf`/`intOf`
  coerce msgpack values (String/ByteArray/Number).

- **`data/MsfRepository.kt`** — **singleton `object`**, single source of truth, RPC-backed. Holds
  all state in `MutableStateFlow`s exposed as read-only `StateFlow`s (workspaces, sessions, modules,
  listeners, consoles, tasks, server config, available payloads/encoders, generated payloads,
  payload-host state). Mutations emit new immutable copies. **No ViewModel, no persistence** (Room is
  on the classpath but unused). Key real behaviors:
  - `connectToServer()` parses `user:pass`, logs in, `refreshAll()`, then `startPolling()`.
  - **Polling**: while connected, a background job re-fetches `session.list` + `job.list` every ~4s
    so sessions/listeners opened anywhere (incl. msfconsole) appear automatically. `refreshNow()` is
    a manual one-shot (not yet wired to UI).
  - `refreshWorkspaces/Sessions/Consoles/Listeners/Modules/Payloads` map RPC responses to models
    (`db.workspaces`/`db.hosts`/`db.services`/`db.vulns`/`db.creds`, `session.list`, `console.list`,
    `job.list`, `module.exploits`, `module.payloads`/`module.encoders`).
  - `executeExploit(module, targetIp)` runs `module.execute("exploit", …)` then polls `session.list`
    for a new session.
  - `executeSessionCommand` / `runSessionCommand` — write+read a session via
    `session.meterpreter_write`/`meterpreter_read` (or `shell_*`); the latter **returns** the output
    (used by the file/process browsers). Shared helper `sessionWriteRead`.
  - `executeConsoleCommand` / `createMsfConsole` / `deleteMsfConsole` — `console.write`/`read`/
    `create`/`destroy`.
  - `createListener` / `editListener` / `deleteListener` — `module.execute("exploit","multi/handler",…)`
    with PAYLOAD/LHOST/LPORT, and `job.stop`. Because `job.list` returns no payload/port/lhost, a local
    `listenerConfigs` overlay (keyed by returned `job_id`) preserves them.
  - `generatePayload(PayloadGenOptions)` — `module.execute("payload", name, datastore)` with msfvenom-style
    options (LHOST/LPORT/Format/Encoder/Iterations/BadChars/NopSledSize/Template + free-form extras);
    returns a `GeneratedPayload` (raw bytes Base64'd + hex/text preview). `hostPayload`/`stopHostingPayload`
    serve it over HTTP (see `PayloadHostServer`); `payloadBytes`/`payloadFileName` help the UI Save it.
  - **Automation** (saved-script/workflow data persisted as JSON in a plain `msf_automation` prefs
    blob, loaded in `initPersistence`):
    - Listener `AutoRunScript`: `createListener`/`editListener` take `autoCommands` and set the
      handler's `AutoRunScript = multi_console_command -c "..."` (runs on new meterpreter sessions).
    - `runResourceOnSession(sessionId, body)` — run rc lines on a session (via `sessionWriteRead`).
    - `runResourceInConsole(body)` — feed rc lines into a transient console (full msfconsole rc).
    - `scripts` flow + `addScript`/`updateScript`/`deleteScript` (saved-script library).
    - `workflows` flow + `saveWorkflow`/`deleteWorkflow`; `runWorkflow(wf)` runs ordered steps
      (EXPLOIT→`executeExploit`, AUX/POST→`runModule`, COMMANDS/SCRIPT→`runResourceOnSession` on the
      last-opened session) streaming progress into `workflowRun`. `buildStepModule` maps a step to a
      `MetasploitModule`.
    - `importArtifact(kind, relativePath, content)` — writes a custom module/plugin/script/payload to
      `~/.msf4/...` on the MSF host via a `<ruby>` Base64 file-write in a transient console, then
      `reload_all`/`load`.
  - **Local-only overlays** (no MSF RPC equivalent), kept in maps and merged via `rebuildWorkspaces()`:
    host topology positions, evidence, lab checkpoints, reports, workspace descriptions, task log.
  - **Persistence**: `initPersistence(context)` (called from `MainActivity.onCreate`) loads
    host/port/SSL/token from **`EncryptedSharedPreferences`** (AES‑256, Keystore-backed; falls back
    to plain prefs if Keystore init fails) and prefills `serverConfig`; `updateServerConfig` writes
    them back. Only the *connection details* persist — not sessions/workspaces.
  - **Status surfacing**: `publishStatus()` updates the ongoing notification + home-screen widget on
    connect/disconnect and after each session/listener poll. `refreshSessions` diffs against a
    connect-time baseline (`knownSessionIds` / `sessionBaselineReady`) to fire a "new session" alert
    only for genuinely new sessions.
  - msgpack helpers `asMap()`/`asList()`.

- **`data/PayloadHostServer.kt`** — tiny single-file HTTP/1.0 server (raw `ServerSocket`, daemon
  thread) that serves one in-memory payload buffer as an `attachment`, for hosting a generated
  payload so a target can download it. `localIpAddress()` finds the device's site-local IPv4.

- **`data/AppNotifications.kt`** — notification helper. Two channels: the **ongoing status**
  notification (`buildStatusNotification`, owned by `ConnectionService`) and a **high-priority "new
  session"** alert (`showNewSession`). `ensureChannel` is called from `initPersistence`; posting is
  best-effort and no-ops without `POST_NOTIFICATIONS` (requested at runtime on API 33+ in
  `MainActivity.onCreate`).

- **`service/ConnectionService.kt`** — **foreground service** (`foregroundServiceType="dataSync"`,
  permissions `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_DATA_SYNC`) that keeps the process — and
  thus the RPC connection + poller — alive in the background and owns the status notification.
  `publishStatus()` calls `ConnectionService.start(ctx)` on connect / count-changes (re-posts the
  notification via `startForeground`) and `stop(ctx)` on disconnect. `START_NOT_STICKY` (no
  auto-restart, since the in-memory session is gone if the OS kills it).

- **`ui/screens/AutomationScreen.kt`** — the **Automation** tab, three sub-tabs: **Scripts**
  (saved rc-script library, run-in-console), **Workflows** (build ordered playbooks + live run
  progress bound to `workflowRun`), **Import** (push a custom artifact to the MSF host, with optional
  SAF `.rb` file load). RC entry points also live in the listener dialog (`ListenersScreen.kt`,
  auto-run field) and the Sessions screen (`SessionsBrowserScreen.kt`, "Run Script").

- **`widget/MsfWidgetProvider.kt`** — home-screen `AppWidgetProvider` (layout
  `res/layout/widget_msf_status.xml`, config `res/xml/msf_widget_info.xml`, registered as a
  `<receiver>` in the manifest). Shows live connection status + session/listener counts (read from a
  small `msf_widget` prefs blob written by `pushUpdate`); tapping it opens the app.

- **`data/MsfModels.kt`** — data classes/enums (`ServerConfig`, `Workspace`, `Host`, `Service`,
  `Vulnerability`, `Credential`, `MetasploitModule`, `ModuleOption`, `ActiveSession`, `ConsoleLine` +
  `ConsoleLineType`, `Listener` (incl. `lhost`), `PayloadGenOptions`, `GeneratedPayload`,
  `PayloadHostState`, etc.).

- **`data/GemmaRepository.kt`** — singleton for **on-device GenAI** via ML Kit GenAI **Prompt API**
  (`com.google.mlkit:genai-prompt`), backed by **AICore** on the NPU. `generateContent(prompt,
  useOnDeviceModel)` returns a `Flow<String>` streaming progressively-accumulated text from
  `generateContentStream`. Call `GemmaRepository.initialize(context)` once in `MainActivity.onCreate`.
  If AICore/the model is unavailable (non-enrolled device, `checkStatus()` UNAVAILABLE) or
  `useOnDeviceModel` is false, it emits a short explanatory message — **there are no offline templates
  and no cloud/REST path**. **Model picker + download:** probes the four AICore variants
  (PREVIEW/STABLE × FULL/FAST) via `checkStatus()`, exposing `modelOptions`, `selectedModelId`, and
  `downloadState`; `refreshAvailableModels()`, `selectModel(id)`, `downloadModel(id)` (streams
  `download()` progress). The floating AI panel lists downloaded/downloadable variants.

- **`ui/screens/`** — one Composable per screen (plus `AiAssistantPanel`). Stateless w.r.t. app data:
  they receive collected state + callbacks from `MainCyberLabNavigator`. `SessionsBrowserScreen`'s
  filesystem/process tabs call `MsfRepository.runSessionCommand` directly and parse real `ls`/`ps`
  output (`parseLsOutput`/`parsePsOutput`).

- **`ui/theme/`** — Material3 dark theme; `Color.kt` defines named colors used directly in screens.

### Data-flow pattern to follow

Add state as a `MutableStateFlow` in `MsfRepository`, expose a read-only `StateFlow`, add mutation
function(s) (RPC call + emit new immutable copy), collect the flow in `MainCyberLabNavigator`, and pass
value + lambda callbacks to the screen. Don't introduce a ViewModel or NavHost — the codebase
deliberately centralizes everything in the repository singleton.

## Roadmap / TODO — Armitage feature parity

Features Armitage has that this app is missing. **#1 and #2 are now implemented** (kept here for
context); the rest are open, roughly in priority order.

- [x] **1. Real scanning from the GUI** — `MsfRepository.scanTarget(target, profile)` runs `db_nmap`
  through a transient console; results import into the workspace. Wired to the topology per-host
  **Scan** button and a network-wide **Scan** dialog (target + profile). Replaced the old fake stub.
- [x] **2. Find Attacks + exploit `check`** — `MsfRepository.findAttacks(host)` searches MSF
  (`module.search`) per open service/port and returns candidate exploits (topology **Find Attacks**
  button → results dialog → opens the module with RHOSTS pre-filled). `MsfRepository.checkExploit(
  modulePath, targetIp)` runs `check` in a transient console; surfaced as a **Check** button in
  `ModuleBrowserScreen`.
- [ ] **3. Pivoting setup** — actually *create* routes (`run autoroute -s <subnet>`) and start a
  SOCKS proxy / port forwards, not just print routes. The topology "Pivot" action is still a fake stub.
- [ ] **4. Post-module launcher** — browse/run `post/*` modules against a session; add `getsystem`
  and file **upload** to target (currently download + rm only).
- [ ] **5. "Hail Mary" auto-exploit** — try all matching exploits against a host/workspace.
- [ ] **6. Bruteforce / login wizards** — `ssh_login`, `smb_login`, pass-the-hash flows.
- [ ] **7. Aux scanner wizards** — portscan/SMB/SSH version sweeps as guided forms.
- [ ] **8. Add host manually / DNS enum**; sortable services table; host filtering / dynamic workspaces.
- [ ] **9. Team server / collaboration** — multi-user shared sessions, shared targets/event log,
  deconfliction, chat (large effort).
- [ ] **10. Extra post-ex**: webcam snap, keyscan/keylogging, kiwi/mimikatz, token stealing.

Non-Armitage extras this app already has: msfvenom-style **payload generation** + Save + HTTP
hosting, an **on-device AI tutor** (Gemma 4 on NPU), listener **edit** with explicit LHOST,
**encrypted persistence** of connection details, a **foreground service** that keeps the connection
+ poller alive in the background with an ongoing **status notification** + "new session" alerts, and
a **home-screen widget** showing live connection/session status.

## Testing

Tests use **Robolectric** + **Roborazzi** for JVM-side Compose screenshot tests (`GraphicsMode.NATIVE`,
Pixel8 qualifiers, sdk 36). `GreetingScreenshotTest` renders `MainCyberLabNavigator` and captures
`src/test/screenshots/greeting.png`. (The old `Example*Test` template stubs were removed.)
