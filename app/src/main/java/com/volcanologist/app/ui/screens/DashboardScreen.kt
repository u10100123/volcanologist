package com.volcanologist.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.volcanologist.app.ble.ConnectionStatus
import com.volcanologist.app.ble.VolcanoDeviceState
import com.volcanologist.app.engine.ExecutionPhase
import com.volcanologist.app.engine.ExecutionState
import com.volcanologist.app.engine.RecipeExecutionEngine
import com.volcanologist.app.model.BagProfile
import com.volcanologist.app.model.BagScalingEngine
import com.volcanologist.app.model.PersistedAppState
import com.volcanologist.app.model.Recipe
import com.volcanologist.app.ui.components.AddOrRenameBagDialog
import com.volcanologist.app.ui.components.FirstBagCalibrationDialog
import com.volcanologist.app.ui.theme.CharcoalText
import com.volcanologist.app.ui.theme.CrispWhite
import com.volcanologist.app.ui.theme.DangerRed
import com.volcanologist.app.ui.theme.DangerRedBg
import com.volcanologist.app.ui.theme.HairlineBorder
import com.volcanologist.app.ui.theme.LightSurface
import com.volcanologist.app.ui.theme.MutedLabel
import com.volcanologist.app.ui.theme.SbDeepOrange
import com.volcanologist.app.ui.theme.SbOrange
import com.volcanologist.app.ui.theme.SbOrangeBorder
import com.volcanologist.app.ui.theme.SbOrangeTint
import com.volcanologist.app.ui.theme.SuccessGreen
import com.volcanologist.app.ui.theme.SuccessGreenBg
import com.volcanologist.app.ui.theme.TabularNumberStyle
import java.util.Locale

@Composable
fun DashboardScreen(
    persistedState: PersistedAppState,
    deviceState: VolcanoDeviceState,
    executionState: ExecutionState,
    onOpenBleDialog: () -> Unit,
    onSelectBag: (String) -> Unit,
    onAddBag: (String) -> Unit,
    onAdjustTargetTemp: (Int) -> Unit,
    onToggleHeater: () -> Unit,
    onTogglePump: () -> Unit,
    onStopBagFull: () -> Unit,
    onStartFirstBagSingleTemp: (Int) -> Unit,
    onStartFirstBagWithRecipe: (Recipe) -> Unit,
    onAutoRunRecipe: (Recipe) -> Unit,
    onEditRecipe: (Recipe, Boolean) -> Unit,
    onCreateForFavoriteSlot: (Int) -> Unit,
) {
    val selectedBag = persistedState.bags.find { it.id == persistedState.selectedBagId }
        ?: persistedState.bags.firstOrNull()
    val officialRecipes = persistedState.recipes.filter { it.isOfficial }
    val favoritesBySlot = persistedState.recipes
        .filter { it.favoriteSlot in 1..3 }
        .associateBy { it.favoriteSlot!! }

    var showAddBagDialog by remember { mutableStateOf(false) }
    var showFirstBagDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CrispWhite),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Header & BLE status pill
        item {
            DashboardHeader(
                deviceState = deviceState,
                onOpenBleDialog = onOpenBleDialog,
            )
        }

        // 2. Horizontal Bag Profile Quick Switcher
        item {
            BagQuickSwitcherRow(
                bags = persistedState.bags,
                selectedBagId = selectedBag?.id,
                onSelectBag = onSelectBag,
                onAddClick = { showAddBagDialog = true },
            )
        }

        // 3. Disconnect Warning Banner (if mid-run disconnect)
        if (executionState.phase == ExecutionPhase.DISCONNECTED_ALERT) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = DangerRedBg,
                    border = BorderStroke(1.5.dp, DangerRed),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = DangerRed)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = executionState.statusMessage,
                            color = DangerRed,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }

        // 4. Giant "STOP (BAG FULL)" Emergency / Calibration Stop Button when active
        item {
            AnimatedVisibility(visible = executionState.isRunning || deviceState.pumpOn) {
                Button(
                    onClick = onStopBagFull,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DangerRed,
                        contentColor = CrispWhite,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
                ) {
                    Icon(
                        Icons.Default.StopCircle,
                        contentDescription = null,
                        modifier = Modifier.size(30.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = "STOP · BAG FULL (PUMP OFF)",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        if (executionState.isRunning) {
                            Text(
                                text = "Pumped ${RecipeExecutionEngine.formatSec(executionState.accumulatedPumpSec)}s so far",
                                style = TabularNumberStyle.copy(fontSize = 13.sp, color = CrispWhite.copy(alpha = 0.9f)),
                            )
                        }
                    }
                }
            }
        }

        // 5. Industrial Telemetry & Live Execution Card
        item {
            TelemetryCard(
                deviceState = deviceState,
                executionState = executionState,
                onAdjustTargetTemp = onAdjustTargetTemp,
                onToggleHeater = onToggleHeater,
                onTogglePump = onTogglePump,
            )
        }

        // 6. First Bag Manual Calibration Primary CTA
        item {
            FirstBagCalibrationCard(
                bag = selectedBag,
                enabled = !executionState.isRunning,
                onClick = { showFirstBagDialog = true },
            )
        }

        // 7. Favorite Recipe Quick Slots (Favorite 1 / Favorite 2 / Favorite 3)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Favorite Quick-Launch Slots",
                    style = MaterialTheme.typography.titleMedium,
                    color = CharcoalText,
                )
                listOf(1, 2, 3).forEach { slot ->
                    FavoriteSlotCard(
                        slot = slot,
                        recipe = favoritesBySlot[slot],
                        selectedBag = selectedBag,
                        isBusy = executionState.isRunning,
                        onRun = { recipe -> onAutoRunRecipe(recipe) },
                        onEdit = { recipe -> onEditRecipe(recipe, false) },
                        onCreate = { onCreateForFavoriteSlot(slot) },
                    )
                }
            }
        }

        // 8. Official Default Recipes (Flow One / Flow Two / Flow Three / Balloon)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Official Presets (Storz & Bickel)",
                    style = MaterialTheme.typography.titleMedium,
                    color = CharcoalText,
                )
                officialRecipes.forEach { recipe ->
                    OfficialRecipeCard(
                        recipe = recipe,
                        selectedBag = selectedBag,
                        isBusy = executionState.isRunning,
                        onAutoRun = { onAutoRunRecipe(recipe) },
                        onFirstBagCalibrate = { onStartFirstBagWithRecipe(recipe) },
                        onCopyEdit = { onEditRecipe(recipe, true) },
                    )
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showAddBagDialog) {
        AddOrRenameBagDialog(
            title = "Add Bag Size",
            initialName = "",
            confirmLabel = "Add",
            onConfirm = onAddBag,
            onDismiss = { showAddBagDialog = false },
        )
    }

    if (showFirstBagDialog && selectedBag != null) {
        FirstBagCalibrationDialog(
            bag = selectedBag,
            recipes = persistedState.recipes,
            onStartSingleTemp = onStartFirstBagSingleTemp,
            onStartWithRecipe = onStartFirstBagWithRecipe,
            onDismiss = { showFirstBagDialog = false },
        )
    }
}

@Composable
private fun DashboardHeader(
    deviceState: VolcanoDeviceState,
    onOpenBleDialog: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(SbOrange)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "VOLCANO HYBRID",
                    style = MaterialTheme.typography.headlineSmall.copy(letterSpacing = 0.6.sp),
                    color = CharcoalText,
                )
            }
            if (deviceState.isMockMode) {
                Text(
                    text = "Simulator Mode (Mock BLE)",
                    style = MaterialTheme.typography.labelSmall,
                    color = SbOrange,
                )
            }
        }

        val (pillBg, pillText, pillLabel) = when (deviceState.connectionStatus) {
            ConnectionStatus.CONNECTED -> Triple(SuccessGreenBg, SuccessGreen, "Connected")
            ConnectionStatus.CONNECTING, ConnectionStatus.SCANNING -> Triple(SbOrangeTint, SbOrange, "Connecting…")
            ConnectionStatus.RECONNECTING -> Triple(DangerRedBg, DangerRed, "Reconnecting…")
            ConnectionStatus.DISCONNECTED -> Triple(LightSurface, MutedLabel, "Disconnected")
        }

        Surface(
            onClick = onOpenBleDialog,
            shape = RoundedCornerShape(20.dp),
            color = pillBg,
            border = BorderStroke(1.dp, pillText.copy(alpha = 0.4f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (deviceState.isConnected) Icons.Default.BluetoothConnected else Icons.Default.Bluetooth,
                    contentDescription = null,
                    tint = pillText,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = pillLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = pillText,
                )
            }
        }
    }
}

@Composable
private fun BagQuickSwitcherRow(
    bags: List<BagProfile>,
    selectedBagId: String?,
    onSelectBag: (String) -> Unit,
    onAddClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        bags.forEach { bag ->
            val selected = bag.id == selectedBagId
            val effectiveSec = bag.effectiveTargetPumpSec
            val subtitle = if (effectiveSec != null) {
                val factorTag = if (bag.capacityFactorPercent != 100) " (${bag.capacityFactorPercent}%)" else ""
                "${RecipeExecutionEngine.formatSec(effectiveSec)}s$factorTag"
            } else {
                "Uncalibrated"
            }
            Surface(
                onClick = { onSelectBag(bag.id) },
                shape = RoundedCornerShape(12.dp),
                color = if (selected) SbOrange else LightSurface,
                border = BorderStroke(1.dp, if (selected) SbDeepOrange else HairlineBorder),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = bag.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (selected) CrispWhite else CharcoalText,
                    )
                    Text(
                        text = subtitle,
                        style = TabularNumberStyle.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (selected) CrispWhite.copy(alpha = 0.9f) else MutedLabel,
                        ),
                    )
                }
            }
        }

        Surface(
            onClick = onAddClick,
            shape = RoundedCornerShape(12.dp),
            color = CrispWhite,
            border = BorderStroke(1.dp, HairlineBorder),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Bag", tint = SbOrange, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Bag", style = MaterialTheme.typography.labelLarge, color = CharcoalText)
            }
        }
    }
}

@Composable
private fun TelemetryCard(
    deviceState: VolcanoDeviceState,
    executionState: ExecutionState,
    onAdjustTargetTemp: (Int) -> Unit,
    onToggleHeater: () -> Unit,
    onTogglePump: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = LightSurface,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Current vs Target Temperature Display
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column {
                    Text("CURRENT TEMP", style = MaterialTheme.typography.labelSmall, color = MutedLabel)
                    Text(
                        text = String.format(Locale.US, "%.1f°C", deviceState.currentTempC),
                        style = TabularNumberStyle.copy(
                            fontSize = 42.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (deviceState.heaterOn) SbOrange else CharcoalText,
                        ),
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text("TARGET TEMP", style = MaterialTheme.typography.labelSmall, color = MutedLabel)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            onClick = { onAdjustTargetTemp(-1) },
                            shape = RoundedCornerShape(8.dp),
                            color = CrispWhite,
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier.size(36.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("−", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = CharcoalText)
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${deviceState.targetTempC}°C",
                            style = TabularNumberStyle.copy(
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = CharcoalText,
                            ),
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            onClick = { onAdjustTargetTemp(1) },
                            shape = RoundedCornerShape(8.dp),
                            color = CrispWhite,
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier.size(36.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("+", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = CharcoalText)
                            }
                        }
                    }
                }
            }

            // Heater & Air Pump Manual Toggle Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    onClick = onToggleHeater,
                    shape = RoundedCornerShape(12.dp),
                    color = if (deviceState.heaterOn) SbOrange else CrispWhite,
                    border = BorderStroke(1.dp, if (deviceState.heaterOn) SbDeepOrange else HairlineBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            Icons.Default.Whatshot,
                            contentDescription = null,
                            tint = if (deviceState.heaterOn) CrispWhite else MutedLabel,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (deviceState.heaterOn) "Heater: ON" else "Heater: OFF",
                            fontWeight = FontWeight.SemiBold,
                            color = if (deviceState.heaterOn) CrispWhite else CharcoalText,
                        )
                    }
                }

                Surface(
                    onClick = onTogglePump,
                    shape = RoundedCornerShape(12.dp),
                    color = if (deviceState.pumpOn) SbOrange else CrispWhite,
                    border = BorderStroke(1.dp, if (deviceState.pumpOn) SbDeepOrange else HairlineBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            Icons.Default.Air,
                            contentDescription = null,
                            tint = if (deviceState.pumpOn) CrispWhite else MutedLabel,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (deviceState.pumpOn) "Air: ON" else "Air: OFF",
                            fontWeight = FontWeight.SemiBold,
                            color = if (deviceState.pumpOn) CrispWhite else CharcoalText,
                        )
                    }
                }
            }

            // Live Recipe Execution Status Strip
            if (executionState.phase != ExecutionPhase.IDLE) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CrispWhite,
                    border = BorderStroke(1.dp, SbOrangeBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val modeLabel = if (executionState.runMode == com.volcanologist.app.engine.RunMode.CALIBRATION_FIRST_BAG) {
                                "[Calibrating] "
                            } else if (executionState.isScaled) {
                                "[Scaled ${RecipeExecutionEngine.formatSec(executionState.totalPlannedPumpSec)}s] "
                            } else {
                                "[Auto] "
                            }
                            Text(
                                text = "$modeLabel${executionState.recipeName}",
                                style = MaterialTheme.typography.titleSmall,
                                color = CharcoalText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "Pumped ${RecipeExecutionEngine.formatSec(executionState.accumulatedPumpSec)}s",
                                style = TabularNumberStyle.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = SbOrange,
                                ),
                            )
                        }
                        Text(
                            text = executionState.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedLabel,
                        )
                        if (executionState.totalPlannedPumpSec > 0.0) {
                            LinearProgressIndicator(
                                progress = { executionState.progressFraction },
                                color = SbOrange,
                                trackColor = LightSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FirstBagCalibrationCard(
    bag: BagProfile?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SbOrangeTint,
        border = BorderStroke(1.dp, SbOrangeBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "First-Bag Manual Calibration",
                    style = MaterialTheme.typography.titleSmall,
                    color = CharcoalText,
                )
                Spacer(Modifier.height(2.dp))
                val desc = if (bag?.isCalibrated == true) {
                    "Current \"${bag.name}\" benchmark: ${RecipeExecutionEngine.formatSec(bag.calibratedPumpSec!!)}s · Recalibrate anytime"
                } else {
                    "\"${bag?.name ?: "Bag"}\" is uncalibrated — stop when full to enable proportional scaling"
                }
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MutedLabel)
            }
            Spacer(Modifier.width(10.dp))
            Button(
                onClick = onClick,
                enabled = enabled,
                colors = ButtonDefaults.buttonColors(containerColor = SbOrange),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Calibrate", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun FavoriteSlotCard(
    slot: Int,
    recipe: Recipe?,
    selectedBag: BagProfile?,
    isBusy: Boolean,
    onRun: (Recipe) -> Unit,
    onEdit: (Recipe) -> Unit,
    onCreate: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (recipe != null) CrispWhite else LightSurface,
        border = BorderStroke(1.dp, if (recipe != null) SbOrangeBorder else HairlineBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (recipe == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onCreate() }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Star, contentDescription = null, tint = HairlineBorder, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Favorite $slot (Empty)", color = MutedLabel, fontWeight = FontWeight.Medium)
                }
                Text("Build in Editor +", color = SbOrange, style = MaterialTheme.typography.labelLarge)
            }
        } else {
            val plan = BagScalingEngine.buildScaledPlan(recipe, selectedBag)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = SbOrange,
                        ) {
                            Text(
                                text = "Fav $slot",
                                color = CrispWhite,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = recipe.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = CharcoalText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    val pumpSummary = if (plan.isScaled) {
                        "Raw ${plan.totalRawPumpSec}s → Scaled ${RecipeExecutionEngine.formatSec(plan.totalEffectivePumpSec)}s"
                    } else {
                        "Pump ${plan.totalRawPumpSec}s · Wait ${plan.totalWaitSec}s"
                    }
                    Text(
                        text = "${recipe.tempRangeLabel} · $pumpSummary",
                        style = TabularNumberStyle.copy(fontSize = 12.sp, color = MutedLabel),
                    )
                }
                IconButton(onClick = { onEdit(recipe) }) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = MutedLabel)
                }
                Button(
                    onClick = { onRun(recipe) },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = SbOrange),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Run")
                }
            }
        }
    }
}

@Composable
private fun OfficialRecipeCard(
    recipe: Recipe,
    selectedBag: BagProfile?,
    isBusy: Boolean,
    onAutoRun: () -> Unit,
    onFirstBagCalibrate: () -> Unit,
    onCopyEdit: () -> Unit,
) {
    val plan = BagScalingEngine.buildScaledPlan(recipe, selectedBag)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CrispWhite,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = recipe.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = CharcoalText,
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = LightSurface,
                        border = BorderStroke(1.dp, HairlineBorder),
                    ) {
                        Text(
                            text = "Official",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedLabel,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    text = recipe.tempRangeLabel,
                    style = TabularNumberStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SbOrange),
                )
            }

            if (recipe.description.isNotBlank()) {
                Text(recipe.description, style = MaterialTheme.typography.bodySmall, color = MutedLabel)
            }

            val scaleInfo = if (plan.isScaled && selectedBag != null) {
                "Scaled for \"${selectedBag.name}\": ${plan.totalRawPumpSec}s → ${RecipeExecutionEngine.formatSec(plan.totalEffectivePumpSec)}s (wait ${plan.totalWaitSec}s unchanged)"
            } else {
                "${recipe.blocks.size} blocks · Raw pump ${plan.totalRawPumpSec}s · Wait ${plan.totalWaitSec}s"
            }
            Text(
                text = scaleInfo,
                style = TabularNumberStyle.copy(fontSize = 12.sp, color = CharcoalText.copy(alpha = 0.8f)),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onAutoRun,
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = SbOrange),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1.2f),
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Auto Run")
                }

                if (selectedBag?.isCalibrated != true) {
                    OutlinedButton(
                        onClick = onFirstBagCalibrate,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, SbOrange),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 8.dp),
                    ) {
                        Text("1st-Bag Cal", color = SbOrange, fontSize = 13.sp)
                    }
                }

                TextButton(
                    onClick = onCopyEdit,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    Text("Copy & Edit", color = MutedLabel, fontSize = 13.sp)
                }
            }
        }
    }
}
