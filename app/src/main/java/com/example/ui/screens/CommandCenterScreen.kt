package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.db.ReminderTaskEntity
import com.example.domain.model.DeviceExecutionState
import com.example.domain.model.FridayActionCatalog
import com.example.ui.components.GlassPanel
import com.example.ui.components.HudBackground
import com.example.ui.components.HudTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.TechKey
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonDenied
import com.example.ui.theme.DimLabel
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.MutedBlueGrey
import com.example.ui.theme.PanelElevated
import com.example.ui.theme.VerifiedEmerald

@Composable
fun CommandCenterScreen(
    tasks: List<ReminderTaskEntity>,
    isOnline: Boolean,
    executionState: DeviceExecutionState,
    totalTokens: Long,
    isAppInstalled: (String) -> Boolean,
    onQuickAction: (pkg: String, actionId: String, query: String, durationSeconds: Int?, alarmHour: Int?, alarmMinute: Int?, label: String) -> Unit,
    onAddTask: (String, String) -> Unit,
    onToggleTask: (Int, Boolean) -> Unit,
    onDeleteTask: (Int) -> Unit,
    onOpenMemory: () -> Unit,
    onOpenVision: () -> Unit,
    onOpenAccessControl: () -> Unit,
    onOpenAnalytics: () -> Unit = {}
) {
    var newItemText by remember { mutableStateOf("") }
    var selectedKind by remember { mutableStateOf("TASK") }
    var mapsQuery by remember { mutableStateOf("") }

    val spotifyInstalled = isAppInstalled(FridayActionCatalog.PKG_SPOTIFY)
    val youtubeInstalled = isAppInstalled(FridayActionCatalog.PKG_YOUTUBE)
    val mapsInstalled = isAppInstalled(FridayActionCatalog.PKG_MAPS)

    HudBackground(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            HudTopBar(title = "Command Center", subtitle = "TACTICAL OPERATIONS CONSOLE", moduleCode = "OPS")
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Live System Matrix Telemetry
                item {
                    GlassPanel(headerCode = "SYS.DIAGNOSTICS // LIVE", modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TelemetryCell("NETWORK", if (isOnline) "ONLINE" else "OFFLINE", if (isOnline) VerifiedEmerald else AmberWarning, Modifier.weight(1f))
                            TelemetryCell("LOCK STATE", if (executionState == DeviceExecutionState.UNLOCKED) "OPEN" else "SAFE", if (executionState == DeviceExecutionState.UNLOCKED) ElectricCyan else AmberWarning, Modifier.weight(1f))
                            TelemetryCell("TOKENS", "$totalTokens", ElectricCyan, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(thickness = 0.75.dp, color = HairlineSlate)
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TelemetryCell("SPOTIFY", if (spotifyInstalled) "READY" else "ABSENT", if (spotifyInstalled) VerifiedEmerald else AmberWarning, Modifier.weight(1f))
                            TelemetryCell("YOUTUBE", if (youtubeInstalled) "READY" else "ABSENT", if (youtubeInstalled) VerifiedEmerald else AmberWarning, Modifier.weight(1f))
                            TelemetryCell("MAPS", if (mapsInstalled) "READY" else "ABSENT", if (mapsInstalled) VerifiedEmerald else AmberWarning, Modifier.weight(1f))
                        }
                    }
                }

                // Subsystem Route Keys
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TechKey("MEMORY", "GRAPH", onOpenMemory, modifier = Modifier.weight(1f).testTag("cc_memory_btn"))
                        TechKey("VISION", "OCR", onOpenVision, modifier = Modifier.weight(1f).testTag("cc_vision_btn"))
                        TechKey("CHARTS", "STATS", onOpenAnalytics, modifier = Modifier.weight(1f).testTag("cc_charts_btn"))
                        TechKey("SECURE", "POLICY", onOpenAccessControl, modifier = Modifier.weight(1f).testTag("cc_security_btn"))
                    }
                }

                // Media Transport Deck
                item {
                    GlassPanel(headerCode = "MEDIA.SESSION // ALLOWLIST", modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TechKey("PLAY", "SPOTIFY", {
                                onQuickAction(FridayActionCatalog.PKG_SPOTIFY, FridayActionCatalog.ACT_PLAY, "", null, null, null, "Spotify Play")
                            }, modifier = Modifier.weight(1f), active = true)
                            TechKey("PAUSE", "SESSION", {
                                onQuickAction(FridayActionCatalog.PKG_SPOTIFY, FridayActionCatalog.ACT_PAUSE, "", null, null, null, "Spotify Pause")
                            }, modifier = Modifier.weight(1f))
                            TechKey("NEXT", "SKIP", {
                                onQuickAction(FridayActionCatalog.PKG_SPOTIFY, FridayActionCatalog.ACT_NEXT, "", null, null, null, "Spotify Next")
                            }, modifier = Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TechKey("OPEN SPOTIFY", null, {
                                onQuickAction(FridayActionCatalog.PKG_SPOTIFY, FridayActionCatalog.ACT_OPEN_APP, "", null, null, null, "Open Spotify")
                            }, modifier = Modifier.weight(1f))
                            TechKey("OPEN YOUTUBE", null, {
                                onQuickAction(FridayActionCatalog.PKG_YOUTUBE, FridayActionCatalog.ACT_OPEN_APP, "", null, null, null, "Open YouTube")
                            }, modifier = Modifier.weight(1f))
                        }
                    }
                }

                // Device Hardware & Quick System Controls
                item {
                    GlassPanel(headerCode = "DEVICE.CONTROLS // HARDWARE", modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TechKey("TORCH", "TOGGLE", {
                                onQuickAction(FridayActionCatalog.PKG_SYSTEM, FridayActionCatalog.ACT_FLASHLIGHT_TOGGLE, "", null, null, null, "Toggle Flashlight")
                            }, modifier = Modifier.weight(1f).testTag("cc_torch_btn"))
                            TechKey("BATTERY", "READOUT", {
                                onQuickAction(FridayActionCatalog.PKG_SYSTEM, FridayActionCatalog.ACT_BATTERY_STATUS, "", null, null, null, "Battery Status")
                            }, modifier = Modifier.weight(1f).testTag("cc_battery_btn"))
                            TechKey("MUTE", "AUDIO", {
                                onQuickAction(FridayActionCatalog.PKG_SYSTEM, FridayActionCatalog.ACT_VOLUME_MUTE, "", null, null, null, "Mute Audio")
                            }, modifier = Modifier.weight(1f).testTag("cc_mute_btn"))
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TechKey("VOL -", "DOWN", {
                                onQuickAction(FridayActionCatalog.PKG_SYSTEM, FridayActionCatalog.ACT_VOLUME_DOWN, "", null, null, null, "Volume Down")
                            }, modifier = Modifier.weight(1f))
                            TechKey("VOL +", "UP", {
                                onQuickAction(FridayActionCatalog.PKG_SYSTEM, FridayActionCatalog.ACT_VOLUME_UP, "", null, null, null, "Volume Up")
                            }, modifier = Modifier.weight(1f))
                            TechKey("UNMUTE", "RESTORE", {
                                onQuickAction(FridayActionCatalog.PKG_SYSTEM, FridayActionCatalog.ACT_VOLUME_UNMUTE, "", null, null, null, "Unmute Audio")
                            }, modifier = Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TechKey("DIM", "BRIGHT -", {
                                onQuickAction(FridayActionCatalog.PKG_SYSTEM, FridayActionCatalog.ACT_BRIGHTNESS_DOWN, "", null, null, null, "Brightness Down")
                            }, modifier = Modifier.weight(1f))
                            TechKey("BRIGHT", "BRIGHT +", {
                                onQuickAction(FridayActionCatalog.PKG_SYSTEM, FridayActionCatalog.ACT_BRIGHTNESS_UP, "", null, null, null, "Brightness Up")
                            }, modifier = Modifier.weight(1f))
                            TechKey("DND ON", "SILENT", {
                                onQuickAction(FridayActionCatalog.PKG_SYSTEM, FridayActionCatalog.ACT_DND_ON, "", null, null, null, "Enable DND")
                            }, modifier = Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TechKey("DND OFF", "NOTIFY", {
                                onQuickAction(FridayActionCatalog.PKG_SYSTEM, FridayActionCatalog.ACT_DND_OFF, "", null, null, null, "Disable DND")
                            }, modifier = Modifier.weight(1f))
                            TechKey("WI-FI", "PANEL", {
                                onQuickAction(FridayActionCatalog.PKG_SYSTEM, FridayActionCatalog.ACT_WIFI_SETTINGS, "", null, null, null, "Wi-Fi Settings")
                            }, modifier = Modifier.weight(1f).testTag("cc_wifi_btn"))
                            TechKey("BT", "DEVICES", {
                                onQuickAction(FridayActionCatalog.PKG_SYSTEM, FridayActionCatalog.ACT_BLUETOOTH_SETTINGS, "", null, null, null, "Bluetooth Settings")
                            }, modifier = Modifier.weight(1f).testTag("cc_bt_btn"))
                        }
                    }
                }

                // Navigation & Clock Dispatch
                item {
                    GlassPanel(headerCode = "NAV.DISPATCH // CLOCK", modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = mapsQuery,
                            onValueChange = { mapsQuery = it },
                            placeholder = { Text("Vector destination / place…", style = MaterialTheme.typography.labelMedium, color = DimLabel) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("cc_maps_input"),
                            shape = CutCornerShape(4.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricCyan,
                                unfocusedBorderColor = HairlineSlate
                            )
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TechKey("NAVIGATE", "MAPS", {
                                onQuickAction(
                                    FridayActionCatalog.PKG_MAPS,
                                    FridayActionCatalog.ACT_NAVIGATE,
                                    mapsQuery.ifBlank { "nearest coffee" },
                                    null, null, null,
                                    "Navigate ${mapsQuery.ifBlank { "nearest coffee" }}"
                                )
                            }, modifier = Modifier.weight(1f), active = true)
                            TechKey("05:00", "TIMER", {
                                onQuickAction(FridayActionCatalog.PKG_SYSTEM, FridayActionCatalog.ACT_SET_TIMER, "FRIDAY Timer", 300, null, null, "5m Timer")
                            }, modifier = Modifier.weight(1f))
                            TechKey("07:00", "ALARM", {
                                onQuickAction(FridayActionCatalog.PKG_SYSTEM, FridayActionCatalog.ACT_SET_ALARM, "Wake up", null, 7, 0, "7 AM Alarm")
                            }, modifier = Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        // Default-deny verification trigger
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(CrimsonDenied.copy(alpha = 0.08f), CutCornerShape(3.dp))
                                .border(0.75.dp, CrimsonDenied.copy(alpha = 0.45f), CutCornerShape(3.dp))
                                .clickable {
                                    onQuickAction("com.whatsapp", FridayActionCatalog.ACT_SEND_MESSAGE, "Probe", null, null, null, "Default-Deny Probe")
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp)
                                .testTag("cc_test_default_deny"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("RUN DEFAULT-DENY PROBE (UNAUTHORIZED APP)", style = MaterialTheme.typography.labelSmall, color = CrimsonDenied)
                            Text("TEST →", style = MaterialTheme.typography.labelSmall, color = CrimsonDenied)
                        }
                    }
                }

                // Task / Reminder / Note Ledger
                item {
                    GlassPanel(headerCode = "OPS.LEDGER // TASKS & NOTES", modifier = Modifier.fillMaxWidth()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("TASK", "REMINDER", "NOTE").forEach { kind ->
                                val active = selectedKind == kind
                                Box(
                                    modifier = Modifier
                                        .background(if (active) ElectricCyan.copy(alpha = 0.16f) else PanelElevated, CutCornerShape(3.dp))
                                        .border(0.75.dp, if (active) ElectricCyan else HairlineSlate, CutCornerShape(3.dp))
                                        .clickable { selectedKind = kind }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(kind, style = MaterialTheme.typography.labelSmall, color = if (active) ElectricCyan else MutedBlueGrey)
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = newItemText,
                                onValueChange = { newItemText = it },
                                placeholder = { Text("Log new $selectedKind…", style = MaterialTheme.typography.labelMedium, color = DimLabel) },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("cc_task_input"),
                                shape = CutCornerShape(4.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ElectricCyan,
                                    unfocusedBorderColor = HairlineSlate
                                )
                            )
                            Box(
                                modifier = Modifier
                                    .height(52.dp)
                                    .background(ElectricCyan.copy(alpha = 0.16f), CutCornerShape(topEnd = 6.dp, bottomStart = 6.dp))
                                    .border(0.9.dp, ElectricCyan, CutCornerShape(topEnd = 6.dp, bottomStart = 6.dp))
                                    .clickable {
                                        if (newItemText.isNotBlank()) {
                                            onAddTask(newItemText, selectedKind)
                                            newItemText = ""
                                        }
                                    }
                                    .padding(horizontal = 14.dp)
                                    .testTag("cc_task_add_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Add", tint = ElectricCyan)
                            }
                        }
                    }
                }

                if (tasks.isEmpty()) {
                    item {
                        Text(
                            "// LEDGER EMPTY. ADD A LOCAL TASK, REMINDER, OR NOTE ABOVE.",
                            style = MaterialTheme.typography.labelSmall,
                            color = DimLabel
                        )
                    }
                } else {
                    items(tasks, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(PanelElevated.copy(alpha = 0.45f), CutCornerShape(topEnd = 4.dp, bottomStart = 4.dp))
                                .border(0.75.dp, HairlineSlate, CutCornerShape(topEnd = 4.dp, bottomStart = 4.dp))
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { onToggleTask(item.id, !item.completed) }) {
                                Icon(
                                    imageVector = if (item.completed) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                    contentDescription = "Toggle completion",
                                    tint = if (item.completed) VerifiedEmerald else MutedBlueGrey
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                StatusPill(item.kind, if (item.completed) VerifiedEmerald else ElectricCyan, showDot = false)
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    item.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (item.completed) MutedBlueGrey else MaterialTheme.colorScheme.onBackground
                                )
                            }
                            IconButton(onClick = { onDeleteTask(item.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete item", tint = DimLabel)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryCell(label: String, value: String, valueColor: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = DimLabel)
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.labelLarge, color = valueColor)
    }
}
