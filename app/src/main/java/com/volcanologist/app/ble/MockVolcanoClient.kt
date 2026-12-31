package com.volcanologist.app.ble

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Built-in Mock BLE simulator for testing without physical Volcano Hybrid hardware.
 * Simulates realistic heating ramp (~12°C/s in accelerated test feel), cooling, pump state,
 * BLE scan discovery, and optional disconnect/reconnect testing.
 */
class MockVolcanoClient(
    private val heatRateCPerSec: Double = 12.0,
    private val coolRateCPerSec: Double = 1.5,
    private val ambientTempC: Double = 26.0,
) : VolcanoClient {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var simulationJob: Job? = null

    private val _state = MutableStateFlow(
        VolcanoDeviceState(
            connectionStatus = ConnectionStatus.DISCONNECTED,
            currentTempC = ambientTempC,
            targetTempC = 180,
            isMockMode = true,
        )
    )
    override val state: StateFlow<VolcanoDeviceState> = _state.asStateFlow()

    private val _scannedDevices = MutableStateFlow<List<ScannedVolcanoDevice>>(emptyList())
    override val scannedDevices: StateFlow<List<ScannedVolcanoDevice>> = _scannedDevices.asStateFlow()

    override fun startScan() {
        _state.update {
            if (it.connectionStatus == ConnectionStatus.DISCONNECTED) {
                it.copy(connectionStatus = ConnectionStatus.SCANNING, lastError = null)
            } else {
                it
            }
        }
        _scannedDevices.value = listOf(
            ScannedVolcanoDevice(
                name = "S&B VOLCANO HYBRID (Simulator)",
                address = MOCK_ADDRESS,
                rssi = -42,
            )
        )
    }

    override fun stopScan() {
        _state.update {
            if (it.connectionStatus == ConnectionStatus.SCANNING) {
                it.copy(connectionStatus = ConnectionStatus.DISCONNECTED)
            } else {
                it
            }
        }
    }

    override fun connect(address: String, deviceName: String?) {
        stopScan()
        _state.update {
            it.copy(
                connectionStatus = ConnectionStatus.CONNECTED,
                deviceName = deviceName ?: "S&B VOLCANO HYBRID (Simulator)",
                deviceAddress = address.ifBlank { MOCK_ADDRESS },
                firmwareVersion = "V01.03-MOCK",
                serialNumber = "VH-MOCK-001",
                lastError = null,
            )
        }
        startSimulationLoop()
    }

    override fun disconnect() {
        simulationJob?.cancel()
        simulationJob = null
        _state.update {
            it.copy(
                connectionStatus = ConnectionStatus.DISCONNECTED,
                pumpOn = false,
            )
        }
    }

    fun simulateUnexpectedDisconnect() {
        _state.update {
            it.copy(
                connectionStatus = ConnectionStatus.RECONNECTING,
                lastError = "Simulated BLE disconnect — attempting auto-reconnect…",
            )
        }
        scope.launch {
            delay(3_000L)
            if (_state.value.connectionStatus == ConnectionStatus.RECONNECTING) {
                _state.update {
                    it.copy(
                        connectionStatus = ConnectionStatus.CONNECTED,
                        lastError = null,
                    )
                }
            }
        }
    }

    override suspend fun setTargetTemperature(tempC: Int): Boolean {
        if (!_state.value.isConnected) return false
        val clamped = tempC.coerceIn(VolcanoBleConstants.MIN_TEMP_C, VolcanoBleConstants.MAX_TEMP_C)
        _state.update {
            it.copy(
                targetTempC = clamped,
                atTemperature = it.heaterOn && it.currentTempC >= clamped - 1.0,
            )
        }
        return true
    }

    override suspend fun setHeater(on: Boolean): Boolean {
        if (!_state.value.isConnected) return false
        _state.update {
            it.copy(
                heaterOn = on,
                atTemperature = on && it.currentTempC >= it.targetTempC - 1.0,
            )
        }
        return true
    }

    override suspend fun setPump(on: Boolean): Boolean {
        if (!_state.value.isConnected) return false
        _state.update { it.copy(pumpOn = on) }
        return true
    }

    override suspend fun emergencyStopPump(): Boolean {
        _state.update { it.copy(pumpOn = false) }
        return true
    }

    override suspend fun refreshStatus() {
        // State is already live in memory.
    }

    override fun release() {
        simulationJob?.cancel()
        scope.cancel()
    }

    private fun startSimulationLoop() {
        simulationJob?.cancel()
        simulationJob = scope.launch {
            val tickMs = 200L
            val dt = tickMs / 1000.0
            while (isActive) {
                delay(tickMs)
                _state.update { s ->
                    if (!s.isConnected) return@update s
                    val target = if (s.heaterOn) s.targetTempC.toDouble() else ambientTempC
                    val diff = target - s.currentTempC
                    val nextTemp = when {
                        abs(diff) < 0.2 -> target
                        diff > 0 -> minOf(target, s.currentTempC + heatRateCPerSec * dt)
                        else -> maxOf(target, s.currentTempC - coolRateCPerSec * dt)
                    }
                    val rounded = (nextTemp * 10.0).roundToInt() / 10.0
                    s.copy(
                        currentTempC = rounded,
                        atTemperature = s.heaterOn && rounded >= s.targetTempC - 1.0,
                    )
                }
            }
        }
    }

    companion object {
        const val MOCK_ADDRESS = "00:11:22:33:44:55"
    }
}
