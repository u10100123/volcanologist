# Complete Beginner's Guide: ESP32-S3 Google Home Voice Control for Volcano Hybrid

Control your **Storz & Bickel Volcano Hybrid** completely hands-free with **Google Home / Google Nest Mini / Google Assistant** using a tiny, inexpensive **ESP32-S3** board.

* **100% Free Cloud Bridge**: Uses **SinricPro's Free Tier** (includes 3 devices forever — no credit card, no monthly subscription, no Home Assistant server, and no router port forwarding).
* **Official Proportional Bag Scaling**: Calibrate your balloon once, and **Flow 1**, **Flow 2**, and **Flow 3** automatically scale their air-pump stages to fill your exact bag size every time.
* **Works Alongside the Volcanologist Android App**: Automatically disconnects Bluetooth 2 minutes after finishing a bag so your Android phone can connect freely whenever you want.

---

## Table of Contents

1. [What Voice Commands You Will Get](#1-what-voice-commands-you-will-get)
2. [How It Works (Plain-English Overview)](#2-how-it-works-plain-english-overview)
3. [What You Need Before Starting](#3-what-you-need-before-starting)
4. [Step 1: Create Your Free SinricPro Account & 3 Switches (3 mins)](#step-1-create-your-free-sinricpro-account--3-switches-3-mins)
5. [Step 2: Install VS Code & PlatformIO on Your Computer (5 mins)](#step-2-install-vs-code--platformio-on-your-computer-5-mins)
6. [Step 3: Add Your Wi-Fi & SinricPro Keys to `secrets.h` (3 mins)](#step-3-add-your-wi-fi--sinricpro-keys-to-secretsh-3-mins)
7. [Step 4: Plug In & Flash Your ESP32-S3 Board (3 mins)](#step-4-plug-in--flash-your-esp32-s3-board-3-mins)
8. [Step 5: Link SinricPro to the Google Home App (2 mins)](#step-5-link-sinricpro-to-the-google-home-app-2-mins)
9. [Step 6: Create Short Natural Voice Commands ("OK Google, Volcano Flow 3") (3 mins)](#step-6-create-short-natural-voice-commands-ok-google-volcano-flow-3-3-mins)
10. [Step 7: Place Near Your Volcano & Calibrate Your Bag Once (2 mins)](#step-7-place-near-your-volcano--calibrate-your-bag-once-2-mins)
11. [Using Both Google Home & the Android App Together](#using-both-google-home--the-android-app-together)
12. [Built-In Safety Protections](#built-in-safety-protections)
13. [Troubleshooting Guide (Symptom → Exact Fix)](#troubleshooting-guide-symptom--exact-fix)

---

## 1. What Voice Commands You Will Get

Once finished, you can attach a balloon to your Volcano Hybrid and simply say to your Google Nest Mini, Nest Hub, or phone:

| What You Say | What Your Volcano Hybrid Does Automatically |
| :--- | :--- |
| **"OK Google, Volcano Flow 1"** | **Smooth Flavor Ladder**: Heats to `170°C` (waits 5s, pumps stage 1) → `175°C` → `180°C` → `185°C` → `190°C`, then stops automatically when your bag is full. |
| **"OK Google, Volcano Flow 2"** | **Balanced Mid-Temp**: Heats & pumps across 3 balanced stages (`180°C` → `190°C` → `200°C`), then stops automatically when your bag is full. |
| **"OK Google, Volcano Flow 3"** | **Full Deep Extraction**: Heats & pumps across 3 high-temp stages (`190°C` → `205°C` → `220°C`), then stops automatically when your bag is full. |
| **"OK Google, Stop Volcano"** | **Instant Pump Stop**: Immediately turns the air pump OFF (with 4x hardware status verification). |

---

## 2. How It Works (Plain-English Overview)

Google Home speakers cannot talk directly to Bluetooth-only devices like the Volcano Hybrid. The ESP32-S3 acts as a tiny Wi-Fi-to-Bluetooth translator sitting quietly on a USB charger near your Volcano:

```text
You: "OK Google, Volcano Flow 3"
  │
  ▼
Google Nest Speaker / Google Home App
  │  (Google Smart Home Cloud)
  ▼
SinricPro Free Cloud (3 Virtual Smart Switches: Flow 1, Flow 2, Flow 3)
  │  (Instant WebSocket message over your 2.4 GHz home Wi-Fi)
  ▼
ESP32-S3 Voice Bridge (runs the Flow state machine & proportional bag timer)
  │  (Bluetooth Low Energy / BLE GATT)
  ▼
Storz & Bickel Volcano Hybrid (heats, waits, inflates your exact bag size, and stops!)
```

---

## 3. What You Need Before Starting

1. **An ESP32-S3 Development Board** (~$5–$10 USD on Amazon / AliExpress / Adafruit):
   * Recommended: **`ESP32-S3-DevKitC-1`** (any flash size such as `N8`, `N16`, `N8R2`, or `N16R8` works).
   * Other standard ESP32-S3 boards (Seeed XIAO ESP32S3, Waveshare ESP32-S3, Lolin S3) also work.
   * *(Note: Make sure it is an **ESP32-S3**, not an ESP8266 or ESP32-C2 without BLE.)*
2. **A USB-C Data Cable** (very important!):
   * Many cheap cables included with rechargeable lamps/fans are **charge-only** (power wires only, no data wires). If your computer makes no sound and sees no USB port when you plug the board in, swap to a phone data cable.
3. **Any Standard 5V USB Wall Charger** (an old phone charger brick works great) to power the ESP32-S3 near your Volcano Hybrid after setup.
4. **A 2.4 GHz Wi-Fi Network**:
   * Like almost all smart-home chips, the ESP32-S3 connects to **2.4 GHz Wi-Fi** (not 5 GHz-only networks). Dual-band routers that broadcast 2.4 GHz + 5 GHz under one name work fine in most cases (tips below if yours is stubborn).
5. **Google Home App** installed on your phone (and optionally a Google Nest Mini / Nest Audio / Nest Hub speaker).
6. **A Computer (Windows, macOS, or Linux)** for the one-time 5-minute USB flash.

### Crucial Hardware Tip: Which USB-C Port on the ESP32-S3 Should I Use?

Most `ESP32-S3-DevKitC-1` boards have **two** USB-C ports at one end:
* One port is labeled **`USB`** (or **`OTG`**).
* The other port is labeled **`UART`** (or **`COM`**).

> **Plug your cable into the port labeled `USB`!**
> This firmware enables native USB Serial (`ARDUINO_USB_CDC_ON_BOOT=1`), which means **both firmware uploading AND live Serial Monitor logs** work directly through the **`USB`** port. (If you plug into the `UART` port, the code can still upload, but you won't see status messages in Serial Monitor!)

<p align="center">
  <img src="screenshots/esp32s3-hardware-and-serial.png" alt="ESP32-S3 Dual USB-C Port Guide and PlatformIO Serial Monitor Output" width="780" />
</p>

---

## Step 1: Create Your Free SinricPro Account & 3 Switches (3 mins)

SinricPro gives you **3 smart-home devices free forever** (no credit card needed) — which matches **Flow 1**, **Flow 2**, and **Flow 3**!

### 1.1 Sign Up & Copy Your App Credentials
1. On your computer, open [https://portal.sinric.pro](https://portal.sinric.pro) and click **Register** to create a free account, then log in.
2. In the left menu, click **Credentials**.
3. Keep this tab open or copy these two items into Notepad — you will paste them in Step 3:
   * **App Key** *(looks like: `de0bxxxx-1x3x-4x3x-ax2x-5dabxxxxxxxx`)*
   * **App Secret** *(click the eye icon to reveal; looks like two long blocks separated by a dash: `4b3fxxxx-...-xxxxxxxx`)*

### 1.2 Create the 3 Volcano Switch Devices
1. In the left menu, click **Devices** → click the **+ Add Device** button at the top right.
2. Fill out the first device:
   * **Device Name**: `Volcano Flow 1`
   * **Description**: `Volcano Hybrid Flow 1`
   * **Device Type**: Select **`Switch`** *(usually the very first option — Smart Switch)*
   * **Room**: Pick whatever room your Volcano is in (e.g., `Living Room`).
   * **App Key**: Leave on `Default`.
   * Click **Next** → **Next** → **Next** → **Save** (you can leave notifications, timers, and energy fields at their defaults).
3. Repeat **+ Add Device** a second time:
   * **Device Name**: `Volcano Flow 2`
   * **Device Type**: **`Switch`**
   * Click **Next** through the tabs and click **Save**.
4. Repeat **+ Add Device** a third time:
   * **Device Name**: `Volcano Flow 3`
   * **Device Type**: **`Switch`**
   * Click **Next** through the tabs and click **Save**.
5. Now look at your **Devices** list. Next to each of your 3 switches you will see a **24-character Device ID** (for example: `65f1a2b3c4d5e6f7a8b9c0d1`). Copy the **Device ID** for:
   * `Volcano Flow 1`
   * `Volcano Flow 2`
   * `Volcano Flow 3`

---

## Step 2: Install VS Code & PlatformIO on Your Computer (5 mins)

PlatformIO automatically downloads the exact compiler and libraries (`NimBLE`, `SinricPro`, `ArduinoJson`) so you don't have to hunt down zip files manually.

1. Download and install **Visual Studio Code (VS Code)** from [https://code.visualstudio.com](https://code.visualstudio.com).
2. Open **VS Code**.
3. Click the **Extensions** icon on the far-left sidebar (looks like 4 little squares, or press `Ctrl+Shift+X` on Windows/Linux, `Cmd+Shift+X` on Mac).
4. Type **`PlatformIO IDE`** in the search box and click **Install** on the official **PlatformIO IDE** extension (orange alien-ant logo).
5. **Wait 1–2 minutes**: Look at the bottom-right corner of VS Code — it will say *"PlatformIO Installer: Installing PlatformIO Core..."*. Wait until it says *"PlatformIO IDE has been successfully installed! Please reload window"* and click **Reload Now** (or close and reopen VS Code).

> **OS-Specific USB Tips (only if your board isn't detected in Step 4):**
> * **Windows**: Windows 10/11 automatically detects the ESP32-S3's **`USB`** port with no extra driver. (If you ever use the `UART` port instead and don't see a `COM` port in Device Manager, install the standard *Silicon Labs CP210x* or *WCH CH343* USB-to-UART driver.)
> * **Linux (Ubuntu/Debian)**: Give your user access to USB serial ports once by running:
>   `sudo usermod -a -G dialout $USER` — then log out and log back in.
> * **macOS**: Works out of the box — plug directly in (or via a USB-C data adapter).

---

## Step 3: Add Your Wi-Fi & SinricPro Keys to `secrets.h` (3 mins)

1. Download or clone this repository to your computer.
2. In **VS Code**, click **File → Open Folder...**
3. **Important:** Select and open the **`esp32s3-voice-bridge`** subfolder specifically (not the outer parent folder!).
   * *Why?* Opening `esp32s3-voice-bridge` directly makes PlatformIO detect `platformio.ini` and display the **Build (`✓`)**, **Upload (`→`)**, and **Serial Monitor (plug icon)** buttons along the blue bar at the very bottom of VS Code!
4. In the VS Code file explorer on the left, expand the **`include`** folder:
   * Right-click **`secrets.example.h`** → click **Copy**.
   * Right-click the **`include`** folder → click **Paste**.
   * Right-click the copied file (`secrets.example copy.h`) → click **Rename** → name it **`secrets.h`**.
   * *(Or in a terminal inside `esp32s3-voice-bridge`, run: `cp include/secrets.example.h include/secrets.h`)*
5. Click **`include/secrets.h`** to open it, and fill in your Wi-Fi and SinricPro values inside the quotation marks `""`:

```cpp
#pragma once

// 1. Your 2.4 GHz Wi-Fi network name & password (case-sensitive!)
#define WIFI_SSID               "MyHomeWiFi_2.4G"
#define WIFI_PASSWORD           "MySecretWiFiPassword"

// 2. Paste App Key & App Secret from SinricPro -> Credentials
#define SINRIC_APP_KEY          "de0bxxxx-1x3x-4x3x-ax2x-5dabxxxxxxxx"
#define SINRIC_APP_SECRET       "4b3fxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx-xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx"

// 3. Paste each 24-character Device ID from SinricPro -> Devices
#define SINRIC_FLOW1_DEVICE_ID  "65f111111111111111111111"
#define SINRIC_FLOW2_DEVICE_ID  "65f222222222222222222222"
#define SINRIC_FLOW3_DEVICE_ID  "65f333333333333333333333"

// 4. Leave empty "" to auto-discover your nearby Volcano Hybrid automatically!
//    (Only fill this in if you somehow own TWO Volcano Hybrids in the same room)
#define VOLCANO_BLE_MAC         ""

// 5. Local Web Control Panel address -> http://volcano.local
#define MDNS_HOSTNAME           "volcano"

// 6. Auto-disconnect Bluetooth after 120s of idle so your Android phone can connect freely
#define BLE_IDLE_RELEASE_SEC    120

// 7. Hardware safety limit: pump automatically shuts off after 90s max continuous run
#define MAX_SAFETY_PUMP_SEC     90
```

6. Press **`Ctrl+S`** (Windows/Linux) or **`Cmd+S`** (Mac) to save `secrets.h`.

### Checklist Before Moving to Step 4
* Double-check there are **no accidental extra spaces** at the beginning or end inside the `"quotes"`.
* Make sure `WIFI_SSID` is your **2.4 GHz** Wi-Fi name (exact capitalization matters!).
  * *Using a Mesh Router (Google Nest WiFi, Eero, Deco, Orbi) with a single combined 2.4/5 GHz name?* That works automatically! The ESP32-S3 only has a 2.4 GHz radio, so it will join the 2.4 GHz band of your combined network. (Only disable "WPA3-Only" mode if your router blocks WPA2 smart-home devices.)
* Note: `include/secrets.h` is protected in `.gitignore`, so your Wi-Fi password and keys are never uploaded to Git.

---

## Step 4: Plug In & Flash Your ESP32-S3 Board (3 mins)

1. Plug your USB-C data cable into the **`USB`** port on the ESP32-S3 board and into your computer.
2. Look at the thin status bar along the **very bottom** of VS Code:
   * `✓` = Build (compile check)
   * `→` = **PlatformIO: Upload** (compiles AND flashes the ESP32-S3)
   * `🔌` (plug icon) = **Serial Monitor** (shows live status messages from the ESP32-S3)
3. Click the **`→` (Upload)** arrow button!
   * *First-time note:* On the very first upload, PlatformIO downloads the ESP32-S3 toolchain and libraries. This takes **2 to 4 minutes** — let it run until you see `[SUCCESS]` in green in the terminal panel!

### What If Upload Pauses on `Connecting........_____`?
Some brand-new ESP32-S3 boards need to be put into USB Download Mode once on their very first flash. It takes 2 seconds:
1. Locate the two tiny buttons on the ESP32-S3 board labeled **`BOOT`** (or `IO0`) and **`RST`** (or `EN`).
2. **Hold down** the **`BOOT`** button and keep holding it.
3. While still holding `BOOT`, **tap and release** the **`RST`** button once.
4. Now **release** the **`BOOT`** button.
5. Click the **`→` (Upload)** arrow in VS Code again — it will flash immediately!
6. After `[SUCCESS]`, tap **`RST`** once so the board boots your new firmware.

### Verify Everything Connected in Serial Monitor
1. Click the **`🔌` (Serial Monitor / Plug icon)** on the bottom bar of VS Code.
2. Tap the **`RST`** button on your ESP32-S3 board once so you see the startup messages from the beginning.
3. Look for these 3 confirmation lines:

```text
====================================================
  Volcanologist ESP32-S3 Google Nest Voice Bridge
====================================================
[WiFi] Connecting to 'MyHomeWiFi_2.4G'...
[WiFi] Connected! IP: 192.168.1.145
[mDNS] Web UI ready at http://volcano.local
[Voice] Registered SinricPro Switch for Flow 1 (...)
[Voice] Registered SinricPro Switch for Flow 2 (...)
[Voice] Registered SinricPro Switch for Flow 3 (...)
[Voice] Connected to SinricPro Cloud (Google Home ready!)
[System] Ready! Press BOOT button anytime for hardware Emergency Stop.
```

> **Write down that IP address (`192.168.x.x`)!**
> On Android phones, typing `http://192.168.x.x` (your board's IP) into Chrome is the fastest, most reliable way to open the Bag Calibration Web Panel in Step 7!

*(Also check [https://portal.sinric.pro](https://portal.sinric.pro) → **Devices**: all 3 Volcano switches should now show a green **Online** badge!)*

---

## Step 5: Link SinricPro to the Google Home App (2 mins)

Now let's bring those 3 switches into your **Google Home** app!

1. Open the **Google Home** app on your phone.
2. Tap the **Devices** tab at the bottom, then tap **+ Add** (bottom right).
3. Tap **Works with Google Home** (on some versions labeled **Works with Google**).
4. Tap the search magnifying glass and search for **`Sinric Pro`**.
5. Tap **Sinric Pro**, enter the **exact same email and password** you created in Step 1, and tap **Sign In / Authorize**.
6. Within a few seconds, Google Home will discover your 3 new devices:
   * **Volcano Flow 1**
   * **Volcano Flow 2**
   * **Volcano Flow 3**
7. Assign them to a Room in Google Home if prompted.

### Quick Test Right Now!
Even before adding custom routines, you can already test the cloud link! Look at the VS Code Serial Monitor (or the Google Home app tiles) and say:
* *"Hey Google, turn on Volcano Flow 1"*
* *"Hey Google, turn off Volcano Flow 1"*

---

## Step 6: Create Short Natural Voice Commands ("OK Google, Volcano Flow 3") (3 mins)

By default, Google Home expects you to say *"turn on..."* for switches. By creating **4 quick Google Home Automations**, you can drop *"turn on"* and speak naturally — plus create a single **"Stop Volcano"** command that turns off any active flow!

1. Open the **Google Home** app and tap the **Automations** tab at the bottom.
2. Tap **+ Add** (bottom right).
3. Choose **Household** *(recommended if anyone in your home uses the Nest speaker)* — or **Personal** *(if only your voice should trigger it)*.
   * *(Tip: If you choose **Household** and don't see "When I say to Google Assistant" as a starter option in your region, choose **Personal** instead — Personal routines always allow custom voice phrases!)*

Create these **4 Routines**:

### Routine 1 — Flow 1 (Gentle Flavor Ladder: 170°C → 190°C)
1. Tap **+ Add starter** → **When I say to Google Assistant** → add **both** spellings so Google never mishears numbers:
   * `Volcano Flow 1`
   * `Volcano Flow One`
   * Tap **Done / Add starter**.
2. Tap **+ Add action** → **Adjust Home devices** → find **Volcano Flow 1** → set to **Turn on** → tap **Done**.
3. Tap **Save**.

### Routine 2 — Flow 2 (Balanced Mid-Temp: 180°C → 200°C)
1. Tap **+ Add** → **+ Add starter** → **When I say to Google Assistant**:
   * `Volcano Flow 2`
   * `Volcano Flow Two`
2. Tap **+ Add action** → **Adjust Home devices** → find **Volcano Flow 2** → set to **Turn on**.
3. Tap **Save**.

### Routine 3 — Flow 3 (Full High-Temp Extraction: 190°C → 220°C)
1. Tap **+ Add** → **+ Add starter** → **When I say to Google Assistant**:
   * `Volcano Flow 3`
   * `Volcano Flow Three`
2. Tap **+ Add action** → **Adjust Home devices** → find **Volcano Flow 3** → set to **Turn on**.
3. Tap **Save**.

### Routine 4 — Stop Volcano (Emergency / Early Full-Bag Stop)
1. Tap **+ Add** → **+ Add starter** → **When I say to Google Assistant**:
   * `Stop Volcano`
   * `Volcano Stop`
2. Tap **+ Add action** → **Adjust Home devices** → select **all three** (`Volcano Flow 1`, `Volcano Flow 2`, and `Volcano Flow 3`) and set all three to **Turn off**.
3. Tap **Save**.

<p align="center">
  <img src="screenshots/google-home-sinricpro-setup.png" alt="SinricPro Free 3-Switch Portal and Google Home Automations" width="780" />
</p>

---

## Step 7: Place Near Your Volcano & Calibrate Your Bag Once (2 mins)

Your ESP32-S3 no longer needs to stay plugged into your computer!

1. Unplug the ESP32-S3 from your computer and plug it into any **5V USB phone charger** within **3–5 meters (10–15 feet)** of your Volcano Hybrid.
2. Wait ~10 seconds for it to join Wi-Fi.
3. Make sure your **Volcano Hybrid** is plugged into wall power (standby mode is fine — you do not even need to press the Heater button on the Volcano) and **make sure your phone's Volcanologist app or S&B Web App is NOT currently connected over Bluetooth**.
4. On your phone or computer (connected to the same home Wi-Fi), open a web browser and go to:
   * **`http://volcano.local`** *(works on iPhone, Mac, and Windows)*
   * **OR `http://192.168.x.x`** *(use the IP address you wrote down in Step 4 — **recommended on Android phones**, since some Android browsers ignore `.local` addresses!)*

You will see the **Volcano Hybrid · S3 Voice Bridge** live control panel!

| `http://volcano.local` — Live Voice Flow Execution | `http://192.168.x.x` — First-Bag Calibration Mode |
| :---: | :---: |
| <img src="screenshots/volcano-local-active.png" alt="volcano.local Live Flow Execution" width="340" /> | <img src="screenshots/volcano-local-calibration.png" alt="volcano.local First Bag Calibration" width="340" /> |

### Calibrate Your Balloon Size (Do This Just Once)

Every balloon length (standard Easy Valve bag vs custom XL roll) takes a different number of pump seconds to fill. You have **two easy ways** to set it:

#### Method A: Already Calibrated in the Volcanologist Android App? (10 seconds)
1. Check your calibrated seconds in the **Volcanologist Android App** (*Bags & Settings* tab, e.g. `36.5s` or `44.0s`).
2. Type that number into **Bag Pump Benchmark (s)** on the ESP32-S3 web page.
3. Tap **Save Bag Settings**. Done!

#### Method B: Live First-Bag Calibration from the Web Page
1. Attach your filling chamber and empty balloon to the Volcano Hybrid.
2. On the ESP32-S3 web page, leave calibration temperature at `185 °C` (or pick your preferred temp) and tap **Start First-Bag Calibration**.
3. Watch the live status card:
   * The ESP32-S3 connects over BLE, turns the Volcano's heater ON, and waits until it reaches `185°C` *(heating time is NOT counted toward your bag time!)*.
   * Once at temperature, the air pump starts inflating your balloon and counts active pump seconds (`Pumped: 12.4s...`).
4. The moment your balloon looks full, tap the giant red **`STOP PUMP / FULL BAG`** button at the top of the screen!
5. Your exact bag fill time is permanently saved into the ESP32-S3's flash memory (survives unplugging & power outages) and is automatically applied proportionally across all stages of **Flow 1**, **Flow 2**, and **Flow 3**!

### You're Ready!
Attach an empty balloon, sit back, and say:
> **"OK Google, Volcano Flow 2"**

When the bag finishes inflating, the ESP32-S3 automatically stops the pump and resets the Google Home switch back to **OFF** ready for your next bag!

---

## Using Both Google Home & the Android App Together

### Important Hardware Rule: The Volcano Hybrid Allows Only 1 Bluetooth Connection at a Time
The Storz & Bickel Volcano Hybrid refuses new Bluetooth connections while another device is actively connected to it.

We engineered the ESP32-S3 firmware specifically so you never have to unplug it to use your phone:
1. **On-Demand Connection**: While idle, the ESP32-S3 sits in **BLE Standby** (zero Bluetooth connection held). Your **Volcanologist Android App** can scan and connect anytime.
2. **Automatic 2-Minute Idle Release**: After you use a Google Home voice command to fill a bag, the ESP32-S3 keeps BLE connected for **2 minutes (`120s`)** in case you want to blow a second bag right away, then automatically disconnects BLE so your phone can take over.
3. **Switching Instantly**:
   * **Using Phone → Want Voice?** Tap **Disconnect** (or close the BLE connection) in the Android app before speaking to Google Home.
   * **Used Voice 10 Seconds Ago → Want Phone Right Now?** Tap **Release BLE (For Phone)** on `http://volcano.local` (or wait 2 minutes).

---

## Built-In Safety Protections

1. **4x Hardware-Verified Pump Shutdown**: Stopping the pump writes to the Volcano's `PUMP_OFF` GATT characteristic and reads back the Volcano's `PRJ1V` hardware status register up to **4 times** to confirm the physical air pump actually stopped.
2. **90-Second Hard Pump Cutoff (`MAX_SAFETY_PUMP_SEC = 90`)**: Even if your home Wi-Fi or internet drops in the middle of inflating a bag, the ESP32-S3 runs its timer locally on-chip and guarantees the pump turns OFF within your calibrated time (and never exceeds 90 seconds).
3. **Power-Outage Safe Boot**: If your house power flickers, the ESP32-S3 boots in `IDLE` and forces all 3 SinricPro switches to `OFF` so it can never unexpectedly heat or blow air after a reboot.
4. **Physical Emergency Stop Button**: Pressing the physical **`BOOT`** button on the ESP32-S3 board immediately kills the Volcano air pump over BLE.

---

## Troubleshooting Guide (Symptom → Exact Fix)

| Symptom | Most Likely Cause | Exact Fix |
| :--- | :--- | :--- |
| **Computer doesn't detect the ESP32-S3 at all when plugged in** | Charge-only USB-C cable | Swap to a known **USB-C data cable** (such as one that transfers files with a phone or SSD). |
| **Firmware uploaded `[SUCCESS]`, but Serial Monitor is totally blank** | Plugged into `UART` port instead of `USB` port | Move the USB-C cable to the other port on the ESP32-S3 board labeled **`USB`** (or **`OTG`**), then click Serial Monitor again and tap `RST`. |
| **Upload gets stuck on `Connecting........_____`** | Board needs manual bootloader entry | Hold down **`BOOT`**, tap **`RST`** once, release **`BOOT`**, and click Upload (`→`) again. After upload completes, tap `RST` once. |
| **Serial Monitor stays on `[WiFi] Connecting to '...'` with dots `.....`** | 5 GHz-only Wi-Fi name, or typo in Wi-Fi password | ESP32-S3 only supports **2.4 GHz Wi-Fi**. Check exact capitalization of `WIFI_SSID` and `WIFI_PASSWORD` in `include/secrets.h` and re-upload. If your router uses WPA3-only, set security to `WPA2/WPA3 Mixed`. |
| **`http://volcano.local` won't open on my Android phone** | Android browser blocking `.local` mDNS | Open **`http://192.168.x.x`** using the IP address printed in Serial Monitor (or shown in your Wi-Fi router's connected devices list for `espressif` / `volcano`). Bookmark that IP on your phone! |
| **Google Assistant says *"Sorry, Sinric Pro isn't responding"* or *"Device is offline"*** | Typo/space in SinricPro keys, or ESP32-S3 lost Wi-Fi | 1. Open [portal.sinric.pro](https://portal.sinric.pro) → **Devices** and check if the 3 switches say **Online**.<br>2. If **Offline**, check `SINRIC_APP_KEY`, `SINRIC_APP_SECRET`, and the 3 `DEVICE_ID`s in `include/secrets.h` for missing characters or extra spaces, then re-upload. |
| **Google Assistant hears me, switch turns ON briefly, then turns right back OFF without Volcano heating** | Volcano Hybrid BLE slot is busy or out of range | 1. Make sure **no phone app or browser Web App** is currently connected to the Volcano Hybrid over Bluetooth.<br>2. Make sure the Volcano Hybrid has wall power (standby is fine).<br>3. Move the ESP32-S3 within **3–5 meters (10–15 ft)** of the Volcano Hybrid. |
| **Saying *"OK Google, Volcano Flow 1"* does a Google web search instead of running the Volcano** | Routine starter missed number vs word spelling | Open **Google Home → Automations**, edit your Routine starter, and add **both** `Volcano Flow 1` AND `Volcano Flow One` (same for `2`/`Two` and `3`/`Three`). You can also say *"Hey Google, turn on Volcano Flow 1"* anytime without routines. |
| **Heater stays warm after my bag finishes** | Default back-to-back bag behavior | By default, the heater stays on so consecutive bags don't wait to reheat (Volcano's built-in 30-min auto-shutoff still protects it). To turn the heater off automatically after every bag, check **"Turn off heater after bag finishes"** on `http://volcano.local` and click **Save Bag Settings**. |
