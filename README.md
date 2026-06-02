# msfcat 🐱

An Android Metasploit console — a modern, mobile-native alternative to Armitage/Metasploit Pro GUI, built with Kotlin + Jetpack Compose. It connects directly to a live `msfrpcd` instance over RPC and gives you a full penetration-testing workflow from your phone.

> **For authorized security testing and cybersecurity education only.**

---

## Features

- **Real RPC backend** — connects to `msfrpcd` over MessagePack-over-HTTP; no mocks, no stubs
- **Workspaces & host topology** — live host/service/vuln/credential data from the MSF database, with an interactive network graph
- **Sessions** — list, interact with, and run commands on active Meterpreter/shell sessions; includes file browser and process manager
- **Consoles** — full interactive `msfconsole` terminal tabs
- **Module browser** — search and launch exploit/auxiliary/post modules with auto-populated options
- **Listeners** — create, edit, and delete `multi/handler` listeners with AutoRunScript support
- **Payload generation** — msfvenom-style payload builder with format/encoder/badchars options; save to device or serve over HTTP for target download
- **Automation** — saved RC script library, ordered workflow playbooks, custom module/plugin import to the MSF host
- **Scanning** — `db_nmap` integration triggered from the topology UI
- **Find Attacks** — searches matching exploit modules per open service; `check` support in the module browser
- **On-device AI tutor** — Gemma 4 (E2B) running on the NPU via Android AICore (Galaxy S25/S26 Developer Preview)
- **Home-screen widget** — live connection status + session/listener counts
- **Encrypted persistence** — connection details stored in AES-256 `EncryptedSharedPreferences`; autofill hints for host/token fields
- **Background foreground service** — keeps the RPC connection and session poller alive while the app is backgrounded; ongoing status notification + "new session" high-priority alerts

---

## Requirements

- Android device running API 26+ (Android 8.0)
- A running `msfrpcd` instance reachable from the device (LAN, VPN, or reverse tunnel)
- Android Studio (for building from source)

---

## Building

```bash
# Clone
git clone https://github.com/0xriasaat/msfcat.git
cd msfcat

# Create the required .env file (value unused at runtime — just needed for the build)
echo "GEMINI_API_KEY=placeholder" > .env

# Build debug APK
./gradlew :app:assembleDebug          # Linux/macOS
.\gradlew.bat :app:assembleDebug      # Windows

# Install on connected device
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

> **Note:** The build references `BuildConfig.GEMINI_API_KEY` via the Secrets Gradle plugin. A placeholder value is fine — on-device AI uses Android AICore, not the Gemini REST API.

---

## Connecting to msfrpcd

Start `msfrpcd` on your Metasploit host:

```bash
msfrpcd -P yourpassword -S   # SSL on (default port 55553)
```

In the app, open the **RPC Tunnel** tab and enter:
- **Host** — IP or hostname of the MSF machine
- **Port** — `55553` (default)
- **SSL** — on (msfrpcd uses a self-signed cert; the app trusts it)
- **Token** — `msf:yourpassword` (format: `user:pass`; bare value defaults user to `msf`)

Connection details are saved in encrypted storage and prefilled on next launch.

---

## Architecture

| Layer | Technology |
|---|---|
| UI | Jetpack Compose + Material3 dark theme |
| State | `MutableStateFlow` in a singleton `MsfRepository` |
| RPC | MessagePack over HTTP POST to `/api/1.0/` (`jackson-dataformat-msgpack`) |
| AI | ML Kit GenAI Prompt API → Android AICore NPU |
| Persistence | `EncryptedSharedPreferences` (AES-256, Android Keystore) |
| Background | Foreground service (`dataSync`) |
| Widget | `AppWidgetProvider` + SharedPreferences bridge |
| Tests | Robolectric + Roborazzi screenshot tests |

Single-Activity, no NavHost — screen routing is an enum-driven `when` block in `MainActivity`.

---

## Screenshots

*Coming soon.*

---

## Disclaimer

This tool is intended for **authorized penetration testing, security research, and cybersecurity education**. Use it only against systems you own or have explicit written permission to test. Unauthorized use is illegal and unethical.

---

## License

Licensed under the [Apache License 2.0](LICENSE). See [NOTICE](NOTICE) for attribution.

Contributions are welcome — by submitting a contribution you agree it is licensed under Apache 2.0.
