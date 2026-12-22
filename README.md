# GitHub Copilot Android (Desktop-Style Agent App)

A Kotlin + Jetpack Compose (Material 3) Android app modeled after the GitHub Copilot desktop experience, paired with a lightweight Node.js/TypeScript **Copilot SDK Bridge Server** using the official `@microsoft/copilot-sdk` (v2).

## Why a Bridge Server?

The GitHub Copilot SDK (transitioning to Microsoft Copilot SDK in `microsoft/copilot-sdk`) drives the Copilot agent runtime over protocol-4 JSON-RPC. Its native runtime is bundled for desktop/server platforms (`linux-x64`, macOS, Windows) via C ABI or the Copilot CLI—there is no native `android-arm64` runtime for Android ART.

This project matches the official architecture by running the real Copilot SDK inside `bridge-server/` on your computer/server and streaming events (`assistant.message_delta`, `tool.execution_start`, `tool.execution_complete`, `session.task_complete`, `session.idle`, `session.error`) to the Android app over HTTP + Server-Sent Events (SSE).

## Project Structure

- `bridge-server/` — TypeScript/Express bridge using `@microsoft/copilot-sdk` (`CopilotClient`, `RuntimeConnection`, `createSession`, `setModel`, `listModels`, `getAuthStatus`, `session.send`, `session.abort`).
- `android-app/` — Gradle Kotlin DSL Android project (API 26+, Jetpack Compose, Material 3, OkHttp SSE, `EncryptedSharedPreferences`).

## 1. Run the Bridge Server

Prerequisites: Node.js 20.19+ (or 22.12+), authenticated GitHub Copilot CLI (`copilot login`) or a fine-grained PAT in `COPILOT_GITHUB_TOKEN` / `GH_TOKEN` / `GITHUB_TOKEN`.

```bash
cd bridge-server
cp .env.example .env
# Edit .env to set BRIDGE_API_KEY (optional but recommended for LAN/remote use)
npm install
npm run dev
```

Health check:
```bash
curl http://127.0.0.1:8787/health
```

Security default: `BRIDGE_ALLOW_ALL_TOOLS` defaults to `false`. The bridge only exposes safe tool auto-approval when you explicitly opt in (`BRIDGE_ALLOW_ALL_TOOLS=true`), and you can require a bearer token via `BRIDGE_API_KEY`.

## 2. Open & Build the Android App

1. Open `android-app/` in Android Studio (Meerkat / Narwhal or newer with JDK 17).
2. Let Gradle sync using `gradle/libs.versions.toml` (AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.12.01).
3. Run on an emulator or physical device, or build from the command line:
   ```bash
   cd android-app
   ./gradlew assembleDebug
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
   (On first build outside Android Studio, run `gradle wrapper` or open in Android Studio so the Gradle wrapper JAR is generated.)

## 3. Connect Android App to Bridge

Open **Settings** (gear icon) in the app:
- **Android Emulator** pointing at your host machine: `http://10.0.2.2:8787`
- **Physical Phone on the same Wi-Fi**: `http://<YOUR_PC_LAN_IP>:8787`
- **Remote / Tailscale / HTTPS Tunnel**: `https://<YOUR_HOST>`
- **Bridge API Key / Token**: Enter your `BRIDGE_API_KEY` (stored encrypted via `EncryptedSharedPreferences` backed by Android Keystore).

## Features Included

- Streaming chat & agent session UI with live token deltas (`assistant.message_delta`)
- Tool-call / agent-step status cards (`tool.execution_start` / `tool.execution_complete`)
- Syntax-styled fenced code blocks with one-tap Copy button
- Stop / Cancel generation (`session.abort()`)
- Session history drawer (create, switch, delete sessions)
- Model picker populated dynamically from `client.listModels()`
- Repository / workspace context selector & snippet attachment
- Quick slash commands (`/explain`, `/fix`, `/review`, `/tests`, `/plan`, `/clear`)
- Secure encrypted settings screen with live bridge connectivity & auth status check

## Notes on Transition & APIs

- Per `microsoft/copilot-sdk`, GitHub Copilot SDK is transitioning to Microsoft Copilot SDK while keeping existing package names (`@github/copilot-sdk`) working during the transition.
- `session.idle` is used as the authoritative completion signal; `session.idle` with `aborted: true` confirms cancellation.
- `COPILOT_GITHUB_TOKEN` / GitHub OAuth stays on the bridge host and is never hardcoded in the Android app.
