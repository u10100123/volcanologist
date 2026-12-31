package com.volcanologist.app.ui

import android.app.Application
import android.content.Context
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.volcanologist.app.VolcanologistApp
import com.volcanologist.app.ble.ScannedVolcanoDevice
import com.volcanologist.app.ble.VolcanoDeviceState
import com.volcanologist.app.engine.ExecutionEvent
import com.volcanologist.app.engine.ExecutionState
import com.volcanologist.app.engine.RecipeExecutionEngine
import com.volcanologist.app.model.BagProfile
import com.volcanologist.app.model.BlockType
import com.volcanologist.app.model.OfficialRecipes
import com.volcanologist.app.model.PersistedAppState
import com.volcanologist.app.model.Recipe
import com.volcanologist.app.model.RecipeBlock
import com.volcanologist.app.service.VolcanoForegroundService
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class AppTab(val label: String) {
    DASHBOARD("Dashboard"),
    EDITOR("Block Editor"),
    SETTINGS("Bags & Settings"),
}

data class EditorDraft(
    val sourceRecipeId: String? = null,
    val isFromOfficial: Boolean = false,
    val name: String = "Custom Flow",
    val favoriteSlot: Int? = null,
    val blocks: List<RecipeBlock> = listOf(
        RecipeBlock(type = BlockType.TEMPERATURE, value = 185),
        RecipeBlock(type = BlockType.WAIT, value = 5),
        RecipeBlock(type = BlockType.PUMP, value = 15),
    ),
)

class VolcanoViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as VolcanologistApp
    private val runtime = app.runtime
    private val repository = runtime.repository

    val persistedState: StateFlow<PersistedAppState> = repository.appState
        .stateIn(viewModelScope, SharingStarted.Eagerly, OfficialRecipes.initialState())

    val deviceState: StateFlow<VolcanoDeviceState> = runtime.deviceState
    val scannedDevices: StateFlow<List<ScannedVolcanoDevice>> = runtime.scannedDevices
    val executionState: StateFlow<ExecutionState> = runtime.executionEngine.state

    private val _selectedTab = MutableStateFlow(AppTab.DASHBOARD)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _editorDraft = MutableStateFlow(EditorDraft())
    val editorDraft: StateFlow<EditorDraft> = _editorDraft.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val _pendingUncalibratedRecipe = MutableStateFlow<Recipe?>(null)
    val pendingUncalibratedRecipe: StateFlow<Recipe?> = _pendingUncalibratedRecipe.asStateFlow()

    init {
        viewModelScope.launch {
            persistedState.collect { state ->
                runtime.setMockMode(state.settings.useMockMode)
            }
        }

        viewModelScope.launch {
            runtime.executionEngine.events.collect { event ->
                when (event) {
                    is ExecutionEvent.CalibrationRecorded -> {
                        vibrateFeedback(longPattern = false)
                        _snackbarMessages.tryEmit(
                            "Updated \"${event.bagName}\" benchmark to ${RecipeExecutionEngine.formatSec(event.measuredPumpSec)}s — auto-scaling enabled"
                        )
                    }

                    is ExecutionEvent.RecipeCompleted -> {
                        vibrateFeedback(longPattern = true)
                        playCompletionChime()
                        _snackbarMessages.tryEmit(
                            "Bag full! \"${event.recipeName}\" pumped ${RecipeExecutionEngine.formatSec(event.totalPumpSec)}s total"
                        )
                    }

                    is ExecutionEvent.DisconnectedMidRun -> {
                        vibrateFeedback(longPattern = true)
                        _snackbarMessages.tryEmit(event.message)
                    }
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun currentSelectedBag(): BagProfile? {
        val st = persistedState.value
        return st.bags.find { it.id == st.selectedBagId } ?: st.bags.firstOrNull()
    }

    // --- BLE & Direct Device Control ---

    fun startBleScan() {
        runtime.activeClient.startScan()
    }

    fun stopBleScan() {
        runtime.activeClient.stopScan()
    }

    fun connectDevice(device: ScannedVolcanoDevice) {
        runtime.activeClient.connect(device.address, device.name)
        startForegroundProtection()
        viewModelScope.launch {
            repository.updateSettings(persistedState.value) {
                it.copy(lastDeviceAddress = device.address, lastDeviceName = device.name)
            }
        }
    }

    fun connectMockQuick() {
        if (!persistedState.value.settings.useMockMode) {
            setMockMode(true)
        }
        viewModelScope.launch {
            runtime.setMockMode(true)
            runtime.activeClient.connect("00:11:22:33:44:55", "S&B VOLCANO HYBRID (Simulator)")
            startForegroundProtection()
        }
    }

    fun disconnectDevice() {
        runtime.executionEngine.stopBagFull()
        runtime.activeClient.disconnect()
        VolcanoForegroundService.stop(app)
    }

    fun simulateMockDisconnect() {
        runtime.getMockClientOrNull()?.simulateUnexpectedDisconnect()
            ?: _snackbarMessages.tryEmit("Enable Simulator Mode first")
    }

    fun adjustTargetTemp(deltaC: Int) {
        val current = deviceState.value.targetTempC
        setTargetTemp((current + deltaC).coerceIn(40, 230))
    }

    fun setTargetTemp(tempC: Int) {
        viewModelScope.launch {
            if (!deviceState.value.isConnected) {
                _snackbarMessages.tryEmit("Not connected to Volcano Hybrid (or enable Simulator in Settings)")
                return@launch
            }
            runtime.activeClient.setTargetTemperature(tempC)
        }
    }

    fun toggleHeater() {
        viewModelScope.launch {
            if (!deviceState.value.isConnected) {
                _snackbarMessages.tryEmit("Not connected to Volcano Hybrid")
                return@launch
            }
            runtime.activeClient.setHeater(!deviceState.value.heaterOn)
        }
    }

    fun togglePump() {
        viewModelScope.launch {
            if (!deviceState.value.isConnected) {
                _snackbarMessages.tryEmit("Not connected to Volcano Hybrid")
                return@launch
            }
            val next = !deviceState.value.pumpOn
            if (!next) {
                runtime.activeClient.emergencyStopPump()
            } else {
                runtime.activeClient.setPump(true)
            }
        }
    }

    // --- Execution & Calibration ---

    fun requestAutoRunRecipe(recipe: Recipe) {
        if (!deviceState.value.isConnected) {
            _snackbarMessages.tryEmit("Connect to Volcano Hybrid first (or enable Simulator Mode in Settings)")
            return
        }
        val bag = currentSelectedBag()
        if (bag != null && !bag.isCalibrated) {
            _pendingUncalibratedRecipe.value = recipe
            return
        }
        launchAutoRecipeInternal(recipe, bag, applyScaling = true)
    }

    fun dismissUncalibratedPrompt() {
        _pendingUncalibratedRecipe.value = null
    }

    fun runPendingRecipeWithRawSeconds() {
        val recipe = _pendingUncalibratedRecipe.value ?: return
        _pendingUncalibratedRecipe.value = null
        launchAutoRecipeInternal(recipe, currentSelectedBag(), applyScaling = false)
    }

    fun runPendingRecipeAsFirstBagCalibration() {
        val recipe = _pendingUncalibratedRecipe.value ?: return
        _pendingUncalibratedRecipe.value = null
        val bag = currentSelectedBag() ?: return
        startFirstBagCalibrationWithRecipe(recipe, bag)
    }

    private fun launchAutoRecipeInternal(recipe: Recipe, bag: BagProfile?, applyScaling: Boolean) {
        startForegroundProtection()
        runtime.executionEngine.startAutoRecipe(
            recipe = recipe,
            bag = bag,
            applyScaling = applyScaling,
            turnOffHeaterAfterFinish = persistedState.value.settings.turnOffHeaterAfterFinish,
        )
    }

    fun startFirstBagCalibrationSingleTemp(tempC: Int) {
        if (!deviceState.value.isConnected) {
            _snackbarMessages.tryEmit("Connect to Volcano Hybrid first (or enable Simulator Mode in Settings)")
            return
        }
        val bag = currentSelectedBag() ?: return
        startForegroundProtection()
        runtime.executionEngine.startSingleTempCalibration(
            tempC = tempC,
            bag = bag,
            turnOffHeaterAfterFinish = persistedState.value.settings.turnOffHeaterAfterFinish,
        )
    }

    fun startFirstBagCalibrationWithRecipe(recipe: Recipe, bag: BagProfile? = currentSelectedBag()) {
        val targetBag = bag ?: return
        if (!deviceState.value.isConnected) {
            _snackbarMessages.tryEmit("Connect to Volcano Hybrid first (or enable Simulator Mode in Settings)")
            return
        }
        startForegroundProtection()
        runtime.executionEngine.startFirstBagCalibration(
            recipe = recipe,
            bag = targetBag,
            turnOffHeaterAfterFinish = persistedState.value.settings.turnOffHeaterAfterFinish,
        )
    }

    fun stopBagFull() {
        runtime.executionEngine.stopBagFull()
        vibrateFeedback(longPattern = false)
    }

    fun confirmUpdateBenchmarkFromManualStop() {
        val prompt = executionState.value.pendingCalibrationPrompt ?: return
        runtime.executionEngine.dismissCalibrationPrompt()
        viewModelScope.launch {
            repository.updateBagCalibration(
                current = persistedState.value,
                bagId = prompt.bagId,
                calibratedPumpSec = prompt.measuredPumpSec,
            )
            _snackbarMessages.tryEmit(
                "Updated \"${prompt.bagName}\" benchmark: ${RecipeExecutionEngine.formatSec(prompt.measuredPumpSec)}s"
            )
        }
    }

    fun dismissManualStopPrompt() {
        runtime.executionEngine.dismissCalibrationPrompt()
    }

    // --- Bag Management ---

    fun selectBag(bagId: String) {
        viewModelScope.launch {
            repository.selectBag(persistedState.value, bagId)
        }
    }

    fun addBag(name: String) {
        viewModelScope.launch {
            repository.addBag(persistedState.value, name)
            _snackbarMessages.tryEmit("Added bag \"${name.trim()}\"")
        }
    }

    fun renameBag(bagId: String, newName: String) {
        viewModelScope.launch {
            repository.renameBag(persistedState.value, bagId, newName)
        }
    }

    fun deleteBag(bagId: String) {
        viewModelScope.launch {
            repository.deleteBag(persistedState.value, bagId)
        }
    }

    fun resetBagCalibration(bagId: String) {
        viewModelScope.launch {
            repository.updateBagCalibration(persistedState.value, bagId, null, null)
            _snackbarMessages.tryEmit("Cleared bag calibration benchmark")
        }
    }

    fun updateBagCapacityFactor(bagId: String, factorPercent: Int) {
        viewModelScope.launch {
            repository.updateBagCapacityFactor(persistedState.value, bagId, factorPercent)
        }
    }

    // --- Settings ---

    fun setMockMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings(persistedState.value) { it.copy(useMockMode = enabled) }
            runtime.setMockMode(enabled)
            if (enabled) {
                runtime.activeClient.connect("00:11:22:33:44:55", "S&B VOLCANO HYBRID (Simulator)")
                _snackbarMessages.tryEmit("Simulator Mode (Mock BLE) enabled and connected")
            } else {
                _snackbarMessages.tryEmit("Switched to real Bluetooth LE mode")
            }
        }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings(persistedState.value) { it.copy(keepScreenOn = enabled) }
        }
    }

    fun setTurnOffHeaterAfterFinish(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings(persistedState.value) { it.copy(turnOffHeaterAfterFinish = enabled) }
        }
    }

    // --- RCX Recipe Editor ---

    fun loadRecipeIntoEditor(recipe: Recipe, asDuplicateCopy: Boolean = false) {
        _editorDraft.value = EditorDraft(
            sourceRecipeId = if (asDuplicateCopy || recipe.isOfficial) null else recipe.id,
            isFromOfficial = recipe.isOfficial,
            name = if (asDuplicateCopy || recipe.isOfficial) "${recipe.name} (Custom)" else recipe.name,
            favoriteSlot = if (asDuplicateCopy || recipe.isOfficial) null else recipe.favoriteSlot,
            blocks = recipe.blocks.map { it.copy(id = UUID.randomUUID().toString()) },
        )
        _selectedTab.value = AppTab.EDITOR
    }

    fun startNewBlankEditor(targetFavoriteSlot: Int? = null) {
        _editorDraft.value = EditorDraft(
            sourceRecipeId = null,
            isFromOfficial = false,
            name = if (targetFavoriteSlot != null) "Favorite Flow $targetFavoriteSlot" else "New Custom Flow",
            favoriteSlot = targetFavoriteSlot,
            blocks = listOf(
                RecipeBlock(type = BlockType.TEMPERATURE, value = 185),
                RecipeBlock(type = BlockType.WAIT, value = 5),
                RecipeBlock(type = BlockType.PUMP, value = 15),
            ),
        )
        _selectedTab.value = AppTab.EDITOR
    }

    fun updateEditorName(name: String) {
        _editorDraft.update { it.copy(name = name) }
    }

    fun insertBlockInEditor(type: BlockType, value: Int, index: Int) {
        val newBlock = RecipeBlock(id = UUID.randomUUID().toString(), type = type, value = value)
        _editorDraft.update { draft ->
            val mutable = draft.blocks.toMutableList()
            val safeIdx = index.coerceIn(0, mutable.size)
            mutable.add(safeIdx, newBlock)
            draft.copy(blocks = mutable)
        }
    }

    fun moveBlockInEditor(fromIndex: Int, toIndex: Int) {
        _editorDraft.update { draft ->
            val mutable = draft.blocks.toMutableList()
            if (fromIndex !in mutable.indices) return@update draft
            val targetIdx = toIndex.coerceIn(0, mutable.lastIndex)
            if (fromIndex == targetIdx) return@update draft
            val item = mutable.removeAt(fromIndex)
            mutable.add(targetIdx, item)
            draft.copy(blocks = mutable)
        }
    }

    fun updateBlockValueInEditor(blockId: String, newValue: Int) {
        _editorDraft.update { draft ->
            draft.copy(
                blocks = draft.blocks.map { block ->
                    if (block.id == blockId) {
                        val clamped = when (block.type) {
                            BlockType.TEMPERATURE -> newValue.coerceIn(40, 230)
                            BlockType.PUMP, BlockType.WAIT -> newValue.coerceIn(1, 90)
                        }
                        block.copy(value = clamped)
                    } else {
                        block
                    }
                }
            )
        }
    }

    fun removeBlockInEditor(blockId: String) {
        _editorDraft.update { draft ->
            draft.copy(blocks = draft.blocks.filterNot { it.id == blockId })
        }
    }

    fun saveEditorDraft(favoriteSlot: Int?) {
        val draft = _editorDraft.value
        if (draft.blocks.isEmpty()) {
            _snackbarMessages.tryEmit("Add at least one block to the left sequence stack first")
            return
        }
        val recipeName = draft.name.trim().ifEmpty { "Custom Flow" }
        val recipe = Recipe(
            id = draft.sourceRecipeId ?: UUID.randomUUID().toString(),
            name = recipeName,
            description = "Custom block flow · ${draft.blocks.size} blocks",
            isOfficial = false,
            blocks = draft.blocks,
            favoriteSlot = favoriteSlot,
        )
        viewModelScope.launch {
            repository.saveRecipe(persistedState.value, recipe, favoriteSlot)
            _editorDraft.update {
                it.copy(
                    sourceRecipeId = recipe.id,
                    isFromOfficial = false,
                    name = recipeName,
                    favoriteSlot = favoriteSlot,
                )
            }
            val slotMsg = if (favoriteSlot != null) " and pinned to Favorite $favoriteSlot" else ""
            _snackbarMessages.tryEmit("Saved \"$recipeName\"$slotMsg")
        }
    }

    private fun startForegroundProtection() {
        runCatching { VolcanoForegroundService.start(app) }
    }

    private fun vibrateFeedback(longPattern: Boolean) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                app.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val effect = if (longPattern) {
                VibrationEffect.createWaveform(longArrayOf(0, 180, 100, 240), -1)
            } else {
                VibrationEffect.createOneShot(80, VibrationEffect.DEFAULT_AMPLITUDE)
            }
            vibrator.vibrate(effect)
        }
    }

    private fun playCompletionChime() {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            RingtoneManager.getRingtone(app, uri)?.play()
        }
    }
}
