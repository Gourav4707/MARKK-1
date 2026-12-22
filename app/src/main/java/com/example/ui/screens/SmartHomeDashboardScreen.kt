package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.iot.SmartHomeRegistry
import com.example.ui.components.GlassPanel
import com.example.ui.components.HudBackground
import com.example.ui.components.HudTopBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.MutedBlueGrey
import com.example.ui.theme.VerifiedEmerald

@Composable
fun SmartHomeDashboardScreen(
    onToggleDevice: (String, Boolean) -> Unit
) {
    val devices = remember { SmartHomeRegistry.initialDevices }

    HudBackground(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            HudTopBar(title = "Smart Home IoT", subtitle = "STARK IOT TELEMETRY & CONTROL HUB", moduleCode = "IOT")
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    GlassPanel(headerCode = "IOT.STATUS // MESH NETWORK", modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            StatusPill("MESH: SECURE 5G", VerifiedEmerald)
                            StatusPill("NODES: 5 ONLINE", ElectricCyan)
                        }
                    }
                }

                items(devices, key = { it.deviceId }) { device ->
                    GlassPanel(headerCode = "ROOM // ${device.room.uppercase()}", modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(device.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                                Spacer(Modifier.height(2.dp))
                                Text(device.valueLabel, style = MaterialTheme.typography.bodyMedium, color = MutedBlueGrey)
                            }
                            Switch(
                                checked = device.state.isOn || device.state.locked,
                                onCheckedChange = { checked ->
                                    onToggleDevice(device.deviceId, checked)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = ElectricCyan,
                                    checkedTrackColor = ElectricCyan.copy(alpha = 0.3f)
                                ),
                                modifier = Modifier.testTag("iot_switch_${device.deviceId}")
                            )
                        }
                    }
                }
            }
        }
    }
}
