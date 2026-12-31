# Volcanologist — Android BLE Controller & ESP32-S3 Google Home Voice Bridge

Native **Android BLE Controller** (English default UI, multi-architecture APKs for all mainstream Android phones) + **ESP32-S3 Google Home / Google Nest Voice Bridge** (with built-in **`http://volcano.local`** Web Control Panel) for the **Storz & Bickel Volcano Hybrid**.

---

## Table of Contents

* [Visual Overview (Screenshots)](#visual-overview-screenshots)
  * [Android BLE Controller App](#1-android-ble-controller-app-english-ui)
  * [`http://volcano.local` ESP32-S3 Web Control Panel](#2-httpvolcanolocal-esp32-s3-web-control-panel)
  * [Google Home + SinricPro + ESP32-S3 Hardware Setup](#3-google-home--sinricpro--esp32-s3-hardware-setup)
* [Part 1 — Android BLE Controller App (`app/`)](#part-1--android-ble-controller-app-app)
  * [Download Ready-to-Install APKs (Which APK For My Phone?)](#download-ready-to-install-apks-which-apk-for-my-phone)
  * [Key Android Features](#key-android-features)
  * [How First-Bag Calibration & Proportional Bag Scaling Works](#how-first-bag-calibration--proportional-bag-scaling-works)
  * [Phone Installation & Background BLE Protection (Samsung, Pixel, Xiaomi, OnePlus)](#phone-installation--background-ble-protection)
  * [Build Android APKs From Source](#build-android-apks-from-source)
* [Part 2 — ESP32-S3 Google Home / Nest Voice Bridge (`esp32s3-voice-bridge/`)](#part-2--esp32-s3-google-home--nest-voice-bridge-esp32s3-voice-bridge)
  * [Voice Commands & System Architecture](#voice-commands--system-architecture)
  * [Easy Step-by-Step Google Home Setup Guide](#easy-step-by-step-google-home-setup-guide)
  * [Using `http://volcano.local` & Bag Calibration](#step-7-calibrate-your-bag-once-at-httpvolcanolocal)
  * [Using Both the Android App & Google Home Together (1-BLE-Client Coexistence)](#using-both-the-android-app--google-home-together)
  * [Local REST API (`http://volcano.local/api/...`)](#local-rest-api-for-shortcuts-tasker--home-assistant)
  * [Hardware & Software Safety Protections](#hardware--software-safety-protections)
  * [Troubleshooting FAQ](#troubleshooting-faq)

---

## Visual Overview (Screenshots)

### 1. Android BLE Controller App (English UI)

| Dashboard & Live Telemetry | LEGO RCX Drag-and-Drop Block Editor | Bag Profiles & BLE Settings |
| :---: | :---: | :---: |
| <img src="docs/screenshots/android-dashboard.png" alt="Android Dashboard Screen" width="275" /> | <img src="docs/screenshots/android-block-editor.png" alt="Android LEGO RCX Block Editor" width="275" /> | <img src="docs/screenshots/android-bags-settings.png" alt="Android Bags and Settings Screen" width="275" /> |
| *Real-time temp (`190.0°C`), giant red `STOP · BAG FULL` button, bag switcher, Favorite slots & official S&B Flows* | *Interlocking `Temp`, `Wait / Soak`, and `Pump Air` blocks with live proportional bag-scaling preview* | *Multiple saved bag benchmarks (`Small Bag`, `Large Bag`), `85%–105%` pack-density slider, Simulator Mode & battery tips* |

---

### 2. `http://volcano.local` ESP32-S3 Web Control Panel

| `http://volcano.local` — Live Voice Flow Execution | `http://192.168.x.x` — First-Bag Calibration Mode |
| :---: | :---: |
| <img src="docs/screenshots/volcano-local-active.png" alt="volcano.local Live Flow Execution" width="360" /> | <img src="docs/screenshots/volcano-local-calibration.png" alt="volcano.local First Bag Calibration" width="360" /> |
| *Live telemetry during `"OK Google, Volcano Flow 2"`, plus one-tap `Release BLE (For Phone)` coexistence control* | *One-tap First-Bag Calibration (accessible via `http://volcano.local` or direct LAN IP on Android browsers)* |

---

### 3. Google Home + SinricPro + ESP32-S3 Hardware Setup

<p align="center">
  <img src="docs/screenshots/google-home-sinricpro-setup.png" alt="SinricPro Free 3-Switch Portal and Google Home Automations" width="820" />
</p>

<p align="center">
  <img src="docs/screenshots/esp32s3-hardware-and-serial.png" alt="ESP32-S3 Dual USB-C Port Guide and PlatformIO Serial Monitor Output" width="820" />
</p>

---

## Part 1 — Android BLE Controller App ([`app/`](app/))

### Download Ready-to-Install APKs (Which APK For My Phone?)

Grab the signed APK matching your Android phone from [**GitHub Releases (`v1.1.0`)**](https://github.com/u10100123/volcanologist/releases/latest). Every APK launches in **English** by default and supports **Android 8.0 (API 26) through Android 15 (API 35+)**.

| APK Download ([Releases](https://github.com/u10100123/volcanologist/releases/latest)) | Processor (ABI) | Compatible Mainstream Phones & Devices |
| :--- | :--- | :--- |
| [**`volcanologist-v1.1.0-arm64-v8a.apk`**](https://github.com/u10100123/volcanologist/releases/latest/download/volcanologist-v1.1.0-arm64-v8a.apk) *(Recommended)* | **64-bit ARM (`arm64-v8a`)** | **99% of modern Android smartphones (2018–present)**:<br>• **Samsung Galaxy**: S20–S25, Z Fold/Flip, A14/A15/A16/A17/A25/A35/A54/A55, M-series<br>• **Google Pixel**: Pixel 3 through Pixel 9 / 9 Pro+<br>• **Xiaomi / Redmi / POCO**: Xiaomi 11–15, Redmi Note 9–14, POCO F/X/M<br>• **OnePlus / OPPO / Realme / Vivo / Nothing / Motorola / Sony Xperia / ASUS** |
| [**`volcanologist-v1.1.0-armeabi-v7a.apk`**](https://github.com/u10100123/volcanologist/releases/latest/download/volcanologist-v1.1.0-armeabi-v7a.apk) | **32-bit ARM (`armeabi-v7a`)** | Older or entry-level 32-bit Android 8–11 phones & dedicated spare tablets (older Galaxy J / early A-series, Moto E, Android Go devices) |
| [**`volcanologist-v1.1.0-x86_64.apk`**](https://github.com/u10100123/volcanologist/releases/latest/download/volcanologist-v1.1.0-x86_64.apk) | **64-bit Intel/AMD (`x86_64`)** | Chromebooks (ChromeOS Android container) & PC / Android Studio emulators |
| [**`volcanologist-v1.1.0-x86.apk`**](https://github.com/u10100123/volcanologist/releases/latest/download/volcanologist-v1.1.0-x86.apk) | **32-bit Intel (`x86`)** | Legacy 32-bit Intel Android tablets & older emulators |
| [**`volcanologist-v1.1.0-universal.apk`**](https://github.com/u10100123/volcanologist/releases/latest/download/volcanologist-v1.1.0-universal.apk) | **All ABIs (`Universal`)** | All-in-one APK that installs on **every** Android 8.0+ phone or tablet if you aren't sure which processor your device has |

---

### Key Android Features

* **Direct Native `BluetoothGatt` Engine**: Communicates directly with the Volcano Hybrid's verified `STORZ&BICKEL` BLE services (`10110000-...` & `10100000-...`) using a serialized GATT mutex, 2-second temperature/status polling safety net, automatic mid-run reconnect, and **4x `PRJ1V` hardware-verified pump-off retries**.
* **LEGO RCX-Style Drag-and-Drop Block Editor**:
  * Stack **`Temp` (`40°C–230°C`)**, **`Wait / Soak` (`1s–90s`)**, and **`Pump Air` (`1s–90s`)** blocks visually.
  * Includes official Storz & Bickel workflows (**`Flow One`**, **`Flow Two`**, **`Flow Three`**, and **`Balloon Single-Temp`**) ready to run or duplicate & customize.
  * Pin your top 3 custom workflows to **Favorite Quick-Launch Slots (`Fav 1`, `Fav 2`, `Fav 3`)** on the Dashboard.
* **Multiple Saved Bag Profiles + Pack-Density Tuning**: Create unlimited bag profiles (`Small Bag`, `Large Bag`, `XL Party Bag`) and fine-tune each bag's **Capacity Factor (`85%–105%`)** for tight vs. loose chamber packs without re-calibrating.
* **Foreground Service + Lock-Screen Notification Stop**: Runs an Android `connectedDevice` Foreground Service showing live temperature & bag progress in your notification shade with an instant **`Stop (Bag Full)`** action button.
* **Built-In Simulator Mode (Mock BLE)**: Test heating ramps, first-bag calibration, proportional scaling, and BLE disconnect alerts without physical hardware.

---

### How First-Bag Calibration & Proportional Bag Scaling Works

Standard Easy Valve balloons and custom XL balloon rolls take completely different air-pump durations to fill. Instead of rewriting every recipe when you change bag sizes:

1. **Calibrate Once**: Select a bag profile (e.g. `Large Bag`), tap **Calibrate**, and run either a Single-Temperature fill or any Flow recipe.
   * The engine **only counts active `PUMPING` seconds** — heating ramps and preheat soak waits are excluded automatically.
   * When your balloon looks full, tap the giant red **`STOP · BAG FULL (PUMP OFF)`** button. Your exact benchmark (e.g., `38.5s`) is saved permanently.
2. **Automatic Proportional Scaling**: Every `Pump Air` block $i$ in any official or custom recipe is scaled automatically to match your bag's effective target duration $T_{\text{eff}} = T_{\text{cal}} \times (\text{CapacityFactor} / 100)$:
   $$t_{\text{actual}, i} = T_{\text{eff}} \times \frac{t_{\text{recipe}, i}}{\sum_{k} t_{\text{recipe}, k}}$$
   * `Temp` targets and `Wait / Soak` durations remain strictly unchanged, and rounding residual is compensated on the final pump stage so total inflation matches $T_{\text{eff}}$ within `±0.1s`.

---

### Phone Installation & Background BLE Protection

1. Download your phone's `.apk` from [Releases](https://github.com/u10100123/volcanologist/releases/latest) and tap it to install (approve *"Install unknown apps"* if prompted by Chrome/Files).
2. Grant **Nearby Devices (Bluetooth)** and **Notifications** permissions on first launch.
3. **Recommended for Long Multi-Stage Flows (Prevent Battery Saver Interruptions)**:
   * **Samsung (One UI)**: *Settings → Apps → Volcanologist → Battery → **Unrestricted***
   * **Google Pixel (Stock Android)**: *Settings → Apps → Volcanologist → App battery usage → Allow background usage → **Unrestricted***
   * **Xiaomi / Redmi / POCO (HyperOS / MIUI)**: *Settings → Apps → Volcanologist → Battery saver → **No restrictions***
   * **OnePlus / OPPO / Realme**: *Settings → Apps → App Management → Volcanologist → Battery usage → **Allow background activity***

---

### Build Android APKs From Source

Requires **JDK 17** and **Android SDK Platform 35**:

```bash
./gradlew test assembleRelease
```

Signed APKs are generated in `app/build/outputs/apk/release/`:
* `app-arm64-v8a-release.apk`
* `app-armeabi-v7a-release.apk`
* `app-x86_64-release.apk`
* `app-x86-release.apk`
* `app-universal-release.apk`

---

## Part 2 — ESP32-S3 Google Home / Nest Voice Bridge ([`esp32s3-voice-bridge/`](esp32s3-voice-bridge/))

> **Want every single click explained for first-time beginners?**
> Read the full companion manual: [**Complete Beginner's ESP32-S3 Google Home Setup Guide (`docs/ESP32_S3_GOOGLE_HOME_SETUP_GUIDE.md`)**](docs/ESP32_S3_GOOGLE_HOME_SETUP_GUIDE.md).

### Voice Commands & System Architecture

Control your Volcano Hybrid hands-free with **Google Nest Mini / Nest Audio / Nest Hub / Google Home** — **100% free** using **SinricPro's 3-device Free Tier** (no Home Assistant server, no Raspberry Pi, no monthly fee, no port forwarding):

| Voice Command | Action Executed on Volcano Hybrid |
| :--- | :--- |
| **"OK Google, Volcano Flow 1"** | **Smooth Flavor Ladder**: `170°C` (5s soak + pump) → `175°C` → `180°C` → `185°C` → `190°C` (proportionally scaled to your calibrated bag) |
| **"OK Google, Volcano Flow 2"** | **Balanced Mid-Temp**: `180°C` (5s soak + pump) → `190°C` → `200°C` (proportionally scaled to your calibrated bag) |
| **"OK Google, Volcano Flow 3"** | **High-Temp Full Extraction**: `190°C` (5s soak + pump) → `205°C` → `220°C` (proportionally scaled to your calibrated bag) |
| **"OK Google, Stop Volcano"** | **Emergency Stop**: Immediately shuts off the Volcano air pump (verified up to 4x via hardware status register) |

```text
You ("OK Google, Volcano Flow 2")
  ↓
Google Nest Speaker / Google Home App
  ↓ (Google Smart Home Cloud)
SinricPro Free Cloud (3 Virtual Smart Switches: Volcano Flow 1 / 2 / 3)
  ↓ (2.4 GHz Wi-Fi WebSocket)
ESP32-S3 Voice Bridge (runs Flow state machine + proportional bag timer + http://volcano.local)
  ↓ (Native NimBLE GATT — verified Volcano Hybrid protocol)
Storz & Bickel Volcano Hybrid
```

---

### Easy Step-by-Step Google Home Setup Guide

#### What You Need
1. **ESP32-S3 Development Board** (e.g., `ESP32-S3-DevKitC-1` N8/N16, Seeed XIAO ESP32S3, Waveshare/Lolin S3).
2. **USB-C Data Cable** (must transfer data, not a charge-only cable) + any **5V USB phone charger** for permanent placement near your Volcano.
3. **2.4 GHz Wi-Fi Network** (ESP32-S3 connects to 2.4 GHz Wi-Fi; dual-band 2.4/5 GHz mesh routers work too).
4. **Google Home App** (plus any Google Nest speaker or Android/iOS Google Assistant) & a **free SinricPro account**.

---

#### Step 1: Create 3 Free Switch Devices on SinricPro (3 mins)
1. Register a free account at [https://portal.sinric.pro](https://portal.sinric.pro) (no credit card required).
2. Open **Credentials** in the left menu and copy your **`App Key`** and **`App Secret`**.
3. Open **Devices → + Add Device** three times to create **3 `Switch` devices**:
   * **`Volcano Flow 1`** — Device Type: **`Switch`**
   * **`Volcano Flow 2`** — Device Type: **`Switch`**
   * **`Volcano Flow 3`** — Device Type: **`Switch`**
4. Copy the 24-character **`Device ID`** next to each of the 3 switches.

---

#### Step 2: Install VS Code + PlatformIO
1. Install [**Visual Studio Code**](https://code.visualstudio.com).
2. Open the **Extensions** sidebar (`Ctrl+Shift+X` / `Cmd+Shift+X`), search for **`PlatformIO IDE`**, click **Install**, wait ~1–2 minutes for *"PlatformIO Installer"* to finish, and reload VS Code.

---

#### Step 3: Add Your Wi-Fi & SinricPro Credentials (`include/secrets.h`)
1. In VS Code, click **File → Open Folder...** and open the **`esp32s3-voice-bridge`** subfolder directly *(opening this subfolder makes PlatformIO's `→` Upload button appear on the bottom status bar!)*.
2. Copy `include/secrets.example.h` to **`include/secrets.h`** (`cp include/secrets.example.h include/secrets.h` — gitignored so your credentials stay private).
3. Fill in your **2.4 GHz Wi-Fi** and **SinricPro** credentials inside `esp32s3-voice-bridge/include/secrets.h`:

```cpp
#define WIFI_SSID               "Your_2.4GHz_WiFi_Name"
#define WIFI_PASSWORD           "Your_WiFi_Password"

#define SINRIC_APP_KEY          "de0bxxxx-xxxx-xxxx-xxxx-5dabxxxxxxxx"
#define SINRIC_APP_SECRET       "4b3fxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx-..."

#define SINRIC_FLOW1_DEVICE_ID  "65f111111111111111111111"
#define SINRIC_FLOW2_DEVICE_ID  "65f222222222222222222222"
#define SINRIC_FLOW3_DEVICE_ID  "65f333333333333333333333"
```

---

#### Step 4: Plug Into the `USB` Port & Flash the ESP32-S3
1. **Two USB-C Ports Tip**: Most `ESP32-S3-DevKitC-1` boards have both a **`USB`** port and a **`UART`** port. Plug your data cable into the port labeled **`USB`** so both flashing and live Serial Monitor logs work on one cable!
2. Click the **`→` (PlatformIO: Upload)** arrow on the bottom blue status bar in VS Code.
   * *If upload pauses on `Connecting...`*: Hold down **`BOOT`**, tap **`RST`** once, release **`BOOT`**, and click Upload (`→`) again.
3. Click the **Serial Monitor (plug icon, `115200` baud)** and tap `RST` once to verify:
   * `[WiFi] Connected! IP: 192.168.x.x` *(write down this IP address!)*
   * `[mDNS] Web UI ready at http://volcano.local`
   * `[Voice] Connected to SinricPro Cloud (Google Home ready!)`

---

#### Step 5: Link SinricPro to the Google Home App
1. Open the **Google Home** app on your phone.
2. Tap **Devices → + Add → Works with Google Home**.
3. Search for **`Sinric Pro`** and sign in with your SinricPro account.
4. `Volcano Flow 1`, `Volcano Flow 2`, and `Volcano Flow 3` now appear in Google Home! You can immediately test *"Hey Google, turn on Volcano Flow 1"* and *"Hey Google, turn off Volcano Flow 1"*.

---

#### Step 6: Add 4 Short Voice Automations in Google Home
To speak naturally without saying *"turn on"*, open **Google Home → Automations → + Add → Household** (or **Personal**) and add these 4 routines:

| Starter (*"When I say to Google Assistant..."*) | Action (*"Adjust Home devices"*) |
| :--- | :--- |
| `Volcano Flow 1` **and** `Volcano Flow One` | Turn **ON** `Volcano Flow 1` |
| `Volcano Flow 2` **and** `Volcano Flow Two` | Turn **ON** `Volcano Flow 2` |
| `Volcano Flow 3` **and** `Volcano Flow Three` | Turn **ON** `Volcano Flow 3` |
| `Stop Volcano` **and** `Volcano Stop` | Turn **OFF** `Volcano Flow 1`, `Volcano Flow 2`, and `Volcano Flow 3` |

---

#### Step 7: Calibrate Your Bag Once at `http://volcano.local`
1. Plug the ESP32-S3 into any **5V USB wall charger** within **3–5 meters (10–15 ft)** of your Volcano Hybrid.
2. Open **`http://volcano.local`** on iPhone/Mac/PC — **or `http://192.168.x.x`** (the IP printed in Step 4, recommended on **Android browsers** where `.local` mDNS is sometimes ignored).
3. Either:
   * **Type your existing benchmark** from the Android app (e.g. `38.5`) into **Bag Pump Benchmark (s)** and tap **Save Bag Settings**, **OR**
   * Attach an empty balloon, tap **Start First-Bag Calibration**, wait for it to heat and inflate, and tap the giant red **`STOP PUMP / FULL BAG`** button when your bag is full!
4. Your calibration is stored permanently in ESP32-S3 flash memory, and **Flow 1 / Flow 2 / Flow 3** scale proportionally from now on!

---

### Using Both the Android App & Google Home Together

The Volcano Hybrid hardware allows **only 1 active BLE connection at a time**. To make phone and voice control coexist effortlessly:
* **Idle Standby**: The ESP32-S3 stays disconnected from BLE when idle so your Android phone can connect anytime.
* **2-Minute Auto-Release (`BLE_IDLE_RELEASE_SEC = 120`)**: After finishing a voice-triggered bag, the ESP32-S3 holds BLE for 2 minutes (for quick back-to-back bags) and then automatically releases BLE for your phone.
* **Instant Manual Hand-Off**: Tap **Disconnect** in the Android app before using voice, or tap **`Release BLE (For Phone)`** on `http://volcano.local` to hand control back to your phone immediately.

---

### Local REST API (for Shortcuts, Tasker, & Home Assistant)

The ESP32-S3 also exposes a fast local HTTP JSON API on port `80`:

| Method & Endpoint | Description |
| :--- | :--- |
| `GET  /api/status` | Live JSON telemetry (`ble`, `engine`, and `bag` objects) |
| `POST /api/flow?id=1\|2\|3` | Start proportionally scaled `Flow 1`, `Flow 2`, or `Flow 3` |
| `POST /api/stop` | Immediate 4x-verified pump stop (and saves benchmark if calibrating) |
| `POST /api/calibrate/start?temp=185` | Start First-Bag Calibration at target Celsius (`40–230`) |
| `POST /api/bag?sec=38.5&factor=100&heatOff=0` | Persist bag benchmark seconds, capacity factor (`85–105%`), and auto-heater-off preference |
| `POST /api/ble?action=connect\|disconnect` | Manually connect BLE or release the BLE slot for your Android phone |

---

### Hardware & Software Safety Protections

1. **4x Verified Pump-Off (`PRJ1V` Register Check)**: Both the Android app and ESP32-S3 write `CHAR_PUMP_OFF` (`10110014`) and read back `CHAR_PRJ1V_STATUS` (`1010000c`) up to 4 times to verify the physical air pump stopped.
2. **Hard 90-Second On-Chip Pump Cutoff (`MAX_SAFETY_PUMP_SEC = 90`)**: Runs locally on the ESP32-S3 — even if Wi-Fi or internet drops mid-bag, the pump turns off on schedule and never exceeds 90s.
3. **Power-Cycle Safe Boot**: Boots in `IDLE` and resets all 3 SinricPro switches to `OFF` so power flickers never trigger unexpected heating or pumping.
4. **Physical Hardware Emergency Stop**: Pressing the **`BOOT` (`GPIO 0`)** button on the ESP32-S3 board stops the Volcano pump immediately.

---

### Troubleshooting FAQ

| Problem | Quick Solution |
| :--- | :--- |
| **Firmware uploaded, but Serial Monitor is blank** | Move the USB-C cable from the `UART` port to the **`USB`** port on the ESP32-S3 board and tap `RST`. |
| **Upload stalls at `Connecting........_____`** | Hold **`BOOT`**, tap **`RST`**, release **`BOOT`**, then click Upload (`→`) again. |
| **`http://volcano.local` doesn't load on Android** | Open **`http://192.168.x.x`** using the ESP32-S3's IP address from Serial Monitor (or your router's client list) and bookmark it. |
| **Switch turns ON then immediately OFF without heating** | Disconnect any active phone app or Web App from the Volcano Hybrid (1 BLE connection limit) and keep the ESP32-S3 within 3–5 meters. |
| **ESP32-S3 won't connect to Wi-Fi** | Ensure `WIFI_SSID` is a **2.4 GHz** network (not 5 GHz-only) and router security isn't locked to WPA3-Only. |

---

## License

Released under the [MIT License](LICENSE). Not affiliated with or endorsed by Storz & Bickel GmbH.
