# Volcanologist

Native **Android BLE Controller** + **ESP32-S3 Google Nest Mini Voice Bridge** for the **Storz & Bickel Volcano Hybrid**.

## Projects in This Repository

### 1. Android BLE Controller ([app/](app/))
* Native Kotlin + Jetpack Compose + Material 3 app (S&B orange/white industrial UI)
* Direct Android `BluetoothGatt` control (no cross-platform BLE wrapper)
* **LEGO RCX-style drag-and-drop Recipe Editor** with official **Flow One / Flow Two / Flow Three / Balloon** presets and 3 Favorite quick-launch slots
* **First-bag manual calibration → automatic proportional bag scaling** across multiple saved bag sizes
* Foreground Service (`connectedDevice`) for Samsung One UI background protection
* Download ready-to-install APKs from [Releases](https://github.com/u10100123/volcanologist/releases)

### 2. ESP32-S3 Google Nest Mini Voice Bridge ([esp32s3-voice-bridge/](esp32s3-voice-bridge/))
* Hands-free voice control via **Google Nest Mini** + **SinricPro** (100% free 3-device tier — no Home Assistant required):
  * *"OK Google, Volcano Flow 1"*
  * *"OK Google, Volcano Flow 2"*
  * *"OK Google, Volcano Flow 3"*
  * *"OK Google, Stop Volcano"*
* Connects directly to the Volcano Hybrid over **NimBLE** with 4x verified pump-off retries, 90s safety timeout, hardware BOOT emergency stop, and idle BLE auto-release for Android app coexistence
* Built-in local Web Control Panel at `http://volcano.local` for bag calibration and live telemetry
* See the complete step-by-step setup guide in [esp32s3-voice-bridge/README.md](esp32s3-voice-bridge/README.md)
