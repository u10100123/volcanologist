package com.volcanologist.app.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/**
 * Native Android BluetoothGatt client for Storz & Bickel Volcano Hybrid.
 *
 * Uses a serialized GATT operation mutex to comply with Android's single-in-flight GATT rule,
 * subscribes to PRJ1V / CURRENT_TEMP / SET_TEMP notifications, polls current temperature every 2s
 * as a dropped-notification safety net, auto-reconnects on unexpected drop, and supports
 * priority pump shutdown via [emergencyStopPump].
 */
@SuppressLint("MissingPermission")
class AndroidVolcanoBleClient(
    private val context: Context,
) : VolcanoClient {

    private val tag = "VolcanoBleClient"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gattOpMutex = Mutex()

    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val _state = MutableStateFlow(VolcanoDeviceState(isMockMode = false))
    override val state: StateFlow<VolcanoDeviceState> = _state.asStateFlow()

    private val _scannedDevices = MutableStateFlow<List<ScannedVolcanoDevice>>(emptyList())
    override val scannedDevices: StateFlow<List<ScannedVolcanoDevice>> = _scannedDevices.asStateFlow()

    private var bluetoothGatt: BluetoothGatt? = null
    private var pollJob: Job? = null
    private var reconnectJob: Job? = null
    private var userRequestedDisconnect = false

    @Volatile
    private var pendingOperation: CompletableDeferred<Boolean>? = null

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val name = result.scanRecord?.deviceName ?: device.name ?: return
            if (!isVolcanoDevice(name, result)) return

            val entry = ScannedVolcanoDevice(
                name = name.trim(),
                address = device.address,
                rssi = result.rssi,
            )
            _scannedDevices.update { list ->
                val filtered = list.filterNot { it.address == entry.address }
                (filtered + entry).sortedByDescending { it.rssi }
            }
        }

        override fun onScanFailed(errorCode: Int) {
            Log.e(tag, "BLE scan failed with code $errorCode")
            _state.update {
                it.copy(
                    connectionStatus = ConnectionStatus.DISCONNECTED,
                    lastError = "Bluetooth scan failed (code $errorCode). Check Bluetooth and Location services.",
                )
            }
        }
    }

    private fun isVolcanoDevice(name: String, result: ScanResult): Boolean {
        val upper = name.uppercase()
        if (upper.contains("VOLCANO") || upper.contains("S&B")) return true
        val serviceUuids = result.scanRecord?.serviceUuids.orEmpty()
        return serviceUuids.any {
            it.uuid == VolcanoBleConstants.SERVICE_CONTROL_UUID ||
                it.uuid == VolcanoBleConstants.SERVICE_STATUS_UUID
        }
    }

    override fun startScan() {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            _state.update { it.copy(lastError = "Please turn on Bluetooth first") }
            return
        }
        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            _state.update { it.copy(lastError = "BLE scanner unavailable on this device") }
            return
        }

        _scannedDevices.value = emptyList()
        _state.update {
            if (!it.isConnected) {
                it.copy(connectionStatus = ConnectionStatus.SCANNING, lastError = null)
            } else {
                it.copy(lastError = null)
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        runCatching {
            scanner.startScan(null, settings, scanCallback)
        }.onFailure { e ->
            Log.e(tag, "Failed to start BLE scan", e)
            _state.update {
                it.copy(
                    connectionStatus = ConnectionStatus.DISCONNECTED,
                    lastError = "Failed to start Bluetooth scan: ${e.message}",
                )
            }
        }
    }

    override fun stopScan() {
        val scanner = bluetoothAdapter?.bluetoothLeScanner ?: return
        runCatching { scanner.stopScan(scanCallback) }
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
        reconnectJob?.cancel()
        userRequestedDisconnect = false

        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            _state.update { it.copy(lastError = "Please turn on Bluetooth first") }
            return
        }

        val device = runCatching { adapter.getRemoteDevice(address) }.getOrNull()
        if (device == null) {
            _state.update { it.copy(lastError = "Invalid Bluetooth device address: $address") }
            return
        }

        closeGattInternal()
        _state.update {
            it.copy(
                connectionStatus = ConnectionStatus.CONNECTING,
                deviceAddress = address,
                deviceName = deviceName ?: device.name ?: "S&B VOLCANO HYBRID",
                lastError = null,
            )
        }

        bluetoothGatt = device.connectGatt(
            context,
            false,
            gattCallback,
            BluetoothDevice.TRANSPORT_LE,
        )
    }

    override fun disconnect() {
        userRequestedDisconnect = true
        reconnectJob?.cancel()
        pollJob?.cancel()
        closeGattInternal()
        _state.update {
            it.copy(
                connectionStatus = ConnectionStatus.DISCONNECTED,
                pumpOn = false,
                heaterOn = false,
                lastError = null,
            )
        }
    }

    private fun closeGattInternal() {
        pendingOperation?.complete(false)
        pendingOperation = null
        runCatching {
            bluetoothGatt?.disconnect()
            bluetoothGatt?.close()
        }
        bluetoothGatt = null
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            Log.d(tag, "onConnectionStateChange status=$status newState=$newState")
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    scope.launch {
                        delay(300L)
                        gatt.discoverServices()
                    }
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    pollJob?.cancel()
                    pendingOperation?.complete(false)
                    pendingOperation = null
                    runCatching { gatt.close() }
                    if (bluetoothGatt === gatt) {
                        bluetoothGatt = null
                    }

                    if (userRequestedDisconnect) {
                        _state.update {
                            it.copy(
                                connectionStatus = ConnectionStatus.DISCONNECTED,
                                pumpOn = false,
                            )
                        }
                    } else {
                        _state.update {
                            it.copy(
                                connectionStatus = ConnectionStatus.RECONNECTING,
                                lastError = "Lost BLE connection to Volcano Hybrid — attempting auto-reconnect…",
                            )
                        }
                        scheduleAutoReconnect()
                    }
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                Log.e(tag, "Service discovery failed: $status")
                _state.update { it.copy(lastError = "GATT service discovery failed (code $status)") }
                return
            }

            _state.update {
                it.copy(
                    connectionStatus = ConnectionStatus.CONNECTED,
                    lastError = null,
                )
            }

            scope.launch {
                initializeSubscriptionsAndRead(gatt)
                startPollingLoop()
            }
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int,
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                handleCharacteristicBytes(characteristic.uuid, value)
            }
            pendingOperation?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        @Deprecated("Deprecated in Android 13")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    handleCharacteristicBytes(characteristic.uuid, characteristic.value ?: ByteArray(0))
                }
                pendingOperation?.complete(status == BluetoothGatt.GATT_SUCCESS)
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            handleCharacteristicBytes(characteristic.uuid, value)
        }

        @Deprecated("Deprecated in Android 13")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                handleCharacteristicBytes(characteristic.uuid, characteristic.value ?: ByteArray(0))
            }
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            pendingOperation?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            pendingOperation?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }
    }

    private fun handleCharacteristicBytes(uuid: UUID, bytes: ByteArray) {
        when (uuid) {
            VolcanoBleConstants.CHAR_CURRENT_TEMP_UUID -> {
                VolcanoBleConstants.decodeTemperature(bytes)?.let { tempC ->
                    _state.update { it.copy(currentTempC = tempC) }
                }
            }

            VolcanoBleConstants.CHAR_TARGET_TEMP_UUID -> {
                VolcanoBleConstants.decodeTemperature(bytes)?.let { targetC ->
                    _state.update { it.copy(targetTempC = targetC.toInt()) }
                }
            }

            VolcanoBleConstants.CHAR_PRJ1V_STATUS_UUID -> {
                val status = VolcanoBleConstants.decodePrj1Status(bytes)
                _state.update {
                    it.copy(
                        heaterOn = status.heaterOn,
                        pumpOn = status.pumpOn,
                        atTemperature = status.atTemperature,
                    )
                }
            }

            VolcanoBleConstants.CHAR_FIRMWARE_VERSION_UUID -> {
                val fw = VolcanoBleConstants.decodeAscii(bytes)
                if (fw.isNotBlank()) {
                    _state.update { it.copy(firmwareVersion = fw) }
                }
            }

            VolcanoBleConstants.CHAR_SERIAL_NUMBER_UUID -> {
                val serial = VolcanoBleConstants.decodeAscii(bytes)
                if (serial.isNotBlank()) {
                    _state.update { it.copy(serialNumber = serial) }
                }
            }
        }
    }

    private suspend fun initializeSubscriptionsAndRead(gatt: BluetoothGatt) {
        readCharacteristic(gatt, VolcanoBleConstants.SERVICE_STATUS_UUID, VolcanoBleConstants.CHAR_PRJ1V_STATUS_UUID)
        enableNotification(gatt, VolcanoBleConstants.SERVICE_STATUS_UUID, VolcanoBleConstants.CHAR_PRJ1V_STATUS_UUID)

        readCharacteristic(gatt, VolcanoBleConstants.SERVICE_CONTROL_UUID, VolcanoBleConstants.CHAR_CURRENT_TEMP_UUID)
        enableNotification(gatt, VolcanoBleConstants.SERVICE_CONTROL_UUID, VolcanoBleConstants.CHAR_CURRENT_TEMP_UUID)

        readCharacteristic(gatt, VolcanoBleConstants.SERVICE_CONTROL_UUID, VolcanoBleConstants.CHAR_TARGET_TEMP_UUID)
        enableNotification(gatt, VolcanoBleConstants.SERVICE_CONTROL_UUID, VolcanoBleConstants.CHAR_TARGET_TEMP_UUID)

        readCharacteristic(gatt, VolcanoBleConstants.SERVICE_STATUS_UUID, VolcanoBleConstants.CHAR_FIRMWARE_VERSION_UUID)
        readCharacteristic(gatt, VolcanoBleConstants.SERVICE_STATUS_UUID, VolcanoBleConstants.CHAR_SERIAL_NUMBER_UUID)
    }

    private fun startPollingLoop() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                delay(2_000L)
                val gatt = bluetoothGatt ?: break
                if (!_state.value.isConnected) break
                readCharacteristic(
                    gatt,
                    VolcanoBleConstants.SERVICE_CONTROL_UUID,
                    VolcanoBleConstants.CHAR_CURRENT_TEMP_UUID,
                )
                readCharacteristic(
                    gatt,
                    VolcanoBleConstants.SERVICE_STATUS_UUID,
                    VolcanoBleConstants.CHAR_PRJ1V_STATUS_UUID,
                )
            }
        }
    }

    private fun scheduleAutoReconnect() {
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val address = _state.value.deviceAddress ?: return@launch
            val name = _state.value.deviceName
            var attempt = 0
            while (isActive && !userRequestedDisconnect && !_state.value.isConnected) {
                attempt++
                delay(if (attempt == 1) 1_500L else 4_000L)
                if (userRequestedDisconnect || _state.value.isConnected) break
                Log.d(tag, "Auto-reconnect attempt #$attempt to $address")
                val adapter = bluetoothAdapter ?: continue
                if (!adapter.isEnabled) continue
                val device = runCatching { adapter.getRemoteDevice(address) }.getOrNull() ?: continue
                closeGattInternal()
                _state.update {
                    it.copy(
                        connectionStatus = ConnectionStatus.RECONNECTING,
                        deviceName = name,
                    )
                }
                bluetoothGatt = device.connectGatt(
                    context,
                    false,
                    gattCallback,
                    BluetoothDevice.TRANSPORT_LE,
                )
                delay(6_000L)
            }
        }
    }

    override suspend fun setTargetTemperature(tempC: Int): Boolean {
        val gatt = bluetoothGatt ?: return false
        val clamped = tempC.coerceIn(VolcanoBleConstants.MIN_TEMP_C, VolcanoBleConstants.MAX_TEMP_C)
        val payload = VolcanoBleConstants.encodeTargetTemperature(clamped)
        val ok = writeCharacteristic(
            gatt,
            VolcanoBleConstants.SERVICE_CONTROL_UUID,
            VolcanoBleConstants.CHAR_TARGET_TEMP_UUID,
            payload,
        )
        if (ok) {
            _state.update { it.copy(targetTempC = clamped) }
        }
        return ok
    }

    override suspend fun setHeater(on: Boolean): Boolean {
        val gatt = bluetoothGatt ?: return false
        val charUuid = if (on) VolcanoBleConstants.CHAR_HEATER_ON_UUID else VolcanoBleConstants.CHAR_HEATER_OFF_UUID
        val ok = writeCharacteristic(
            gatt,
            VolcanoBleConstants.SERVICE_CONTROL_UUID,
            charUuid,
            VolcanoBleConstants.encodeToggleCommand(on),
        )
        if (ok) {
            _state.update { it.copy(heaterOn = on) }
        }
        return ok
    }

    override suspend fun setPump(on: Boolean): Boolean {
        val gatt = bluetoothGatt ?: return false
        val charUuid = if (on) VolcanoBleConstants.CHAR_PUMP_ON_UUID else VolcanoBleConstants.CHAR_PUMP_OFF_UUID
        val maxAttempts = if (on) 2 else 4
        var ok = false
        for (attempt in 1..maxAttempts) {
            ok = writeCharacteristic(
                gatt,
                VolcanoBleConstants.SERVICE_CONTROL_UUID,
                charUuid,
                VolcanoBleConstants.encodeToggleCommand(on),
            )
            if (ok) {
                if (!on) {
                    // Confirm hardware PRJ1V register actually turned pump off
                    delay(80L)
                    readCharacteristic(
                        gatt,
                        VolcanoBleConstants.SERVICE_STATUS_UUID,
                        VolcanoBleConstants.CHAR_PRJ1V_STATUS_UUID,
                    )
                    if (!_state.value.pumpOn) break
                    Log.w(tag, "Pump still reported ON after stop attempt #$attempt, retrying…")
                    ok = false
                } else {
                    break
                }
            }
            if (attempt < maxAttempts) {
                delay(150L)
            }
        }
        if (ok) {
            _state.update { it.copy(pumpOn = on) }
        }
        return ok
    }

    override suspend fun emergencyStopPump(): Boolean {
        val gatt = bluetoothGatt ?: return false
        var anyOk = false
        for (attempt in 1..4) {
            val ok = writeCharacteristic(
                gatt,
                VolcanoBleConstants.SERVICE_CONTROL_UUID,
                VolcanoBleConstants.CHAR_PUMP_OFF_UUID,
                VolcanoBleConstants.encodeToggleCommand(false),
            )
            if (ok) {
                anyOk = true
                delay(80L)
                readCharacteristic(
                    gatt,
                    VolcanoBleConstants.SERVICE_STATUS_UUID,
                    VolcanoBleConstants.CHAR_PRJ1V_STATUS_UUID,
                )
                if (!_state.value.pumpOn) break
            }
            if (attempt < 4) delay(120L)
        }
        if (anyOk) {
            _state.update { it.copy(pumpOn = false) }
        }
        return anyOk
    }

    override suspend fun refreshStatus() {
        val gatt = bluetoothGatt ?: return
        readCharacteristic(gatt, VolcanoBleConstants.SERVICE_STATUS_UUID, VolcanoBleConstants.CHAR_PRJ1V_STATUS_UUID)
        readCharacteristic(gatt, VolcanoBleConstants.SERVICE_CONTROL_UUID, VolcanoBleConstants.CHAR_CURRENT_TEMP_UUID)
        readCharacteristic(gatt, VolcanoBleConstants.SERVICE_CONTROL_UUID, VolcanoBleConstants.CHAR_TARGET_TEMP_UUID)
    }

    override fun release() {
        disconnect()
        scope.cancel()
    }

    private suspend fun readCharacteristic(
        gatt: BluetoothGatt,
        serviceUuid: UUID,
        charUuid: UUID,
    ): Boolean = gattOpMutex.withLock {
        val characteristic = gatt.getService(serviceUuid)?.getCharacteristic(charUuid) ?: return false
        val deferred = CompletableDeferred<Boolean>()
        pendingOperation = deferred
        val initiated = runCatching { gatt.readCharacteristic(characteristic) }.getOrDefault(false)
        if (!initiated) {
            pendingOperation = null
            return false
        }
        withTimeoutOrNull(3_000L) { deferred.await() } ?: false
    }

    private suspend fun writeCharacteristic(
        gatt: BluetoothGatt,
        serviceUuid: UUID,
        charUuid: UUID,
        value: ByteArray,
    ): Boolean = gattOpMutex.withLock {
        val characteristic = gatt.getService(serviceUuid)?.getCharacteristic(charUuid) ?: return false
        val deferred = CompletableDeferred<Boolean>()
        pendingOperation = deferred
        val writeType = if (
            (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
        ) {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        }
        val initiated = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeCharacteristic(
                    characteristic,
                    value,
                    writeType,
                ) == BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                characteristic.value = value
                @Suppress("DEPRECATION")
                characteristic.writeType = writeType
                @Suppress("DEPRECATION")
                gatt.writeCharacteristic(characteristic)
            }
        }.getOrDefault(false)
        if (!initiated) {
            pendingOperation = null
            return false
        }
        withTimeoutOrNull(3_000L) { deferred.await() } ?: false
    }

    private suspend fun enableNotification(
        gatt: BluetoothGatt,
        serviceUuid: UUID,
        charUuid: UUID,
    ): Boolean = gattOpMutex.withLock {
        val characteristic = gatt.getService(serviceUuid)?.getCharacteristic(charUuid) ?: return false
        gatt.setCharacteristicNotification(characteristic, true)
        val descriptor = characteristic.getDescriptor(VolcanoBleConstants.CCCD_UUID) ?: return true
        val deferred = CompletableDeferred<Boolean>()
        pendingOperation = deferred
        val initiated = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) ==
                    BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                gatt.writeDescriptor(descriptor)
            }
        }.getOrDefault(false)
        if (!initiated) {
            pendingOperation = null
            return false
        }
        withTimeoutOrNull(3_000L) { deferred.await() } ?: false
    }
}
