#include "web_ui.h"
#include <ArduinoJson.h>

static const char INDEX_HTML[] PROGMEM = R"rawliteral(
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Volcano Hybrid Voice Bridge</title>
<style>
  :root { --orange:#FF6600; --dark:#1A1A1A; --muted:#666668; --bg:#F5F5F7; --border:#E2E2E6; --red:#D92D20; }
  * { box-sizing:border-box; font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,sans-serif; }
  body { margin:0; background:#FFF; color:var(--dark); padding:16px; max-width:520px; margin-inline:auto; }
  h1 { font-size:20px; margin:0 0 12px; display:flex; align-items:center; gap:8px; }
  .dot { width:10px; height:10px; border-radius:50%; background:var(--orange); display:inline-block; }
  .card { background:var(--bg); border:1px solid var(--border); border-radius:14px; padding:14px; margin-bottom:14px; }
  .row { display:flex; justify-content:space-between; align-items:center; gap:8px; }
  .temp { font-size:40px; font-weight:800; color:var(--orange); font-variant-numeric:tabular-nums; }
  .pill { font-size:12px; font-weight:700; padding:4px 10px; border-radius:99px; background:#FFF; border:1px solid var(--border); }
  .pill.ok { color:#12B76A; border-color:#12B76A; background:#ECFDF3; }
  button { border:0; border-radius:10px; padding:12px 14px; font-weight:700; font-size:15px; cursor:pointer; }
  .btn-orange { background:var(--orange); color:#FFF; flex:1; }
  .btn-outline { background:#FFF; color:var(--dark); border:1px solid var(--border); }
  .btn-stop { background:var(--red); color:#FFF; width:100%; font-size:18px; padding:18px; margin-bottom:14px; }
  .grid3 { display:grid; grid-template-columns:repeat(3,1fr); gap:8px; }
  input[type=number] { width:90px; padding:8px; border-radius:8px; border:1px solid var(--border); font-size:15px; }
  .muted { color:var(--muted); font-size:13px; }
  .status { background:#FFF; border:1px solid #FFC7A3; border-radius:10px; padding:10px; margin-top:10px; font-size:13px; }
</style>
</head>
<body>
  <h1><span class="dot"></span>VOLCANO HYBRID · S3 VOICE BRIDGE</h1>

  <button class="btn-stop" onclick="post('/api/stop')">STOP PUMP / FULL BAG</button>

  <div class="card">
    <div class="row">
      <div>
        <div class="muted">Current Temp</div>
        <div class="temp" id="temp">--.-°C</div>
      </div>
      <div style="text-align:right">
        <div id="blePill" class="pill">BLE: Disconnected</div>
        <div class="muted" style="margin-top:6px">Target: <b id="target">--°C</b></div>
        <div class="muted">Heater: <b id="heater">OFF</b> · Pump: <b id="pump">OFF</b></div>
      </div>
    </div>
    <div class="status">
      <b id="phase">IDLE</b> — <span id="msg">Ready</span><br>
      <span class="muted">Pumped: <b id="pumped">0.0s</b> / Planned: <b id="planned">0.0s</b></span>
    </div>
    <div class="row" style="margin-top:10px">
      <button class="btn-outline" style="flex:1" onclick="post('/api/ble?action=connect')">Connect BLE</button>
      <button class="btn-outline" style="flex:1" onclick="post('/api/ble?action=disconnect')">Release BLE (For Phone)</button>
    </div>
  </div>

  <div class="card">
    <div style="font-weight:700;margin-bottom:8px">Official Flows (Voice: "OK Google, Volcano Flow 1/2/3")</div>
    <div class="grid3">
      <button class="btn-orange" onclick="post('/api/flow?id=1')">Flow 1<br><small>170→190°C</small></button>
      <button class="btn-orange" onclick="post('/api/flow?id=2')">Flow 2<br><small>180→200°C</small></button>
      <button class="btn-orange" onclick="post('/api/flow?id=3')">Flow 3<br><small>190→220°C</small></button>
    </div>
  </div>

  <div class="card">
    <div style="font-weight:700;margin-bottom:8px">Bag Capacity Calibration</div>
    <div class="muted" style="margin-bottom:10px">
      Tap <b>Start First-Bag Calibration</b>, then press the red <b>STOP PUMP</b> button when your bag is full.
      All 3 Flows automatically scale proportionally to this bag time.
    </div>
    <div class="row" style="margin-bottom:10px">
      <input type="number" id="calTemp" value="185" min="40" max="230"> °C
      <button class="btn-orange" onclick="post('/api/calibrate/start?temp='+document.getElementById('calTemp').value)">Start First-Bag Calibration</button>
    </div>
    <hr style="border:0;border-top:1px solid var(--border);margin:12px 0">
    <div class="row" style="margin-bottom:8px">
      <label class="muted">Bag Pump Benchmark (s):</label>
      <input type="number" id="bagSec" step="0.5" min="5" max="120" value="35.0">
    </div>
    <div class="row" style="margin-bottom:8px">
      <label class="muted">Capacity Factor (85–105%):</label>
      <input type="number" id="bagFactor" step="1" min="85" max="105" value="100">
    </div>
    <div class="row" style="margin-bottom:10px">
      <label class="muted"><input type="checkbox" id="heatOff"> Turn off heater after bag finishes</label>
    </div>
    <button class="btn-outline" style="width:100%" onclick="saveBag()">Save Bag Settings</button>
  </div>

<script>
let initialized = false;
async function post(url) {
  await fetch(url, { method: 'POST' });
  refresh();
}
async function saveBag() {
  const sec = document.getElementById('bagSec').value;
  const fac = document.getElementById('bagFactor').value;
  const ho  = document.getElementById('heatOff').checked ? '1' : '0';
  await post(`/api/bag?sec=${sec}&factor=${fac}&heatOff=${ho}`);
  alert('Saved bag settings to ESP32-S3!');
}
async function refresh() {
  try {
    const r = await fetch('/api/status');
    const d = await r.json();
    document.getElementById('temp').textContent = d.ble.connected ? d.ble.currentTempC.toFixed(1) + '°C' : '--.-°C';
    document.getElementById('target').textContent = d.ble.targetTempC + '°C';
    document.getElementById('heater').textContent = d.ble.heaterOn ? 'ON' : 'OFF';
    document.getElementById('pump').textContent = d.ble.pumpOn ? 'ON' : 'OFF';
    const pill = document.getElementById('blePill');
    pill.textContent = d.ble.connected ? 'BLE: Connected' : 'BLE: Standby';
    pill.className = 'pill' + (d.ble.connected ? ' ok' : '');
    document.getElementById('phase').textContent = d.engine.phase;
    document.getElementById('msg').textContent = d.engine.message;
    document.getElementById('pumped').textContent = d.engine.accumulatedPumpSec.toFixed(1) + 's';
    document.getElementById('planned').textContent = d.engine.plannedPumpSec.toFixed(1) + 's';
    if (!initialized) {
      document.getElementById('bagSec').value = d.bag.calibratedPumpSec.toFixed(1);
      document.getElementById('bagFactor').value = d.bag.capacityFactorPercent;
      document.getElementById('heatOff').checked = d.bag.turnOffHeaterAfterFinish;
      initialized = true;
    }
  } catch (e) {}
}
setInterval(refresh, 1000);
refresh();
</script>
</body>
</html>
)rawliteral";

void VolcanoWebUi::begin(VolcanoBleClient* ble, VolcanoRecipeEngine* engine,
                         std::function<void(int flowId, bool on)> syncVoiceSwitchCb) {
    ble_ = ble;
    engine_ = engine;
    syncVoiceSwitchCb_ = std::move(syncVoiceSwitchCb);

    server_.on("/", HTTP_GET, [this]() { handleRoot(); });
    server_.on("/api/status", HTTP_GET, [this]() { handleApiStatus(); });
    server_.on("/api/flow", HTTP_POST, [this]() { handleApiFlow(); });
    server_.on("/api/stop", HTTP_POST, [this]() { handleApiStop(); });
    server_.on("/api/bag", HTTP_POST, [this]() { handleApiBag(); });
    server_.on("/api/calibrate/start", HTTP_POST, [this]() { handleApiCalibrateStart(); });
    server_.on("/api/ble", HTTP_POST, [this]() { handleApiBleToggle(); });
    server_.begin();
    Serial.println("[WebUI] HTTP server started on port 80.");
}

void VolcanoWebUi::handleClient() {
    server_.handleClient();
}

void VolcanoWebUi::handleRoot() {
    server_.send_P(200, "text/html", INDEX_HTML);
}

void VolcanoWebUi::handleApiStatus() {
    JsonDocument doc;

    JsonObject bleObj = doc["ble"].to<JsonObject>();
    const auto& bs = ble_->status();
    bleObj["connected"] = ble_->isConnected();
    bleObj["currentTempC"] = bs.currentTempC;
    bleObj["targetTempC"] = bs.targetTempC;
    bleObj["heaterOn"] = bs.heaterOn;
    bleObj["pumpOn"] = bs.pumpOn;
    bleObj["deviceName"] = bs.deviceName;
    bleObj["deviceAddress"] = bs.deviceAddress;
    bleObj["lastError"] = bs.lastError;

    JsonObject engObj = doc["engine"].to<JsonObject>();
    const auto& es = engine_->state();
    engObj["phase"] = VolcanoRecipeEngine::phaseToString(es.phase);
    engObj["activeFlowId"] = es.activeFlowId;
    engObj["recipeName"] = es.activeRecipeName;
    engObj["stepIndex"] = es.currentStepIndex;
    engObj["totalSteps"] = es.totalSteps;
    engObj["stepRemainingSec"] = es.stepRemainingSec;
    engObj["accumulatedPumpSec"] = es.accumulatedPumpSec;
    engObj["plannedPumpSec"] = es.plannedPumpSec;
    engObj["message"] = es.statusMessage;

    JsonObject bagObj = doc["bag"].to<JsonObject>();
    const auto& bg = engine_->bagConfig();
    bagObj["calibratedPumpSec"] = bg.calibratedPumpSec;
    bagObj["capacityFactorPercent"] = bg.capacityFactorPercent;
    bagObj["effectivePumpSec"] = engine_->effectiveBagPumpSec();
    bagObj["turnOffHeaterAfterFinish"] = bg.turnOffHeaterAfterFinish;
    bagObj["isCalibrated"] = bg.isCalibrated;

    String out;
    serializeJson(doc, out);
    server_.send(200, "application/json", out);
}

void VolcanoWebUi::handleApiFlow() {
    int id = server_.hasArg("id") ? server_.arg("id").toInt() : 0;
    if (id < 1 || id > 3) {
        server_.send(400, "application/json", "{\"error\":\"id must be 1, 2, or 3\"}");
        return;
    }
    bool ok = engine_->startFlow(id);
    if (ok && syncVoiceSwitchCb_) {
        syncVoiceSwitchCb_(id, true);
    }
    server_.send(ok ? 200 : 500, "application/json", ok ? "{\"ok\":true}" : "{\"ok\":false}");
}

void VolcanoWebUi::handleApiStop() {
    engine_->stopBagFull();
    if (syncVoiceSwitchCb_) {
        syncVoiceSwitchCb_(1, false);
        syncVoiceSwitchCb_(2, false);
        syncVoiceSwitchCb_(3, false);
    }
    server_.send(200, "application/json", "{\"ok\":true}");
}

void VolcanoWebUi::handleApiBag() {
    float sec = server_.hasArg("sec") ? server_.arg("sec").toFloat() : engine_->bagConfig().calibratedPumpSec;
    int fac = server_.hasArg("factor") ? server_.arg("factor").toInt() : engine_->bagConfig().capacityFactorPercent;
    bool heatOff = server_.hasArg("heatOff") ? (server_.arg("heatOff") == "1" || server_.arg("heatOff") == "true")
                                             : engine_->bagConfig().turnOffHeaterAfterFinish;
    engine_->saveBagConfig(sec, fac, heatOff, true);
    server_.send(200, "application/json", "{\"ok\":true}");
}

void VolcanoWebUi::handleApiCalibrateStart() {
    int temp = server_.hasArg("temp") ? server_.arg("temp").toInt() : 185;
    bool ok = engine_->startFirstBagCalibration(temp);
    server_.send(ok ? 200 : 500, "application/json", ok ? "{\"ok\":true}" : "{\"ok\":false}");
}

void VolcanoWebUi::handleApiBleToggle() {
    String action = server_.hasArg("action") ? server_.arg("action") : "";
    if (action == "disconnect") {
        engine_->stopBagFull();
        ble_->disconnect();
        server_.send(200, "application/json", "{\"connected\":false}");
    } else {
        bool ok = ble_->ensureConnected(10000);
        server_.send(ok ? 200 : 500, "application/json", ok ? "{\"connected\":true}" : "{\"connected\":false}");
    }
}
