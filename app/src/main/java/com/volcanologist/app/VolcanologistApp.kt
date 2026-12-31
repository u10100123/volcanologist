package com.volcanologist.app

import android.app.Application
import android.content.Context
import com.volcanologist.app.ble.AndroidVolcanoBleClient
import com.volcanologist.app.ble.MockVolcanoClient
import com.volcanologist.app.ble.ScannedVolcanoDevice
import com.volcanologist.app.ble.VolcanoClient
import com.volcanologist.app.ble.VolcanoDeviceState
import com.volcanologist.app.data.AppRepository
import com.volcanologist.app.data.DataStoreAppStateStorage
import com.volcanologist.app.engine.ExecutionEvent
import com.volcanologist.app.engine.RecipeExecutionEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class VolcanoRuntime(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val repository = AppRepository(DataStoreAppStateStorage(context.applicationContext))

    private val bleClient = AndroidVolcanoBleClient(context.applicationContext)
    private val mockClient = MockVolcanoClient()

    private val activeClientFlow = MutableStateFlow<VolcanoClient>(bleClient)

    val activeClient: VolcanoClient
        get() = activeClientFlow.value

    val deviceState: StateFlow<VolcanoDeviceState> = activeClientFlow
        .flatMapLatest { it.state }
        .stateIn(appScope, SharingStarted.Eagerly, VolcanoDeviceState())

    val scannedDevices: StateFlow<List<ScannedVolcanoDevice>> = activeClientFlow
        .flatMapLatest { it.scannedDevices }
        .stateIn(appScope, SharingStarted.Eagerly, emptyList())

    val executionEngine = RecipeExecutionEngine(
        scope = appScope,
        clientProvider = { activeClient },
    )

    init {
        // Persist first-bag calibration at the Application/Runtime level so it is never lost
        // even when "STOP (BAG FULL)" is tapped from the foreground notification while Activity is backgrounded.
        appScope.launch {
            executionEngine.events.collect { event ->
                if (event is ExecutionEvent.CalibrationRecorded) {
                    val latest = repository.appState.first()
                    repository.updateBagCalibration(
                        current = latest,
                        bagId = event.bagId,
                        calibratedPumpSec = event.measuredPumpSec,
                    )
                }
            }
        }
    }

    fun setMockMode(enabled: Boolean) {
        val target: VolcanoClient = if (enabled) mockClient else bleClient
        if (activeClientFlow.value !== target) {
            executionEngine.resetToIdle()
            activeClientFlow.value.stopScan()
            activeClientFlow.value.disconnect()
            activeClientFlow.value = target
        }
    }

    fun getMockClientOrNull(): MockVolcanoClient? =
        activeClientFlow.value as? MockVolcanoClient
}

class VolcanologistApp : Application() {
    lateinit var runtime: VolcanoRuntime
        private set

    override fun onCreate() {
        super.onCreate()
        Locale.setDefault(Locale.ENGLISH)
        runtime = VolcanoRuntime(this)
    }
}
