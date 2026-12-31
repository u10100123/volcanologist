package com.volcanologist.app.ble

import kotlinx.coroutines.flow.StateFlow

enum class ConnectionStatus {
    DISCONNECTED,
    SCANNING,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
}

data class ScannedVolcanoDevice(
    val name: String,
    val address: String,
    val rssi: Int,
)

data class VolcanoDeviceState(
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val deviceName: String? = null,
    val deviceAddress: String? = null,
    val currentTempC: Double = 25.0,
    val targetTempC: Int = 180,
    val heaterOn: Boolean = false,
    val pumpOn: Boolean = false,
    val atTemperature: Boolean = false,
    val firmwareVersion: String? = null,
    val serialNumber: String? = null,
    val isMockMode: Boolean = false,
    val lastError: String? = null,
) {
    val isConnected: Boolean
        get() = connectionStatus == ConnectionStatus.CONNECTED
}

interface VolcanoClient {
    val state: StateFlow<VolcanoDeviceState>
    val scannedDevices: StateFlow<List<ScannedVolcanoDevice>>

    fun startScan()
    fun stopScan()
    fun connect(address: String, deviceName: String? = null)
    fun disconnect()

    suspend fun setTargetTemperature(tempC: Int): Boolean
    suspend fun setHeater(on: Boolean): Boolean
    suspend fun setPump(on: Boolean): Boolean

    /**
     * Zero-latency priority pump shutdown used by the "STOP (BAG FULL)" button.
     */
    suspend fun emergencyStopPump(): Boolean

    suspend fun refreshStatus()
    fun release()
}
