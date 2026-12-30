#pragma once

#include <Arduino.h>
#include <NimBLEDevice.h>

// Verified Storz & Bickel Volcano Hybrid BLE GATT UUIDs
// Base suffix "5354-4f52-5a26-4249434b454c" = ASCII "STORZ&BICKEL"
namespace VolcanoBleUuid {
    static constexpr const char* SERVICE_CONTROL     = "10110000-5354-4f52-5a26-4249434b454c";
    static constexpr const char* CHAR_CURRENT_TEMP   = "10110001-5354-4f52-5a26-4249434b454c";
    static constexpr const char* CHAR_TARGET_TEMP    = "10110003-5354-4f52-5a26-4249434b454c";
    static constexpr const char* CHAR_HEATER_ON      = "1011000f-5354-4f52-5a26-4249434b454c";
    static constexpr const char* CHAR_HEATER_OFF     = "10110010-5354-4f52-5a26-4249434b454c";
    static constexpr const char* CHAR_PUMP_ON        = "10110013-5354-4f52-5a26-4249434b454c";
    static constexpr const char* CHAR_PUMP_OFF       = "10110014-5354-4f52-5a26-4249434b454c";

    static constexpr const char* SERVICE_STATUS      = "10100000-5354-4f52-5a26-4249434b454c";
    static constexpr const char* CHAR_PRJ1V_STATUS   = "1010000c-5354-4f52-5a26-4249434b454c";

    // PRJSTAT1 bitmasks
    static constexpr uint16_t MASK_ACTUATOR_FAULT    = 0x0010;
    static constexpr uint16_t MASK_HEATER_ON         = 0x0020;
    static constexpr uint16_t MASK_AUTO_SHUTDOWN     = 0x0200;
    static constexpr uint16_t MASK_TEMP_REACHED      = 0x0400;
    static constexpr uint16_t MASK_PUMP_ON           = 0x2000;

    static constexpr int MIN_TEMP_C = 40;
    static constexpr int MAX_TEMP_C = 230;
}

struct VolcanoStatus {
    bool connected = false;
    bool connecting = false;
    float currentTempC = 0.0f;
    int targetTempC = 180;
    bool heaterOn = false;
    bool pumpOn = false;
    bool atTemperature = false;
    String deviceName = "";
    String deviceAddress = "";
    String lastError = "";
};

class VolcanoBleClient {
public:
    void begin(const char* pinnedMacAddress = "");

    // Connects synchronously if not already connected (scans if MAC is unknown).
    bool ensureConnected(uint32_t timeoutMs = 10000);
    void disconnect();
    void pollStatus();

    bool setTargetTemperature(int tempC);
    bool setHeater(bool on);
    bool setPump(bool on);

    // Retries up to 4 times and reads back PRJ1V to verify hardware pump actually stopped.
    bool emergencyStopPump();

    bool isConnected() const;
    const VolcanoStatus& status() const { return status_; }

private:
    bool scanForVolcano(uint32_t scanSeconds);
    bool connectToAddress(const NimBLEAddress& addr);
    bool readCurrentTemp();
    bool readTargetTemp();
    bool readPrj1Status();
    static uint32_t decodeLittleEndian(const uint8_t* data, size_t len);

    String pinnedMac_;
    NimBLEAddress discoveredAddr_;
    bool hasDiscoveredAddr_ = false;
    NimBLEClient* client_ = nullptr;

    NimBLERemoteCharacteristic* charCurrentTemp_ = nullptr;
    NimBLERemoteCharacteristic* charTargetTemp_ = nullptr;
    NimBLERemoteCharacteristic* charHeaterOn_ = nullptr;
    NimBLERemoteCharacteristic* charHeaterOff_ = nullptr;
    NimBLERemoteCharacteristic* charPumpOn_ = nullptr;
    NimBLERemoteCharacteristic* charPumpOff_ = nullptr;
    NimBLERemoteCharacteristic* charPrj1Status_ = nullptr;

    VolcanoStatus status_;
    uint32_t lastPollMs_ = 0;
};
