#include "recipe_engine.h"
#include <cmath>

static float roundToTenth(float v) {
    return roundf(v * 10.0f) / 10.0f;
}

void VolcanoRecipeEngine::begin(VolcanoBleClient* ble, uint32_t maxSafetyPumpSec) {
    ble_ = ble;
    maxSafetyPumpMs_ = maxSafetyPumpSec * 1000UL;
    state_.lastActivityMs = millis();
    loadBagConfig();
}

void VolcanoRecipeEngine::loadBagConfig() {
    prefs_.begin("volcano_bag", true);
    bag_.calibratedPumpSec = prefs_.getFloat("cal_sec", 35.0f);
    bag_.capacityFactorPercent = constrain(prefs_.getInt("factor", 100), 85, 105);
    bag_.turnOffHeaterAfterFinish = prefs_.getBool("heat_off", false);
    bag_.isCalibrated = prefs_.getBool("is_cal", false);
    prefs_.end();

    Serial.printf("[Engine] Loaded BagConfig: %.1fs x %d%% (calibrated=%d, heaterOff=%d)\n",
                  bag_.calibratedPumpSec, bag_.capacityFactorPercent,
                  bag_.isCalibrated ? 1 : 0, bag_.turnOffHeaterAfterFinish ? 1 : 0);
}

void VolcanoRecipeEngine::saveBagConfig(float calibratedSec, int capacityFactorPercent,
                                        bool turnOffHeaterAfterFinish, bool markCalibrated) {
    bag_.calibratedPumpSec = constrain(roundToTenth(calibratedSec), 3.0f, 180.0f);
    bag_.capacityFactorPercent = constrain(capacityFactorPercent, 85, 105);
    bag_.turnOffHeaterAfterFinish = turnOffHeaterAfterFinish;
    if (markCalibrated) {
        bag_.isCalibrated = true;
    }

    prefs_.begin("volcano_bag", false);
    prefs_.putFloat("cal_sec", bag_.calibratedPumpSec);
    prefs_.putInt("factor", bag_.capacityFactorPercent);
    prefs_.putBool("heat_off", bag_.turnOffHeaterAfterFinish);
    prefs_.putBool("is_cal", bag_.isCalibrated);
    prefs_.end();

    Serial.printf("[Engine] Saved BagConfig: %.1fs x %d%% (heaterOff=%d)\n",
                  bag_.calibratedPumpSec, bag_.capacityFactorPercent,
                  bag_.turnOffHeaterAfterFinish ? 1 : 0);
}

float VolcanoRecipeEngine::effectiveBagPumpSec() const {
    return roundToTenth(bag_.calibratedPumpSec * (static_cast<float>(bag_.capacityFactorPercent) / 100.0f));
}

bool VolcanoRecipeEngine::isRunning() const {
    return state_.phase == EnginePhase::CONNECTING ||
           state_.phase == EnginePhase::HEATING ||
           state_.phase == EnginePhase::WAITING ||
           state_.phase == EnginePhase::PUMPING;
}

const char* VolcanoRecipeEngine::phaseToString(EnginePhase p) {
    switch (p) {
        case EnginePhase::IDLE:       return "IDLE";
        case EnginePhase::CONNECTING: return "CONNECTING";
        case EnginePhase::HEATING:    return "HEATING";
        case EnginePhase::WAITING:    return "WAITING";
        case EnginePhase::PUMPING:    return "PUMPING";
        case EnginePhase::COMPLETED:  return "COMPLETED";
        case EnginePhase::STOPPED:    return "STOPPED";
        case EnginePhase::ERROR:      return "ERROR";
    }
    return "UNKNOWN";
}

void VolcanoRecipeEngine::buildScaledFlow(int flowId) {
    // Official Storz & Bickel Flows (matching our Android app)
    RecipeStep rawSteps[MAX_STEPS];
    int rawCount = 0;

    if (flowId == 1) {
        state_.activeRecipeName = "Flow One";
        rawSteps[rawCount++] = { BlockType::TEMPERATURE, 170 };
        rawSteps[rawCount++] = { BlockType::WAIT,          5 };
        rawSteps[rawCount++] = { BlockType::PUMP,          5 };
        rawSteps[rawCount++] = { BlockType::TEMPERATURE, 175 };
        rawSteps[rawCount++] = { BlockType::PUMP,          5 };
        rawSteps[rawCount++] = { BlockType::TEMPERATURE, 180 };
        rawSteps[rawCount++] = { BlockType::PUMP,          5 };
        rawSteps[rawCount++] = { BlockType::TEMPERATURE, 185 };
        rawSteps[rawCount++] = { BlockType::PUMP,          5 };
        rawSteps[rawCount++] = { BlockType::TEMPERATURE, 190 };
        rawSteps[rawCount++] = { BlockType::PUMP,         10 };
    } else if (flowId == 2) {
        state_.activeRecipeName = "Flow Two";
        rawSteps[rawCount++] = { BlockType::TEMPERATURE, 180 };
        rawSteps[rawCount++] = { BlockType::WAIT,          5 };
        rawSteps[rawCount++] = { BlockType::PUMP,          8 };
        rawSteps[rawCount++] = { BlockType::TEMPERATURE, 190 };
        rawSteps[rawCount++] = { BlockType::PUMP,         10 };
        rawSteps[rawCount++] = { BlockType::TEMPERATURE, 200 };
        rawSteps[rawCount++] = { BlockType::PUMP,         12 };
    } else {
        state_.activeRecipeName = "Flow Three";
        rawSteps[rawCount++] = { BlockType::TEMPERATURE, 190 };
        rawSteps[rawCount++] = { BlockType::WAIT,          5 };
        rawSteps[rawCount++] = { BlockType::PUMP,          8 };
        rawSteps[rawCount++] = { BlockType::TEMPERATURE, 205 };
        rawSteps[rawCount++] = { BlockType::PUMP,         10 };
        rawSteps[rawCount++] = { BlockType::TEMPERATURE, 220 };
        rawSteps[rawCount++] = { BlockType::PUMP,         12 };
    }

    float rawPumpSum = 0.0f;
    int lastPumpIdx = -1;
    for (int i = 0; i < rawCount; ++i) {
        if (rawSteps[i].type == BlockType::PUMP) {
            rawPumpSum += rawSteps[i].value;
            lastPumpIdx = i;
        }
    }

    const float targetTotal = effectiveBagPumpSec();
    float accumScaled = 0.0f;
    stepCount_ = rawCount;

    for (int i = 0; i < rawCount; ++i) {
        steps_[i] = rawSteps[i];
        if (steps_[i].type == BlockType::PUMP && rawPumpSum > 0.0f) {
            float scaled = (i == lastPumpIdx)
                ? fmaxf(0.5f, roundToTenth(targetTotal - accumScaled))
                : fmaxf(0.5f, roundToTenth(targetTotal * (rawSteps[i].value / rawPumpSum)));
            steps_[i].value = scaled;
            accumScaled = roundToTenth(accumScaled + scaled);
        }
    }

    state_.totalSteps = stepCount_;
    state_.plannedPumpSec = accumScaled;
}

bool VolcanoRecipeEngine::startFlow(int flowId) {
    if (ble_ == nullptr) return false;
    if (flowId < 1 || flowId > 3) return false;

    if (isRunning()) {
        ble_->emergencyStopPump();
    }

    buildScaledFlow(flowId);
    state_.activeFlowId = flowId;
    state_.isCalibrationMode = false;
    state_.currentStepIndex = -1;
    state_.accumulatedPumpSec = 0.0f;
    state_.stepRemainingSec = 0.0f;
    state_.phase = EnginePhase::CONNECTING;
    state_.statusMessage = "Connecting BLE to Volcano Hybrid...";
    state_.lastActivityMs = millis();

    Serial.printf("[Engine] Starting %s (planned pump %.1fs)\n",
                  state_.activeRecipeName.c_str(), state_.plannedPumpSec);

    if (!ble_->ensureConnected(10000)) {
        finishRun(EnginePhase::ERROR, "BLE connection failed: " + ble_->status().lastError);
        return false;
    }

    advanceToNextStep();
    return true;
}

bool VolcanoRecipeEngine::startFirstBagCalibration(int tempC) {
    if (ble_ == nullptr) return false;
    int clamped = constrain(tempC, VolcanoBleUuid::MIN_TEMP_C, VolcanoBleUuid::MAX_TEMP_C);

    if (isRunning()) {
        ble_->emergencyStopPump();
    }

    stepCount_ = 2;
    steps_[0] = { BlockType::TEMPERATURE, static_cast<float>(clamped) };
    steps_[1] = { BlockType::PUMP, static_cast<float>(maxSafetyPumpMs_ / 1000UL) };

    state_.activeFlowId = 99;
    state_.isCalibrationMode = true;
    state_.activeRecipeName = "Bag Calibration (" + String(clamped) + "C)";
    state_.totalSteps = stepCount_;
    state_.plannedPumpSec = 0.0f;
    state_.currentStepIndex = -1;
    state_.accumulatedPumpSec = 0.0f;
    state_.stepRemainingSec = 0.0f;
    state_.phase = EnginePhase::CONNECTING;
    state_.statusMessage = "Connecting BLE for bag calibration...";
    state_.lastActivityMs = millis();

    if (!ble_->ensureConnected(10000)) {
        finishRun(EnginePhase::ERROR, "BLE connection failed: " + ble_->status().lastError);
        return false;
    }

    advanceToNextStep();
    return true;
}

void VolcanoRecipeEngine::stopBagFull() {
    const bool wasCalibrating = state_.isCalibrationMode && isRunning();
    const float measured = roundToTenth(state_.accumulatedPumpSec);

    if (ble_ != nullptr && ble_->isConnected()) {
        ble_->emergencyStopPump();
    }

    if (wasCalibrating && measured >= 1.0f) {
        saveBagConfig(measured, bag_.capacityFactorPercent, bag_.turnOffHeaterAfterFinish, true);
        finishRun(EnginePhase::STOPPED,
                  "Bag calibrated! Saved " + String(measured, 1) + "s benchmark.");
    } else {
        finishRun(EnginePhase::STOPPED,
                  "Stopped pump (pumped " + String(measured, 1) + "s).");
    }
}

void VolcanoRecipeEngine::advanceToNextStep() {
    state_.currentStepIndex++;
    stepCommandSent_ = false;
    stepLastTickMs_ = millis();
    state_.lastActivityMs = stepLastTickMs_;

    if (state_.currentStepIndex >= stepCount_) {
        // Sequence complete!
        if (ble_ != nullptr && ble_->isConnected()) {
            ble_->emergencyStopPump();
            if (bag_.turnOffHeaterAfterFinish) {
                ble_->setHeater(false);
            }
        }
        float total = roundToTenth(state_.accumulatedPumpSec);
        finishRun(EnginePhase::COMPLETED,
                  state_.activeRecipeName + " complete! Pumped " + String(total, 1) + "s.");
        return;
    }

    const RecipeStep& step = steps_[state_.currentStepIndex];
    if (step.type == BlockType::TEMPERATURE) {
        state_.phase = EnginePhase::HEATING;
        state_.targetTempC = static_cast<int>(step.value);
        state_.stepRemainingSec = 0.0f;
        state_.statusMessage = "Heating to " + String(state_.targetTempC) + "C...";
    } else if (step.type == BlockType::WAIT) {
        state_.phase = EnginePhase::WAITING;
        state_.stepRemainingSec = step.value;
        state_.statusMessage = "Waiting " + String(step.value, 1) + "s...";
    } else {
        state_.phase = EnginePhase::PUMPING;
        state_.stepRemainingSec = state_.isCalibrationMode ? 0.0f : step.value;
        pumpContinuousStartMs_ = millis();
        state_.statusMessage = state_.isCalibrationMode
            ? "Calibrating pump - press STOP when bag is full!"
            : ("Pumping " + String(step.value, 1) + "s...");
    }
}

void VolcanoRecipeEngine::finishRun(EnginePhase finalPhase, const String& msg) {
    int finishedFlow = state_.activeFlowId;
    bool completed = (finalPhase == EnginePhase::COMPLETED);

    state_.phase = finalPhase;
    state_.statusMessage = msg;
    state_.stepRemainingSec = 0.0f;
    state_.activeFlowId = 0;
    state_.isCalibrationMode = false;
    state_.lastActivityMs = millis();

    Serial.printf("[Engine] Run ended (%s): %s\n", phaseToString(finalPhase), msg.c_str());
    if (onRunEnded_ && finishedFlow >= 1 && finishedFlow <= 3) {
        onRunEnded_(finishedFlow, completed);
    }
}

void VolcanoRecipeEngine::tick() {
    if (!isRunning() || ble_ == nullptr) return;

    if (!ble_->isConnected()) {
        finishRun(EnginePhase::ERROR, "Lost BLE connection mid-flow!");
        return;
    }

    const uint32_t now = millis();
    const float dtSec = static_cast<float>(now - stepLastTickMs_) / 1000.0f;
    stepLastTickMs_ = now;
    state_.lastActivityMs = now;

    const RecipeStep& step = steps_[state_.currentStepIndex];

    if (step.type == BlockType::TEMPERATURE) {
        if (!stepCommandSent_) {
            ble_->emergencyStopPump();
            ble_->setHeater(true);
            ble_->setTargetTemperature(static_cast<int>(step.value));
            stepCommandSent_ = true;
        }
        if (ble_->status().currentTempC >= (step.value - 1.0f)) {
            Serial.printf("[Engine] Reached target %.0fC (current %.1fC)\n",
                          step.value, ble_->status().currentTempC);
            advanceToNextStep();
        }
    } else if (step.type == BlockType::WAIT) {
        if (!stepCommandSent_) {
            ble_->emergencyStopPump();
            stepCommandSent_ = true;
        }
        state_.stepRemainingSec = fmaxf(0.0f, state_.stepRemainingSec - dtSec);
        state_.statusMessage = "Waiting: " + String(state_.stepRemainingSec, 1) + "s left";
        if (state_.stepRemainingSec <= 0.0f) {
            advanceToNextStep();
        }
    } else if (step.type == BlockType::PUMP) {
        if (!stepCommandSent_) {
            if (!ble_->setPump(true)) {
                finishRun(EnginePhase::ERROR, "Failed to turn pump ON over BLE");
                return;
            }
            pumpContinuousStartMs_ = now;
            stepCommandSent_ = true;
        }

        state_.accumulatedPumpSec += dtSec;

        // Hard safety cut-off so pump can never run endlessly
        if (now - pumpContinuousStartMs_ >= maxSafetyPumpMs_) {
            ble_->emergencyStopPump();
            finishRun(EnginePhase::STOPPED, "Safety timeout reached - pump stopped automatically.");
            return;
        }

        if (state_.isCalibrationMode) {
            state_.statusMessage = "Calibrating: " + String(state_.accumulatedPumpSec, 1) + "s (tap STOP when full)";
        } else {
            state_.stepRemainingSec = fmaxf(0.0f, state_.stepRemainingSec - dtSec);
            state_.statusMessage = "Pumping: " + String(state_.stepRemainingSec, 1) + "s left";
            if (state_.stepRemainingSec <= 0.0f) {
                ble_->emergencyStopPump();
                advanceToNextStep();
            }
        }
    }
}
