#pragma once

#include <Arduino.h>
#include <WebServer.h>
#include <functional>
#include "volcano_ble.h"
#include "recipe_engine.h"

class VolcanoWebUi {
public:
    void begin(VolcanoBleClient* ble, VolcanoRecipeEngine* engine,
               std::function<void(int flowId, bool on)> syncVoiceSwitchCb);
    void handleClient();

private:
    void handleRoot();
    void handleApiStatus();
    void handleApiFlow();
    void handleApiStop();
    void handleApiBag();
    void handleApiCalibrateStart();
    void handleApiBleToggle();

    WebServer server_{80};
    VolcanoBleClient* ble_ = nullptr;
    VolcanoRecipeEngine* engine_ = nullptr;
    std::function<void(int, bool)> syncVoiceSwitchCb_;
};
