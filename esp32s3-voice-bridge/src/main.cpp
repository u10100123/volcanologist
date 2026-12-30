#include <Arduino.h>
#include <WiFi.h>
#include <ESPmDNS.h>
#include <SinricPro.h>
#include <SinricProSwitch.h>

#if __has_include("secrets.h")
  #include "secrets.h"
#else
  #include "secrets.example.h"
#endif

#include "volcano_ble.h"
#include "recipe_engine.h"
#include "web_ui.h"

// Physical BOOT button on ESP32-S3 dev boards acts as an instant Hardware Emergency Stop!
static constexpr int EMERGENCY_STOP_PIN = 0;

VolcanoBleClient bleClient;
VolcanoRecipeEngine recipeEngine;
VolcanoWebUi webUi;

bool sinricEnabled = false;
int pendingVoiceFlowId = 0;
bool pendingVoiceStop = false;
uint32_t lastWifiReconnectMs = 0;

static String getDeviceIdForFlow(int flowId) {
    switch (flowId) {
        case 1: return String(SINRIC_FLOW1_DEVICE_ID);
        case 2: return String(SINRIC_FLOW2_DEVICE_ID);
        case 3: return String(SINRIC_FLOW3_DEVICE_ID);
        default: return "";
    }
}

static int getFlowIdForDevice(const String& deviceId) {
    if (deviceId.length() > 0) {
        if (deviceId == SINRIC_FLOW1_DEVICE_ID) return 1;
        if (deviceId == SINRIC_FLOW2_DEVICE_ID) return 2;
        if (deviceId == SINRIC_FLOW3_DEVICE_ID) return 3;
    }
    return 0;
}

static void syncSinricSwitchState(int flowId, bool isOn) {
    if (!sinricEnabled) return;
    String devId = getDeviceIdForFlow(flowId);
    if (devId.isEmpty()) return;
    SinricProSwitch& sw = SinricPro[devId];
    sw.sendPowerStateEvent(isOn);
}

static bool onSinricPowerState(const String& deviceId, bool& state) {
    int flowId = getFlowIdForDevice(deviceId);
    Serial.printf("[Voice] SinricPro callback: device=%s (Flow %d) -> %s\n",
                  deviceId.c_str(), flowId, state ? "ON" : "OFF");

    if (state && flowId >= 1 && flowId <= 3) {
        // Defer BLE connect/start to loop() so SinricPro WebSocket ACK returns immediately
        // (prevents Google Assistant "device isn't responding" timeout while BLE scans!)
        pendingVoiceFlowId = flowId;
        pendingVoiceStop = false;
    } else {
        pendingVoiceStop = true;
        pendingVoiceFlowId = 0;
    }
    return true;
}

static void setupWiFi() {
    WiFi.mode(WIFI_STA);
    WiFi.setAutoReconnect(true);
    Serial.printf("[WiFi] Connecting to '%s'...\n", WIFI_SSID);
    WiFi.begin(WIFI_SSID, WIFI_PASSWORD);

    uint32_t start = millis();
    while (WiFi.status() != WL_CONNECTED && millis() - start < 15000) {
        delay(400);
        Serial.print(".");
    }
    Serial.println();

    if (WiFi.status() == WL_CONNECTED) {
        Serial.printf("[WiFi] Connected! IP: %s\n", WiFi.localIP().toString().c_str());
        if (MDNS.begin(MDNS_HOSTNAME)) {
            MDNS.addService("http", "tcp", 80);
            Serial.printf("[mDNS] Web UI ready at http://%s.local\n", MDNS_HOSTNAME);
        }
    } else {
        Serial.println("[WiFi] Not connected yet (will keep retrying in background).");
    }
}

static void setupSinricPro() {
    String appKey(SINRIC_APP_KEY);
    String appSecret(SINRIC_APP_SECRET);
    if (appKey.isEmpty() || appSecret.isEmpty()) {
        Serial.println("[Voice] SinricPro credentials not configured - running in Local Web UI + BLE mode.");
        sinricEnabled = false;
        return;
    }

    int registered = 0;
    for (int flowId = 1; flowId <= 3; ++flowId) {
        String devId = getDeviceIdForFlow(flowId);
        if (!devId.isEmpty()) {
            SinricProSwitch& sw = SinricPro[devId];
            sw.onPowerState(onSinricPowerState);
            registered++;
            Serial.printf("[Voice] Registered SinricPro Switch for Flow %d (%s)\n", flowId, devId.c_str());
        }
    }

    if (registered == 0) {
        Serial.println("[Voice] No SinricPro device IDs configured.");
        sinricEnabled = false;
        return;
    }

    SinricPro.onConnected([]() {
        Serial.println("[Voice] Connected to SinricPro Cloud (Google Home ready!)");
        // Ensure all switches start OFF on boot so we never accidentally blow a bag on power cycle
        syncSinricSwitchState(1, false);
        syncSinricSwitchState(2, false);
        syncSinricSwitchState(3, false);
    });
    SinricPro.onDisconnected([]() {
        Serial.println("[Voice] Disconnected from SinricPro Cloud (reconnecting...)");
    });

    // IMPORTANT: restoreDeviceStates(false) so a power outage NEVER resumes blowing the Volcano!
    SinricPro.restoreDeviceStates(false);
    SinricPro.begin(appKey.c_str(), appSecret.c_str());
    sinricEnabled = true;
}

void setup() {
    Serial.begin(115200);
    delay(800);
    Serial.println("\n====================================================");
    Serial.println("  Volcanologist ESP32-S3 Google Nest Voice Bridge");
    Serial.println("====================================================");

    pinMode(EMERGENCY_STOP_PIN, INPUT_PULLUP);

    bleClient.begin(VOLCANO_BLE_MAC);
    recipeEngine.begin(&bleClient, MAX_SAFETY_PUMP_SEC);

    recipeEngine.setOnRunEndedCallback([](int flowId, bool /*completed*/) {
        // Automatically reset Google Home switch to OFF when bag finishes or stops
        syncSinricSwitchState(flowId, false);
    });

    setupWiFi();
    setupSinricPro();
    webUi.begin(&bleClient, &recipeEngine, [](int flowId, bool on) {
        syncSinricSwitchState(flowId, on);
    });

    Serial.println("[System] Ready! Press BOOT button anytime for hardware Emergency Stop.");
}

void loop() {
    // 1. Physical BOOT button -> instant hardware Emergency Stop Pump
    if (digitalRead(EMERGENCY_STOP_PIN) == LOW) {
        if (recipeEngine.isRunning() || bleClient.status().pumpOn) {
            Serial.println("[HW] BOOT button pressed -> EMERGENCY STOP PUMP!");
            recipeEngine.stopBagFull();
            syncSinricSwitchState(1, false);
            syncSinricSwitchState(2, false);
            syncSinricSwitchState(3, false);
            delay(300); // simple debounce
        }
    }

    // 2. Keep Wi-Fi alive
    if (WiFi.status() != WL_CONNECTED && millis() - lastWifiReconnectMs > 15000) {
        lastWifiReconnectMs = millis();
        WiFi.reconnect();
    }

    // 3. Handle SinricPro Google Assistant events & Local Web UI
    if (sinricEnabled && WiFi.status() == WL_CONNECTED) {
        SinricPro.handle();
    }
    webUi.handleClient();

    // 4. Execute deferred voice commands (keeps WebSocket ACK fast for Google Assistant)
    if (pendingVoiceStop) {
        pendingVoiceStop = false;
        recipeEngine.stopBagFull();
        syncSinricSwitchState(1, false);
        syncSinricSwitchState(2, false);
        syncSinricSwitchState(3, false);
    } else if (pendingVoiceFlowId >= 1 && pendingVoiceFlowId <= 3) {
        int flowId = pendingVoiceFlowId;
        pendingVoiceFlowId = 0;

        // Turn off other two Flow switches in Google Home so UI stays tidy
        for (int other = 1; other <= 3; ++other) {
            if (other != flowId) syncSinricSwitchState(other, false);
        }

        if (!recipeEngine.startFlow(flowId)) {
            syncSinricSwitchState(flowId, false);
        }
    }

    // 5. Poll BLE & tick non-blocking Recipe State Machine
    bleClient.pollStatus();
    recipeEngine.tick();

    // 6. Auto-release BLE after idle period so your Android app can connect freely too!
    if (BLE_IDLE_RELEASE_SEC > 0 && !recipeEngine.isRunning() && bleClient.isConnected()) {
        uint32_t idleMs = millis() - recipeEngine.state().lastActivityMs;
        if (idleMs >= static_cast<uint32_t>(BLE_IDLE_RELEASE_SEC) * 1000UL) {
            Serial.println("[BLE] Idle timeout reached -> releasing BLE slot for phone coexistence.");
            bleClient.disconnect();
        }
    }

    delay(10);
}
