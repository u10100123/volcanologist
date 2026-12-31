package com.volcanologist.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.volcanologist.app.ble.ConnectionStatus
import com.volcanologist.app.ble.ScannedVolcanoDevice
import com.volcanologist.app.ble.VolcanoDeviceState
import com.volcanologist.app.engine.PendingCalibrationPrompt
import com.volcanologist.app.engine.RecipeExecutionEngine
import com.volcanologist.app.model.BagProfile
import com.volcanologist.app.model.Recipe
import com.volcanologist.app.ui.theme.CharcoalText
import com.volcanologist.app.ui.theme.CrispWhite
import com.volcanologist.app.ui.theme.HairlineBorder
import com.volcanologist.app.ui.theme.LightSurface
import com.volcanologist.app.ui.theme.MutedLabel
import com.volcanologist.app.ui.theme.SbOrange
import com.volcanologist.app.ui.theme.SbOrangeTint
import com.volcanologist.app.ui.theme.SuccessGreen

@Composable
fun BleScanDialog(
    deviceState: VolcanoDeviceState,
    scannedDevices: List<ScannedVolcanoDevice>,
    onStartScan: () -> Unit,
    onConnect: (ScannedVolcanoDevice) -> Unit,
    onDisconnect: () -> Unit,
    onQuickMockConnect: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CrispWhite,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.BluetoothSearching, contentDescription = null, tint = SbOrange)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (deviceState.isMockMode) "Simulator Connection" else "Connect Volcano Hybrid (BLE)",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (deviceState.isConnected) {
                    Surface(
                        color = LightSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, SuccessGreen),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = deviceState.deviceName ?: "Volcano Hybrid",
                                    fontWeight = FontWeight.Bold,
                                    color = CharcoalText,
                                )
                                Text(
                                    text = "Connected · ${deviceState.deviceAddress ?: ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SuccessGreen,
                                )
                            }
                            TextButton(onClick = onDisconnect) {
                                Text("Disconnect", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                if (!deviceState.lastError.isNullOrBlank()) {
                    Text(
                        text = deviceState.lastError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Nearby Devices", style = MaterialTheme.typography.labelLarge, color = MutedLabel)
                    TextButton(onClick = onStartScan) {
                        if (deviceState.connectionStatus == ConnectionStatus.SCANNING) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = SbOrange,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Scanning…")
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Rescan")
                        }
                    }
                }

                if (scannedDevices.isEmpty()) {
                    Text(
                        text = "No S&B VOLCANO device found yet.\nMake sure your Volcano Hybrid is powered on (and no other phone/ESP32 is connected), or test with Simulator Mode.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedLabel,
                    )
                } else {
                    scannedDevices.forEach { dev ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, HairlineBorder),
                            color = LightSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onConnect(dev)
                                    onDismiss()
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(dev.name, fontWeight = FontWeight.SemiBold, color = CharcoalText)
                                    Text(dev.address, style = MaterialTheme.typography.bodySmall, color = MutedLabel)
                                }
                                Text("${dev.rssi} dBm", style = MaterialTheme.typography.labelSmall, color = SbOrange)
                            }
                        }
                    }
                }

                if (!deviceState.isMockMode) {
                    HorizontalDivider(color = HairlineBorder)
                    OutlinedButton(
                        onClick = {
                            onQuickMockConnect()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("No device nearby? Switch to Simulator Mode")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
fun FirstBagCalibrationDialog(
    bag: BagProfile,
    recipes: List<Recipe>,
    onStartSingleTemp: (Int) -> Unit,
    onStartWithRecipe: (Recipe) -> Unit,
    onDismiss: () -> Unit,
) {
    var singleTemp by remember { mutableIntStateOf(185) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CrispWhite,
        title = {
            Text("First-Bag Calibration: ${bag.name}", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Only active air-pump seconds are counted (heating and soak waits are excluded). Tap \"STOP · BAG FULL\" as soon as your balloon is full to save the benchmark.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedLabel,
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SbOrangeTint,
                    border = BorderStroke(1.dp, SbOrange),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Option 1: Single-Temperature Fill", fontWeight = FontWeight.SemiBold, color = CharcoalText)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            OutlinedButton(onClick = { singleTemp = (singleTemp - 5).coerceAtLeast(40) }) {
                                Text("-5°C")
                            }
                            Text(
                                text = "${singleTemp}°C",
                                style = MaterialTheme.typography.headlineSmall,
                                color = SbOrange,
                            )
                            OutlinedButton(onClick = { singleTemp = (singleTemp + 5).coerceAtMost(230) }) {
                                Text("+5°C")
                            }
                        }
                        Button(
                            onClick = {
                                onStartSingleTemp(singleTemp)
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = SbOrange),
                        ) {
                            Text("Start Single-Temp Calibration")
                        }
                    }
                }

                Text("Option 2: Run a Recipe & Stop Manually When Full", style = MaterialTheme.typography.labelLarge, color = MutedLabel)
                recipes.take(4).forEach { recipe ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, HairlineBorder),
                        color = LightSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onStartWithRecipe(recipe)
                                onDismiss()
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(recipe.name, fontWeight = FontWeight.SemiBold, color = CharcoalText)
                                Text(
                                    text = "${recipe.tempRangeLabel} · Raw pump ${recipe.totalRawPumpSeconds}s",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedLabel,
                                )
                            }
                            Text("Start →", color = SbOrange, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun UncalibratedBagDialog(
    bagName: String,
    recipeName: String,
    onRunFirstBagCalibration: () -> Unit,
    onRunRawSeconds: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CrispWhite,
        title = { Text("\"$bagName\" Is Not Calibrated") },
        text = {
            Text(
                "No full-bag pump benchmark has been saved for \"$bagName\" yet.\nRun a First-Bag Manual Calibration with \"$recipeName\", or run using the recipe's raw unscaled seconds.",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onRunFirstBagCalibration,
                colors = ButtonDefaults.buttonColors(containerColor = SbOrange),
            ) {
                Text("Calibrate First Bag")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onRunRawSeconds) {
                    Text("Use Raw Seconds")
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = MutedLabel)
                }
            }
        },
    )
}

@Composable
fun ManualStopBenchmarkDialog(
    prompt: PendingCalibrationPrompt,
    onConfirmUpdate: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CrispWhite,
        title = { Text("Update Bag Capacity Benchmark?") },
        text = {
            Text(
                "Pumped ${RecipeExecutionEngine.formatSec(prompt.measuredPumpSec)}s total during this run. Save this as the new full-bag benchmark for \"${prompt.bagName}\"?",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmUpdate,
                colors = ButtonDefaults.buttonColors(containerColor = SbOrange),
            ) {
                Text("Update Benchmark")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Keep Current", color = MutedLabel)
            }
        },
    )
}

@Composable
fun AddOrRenameBagDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CrispWhite,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Bag name (e.g. XL Bag, Party Bag)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.trim().isNotEmpty()) {
                        onConfirm(name.trim())
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = SbOrange),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun SaveFavoriteSlotDialog(
    recipeName: String,
    currentSlot: Int?,
    existingFavorites: Map<Int, Recipe>,
    onSave: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedSlot by remember { mutableStateOf(currentSlot) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CrispWhite,
        title = { Text("Save \"$recipeName\"") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Choose a Dashboard quick-launch slot (Favorite 1–3):",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedLabel,
                )
                listOf(1, 2, 3).forEach { slot ->
                    val occupied = existingFavorites[slot]
                    val isSelected = selectedSlot == slot
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) SbOrangeTint else LightSurface,
                        border = BorderStroke(1.5.dp, if (isSelected) SbOrange else HairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedSlot = slot },
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text("Favorite $slot", fontWeight = FontWeight.Bold, color = CharcoalText)
                                Text(
                                    text = occupied?.let { "Currently: ${it.name} (will replace)" } ?: "Empty slot",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedLabel,
                                )
                            }
                            if (isSelected) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SbOrange)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selectedSlot == null) SbOrangeTint else LightSurface,
                    border = BorderStroke(1.5.dp, if (selectedSlot == null) SbOrange else HairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedSlot = null },
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Save to custom list only (no slot)", color = CharcoalText)
                        if (selectedSlot == null) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SbOrange)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(selectedSlot)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = SbOrange),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
