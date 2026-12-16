# Text Sharer

Text Sharer is a cross-platform desktop and mobile app for sending text between devices on the same local network. The Windows app hosts a WebSocket relay and QR-based connection details, while the Android app connects to that relay and can scan the QR code from a device camera.

Built with **Tauri 2, Rust, SQLite, WebSockets, HTML, CSS, and JavaScript**.

> [!NOTE]
> Text Sharer is designed for a trusted local network. It currently uses plain `ws://` connections and does not provide end-to-end encryption or user authentication.

## Features

- Send text between Windows and Android devices
- Host a WebSocket server from the Windows desktop app
- Share the server address through a QR code
- Scan QR codes with an Android device camera
- Choose all connected devices or selected recipients
- Store received messages locally with SQLite
- Copy messages and open detected URLs, email addresses, or phone numbers
- Use the Android share sheet through the app's text-share intent
- Switch between light and dark themes

## How It Works

```mermaid
flowchart LR
    A[Windows desktop app] -->|Tauri sidecar| B[Node.js WebSocket relay]
    C[Android app] -->|ws:// LAN address| B
    D[Another client] -->|ws:// LAN address| B
    B -->|Client list and selected messages| A
    B -->|Client list and selected messages| C
    B -->|Client list and selected messages| D
    A -->|Tauri commands| E[(SQLite)]
    C -->|Tauri commands| F[(SQLite)]
```

1. The Windows app starts the Node.js WebSocket relay as a Tauri sidecar.
2. The relay listens on port `8080` and assigns each connected client a UUID.
3. The Windows app displays its private IPv4 address and a QR code containing the WebSocket URL.
4. Android users can enter the URL manually or scan the QR code.
5. Users select one or more recipients; messages with no recipients are broadcast to all clients.
6. Received messages are saved in a local SQLite database and loaded when the app starts.

## Download

Prebuilt artifacts are available in [`bin`](./bin):

- **Windows:** [`Text Sharer_0.1.0_x64_en-US.msi`](./bin/Text%20Sharer_0.1.0_x64_en-US.msi)
- **Android:** [`app-universal-release-signed.apk`](./bin/app-universal-release-signed.apk)

## Project Structure

```text
text_sharer/
├── Android/
│   └── src-tauri/
│       ├── frontend/       # Android web interface
│       ├── gen/android/    # Generated Android project
│       └── src/            # Rust/Tauri commands and SQLite storage
├── Windows/
│   ├── src-tauri/
│   │   ├── frontend/       # Windows web interface
│   │   ├── src/            # Rust/Tauri commands and SQLite storage
│   │   └── tauri.conf.json # Tauri configuration and sidecar settings
│   └── ws-sidecar/
│       ├── index.js        # WebSocket relay
│       └── package.json
└── bin/                    # Prebuilt Windows and Android artifacts
```

## Prerequisites

### Windows host

- Windows 10 or later
- [Node.js](https://nodejs.org/) 18+
- [Rust](https://www.rust-lang.org/tools/install)
- [Tauri 2 prerequisites](https://v2.tauri.app/start/prerequisites/)
- The Windows and mobile devices must be on the same local network

### Android client

- Android device or emulator
- Camera access for QR scanning
- A browser/WebView implementation that supports `BarcodeDetector`

## Run the Windows App

From the Windows sidecar directory, install the relay dependency and build its executable:

```powershell
cd Windows\ws-sidecar
npm install ws esbuild
npx esbuild index.js --bundle --platform=node --format=cjs --outfile=index.exe
```

Place the built executable at the path configured by `tauri.conf.json`, then move the Tauri project to the expected binary name:

```powershell
cd ..\src-tauri
mkdir binaries
Copy-Item ..\ws-sidecar\index.exe .\binaries\index-x86_64-pc-windows-gnu.exe
```

Build or run the desktop app:

```powershell
cargo tauri dev
# or
cargo tauri build
```

Before starting a connection, click **Start Server** in the Windows app. The app will display a LAN WebSocket URL such as `ws://192.168.1.25:8080` and a matching QR code.

## Run the Android App

The Android project includes a Tauri-generated Gradle project. With Android Studio and the Android SDK configured:

```powershell
cd Android\src-tauri
cargo tauri android dev
```

To produce a signed or release APK:

```powershell
cargo tauri android build
```

On the Android app:

1. Enter the Windows computer's WebSocket URL, or scan the QR code.
2. Enter a display name.
3. Connect and select recipients, or leave recipients unselected to broadcast.

## Development

Run the SQLite unit test in either Tauri project:

```powershell
cd Windows\src-tauri
cargo test

cd ..\..\Android\src-tauri
cargo test
```

The SQLite module contains tests for schema initialization and ordered message persistence.

## Technical Highlights

- **Cross-platform shell:** Tauri 2 provides a Rust backend and native application window for both desktop and Android.
- **Native storage:** Rust and `rusqlite` manage a local `messages.sqlite3` database.
- **Process integration:** The Windows app launches and controls a Node.js WebSocket relay through a Tauri sidecar.
- **LAN discovery:** The Rust backend discovers the active private IPv4 address instead of exposing a loopback address.
- **Client routing:** The relay maintains a live client registry and routes messages to explicitly selected UUIDs or all clients.
- **Mobile workflow:** Android supports QR scanning, camera permissions, the system share intent, and local history persistence.
- **Safe rendering:** Incoming message text is HTML-escaped before URL and contact patterns are converted to links.

## Limitations

- Both devices must be reachable on the same network.
- The relay is unauthenticated and the transport is unencrypted (`ws://`).
- QR scanning requires a compatible Android WebView and camera permission.
- The Windows sidecar depends on a prebuilt platform-specific executable.
- The Node relay prompts for approval from non-loopback connections; the Windows UI writes the prompt response to the sidecar process.

## License

No license is currently specified. A license can be added here before the project is reused or distributed publicly.
