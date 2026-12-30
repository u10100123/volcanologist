#pragma once

#include <Arduino.h>
#include <Preferences.h>
#include <functional>
#include "volcano_ble.h"

enum class BlockType : uint8_t {
    TEMPERATURE,
    WAIT,
    PUMP,
};

struct RecipeStep {
    BlockType type;
    float value; // Celsius for TEMPERATURE, seconds for WAIT/PUMP
};

enum class EnginePhase : uint8_t {
    IDLE,
    CONNECTING,
    HEATING,
    WAITING,
    PUMPING,
    COMPLETED,
    STOPPED,
    ERROR,
};

struct BagConfig {
    float calibratedPumpSec = 35.0f; // Default 35.0s; calibrate via Web UI to match your bag!
    int capacityFactorPercent = 100; // 85..105%
    bool turnOffHeaterAfterFinish = false;
    bool isCalibrated = false;
};

struct EngineState {
    EnginePhase phase = EnginePhase::IDLE;
    int activeFlowId = 0; // 1, 2, 3, or 99 for calibration
    bool isCalibrationMode = false;
    String activeRecipeName = "";
    int currentStepIndex = -1;
    int totalSteps = 0;
    int targetTempC = 0;
    float stepRemainingSec = 0.0f;
    float accumulatedPumpSec = 0.0f;
    float plannedPumpSec = 0.0f;
    String statusMessage = "Ready";
    uint32_t lastActivityMs = 0;
};

class VolcanoRecipeEngine {
public:
    static constexpr int MAX_STEPS = 16;

    void begin(VolcanoBleClient* ble, uint32_t maxSafetyPumpSec = 90);
    void setOnRunEndedCallback(std::function<void(int flowId, bool completed)> cb) {
        onRunEnded_ = std::move(cb);
    }

    // Start Flow 1, 2, or 3 with proportional scaling to the saved bag capacity
    bool startFlow(int flowId);

    // Start open-ended single-temp first-bag calibration (stop manually when bag is full)
    bool startFirstBagCalibration(int tempC = 185);

    // Immediately stop pump; if in calibration mode, saves measured seconds as new bag benchmark
    void stopBagFull();

    // Must be called frequently from loop() (non-blocking)
    void tick();

    // Persist & update bag calibration/settings in ESP32 NVS flash
    void saveBagConfig(float calibratedSec, int capacityFactorPercent, bool turnOffHeaterAfterFinish, bool markCalibrated = true);

    bool isRunning() const;
    const EngineState& state() const { return state_; }
    const BagConfig& bagConfig() const { return bag_; }
    float effectiveBagPumpSec() const;

    static const char* phaseToString(EnginePhase p);

private:
    void loadBagConfig();
    void buildScaledFlow(int flowId);
    void advanceToNextStep();
    void finishRun(EnginePhase finalPhase, const String& msg);

    VolcanoBleClient* ble_ = nullptr;
    Preferences prefs_;
    BagConfig bag_;
    EngineState state_;

    RecipeStep steps_[MAX_STEPS];
    int stepCount_ = 0;

    uint32_t stepLastTickMs_ = 0;
    uint32_t pumpContinuousStartMs_ = 0;
    uint32_t maxSafetyPumpMs_ = 90000;
    bool stepCommandSent_ = false;

    std::function<void(int, bool)> onRunEnded_;
};
