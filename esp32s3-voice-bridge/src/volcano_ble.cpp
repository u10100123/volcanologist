#include "volcano_ble.h"
#include <cmath>

void VolcanoBleClient::begin(const char* pinnedMacAddress) {
    NimBLEDevice::init("VolcanoBridge-S3");
    NimBLEDevice::setPower(ESP_PWR_LVL_P9);

    if (pinnedMacAddress != nullptr && strlen(pinnedMacAddress) >= 17) {
        pinnedMac_ = String(pinnedMacAddress);
        pinnedMac_.trim();
        discoveredAddr_ = NimBLEAddress(pinnedMac_.c_str());
        hasDiscoveredAddr_ = true;
        Serial.printf("[BLE] Using pinned Volcano MAC: %s\n", pinnedMac_.c_str());
    } else {
        Serial.println("[BLE] Auto-discovery enabled for 'S&B VOLCANO'");
    }
}

bool VolcanoBleClient::isConnected() const {
    return client_ != nullptr && client_->isConnected() && status_.connected;
}

bool VolcanoBleClient::ensureConnected(uint32_t timeoutMs) {
    if (isConnected()) return true;

    status_.connecting = true;
    status_.lastError = "";

    const uint32_t startMs = millis();

    if (!hasDiscoveredAddr_) {
        uint32_t scanSec = (timeoutMs >= 6000) ? 5 : 3;
        if (!scanForVolcano(scanSec)) {
            status_.connecting = false;
            status_.lastError = "Volcano Hybrid not found via BLE scan";
            return false;
        }
    }

    if (millis() - startMs > timeoutMs) {
        status_.connecting = false;
        status_.lastError = "BLE connect timed out";
        return false;
    }

    bool ok = connectToAddress(discoveredAddr_);
    if (!ok && pinnedMac_.isEmpty()) {
        // Cached MAC might have failed or device restarted; clear and rescan once
        hasDiscoveredAddr_ = false;
        if (scanForVolcano(4)) {
            ok = connectToAddress(discoveredAddr_);
        }
    }

    status_.connecting = false;
    return ok;
}

bool VolcanoBleClient::scanForVolcano(uint32_t scanSeconds) {
    Serial.printf("[BLE] Scanning for S&B VOLCANO (%lu s)...\n", (unsigned long)scanSeconds);
    NimBLEScan* scan = NimBLEDevice::getScan();
    scan->setActiveScan(true);
    scan->setInterval(100);
    scan->setWindow(99);
    scan->clearResults();

    NimBLEScanResults results = scan->start(scanSeconds, false);
    NimBLEUUID controlSvcUuid(VolcanoBleUuid::SERVICE_CONTROL);
    NimBLEUUID statusSvcUuid(VolcanoBleUuid::SERVICE_STATUS);

    int bestRssi = -1000;
    bool found = false;

    for (int i = 0; i < results.getCount(); ++i) {
        NimBLEAdvertisedDevice dev = results.getDevice(i);
        std::string name = dev.getName();
        String upperName = String(name.c_str());
        upperName.toUpperCase();

        bool nameMatches = upperName.indexOf("VOLCANO") >= 0 || upperName.indexOf("S&B") >= 0;
        bool uuidMatches = dev.isAdvertisingService(controlSvcUuid) || dev.isAdvertisingService(statusSvcUuid);

        if (nameMatches || uuidMatches) {
            Serial.printf("[BLE] Found candidate: %s (%s) RSSI=%d\n",
                          name.c_str(), dev.getAddress().toString().c_str(), dev.getRSSI());
            if (dev.getRSSI() > bestRssi) {
                bestRssi = dev.getRSSI();
                discoveredAddr_ = dev.getAddress();
                status_.deviceName = name.empty() ? "S&B VOLCANO HYBRID" : String(name.c_str());
                status_.deviceAddress = String(discoveredAddr_.toString().c_str());
                hasDiscoveredAddr_ = true;
                found = true;
            }
        }
    }

    scan->clearResults();
    return found;
}

bool VolcanoBleClient::connectToAddress(const NimBLEAddress& addr) {
    Serial.printf("[BLE] Connecting to %s...\n", addr.toString().c_str());

    if (client_ == nullptr) {
        client_ = NimBLEDevice::createClient();
        client_->setConnectionParams(12, 24, 0, 200);
        client_->setConnectTimeout(6);
    }

    if (client_->isConnected()) {
        client_->disconnect();
        delay(100);
    }

    if (!client_->connect(addr)) {
        status_.connected = false;
        status_.lastError = "Failed to connect BLE GATT (is your phone currently connected?)";
        Serial.println("[BLE] Connect failed.");
        return false;
    }

    NimBLERemoteService* ctrlSvc = client_->getService(VolcanoBleUuid::SERVICE_CONTROL);
    NimBLERemoteService* statSvc = client_->getService(VolcanoBleUuid::SERVICE_STATUS);

    if (ctrlSvc == nullptr || statSvc == nullptr) {
        status_.connected = false;
        status_.lastError = "Volcano GATT services missing";
        Serial.println("[BLE] Missing Volcano services, disconnecting.");
        client_->disconnect();
        return false;
    }

    charCurrentTemp_ = ctrlSvc->getCharacteristic(VolcanoBleUuid::CHAR_CURRENT_TEMP);
    charTargetTemp_  = ctrlSvc->getCharacteristic(VolcanoBleUuid::CHAR_TARGET_TEMP);
    charHeaterOn_    = ctrlSvc->getCharacteristic(VolcanoBleUuid::CHAR_HEATER_ON);
    charHeaterOff_   = ctrlSvc->getCharacteristic(VolcanoBleUuid::CHAR_HEATER_OFF);
    charPumpOn_      = ctrlSvc->getCharacteristic(VolcanoBleUuid::CHAR_PUMP_ON);
    charPumpOff_     = ctrlSvc->getCharacteristic(VolcanoBleUuid::CHAR_PUMP_OFF);
    charPrj1Status_  = statSvc->getCharacteristic(VolcanoBleUuid::CHAR_PRJ1V_STATUS);

    if (!charCurrentTemp_ || !charTargetTemp_ || !charHeaterOn_ || !charHeaterOff_ ||
        !charPumpOn_ || !charPumpOff_ || !charPrj1Status_) {
        status_.connected = false;
        status_.lastError = "One or more Volcano characteristics not found";
        Serial.println("[BLE] Missing required characteristic(s).");
        client_->disconnect();
        return false;
    }

    status_.connected = true;
    status_.deviceAddress = String(addr.toString().c_str());
    if (status_.deviceName.isEmpty()) {
        status_.deviceName = "S&B VOLCANO HYBRID";
    }
    status_.lastError = "";

    readPrj1Status();
    readCurrentTemp();
    readTargetTemp();
    lastPollMs_ = millis();

    Serial.printf("[BLE] Connected! Temp=%.1fC Target=%dC Heater=%d Pump=%d\n",
                  status_.currentTempC, status_.targetTempC,
                  status_.heaterOn ? 1 : 0, status_.pumpOn ? 1 : 0);
    return true;
}

void VolcanoBleClient::disconnect() {
    if (client_ != nullptr && client_->isConnected()) {
        client_->disconnect();
    }
    status_.connected = false;
    status_.connecting = false;
    status_.pumpOn = false;
    charCurrentTemp_ = nullptr;
    charTargetTemp_ = nullptr;
    charHeaterOn_ = nullptr;
    charHeaterOff_ = nullptr;
    charPumpOn_ = nullptr;
    charPumpOff_ = nullptr;
    charPrj1Status_ = nullptr;
    Serial.println("[BLE] Disconnected from Volcano Hybrid.");
}

void VolcanoBleClient::pollStatus() {
    if (client_ == nullptr || !client_->isConnected()) {
        if (status_.connected) {
            status_.connected = false;
            status_.pumpOn = false;
            Serial.println("[BLE] Lost connection to Volcano Hybrid.");
        }
        return;
    }

    const uint32_t now = millis();
    if (now - lastPollMs_ < 1000) return;
    lastPollMs_ = now;

    readCurrentTemp();
    readPrj1Status();
}

bool VolcanoBleClient::setTargetTemperature(int tempC) {
    if (!isConnected() || charTargetTemp_ == nullptr) return false;

    int clamped = constrain(tempC, VolcanoBleUuid::MIN_TEMP_C, VolcanoBleUuid::MAX_TEMP_C);
    uint32_t rawTenths = static_cast<uint32_t>(clamped) * 10u;
    uint8_t payload[4] = {
        static_cast<uint8_t>(rawTenths & 0xFFu),
        static_cast<uint8_t>((rawTenths >> 8) & 0xFFu),
        static_cast<uint8_t>((rawTenths >> 16) & 0xFFu),
        static_cast<uint8_t>((rawTenths >> 24) & 0xFFu),
    };

    bool response = charTargetTemp_->canWrite();
    bool ok = charTargetTemp_->writeValue(payload, sizeof(payload), response);
    if (ok) {
        status_.targetTempC = clamped;
    } else {
        status_.lastError = "Failed to write target temperature";
    }
    return ok;
}

bool VolcanoBleClient::setHeater(bool on) {
    if (!isConnected()) return false;
    NimBLERemoteCharacteristic* ch = on ? charHeaterOn_ : charHeaterOff_;
    if (ch == nullptr) return false;

    uint8_t payload[1] = { static_cast<uint8_t>(on ? 0x01 : 0x00) };
    bool response = ch->canWrite();
    bool ok = ch->writeValue(payload, sizeof(payload), response);
    if (ok) {
        status_.heaterOn = on;
    }
    return ok;
}

bool VolcanoBleClient::setPump(bool on) {
    if (!isConnected()) return false;
    if (!on) return emergencyStopPump();

    if (charPumpOn_ == nullptr) return false;
    uint8_t payload[1] = { 0x01 };
    bool response = charPumpOn_->canWrite();

    for (int attempt = 1; attempt <= 2; ++attempt) {
        if (charPumpOn_->writeValue(payload, sizeof(payload), response)) {
            status_.pumpOn = true;
            return true;
        }
        delay(100);
    }
    status_.lastError = "Failed to turn pump ON";
    return false;
}

bool VolcanoBleClient::emergencyStopPump() {
    if (!isConnected() || charPumpOff_ == nullptr) {
        status_.pumpOn = false;
        return false;
    }

    uint8_t payload[1] = { 0x00 };
    bool response = charPumpOff_->canWrite();
    bool anyOk = false;

    for (int attempt = 1; attempt <= 4; ++attempt) {
        if (charPumpOff_->writeValue(payload, sizeof(payload), response)) {
            anyOk = true;
            delay(80);
            readPrj1Status();
            if (!status_.pumpOn) {
                return true;
            }
            Serial.printf("[BLE] Pump still ON after stop attempt #%d, retrying...\n", attempt);
        }
        delay(120);
    }

    if (anyOk) {
        status_.pumpOn = false;
    }
    return anyOk;
}

bool VolcanoBleClient::readCurrentTemp() {
    if (!isConnected() || charCurrentTemp_ == nullptr) return false;
    std::string raw = charCurrentTemp_->readValue();
    if (raw.empty()) return false;

    uint32_t tenths = decodeLittleEndian(reinterpret_cast<const uint8_t*>(raw.data()), raw.size());
    float celsius = static_cast<float>(tenths) / 10.0f;
    // Ignore invalid startup sentinel readings (>= 653.6C)
    if (celsius >= 0.0f && celsius < 653.6f) {
        status_.currentTempC = roundf(celsius * 10.0f) / 10.0f;
        return true;
    }
    return false;
}

bool VolcanoBleClient::readTargetTemp() {
    if (!isConnected() || charTargetTemp_ == nullptr) return false;
    std::string raw = charTargetTemp_->readValue();
    if (raw.empty()) return false;

    uint32_t tenths = decodeLittleEndian(reinterpret_cast<const uint8_t*>(raw.data()), raw.size());
    int celsius = static_cast<int>((tenths + 5u) / 10u);
    if (celsius >= VolcanoBleUuid::MIN_TEMP_C && celsius <= VolcanoBleUuid::MAX_TEMP_C) {
        status_.targetTempC = celsius;
        return true;
    }
    return false;
}

bool VolcanoBleClient::readPrj1Status() {
    if (!isConnected() || charPrj1Status_ == nullptr) return false;
    std::string raw = charPrj1Status_->readValue();
    if (raw.empty()) return false;

    uint32_t reg = decodeLittleEndian(reinterpret_cast<const uint8_t*>(raw.data()), raw.size());
    status_.heaterOn      = (reg & VolcanoBleUuid::MASK_HEATER_ON) != 0;
    status_.pumpOn        = (reg & VolcanoBleUuid::MASK_PUMP_ON) != 0;
    status_.atTemperature = (reg & VolcanoBleUuid::MASK_TEMP_REACHED) != 0;
    return true;
}

uint32_t VolcanoBleClient::decodeLittleEndian(const uint8_t* data, size_t len) {
    uint32_t val = 0;
    size_t count = (len > 4) ? 4 : len;
    for (size_t i = 0; i < count; ++i) {
        val |= (static_cast<uint32_t>(data[i]) << (8u * i));
    }
    return val;
}
