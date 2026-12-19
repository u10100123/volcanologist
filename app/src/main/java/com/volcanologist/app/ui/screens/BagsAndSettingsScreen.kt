package com.volcanologist.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.volcanologist.app.ble.VolcanoDeviceState
import com.volcanologist.app.engine.RecipeExecutionEngine
import com.volcanologist.app.model.BagProfile
import com.volcanologist.app.model.PersistedAppState
import com.volcanologist.app.ui.components.AddOrRenameBagDialog
import com.volcanologist.app.ui.theme.CharcoalText
import com.volcanologist.app.ui.theme.CrispWhite
import com.volcanologist.app.ui.theme.DangerRed
import com.volcanologist.app.ui.theme.HairlineBorder
import com.volcanologist.app.ui.theme.LightSurface
import com.volcanologist.app.ui.theme.MutedLabel
import com.volcanologist.app.ui.theme.SbOrange
import com.volcanologist.app.ui.theme.SbOrangeBorder
import com.volcanologist.app.ui.theme.SbOrangeTint
import com.volcanologist.app.ui.theme.TabularNumberStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun BagsAndSettingsScreen(
    persistedState: PersistedAppState,
    deviceState: VolcanoDeviceState,
    onSelectBag: (String) -> Unit,
    onAddBag: (String) -> Unit,
    onRenameBag: (String, String) -> Unit,
    onDeleteBag: (String) -> Unit,
    onResetBagCalibration: (String) -> Unit,
    onUpdateBagCapacityFactor: (String, Int) -> Unit,
    onSetMockMode: (Boolean) -> Unit,
    onSimulateMockDisconnect: () -> Unit,
    onSetKeepScreenOn: (Boolean) -> Unit,
    onSetTurnOffHeaterAfterFinish: (Boolean) -> Unit,
    onOpenBleDialog: () -> Unit,
) {
    var showAddBag by remember { mutableStateOf(false) }
    var renamingBag by remember { mutableStateOf<BagProfile?>(null) }
    val dateFormat = remember { SimpleDateFormat("MM/dd HH:mm", Locale.TAIWAN) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CrispWhite),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("袋子容量管理（Bag Profiles）", style = MaterialTheme.typography.titleMedium, color = CharcoalText)
                OutlinedButton(
                    onClick = { showAddBag = true },
                    border = BorderStroke(1.dp, SbOrange),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = SbOrange, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("新增袋子", color = SbOrange)
                }
            }
        }

        // Bag cards
        items(persistedState.bags.size) { index ->
            val bag = persistedState.bags[index]
            val isSelected = bag.id == persistedState.selectedBagId
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isSelected) SbOrangeTint else LightSurface,
                border = BorderStroke(1.dp, if (isSelected) SbOrange else HairlineBorder),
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
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(bag.name, style = MaterialTheme.typography.titleMedium, color = CharcoalText)
                                if (isSelected) {
                                    Spacer(Modifier.width(8.dp))
                                    Surface(color = SbOrange, shape = RoundedCornerShape(6.dp)) {
                                        Text(
                                            "目前使用中",
                                            color = CrispWhite,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                            val calibStr = if (bag.calibratedPumpSec != null) {
                                val timeStr = bag.lastCalibratedAtMillis?.let { " · 校正於 ${dateFormat.format(Date(it))}" } ?: ""
                                "滿袋基準：${RecipeExecutionEngine.formatSec(bag.calibratedPumpSec)}s$timeStr"
                            } else {
                                "尚未校正（請回主控台執行第一袋手動按停校正）"
                            }
                            Text(
                                text = calibStr,
                                style = TabularNumberStyle.copy(fontSize = 12.sp, color = MutedLabel),
                            )
                        }

                        Row {
                            IconButton(onClick = { renamingBag = bag }) {
                                Icon(Icons.Default.Edit, contentDescription = "重新命名", tint = MutedLabel)
                            }
                            if (persistedState.bags.size > 1) {
                                IconButton(onClick = { onDeleteBag(bag.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "刪除", tint = DangerRed)
                                }
                            }
                        }
                    }

                    // Global capacity tuning factor (85% - 105%)
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("容量係數微調（因應填料鬆緊）", style = MaterialTheme.typography.bodySmall, color = MutedLabel)
                            val effectiveLabel = bag.effectiveTargetPumpSec?.let {
                                " → ${RecipeExecutionEngine.formatSec(it)}s"
                            } ?: ""
                            Text(
                                text = "${bag.capacityFactorPercent}%$effectiveLabel",
                                style = TabularNumberStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SbOrange),
                            )
                        }
                        Slider(
                            value = bag.capacityFactorPercent.toFloat(),
                            onValueChange = { onUpdateBagCapacityFactor(bag.id, it.roundToInt()) },
                            valueRange = 85f..105f,
                            steps = 19,
                            colors = SliderDefaults.colors(
                                thumbColor = SbOrange,
                                activeTrackColor = SbOrange,
                            ),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        if (!isSelected) {
                            TextButton(onClick = { onSelectBag(bag.id) }) {
                                Text("切換為目前袋子", color = SbOrange)
                            }
                        } else {
                            Spacer(Modifier.width(1.dp))
                        }
                        if (bag.isCalibrated) {
                            TextButton(onClick = { onResetBagCalibration(bag.id) }) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = MutedLabel)
                                Spacer(Modifier.width(4.dp))
                                Text("清除校正基準", color = MutedLabel)
                            }
                        }
                    }
                }
            }
        }

        // Settings Card
        item {
            Spacer(Modifier.height(4.dp))
            Text("藍牙與系統設定", style = MaterialTheme.typography.titleMedium, color = CharcoalText)
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = LightSurface,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingSwitchRow(
                        title = "模擬器模式（Mock BLE）",
                        subtitle = "無實體 Volcano Hybrid 時啟用，完整測試升溫、第一袋校正與等比例縮放",
                        checked = persistedState.settings.useMockMode,
                        onCheckedChange = onSetMockMode,
                    )

                    if (persistedState.settings.useMockMode) {
                        OutlinedButton(
                            onClick = onSimulateMockDisconnect,
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, DangerRed),
                        ) {
                            Text("測試「藍牙意外斷線與自動重連」警示", color = DangerRed)
                        }
                    }

                    HorizontalDivider(color = HairlineBorder)

                    SettingSwitchRow(
                        title = "執行中保持螢幕常亮",
                        subtitle = "防止操作或目視滿袋時螢幕自動休眠",
                        checked = persistedState.settings.keepScreenOn,
                        onCheckedChange = onSetKeepScreenOn,
                    )

                    HorizontalDivider(color = HairlineBorder)

                    SettingSwitchRow(
                        title = "滿袋完成後自動關閉加熱器",
                        subtitle = "預設維持加熱器溫度以利連續充下一袋；開啟則完成後自動關加熱",
                        checked = persistedState.settings.turnOffHeaterAfterFinish,
                        onCheckedChange = onSetTurnOffHeaterAfterFinish,
                    )

                    HorizontalDivider(color = HairlineBorder)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("藍牙裝置資訊", fontWeight = FontWeight.SemiBold, color = CharcoalText)
                            Text(
                                text = if (deviceState.isConnected) {
                                    "${deviceState.deviceName} · FW ${deviceState.firmwareVersion ?: "--"}"
                                } else {
                                    "目前未連線"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedLabel,
                            )
                        }
                        Button(
                            onClick = onOpenBleDialog,
                            colors = ButtonDefaults.buttonColors(containerColor = SbOrange),
                        ) {
                            Text("掃描連線")
                        }
                    }
                }
            }
        }

        // Samsung Galaxy A17 One UI background protection tip
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SbOrangeTint,
                border = BorderStroke(1.dp, SbOrangeBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Samsung Galaxy A17 / One UI 背景防斷線建議",
                        style = MaterialTheme.typography.titleSmall,
                        color = CharcoalText,
                    )
                    Text(
                        "請至手機「設定 → 應用程式 → Volcano 控溫儀 → 電池」選擇「不受限制」，即可避免鎖屏時 One UI 省電機制中斷藍牙與打氣計時。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedLabel,
                    )
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showAddBag) {
        AddOrRenameBagDialog(
            title = "新增袋子尺寸",
            initialName = "",
            confirmLabel = "新增",
            onConfirm = onAddBag,
            onDismiss = { showAddBag = false },
        )
    }

    renamingBag?.let { bag ->
        AddOrRenameBagDialog(
            title = "重新命名袋子",
            initialName = bag.name,
            confirmLabel = "儲存",
            onConfirm = { newName -> onRenameBag(bag.id, newName) },
            onDismiss = { renamingBag = null },
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = CharcoalText)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MutedLabel)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = CrispWhite,
                checkedTrackColor = SbOrange,
            ),
        )
    }
}
