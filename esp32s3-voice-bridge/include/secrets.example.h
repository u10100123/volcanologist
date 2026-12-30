#pragma once

// ============================================================================
// Copy this file to `include/secrets.h` and fill in your credentials.
// `include/secrets.h` is gitignored so your secrets are never pushed to GitHub.
// ============================================================================

// 1. Your 2.4 GHz Wi-Fi network (ESP32-S3 supports 2.4 GHz Wi-Fi only)
#define WIFI_SSID               "YOUR_24GHZ_WIFI_NAME"
#define WIFI_PASSWORD           "YOUR_WIFI_PASSWORD"

// 2. SinricPro Free Account Credentials (https://portal.sinric.pro)
//    Leave as empty strings "" if you want to test local Web UI / BLE only first.
#define SINRIC_APP_KEY          ""
#define SINRIC_APP_SECRET       ""

// Create 3 "Switch" devices in SinricPro (Free plan allows 3 devices forever):
//   - "Volcano Flow 1"
//   - "Volcano Flow 2"
//   - "Volcano Flow 3"
#define SINRIC_FLOW1_DEVICE_ID  ""
#define SINRIC_FLOW2_DEVICE_ID  ""
#define SINRIC_FLOW3_DEVICE_ID  ""

// 3. Optional: Pin your Volcano Hybrid's BLE MAC address (e.g. "aa:bb:cc:dd:ee:ff")
//    Leave empty "" to auto-discover any nearby "S&B VOLCANO" device.
#define VOLCANO_BLE_MAC         ""

// 4. Local mDNS hostname -> access Web UI at http://volcano.local
#define MDNS_HOSTNAME           "volcano"

// 5. BLE Idle Auto-Release (seconds):
//    Volcano Hybrid only accepts 1 BLE client at a time.
//    After finishing a Flow and sitting idle for this many seconds, ESP32-S3 releases BLE
//    so your Android phone can connect freely, then auto-reconnects on the next voice command.
//    Set to 0 to stay permanently connected.
#define BLE_IDLE_RELEASE_SEC    120

// 6. Hardware Safety: hard upper bound for continuous air pump operation (seconds)
#define MAX_SAFETY_PUMP_SEC     90
