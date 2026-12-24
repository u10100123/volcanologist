package com.volcanologist.app.engine

import com.volcanologist.app.ble.ConnectionStatus
import com.volcanologist.app.ble.VolcanoClient
import com.volcanologist.app.model.BagProfile
import com.volcanologist.app.model.BagScalingEngine
import com.volcanologist.app.model.BlockType
import com.volcanologist.app.model.Recipe
import com.volcanologist.app.model.RecipeBlock
import com.volcanologist.app.model.ScaledRecipePlan
import com.volcanologist.app.model.ScaledRecipeStep
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.max

enum class ExecutionPhase {
    IDLE,
    HEATING,
    WAITING,
    PUMPING,
    COMPLETED,
    STOPPED,
    DISCONNECTED_ALERT,
}

enum class RunMode {
    AUTO_SCALED,
    CALIBRATION_FIRST_BAG,
}

data class PendingCalibrationPrompt(
    val bagId: String,
    val bagName: String,
    val measuredPumpSec: Double,
)

data class ExecutionState(
    val phase: ExecutionPhase = ExecutionPhase.IDLE,
    val runMode: RunMode = RunMode.AUTO_SCALED,
    val recipeName: String = "",
    val bagId: String? = null,
    val bagName: String = "",
    val steps: List<ScaledRecipeStep> = emptyList(),
    val currentStepIndex: Int = -1,
    val targetTempC: Int? = null,
    val currentStepRemainingSec: Double = 0.0,
    val currentStepTotalSec: Double = 0.0,
    /** Accumulates strictly while in PUMPING state (excludes HEATING and WAITING). */
    val accumulatedPumpSec: Double = 0.0,
    val totalPlannedPumpSec: Double = 0.0,
    val isScaled: Boolean = false,
    val statusMessage: String = "待命中",
    val pendingCalibrationPrompt: PendingCalibrationPrompt? = null,
) {
    val isRunning: Boolean
        get() = phase == ExecutionPhase.HEATING ||
            phase == ExecutionPhase.WAITING ||
            phase == ExecutionPhase.PUMPING ||
            phase == ExecutionPhase.DISCONNECTED_ALERT

    val progressFraction: Float
        get() = when {
            phase == ExecutionPhase.COMPLETED -> 1f
            runMode == RunMode.CALIBRATION_FIRST_BAG -> 0f
            totalPlannedPumpSec > 0.0 -> (accumulatedPumpSec / totalPlannedPumpSec).toFloat().coerceIn(0f, 1f)
            else -> 0f
        }
}

sealed interface ExecutionEvent {
    data class CalibrationRecorded(
        val bagId: String,
        val bagName: String,
        val measuredPumpSec: Double,
    ) : ExecutionEvent

    data class RecipeCompleted(
        val recipeName: String,
        val totalPumpSec: Double,
    ) : ExecutionEvent

    data class DisconnectedMidRun(val message: String) : ExecutionEvent
}

/**
 * Deterministic Recipe Execution State Machine.
 *
 * Rules:
 * 1. TEMPERATURE block: heater ON, write target temp, wait until currentTemp >= targetTemp - 1.0°C.
 * 2. WAIT block: pump OFF, count down fixed unscaled seconds.
 * 3. PUMP block: pump ON, count down scaled seconds (or free-run in calibration), accumulate ONLY PUMPING seconds.
 * 4. Completion / Emergency Stop: always issue pump OFF for safety.
 * 5. Mid-run BLE disconnect: surface DISCONNECTED_ALERT and wait for reconnect + sync.
 */
class RecipeExecutionEngine(
    private val scope: CoroutineScope,
    private val clientProvider: () -> VolcanoClient,
    private val tickIntervalMs: Long = 100L,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val _state = MutableStateFlow(ExecutionState())
    val state: StateFlow<ExecutionState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<ExecutionEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<ExecutionEvent> = _events.asSharedFlow()

    private var runJob: Job? = null

    fun startAutoRecipe(
        recipe: Recipe,
        bag: BagProfile?,
        applyScaling: Boolean = true,
        turnOffHeaterAfterFinish: Boolean = false,
    ) {
        val plan = BagScalingEngine.buildScaledPlan(recipe, bag, applyScaling = applyScaling)
        launchExecution(
            plan = plan,
            bag = bag,
            mode = RunMode.AUTO_SCALED,
            turnOffHeaterAfterFinish = turnOffHeaterAfterFinish,
        )
    }

    /**
     * Starts First-Bag manual calibration using either a chosen Recipe or a single-temperature blow.
     * In calibration mode, if the recipe reaches its final pump block (or finishes all blocks),
     * the pump keeps running until the user taps "滿袋停止" so they can visually confirm a full bag.
     */
    fun startFirstBagCalibration(
        recipe: Recipe,
        bag: BagProfile,
        turnOffHeaterAfterFinish: Boolean = false,
    ) {
        val plan = BagScalingEngine.buildScaledPlan(recipe, bag, applyScaling = false)
        launchExecution(
            plan = plan,
            bag = bag,
            mode = RunMode.CALIBRATION_FIRST_BAG,
            turnOffHeaterAfterFinish = turnOffHeaterAfterFinish,
        )
    }

    fun startSingleTempCalibration(
        tempC: Int,
        bag: BagProfile,
        turnOffHeaterAfterFinish: Boolean = false,
    ) {
        val singleTempRecipe = Recipe(
            id = "calibration_single_temp",
            name = "單溫直吹校正 (${tempC}°C)",
            blocks = listOf(
                RecipeBlock(type = BlockType.TEMPERATURE, value = tempC),
                RecipeBlock(type = BlockType.PUMP, value = 90),
            ),
        )
        startFirstBagCalibration(singleTempRecipe, bag, turnOffHeaterAfterFinish)
    }

    /**
     * Called when user taps the large "滿袋停止" button.
     * Zero-latency pump shutdown -> finalize accumulated PUMPING seconds ->
     * auto-save if in CALIBRATION_FIRST_BAG mode, or show benchmark update prompt if in AUTO_SCALED mode.
     */
    fun stopBagFull() {
        val snapshot = _state.value
        runJob?.cancel()
        runJob = null

        val measuredSec = BagScalingEngine.roundToTenth(snapshot.accumulatedPumpSec)

        scope.launch {
            clientProvider().emergencyStopPump()
        }

        if (snapshot.runMode == RunMode.CALIBRATION_FIRST_BAG && snapshot.bagId != null && measuredSec >= 0.5) {
            _state.update {
                it.copy(
                    phase = ExecutionPhase.STOPPED,
                    accumulatedPumpSec = measuredSec,
                    statusMessage = "已更新「${snapshot.bagName}」容量基準：${formatSec(measuredSec)} 秒，後續將自動套用",
                    pendingCalibrationPrompt = null,
                )
            }
            _events.tryEmit(
                ExecutionEvent.CalibrationRecorded(
                    bagId = snapshot.bagId,
                    bagName = snapshot.bagName,
                    measuredPumpSec = measuredSec,
                )
            )
        } else if (snapshot.runMode == RunMode.AUTO_SCALED && snapshot.bagId != null && measuredSec >= 0.5) {
            _state.update {
                it.copy(
                    phase = ExecutionPhase.STOPPED,
                    accumulatedPumpSec = measuredSec,
                    statusMessage = "已手動停止（累計打氣 ${formatSec(measuredSec)} 秒）",
                    pendingCalibrationPrompt = PendingCalibrationPrompt(
                        bagId = snapshot.bagId,
                        bagName = snapshot.bagName,
                        measuredPumpSec = measuredSec,
                    ),
                )
            }
        } else {
            _state.update {
                it.copy(
                    phase = ExecutionPhase.STOPPED,
                    statusMessage = "已停止打氣",
                    pendingCalibrationPrompt = null,
                )
            }
        }
    }

    fun dismissCalibrationPrompt() {
        _state.update { it.copy(pendingCalibrationPrompt = null) }
    }

    fun resetToIdle() {
        runJob?.cancel()
        runJob = null
        _state.value = ExecutionState()
    }

    private fun launchExecution(
        plan: ScaledRecipePlan,
        bag: BagProfile?,
        mode: RunMode,
        turnOffHeaterAfterFinish: Boolean,
    ) {
        runJob?.cancel()
        val client = clientProvider()

        _state.value = ExecutionState(
            phase = ExecutionPhase.HEATING,
            runMode = mode,
            recipeName = plan.recipe.name,
            bagId = bag?.id,
            bagName = bag?.name ?: "",
            steps = plan.steps,
            currentStepIndex = 0,
            accumulatedPumpSec = 0.0,
            totalPlannedPumpSec = plan.totalEffectivePumpSec,
            isScaled = plan.isScaled,
            statusMessage = "準備執行 ${plan.recipe.name}…",
        )

        runJob = scope.launch {
            try {
                for ((index, step) in plan.steps.withIndex()) {
                    if (!isActive) return@launch
                    ensureConnectedOrWait(client)

                    when (step.block.type) {
                        BlockType.TEMPERATURE -> runTemperatureStep(client, index, step)
                        BlockType.WAIT -> runWaitStep(client, index, step)
                        BlockType.PUMP -> {
                            val isLastPumpInCalibration = mode == RunMode.CALIBRATION_FIRST_BAG &&
                                index == plan.steps.indexOfLast { it.block.type == BlockType.PUMP }
                            runPumpStep(
                                client = client,
                                stepIndex = index,
                                step = step,
                                openEndedUntilManualStop = isLastPumpInCalibration,
                            )
                        }
                    }
                }

                // Safety shutdown of pump upon sequence completion
                stopPumpReliably(client)
                if (turnOffHeaterAfterFinish) {
                    client.setHeater(false)
                }

                val totalPump = BagScalingEngine.roundToTenth(_state.value.accumulatedPumpSec)
                _state.update {
                    it.copy(
                        phase = ExecutionPhase.COMPLETED,
                        currentStepRemainingSec = 0.0,
                        accumulatedPumpSec = totalPump,
                        statusMessage = "滿袋完成！累計打氣 ${formatSec(totalPump)} 秒",
                    )
                }
                _events.tryEmit(
                    ExecutionEvent.RecipeCompleted(
                        recipeName = plan.recipe.name,
                        totalPumpSec = totalPump,
                    )
                )
            } finally {
                // Guarantee pump is never left running if coroutine exits or is cancelled
                if (client.state.value.pumpOn) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                        stopPumpReliably(client)
                    }
                }
            }
        }
    }

    private suspend fun runTemperatureStep(
        client: VolcanoClient,
        stepIndex: Int,
        step: ScaledRecipeStep,
    ) {
        val targetC = step.rawValue
        client.setPump(false)
        client.setHeater(true)
        client.setTargetTemperature(targetC)

        _state.update {
            it.copy(
                phase = ExecutionPhase.HEATING,
                currentStepIndex = stepIndex,
                targetTempC = targetC,
                currentStepRemainingSec = 0.0,
                currentStepTotalSec = 0.0,
                statusMessage = "升溫中：目標 ${targetC}°C（等待達溫後繼續）",
            )
        }

        while (true) {
            ensureConnectedOrWait(client)
            val dev = client.state.value
            if (dev.currentTempC >= targetC - 1.0) {
                break
            }
            delay(tickIntervalMs)
        }
    }

    private suspend fun runWaitStep(
        client: VolcanoClient,
        stepIndex: Int,
        step: ScaledRecipeStep,
    ) {
        val durationSec = step.effectiveValue
        client.setPump(false)

        _state.update {
            it.copy(
                phase = ExecutionPhase.WAITING,
                currentStepIndex = stepIndex,
                currentStepRemainingSec = durationSec,
                currentStepTotalSec = durationSec,
                statusMessage = "等待預熱中：剩餘 ${formatSec(durationSec)} 秒",
            )
        }

        var remainingMs = (durationSec * 1000.0).toLong()
        var lastTick = clockMs()
        while (remainingMs > 0L) {
            ensureConnectedOrWait(client)
            delay(tickIntervalMs)
            val now = clockMs()
            val elapsed = max(0L, now - lastTick)
            lastTick = now
            remainingMs = max(0L, remainingMs - elapsed)
            val remSec = BagScalingEngine.roundToTenth(remainingMs / 1000.0)
            _state.update {
                it.copy(
                    currentStepRemainingSec = remSec,
                    statusMessage = "等待預熱中：剩餘 ${formatSec(remSec)} 秒",
                )
            }
        }
    }

    private suspend fun runPumpStep(
        client: VolcanoClient,
        stepIndex: Int,
        step: ScaledRecipeStep,
        openEndedUntilManualStop: Boolean,
    ) {
        val durationSec = step.effectiveValue
        client.setPump(true)

        _state.update {
            it.copy(
                phase = ExecutionPhase.PUMPING,
                currentStepIndex = stepIndex,
                currentStepRemainingSec = if (openEndedUntilManualStop) 0.0 else durationSec,
                currentStepTotalSec = if (openEndedUntilManualStop) 0.0 else durationSec,
                statusMessage = if (openEndedUntilManualStop) {
                    "第一袋校正打氣中：目視滿袋請按「滿袋停止」"
                } else {
                    "吹氣充袋中：剩餘 ${formatSec(durationSec)} 秒"
                },
            )
        }

        var remainingMs = (durationSec * 1000.0).toLong()
        var lastTick = clockMs()

        while (openEndedUntilManualStop || remainingMs > 0L) {
            if (!client.state.value.isConnected) {
                // Pause accumulation while disconnected
                ensureConnectedOrWait(client)
                client.setPump(true)
                lastTick = clockMs()
            }
            delay(tickIntervalMs)
            val now = clockMs()
            val elapsedMs = max(0L, now - lastTick)
            lastTick = now

            val addedSec = elapsedMs / 1000.0
            val newAccumulated = _state.value.accumulatedPumpSec + addedSec

            if (openEndedUntilManualStop) {
                _state.update {
                    it.copy(
                        phase = ExecutionPhase.PUMPING,
                        accumulatedPumpSec = newAccumulated,
                        statusMessage = "第一袋校正打氣中：已累計 ${formatSec(newAccumulated)} 秒（滿袋請按停）",
                    )
                }
            } else {
                remainingMs = max(0L, remainingMs - elapsedMs)
                val remSec = BagScalingEngine.roundToTenth(remainingMs / 1000.0)
                _state.update {
                    it.copy(
                        phase = ExecutionPhase.PUMPING,
                        accumulatedPumpSec = newAccumulated,
                        currentStepRemainingSec = remSec,
                        statusMessage = "吹氣充袋中：剩餘 ${formatSec(remSec)} 秒",
                    )
                }
            }
        }

        stopPumpReliably(client)
    }

    private suspend fun stopPumpReliably(client: VolcanoClient) {
        val stopped = client.setPump(false)
        if (!stopped || client.state.value.pumpOn) {
            client.emergencyStopPump()
        }
    }

    private suspend fun ensureConnectedOrWait(client: VolcanoClient) {
        if (client.state.value.isConnected) return

        val previousPhase = _state.value.phase
        _state.update {
            it.copy(
                phase = ExecutionPhase.DISCONNECTED_ALERT,
                statusMessage = "藍牙連線中斷！正在嘗試自動重連並同步狀態…",
            )
        }
        _events.tryEmit(ExecutionEvent.DisconnectedMidRun("藍牙連線中斷，請確認 Volcano Hybrid 電源並靠近裝置"))

        while (!client.state.value.isConnected) {
            if (client.state.value.connectionStatus == ConnectionStatus.DISCONNECTED) {
                val addr = client.state.value.deviceAddress
                if (!addr.isNullOrBlank()) {
                    client.connect(addr, client.state.value.deviceName)
                }
            }
            delay(500L)
        }

        client.refreshStatus()
        _state.update {
            it.copy(
                phase = if (previousPhase == ExecutionPhase.DISCONNECTED_ALERT) ExecutionPhase.HEATING else previousPhase,
                statusMessage = "藍牙已重新連線，繼續執行…",
            )
        }
    }

    companion object {
        fun formatSec(sec: Double): String = String.format("%.1f", sec)
    }
}
