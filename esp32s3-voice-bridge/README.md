# Volcano Hybrid ESP32-S3 Voice Bridge (Google Nest Mini)

Control your **Storz & Bickel Volcano Hybrid** hands-free with your **Google Nest Mini** using an **ESP32-S3** — completely free (no Home Assistant server, no monthly subscription, no port forwarding).

Say:
* **"OK Google, Volcano Flow 1"** → Gentle flavor ladder (`170°C → 175°C → 180°C → 185°C → 190°C`)
* **"OK Google, Volcano Flow 2"** → Balanced mid-temp (`180°C → 190°C → 200°C`)
* **"OK Google, Volcano Flow 3"** → High-temp full extraction (`190°C → 205°C → 220°C`)
* **"OK Google, Stop Volcano"** → Instant emergency pump stop

All three Flows automatically scale proportionally to your calibrated bag size, and the ESP32-S3 automatically releases BLE after 2 minutes of idle so your Android app can connect freely too.

> **New to ESP32-S3, PlatformIO, or SinricPro?**
> Follow our **ultra-detailed, beginner-friendly walkthrough**: [**Complete ESP32-S3 Google Home Setup Guide (`docs/ESP32_S3_GOOGLE_HOME_SETUP_GUIDE.md`)**](../docs/ESP32_S3_GOOGLE_HOME_SETUP_GUIDE.md) — covers which USB-C port to use on your board, exact button clicks in VS Code & Google Home, Android browser IP tips, and symptom-by-symptom troubleshooting!

| `http://volcano.local` — Live Voice Flow Execution | `http://192.168.x.x` — First-Bag Calibration Mode |
| :---: | :---: |
| <img src="../docs/screenshots/volcano-local-active.png" alt="volcano.local Live Flow Execution" width="340" /> | <img src="../docs/screenshots/volcano-local-calibration.png" alt="volcano.local First Bag Calibration" width="340" /> |

<p align="center">
  <img src="../docs/screenshots/google-home-sinricpro-setup.png" alt="SinricPro and Google Home Setup" width="760" />
</p>

---

## How It Works

```text
You ("OK Google, Volcano Flow 3")
  ↓
Google Nest Mini → Google Home → SinricPro (Free Tier: 3 devices)
  ↓ (Wi-Fi WebSocket)
ESP32-S3 Voice Bridge (runs Flow state machine + proportional bag scaling)
  ↓ (Native BLE GATT — exact Volcano Hybrid protocol)
Storz & Bickel Volcano Hybrid
```

Plus a built-in local **Web Control Panel** at `http://volcano.local` for:
* One-tap **First-Bag Calibration** (saved permanently in ESP32-S3 flash)
* Manual bag seconds & `85%–105%` capacity factor tuning
* Live temperature, heater/pump telemetry, giant red **STOP PUMP** button, and **Release BLE** button
* REST API (`/api/status`, `/api/flow?id=1|2|3`, `/api/stop`, `/api/bag`) for Home Assistant or shortcuts

---

## What You Need

1. **ESP32-S3 Dev Board** (any standard ESP32-S3 board, e.g., ESP32-S3-DevKitC-1, N8/N16, etc.)
2. **USB-C data cable** (make sure it supports data, not a charge-only cable) + a 5V USB wall adapter for permanent placement near your Volcano Hybrid
3. **2.4 GHz Wi-Fi network** (ESP32-S3 only connects to 2.4 GHz Wi-Fi)
4. **Google Nest Mini** + **Google Home** phone app
5. **Free SinricPro account** (no credit card required — free tier includes **3 devices forever**, which matches Flow 1, Flow 2, and Flow 3!)

---

## Step-by-Step Setup Guide

### Step 1: Create Your Free SinricPro Devices (3 minutes)

1. Go to [https://portal.sinric.pro](https://portal.sinric.pro) and sign up for a free account.
2. Open **Credentials** in the left sidebar and copy:
   * **App Key**
   * **App Secret**
3. Open **Devices** → click **Add Device** three times to create **3 Switch devices**:
   * Device 1: Name = **`Volcano Flow 1`**, Device Type = **`Switch`**
   * Device 2: Name = **`Volcano Flow 2`**, Device Type = **`Switch`**
   * Device 3: Name = **`Volcano Flow 3`**, Device Type = **`Switch`**
4. Copy the **Device ID** for each of the 3 switches.

---

### Step 2: Configure Wi-Fi & SinricPro Secrets

```bash
cd esp32s3-voice-bridge
cp include/secrets.example.h include/secrets.h
```

Edit `esp32s3-voice-bridge/include/secrets.h` and paste:
* `WIFI_SSID` and `WIFI_PASSWORD` (your **2.4 GHz** Wi-Fi)
* `SINRIC_APP_KEY` and `SINRIC_APP_SECRET`
* `SINRIC_FLOW1_DEVICE_ID`, `SINRIC_FLOW2_DEVICE_ID`, `SINRIC_FLOW3_DEVICE_ID`

*(Note: `include/secrets.h` is in `.gitignore`, so your credentials will never be uploaded to GitHub.)*

---

### Step 3: Flash the ESP32-S3

#### Option A: VS Code + PlatformIO (Recommended — Zero library headaches)
1. Install **VS Code** and the **PlatformIO IDE** extension.
2. Open the `esp32s3-voice-bridge` folder specifically in VS Code (**File → Open Folder... → `esp32s3-voice-bridge`**).
3. Plug your USB-C **data** cable into the port labeled **`USB`** (not `UART`) on your ESP32-S3 board.
4. Click **PlatformIO: Upload** (the `→` arrow in the bottom status bar).
5. Click **Serial Monitor** (plug icon, `115200` baud) and tap `RST` once to confirm:
   * `[WiFi] Connected! IP: 192.168.x.x` *(write down this IP address for Android browsers!)*
   * `[mDNS] Web UI ready at http://volcano.local`
   * `[Voice] Connected to SinricPro Cloud (Google Home ready!)`

#### Option B: PlatformIO CLI
```bash
pip install platformio
cd esp32s3-voice-bridge
pio run -t upload
pio device monitor
```

> **Tip if upload stalls on "Connecting..."**: Hold down the **BOOT** button on your ESP32-S3, tap **RST**, then release **BOOT**, and retry upload.

---

### Step 4: Link SinricPro to Your Google Nest Mini

1. Open the **Google Home** app on your phone.
2. Tap **Devices** → **+ Add** → **Works with Google Home**.
3. Search for **Sinric Pro** and log in with your SinricPro account.
4. You will now see **Volcano Flow 1**, **Volcano Flow 2**, and **Volcano Flow 3** in Google Home!

At this point you can already say:
* *"Hey Google, turn on Volcano Flow 3"*
* *"Hey Google, turn off Volcano Flow 3"*

---

### Step 5: Add Short Voice Routines ("OK Google, Volcano Flow 3")

To drop the words "turn on" and speak naturally:

1. In the **Google Home** app, tap **Automations** → **+ Add** → **Personal** (or **Household**).
2. Create 4 quick routines:

| Starter ("When I say to Google Assistant...") | Action ("Adjust Home devices") |
|---|---|
| `Volcano Flow 1` (also add `Volcano Flow One`) | Turn **ON** `Volcano Flow 1` |
| `Volcano Flow 2` (also add `Volcano Flow Two`) | Turn **ON** `Volcano Flow 2` |
| `Volcano Flow 3` (also add `Volcano Flow Three`) | Turn **ON** `Volcano Flow 3` |
| `Stop Volcano` (also add `Volcano Stop`) | Turn **OFF** `Volcano Flow 1`, `Volcano Flow 2`, `Volcano Flow 3` |

Now place your ESP32-S3 plugged into USB power within ~5 meters of your Volcano Hybrid, attach your valve balloon, and say:
> **"OK Google, Volcano Flow 3"**

---

### Step 6: Calibrate Your Bag Size Once (`http://volcano.local` or `http://192.168.x.x`)

1. Open **`http://volcano.local`** (or **`http://192.168.x.x`** using the ESP32-S3's IP printed in Serial Monitor — recommended on Android phones) in your browser.
2. Tap **Start First-Bag Calibration** (or type your already-calibrated bag seconds from the Volcanologist Android app, e.g. `44.5`, and tap **Save Bag Settings**).
3. If calibrating live, tap the big red **STOP PUMP / FULL BAG** button when your balloon is full — the ESP32-S3 saves that exact benchmark into flash memory and proportionally scales Flow 1, Flow 2, and Flow 3 automatically!

---

## Built-in Safety Features

1. **4x Verified Pump-Off**: Every pump-stop sends `CHAR_PUMP_OFF` (`10110014`) and reads back the Volcano's `PRJ1V` status register (`1010000c`) up to 4 times to verify the pump physically stopped.
2. **Hard Safety Timeout (`MAX_SAFETY_PUMP_SEC = 90s`)**: Even if Wi-Fi or Google Cloud drops mid-bag, the ESP32-S3 automatically kills the pump after 90 seconds max.
3. **Power-Cycle Safe (`restoreDeviceStates(false)`)**: If power flickers, the ESP32-S3 boots with all switches OFF and never starts heating/pumping unexpectedly.
4. **Hardware Emergency Stop Button**: Pressing the physical **BOOT** button (`GPIO 0`) on the ESP32-S3 stops the pump immediately.
5. **Phone Coexistence (`BLE_IDLE_RELEASE_SEC = 120s`)**: Because the Volcano Hybrid only accepts **1 BLE connection at a time**, the ESP32-S3 connects on demand when you speak a command and releases BLE 2 minutes after finishing so your Android app can still connect whenever you want.

---

## Troubleshooting

* **"BLE connection failed"**: Make sure your Volcano Hybrid is powered on (standby is fine) and **no phone or browser Web App is currently connected** to it via BLE (Volcano Hybrid allows only 1 BLE central at a time).
* **ESP32-S3 won't join Wi-Fi**: Verify your router has a **2.4 GHz** SSID (ESP32-S3 does not support 5 GHz-only networks).
* **Google says "Sorry, Sinric Pro isn't responding"**: Check Serial Monitor to verify SinricPro connected and that your `SINRIC_APP_KEY`, `SINRIC_APP_SECRET`, and `SINRIC_FLOW*_DEVICE_ID` values have no stray spaces.
