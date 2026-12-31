package com.volcanologist.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.volcanologist.app.ui.AppTab
import com.volcanologist.app.ui.VolcanoViewModel
import com.volcanologist.app.ui.components.BleScanDialog
import com.volcanologist.app.ui.components.ManualStopBenchmarkDialog
import com.volcanologist.app.ui.components.UncalibratedBagDialog
import com.volcanologist.app.ui.screens.BagsAndSettingsScreen
import com.volcanologist.app.ui.screens.DashboardScreen
import com.volcanologist.app.ui.screens.RcxEditorScreen
import com.volcanologist.app.ui.theme.CrispWhite
import com.volcanologist.app.ui.theme.MutedLabel
import com.volcanologist.app.ui.theme.SbOrange
import com.volcanologist.app.ui.theme.SbOrangeTint
import com.volcanologist.app.ui.theme.VolcanologistTheme

class MainActivity : ComponentActivity() {

    private val viewModel: VolcanoViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.all { it }
        if (allGranted) {
            viewModel.startBleScan()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestRuntimePermissionsIfNeeded(startScanOnGrant = false)

        setContent {
            VolcanologistTheme {
                val persistedState by viewModel.persistedState.collectAsStateWithLifecycle()
                val executionState by viewModel.executionState.collectAsStateWithLifecycle()

                // Keep screen on when setting is enabled and device is running or active
                LaunchedEffect(persistedState.settings.keepScreenOn, executionState.isRunning) {
                    val shouldKeepOn = persistedState.settings.keepScreenOn && executionState.isRunning
                    if (shouldKeepOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                VolcanologistRootApp(
                    viewModel = viewModel,
                    onRequestBlePermissionsAndScan = {
                        if (hasBlePermissions()) {
                            viewModel.startBleScan()
                        } else {
                            requestRuntimePermissionsIfNeeded(startScanOnGrant = true)
                        }
                    },
                )
            }
        }
    }

    private fun requiredPermissions(): Array<String> {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms += Manifest.permission.BLUETOOTH_SCAN
            perms += Manifest.permission.BLUETOOTH_CONNECT
        } else {
            perms += Manifest.permission.ACCESS_FINE_LOCATION
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms += Manifest.permission.POST_NOTIFICATIONS
        }
        return perms.toTypedArray()
    }

    private fun hasBlePermissions(): Boolean {
        val blePerms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        return blePerms.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestRuntimePermissionsIfNeeded(startScanOnGrant: Boolean) {
        val missing = requiredPermissions().filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        } else if (startScanOnGrant) {
            viewModel.startBleScan()
        }
    }
}

@Composable
private fun VolcanologistRootApp(
    viewModel: VolcanoViewModel,
    onRequestBlePermissionsAndScan: () -> Unit,
) {
    val persistedState by viewModel.persistedState.collectAsStateWithLifecycle()
    val deviceState by viewModel.deviceState.collectAsStateWithLifecycle()
    val scannedDevices by viewModel.scannedDevices.collectAsStateWithLifecycle()
    val executionState by viewModel.executionState.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val editorDraft by viewModel.editorDraft.collectAsStateWithLifecycle()
    val pendingUncalibratedRecipe by viewModel.pendingUncalibratedRecipe.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showBleDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val selectedBag = persistedState.bags.find { it.id == persistedState.selectedBagId }
        ?: persistedState.bags.firstOrNull()

    Scaffold(
        containerColor = CrispWhite,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(containerColor = CrispWhite) {
                AppTab.entries.forEach { tab ->
                    val icon = when (tab) {
                        AppTab.DASHBOARD -> Icons.Default.Dashboard
                        AppTab.EDITOR -> Icons.Default.Extension
                        AppTab.SETTINGS -> Icons.Default.Tune
                    }
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        icon = { Icon(icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = SbOrange,
                            selectedTextColor = SbOrange,
                            indicatorColor = SbOrangeTint,
                            unselectedIconColor = MutedLabel,
                            unselectedTextColor = MutedLabel,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                AppTab.DASHBOARD -> DashboardScreen(
                    persistedState = persistedState,
                    deviceState = deviceState,
                    executionState = executionState,
                    onOpenBleDialog = {
                        showBleDialog = true
                        onRequestBlePermissionsAndScan()
                    },
                    onSelectBag = viewModel::selectBag,
                    onAddBag = viewModel::addBag,
                    onAdjustTargetTemp = viewModel::adjustTargetTemp,
                    onToggleHeater = viewModel::toggleHeater,
                    onTogglePump = viewModel::togglePump,
                    onStopBagFull = viewModel::stopBagFull,
                    onStartFirstBagSingleTemp = viewModel::startFirstBagCalibrationSingleTemp,
                    onStartFirstBagWithRecipe = { recipe -> viewModel.startFirstBagCalibrationWithRecipe(recipe) },
                    onAutoRunRecipe = viewModel::requestAutoRunRecipe,
                    onEditRecipe = { recipe, asCopy -> viewModel.loadRecipeIntoEditor(recipe, asCopy) },
                    onCreateForFavoriteSlot = { slot -> viewModel.startNewBlankEditor(slot) },
                )

                AppTab.EDITOR -> RcxEditorScreen(
                    draft = editorDraft,
                    selectedBag = selectedBag,
                    allRecipes = persistedState.recipes,
                    onUpdateName = viewModel::updateEditorName,
                    onInsertBlock = viewModel::insertBlockInEditor,
                    onMoveBlock = viewModel::moveBlockInEditor,
                    onUpdateBlockValue = viewModel::updateBlockValueInEditor,
                    onRemoveBlock = viewModel::removeBlockInEditor,
                    onSaveDraft = viewModel::saveEditorDraft,
                    onLoadRecipe = { recipe -> viewModel.loadRecipeIntoEditor(recipe, asDuplicateCopy = recipe.isOfficial) },
                )

                AppTab.SETTINGS -> BagsAndSettingsScreen(
                    persistedState = persistedState,
                    deviceState = deviceState,
                    onSelectBag = viewModel::selectBag,
                    onAddBag = viewModel::addBag,
                    onRenameBag = viewModel::renameBag,
                    onDeleteBag = viewModel::deleteBag,
                    onResetBagCalibration = viewModel::resetBagCalibration,
                    onUpdateBagCapacityFactor = viewModel::updateBagCapacityFactor,
                    onSetMockMode = viewModel::setMockMode,
                    onSimulateMockDisconnect = viewModel::simulateMockDisconnect,
                    onSetKeepScreenOn = viewModel::setKeepScreenOn,
                    onSetTurnOffHeaterAfterFinish = viewModel::setTurnOffHeaterAfterFinish,
                    onOpenBleDialog = {
                        showBleDialog = true
                        onRequestBlePermissionsAndScan()
                    },
                )
            }
        }
    }

    if (showBleDialog) {
        BleScanDialog(
            deviceState = deviceState,
            scannedDevices = scannedDevices,
            onStartScan = onRequestBlePermissionsAndScan,
            onConnect = viewModel::connectDevice,
            onDisconnect = viewModel::disconnectDevice,
            onQuickMockConnect = viewModel::connectMockQuick,
            onDismiss = {
                viewModel.stopBleScan()
                showBleDialog = false
            },
        )
    }

    pendingUncalibratedRecipe?.let { recipe ->
        UncalibratedBagDialog(
            bagName = selectedBag?.name ?: "Current Bag",
            recipeName = recipe.name,
            onRunFirstBagCalibration = viewModel::runPendingRecipeAsFirstBagCalibration,
            onRunRawSeconds = viewModel::runPendingRecipeWithRawSeconds,
            onDismiss = viewModel::dismissUncalibratedPrompt,
        )
    }

    executionState.pendingCalibrationPrompt?.let { prompt ->
        ManualStopBenchmarkDialog(
            prompt = prompt,
            onConfirmUpdate = viewModel::confirmUpdateBenchmarkFromManualStop,
            onDismiss = viewModel::dismissManualStopPrompt,
        )
    }
}
