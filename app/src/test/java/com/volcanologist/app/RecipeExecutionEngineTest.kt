package com.volcanologist.app

import com.volcanologist.app.ble.ConnectionStatus
import com.volcanologist.app.ble.ScannedVolcanoDevice
import com.volcanologist.app.ble.VolcanoClient
import com.volcanologist.app.ble.VolcanoDeviceState
import com.volcanologist.app.engine.ExecutionEvent
import com.volcanologist.app.engine.ExecutionPhase
import com.volcanologist.app.engine.RecipeExecutionEngine
import com.volcanologist.app.model.BagProfile
import com.volcanologist.app.model.BlockType
import com.volcanologist.app.model.Recipe
import com.volcanologist.app.model.RecipeBlock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeVolcanoClient(
    initialTempC: Double = 150.0,
) : VolcanoClient {
    private val _state = MutableStateFlow(
        VolcanoDeviceState(
            connectionStatus = ConnectionStatus.CONNECTED,
            deviceName = "Fake Volcano",
            deviceAddress = "AA:BB:CC:DD:EE:FF",
            currentTempC = initialTempC,
            targetTempC = 180,
            isMockMode = true,
        )
    )
    override val state: StateFlow<VolcanoDeviceState> = _state.asStateFlow()
    override val scannedDevices: StateFlow<List<ScannedVolcanoDevice>> = MutableStateFlow(emptyList())

    var emergencyStopCalls = 0
        private set

    fun setCurrentTemp(tempC: Double) {
        _state.update { it.copy(currentTempC = tempC) }
    }

    override fun startScan() {}
    override fun stopScan() {}
    override fun connect(address: String, deviceName: String?) {
        _state.update { it.copy(connectionStatus = ConnectionStatus.CONNECTED) }
    }
    override fun disconnect() {
        _state.update { it.copy(connectionStatus = ConnectionStatus.DISCONNECTED, pumpOn = false) }
    }
    override suspend fun setTargetTemperature(tempC: Int): Boolean {
        _state.update { it.copy(targetTempC = tempC) }
        return true
    }
    override suspend fun setHeater(on: Boolean): Boolean {
        _state.update { it.copy(heaterOn = on) }
        return true
    }
    override suspend fun setPump(on: Boolean): Boolean {
        _state.update { it.copy(pumpOn = on) }
        return true
    }
    override suspend fun emergencyStopPump(): Boolean {
        emergencyStopCalls++
        _state.update { it.copy(pumpOn = false) }
        return true
    }
    override suspend fun refreshStatus() {}
    override fun release() {}
}

@OptIn(ExperimentalCoroutinesApi::class)
class RecipeExecutionEngineTest {

    @Test
    fun `first bag manual stop counts ONLY PUMPING seconds and excludes HEATING and WAITING`() = runTest {
        val fakeClient = FakeVolcanoClient(initialTempC = 150.0)
        val engine = RecipeExecutionEngine(
            scope = backgroundScope,
            clientProvider = { fakeClient },
            tickIntervalMs = 100L,
            clockMs = { testScheduler.currentTime },
        )

        val events = mutableListOf<ExecutionEvent>()
        val collectorJob = backgroundScope.launch {
            engine.events.collect { events += it }
        }

        val testBag = BagProfile(id = "bag_large", name = "大袋")
        val recipe = Recipe(
            id = "calib_test",
            name = "校正測試流程",
            blocks = listOf(
                RecipeBlock(type = BlockType.TEMPERATURE, value = 185),
                RecipeBlock(type = BlockType.WAIT, value = 4),
                RecipeBlock(type = BlockType.PUMP, value = 30),
            ),
        )

        engine.startFirstBagCalibration(recipe, testBag)
        runCurrent()

        // 1. HEATING for 5.0 seconds while temp is still 150°C (< 184°C)
        assertEquals(ExecutionPhase.HEATING, engine.state.value.phase)
        advanceTimeBy(5_000L)
        runCurrent()
        assertEquals(0.0, engine.state.value.accumulatedPumpSec, 0.001)
        assertFalse(fakeClient.state.value.pumpOn)

        // 2. Reach temperature (184.5°C >= 185 - 1.0) -> enters WAITING for 4.0 seconds
        fakeClient.setCurrentTemp(184.5)
        advanceTimeBy(200L)
        runCurrent()
        assertEquals(ExecutionPhase.WAITING, engine.state.value.phase)
        assertEquals(0.0, engine.state.value.accumulatedPumpSec, 0.001)

        // Advance through 4.0s WAITING
        advanceTimeBy(4_000L)
        runCurrent()

        // 3. Now in PUMPING phase! Pump is ON.
        assertEquals(ExecutionPhase.PUMPING, engine.state.value.phase)
        assertTrue(fakeClient.state.value.pumpOn)

        // Let pump run for exactly 12.5 seconds, then user taps "滿袋停止"
        advanceTimeBy(12_500L)
        runCurrent()
        engine.stopBagFull()
        runCurrent()

        assertEquals(ExecutionPhase.STOPPED, engine.state.value.phase)
        assertFalse(fakeClient.state.value.pumpOn)
        assertEquals(1, fakeClient.emergencyStopCalls)

        // Verify ONLY the ~12.5s of PUMPING was recorded (5s HEATING + 4s WAITING excluded!)
        val recorded = events.filterIsInstance<ExecutionEvent.CalibrationRecorded>().single()
        assertEquals("bag_large", recorded.bagId)
        assertEquals(12.5, recorded.measuredPumpSec, 0.2)

        collectorJob.cancel()
    }
}
