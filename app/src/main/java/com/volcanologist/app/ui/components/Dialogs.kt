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
                    text = if (deviceState.isMockMode) "模擬器裝置連線" else "藍牙連線 Volcano Hybrid",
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
                                    text = "已連線 · ${deviceState.deviceAddress ?: ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SuccessGreen,
                                )
                            }
                            TextButton(onClick = onDisconnect) {
                                Text("中斷連線", color = MaterialTheme.colorScheme.error)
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
                    Text("附近裝置", style = MaterialTheme.typography.labelLarge, color = MutedLabel)
                    TextButton(onClick = onStartScan) {
                        if (deviceState.connectionStatus == ConnectionStatus.SCANNING) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = SbOrange,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("掃描中…")
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("重新掃描")
                        }
                    }
                }

                if (scannedDevices.isEmpty()) {
                    Text(
                        text = "尚未發現 S&B VOLCANO 裝置。\n請確認機器已通電開啟藍牙，或先使用「模擬器模式」測試。",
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
                        Text("沒有實體機器？切換模擬器模式並連線")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("關閉") }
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
            Text("第一袋手動校正：${bag.name}", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "只累計「氣泵開啟」的實際秒數（自動排除升溫與等待）。目視袋子充滿時按下「滿袋停止」即可寫入基準。",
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
                        Text("方式一：單溫直吹校正", fontWeight = FontWeight.SemiBold, color = CharcoalText)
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
                            Text("開始單溫直吹校正")
                        }
                    }
                }

                Text("方式二：跑任一 Recipe 並由手動按停收尾", style = MaterialTheme.typography.labelLarge, color = MutedLabel)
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
                                    text = "${recipe.tempRangeLabel} · 原始打氣 ${recipe.totalRawPumpSeconds}s",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedLabel,
                                )
                            }
                            Text("啟動 →", color = SbOrange, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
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
        title = { Text("「$bagName」尚未校正容量") },
        text = {
            Text(
                "尚未記錄「$bagName」的滿袋打氣基準秒數。\n建議先用「$recipeName」執行一次第一袋手動校正，或直接以 Recipe 原始秒數執行。",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onRunFirstBagCalibration,
                colors = ButtonDefaults.buttonColors(containerColor = SbOrange),
            ) {
                Text("跑第一袋手動校正")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onRunRawSeconds) {
                    Text("用原始秒數執行")
                }
                TextButton(onClick = onDismiss) {
                    Text("取消", color = MutedLabel)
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
        title = { Text("更新袋子容量基準？") },
        text = {
            Text(
                "本次累計打氣 ${RecipeExecutionEngine.formatSec(prompt.measuredPumpSec)} 秒，要更新為「${prompt.bagName}」的新基準嗎？",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmUpdate,
                colors = ButtonDefaults.buttonColors(containerColor = SbOrange),
            ) {
                Text("更新基準")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("維持原基準", color = MutedLabel)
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
                label = { Text("袋子名稱（例如：特大袋、短袋）") },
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
            TextButton(onClick = onDismiss) { Text("取消") }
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
        title = { Text("儲存「$recipeName」") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "選擇要綁定的主畫面最愛槽位（最愛 1–3）：",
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
                                Text("最愛 $slot", fontWeight = FontWeight.Bold, color = CharcoalText)
                                Text(
                                    text = occupied?.let { "目前：${it.name}（將覆蓋槽位）" } ?: "空槽位",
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
                        Text("僅儲存至自訂列表（不綁定槽位）", color = CharcoalText)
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
                Text("確認儲存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
