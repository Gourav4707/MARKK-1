package com.example.ui.screens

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.components.GlassPanel
import com.example.ui.components.HudBackground
import com.example.ui.components.HudTopBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MutedBlueGrey
import com.example.ui.theme.VerifiedEmerald

data class AutomationRoutine(
    val id: String,
    val title: String,
    val trigger: String,
    val action: String,
    val enabled: Boolean
)

@Composable
fun RoutinesAutomationScreen() {
    val routines = remember {
        listOf(
            AutomationRoutine("1", "Morning Energy Briefing", "Trigger: 07:00 AM Daily", "Action: Read weather, unbolt front door, play Spotify", true),
            AutomationRoutine("2", "Night Lockdown & Security", "Trigger: Sunset / 10:30 PM", "Action: Arm perimeter cameras, lock doors, dim lights", true),
            AutomationRoutine("3", "Focus Lab Deep Work", "Trigger: When app opens or voice command", "Action: Enable DND, set thermostat to 21°C", false),
            AutomationRoutine("4", "Away Mode Power Save", "Trigger: GPS / Location exit home radius", "Action: Turn off all lights and plugs", true)
        )
    }

    HudBackground(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            HudTopBar(title = "Routines & AI Agent", subtitle = "AUTOMATED ROUTINES & PROACTIVE TRIGGERS", moduleCode = "AUTO")
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    GlassPanel(headerCode = "AGENT.ENGINE // ACTIVE RULES", modifier = Modifier.fillMaxWidth()) {
                        StatusPill("PROACTIVE ENGINE RUNNING", VerifiedEmerald)
                        Spacer(Modifier.height(6.dp))
                        Text("FRIDAY automatically executes routines based on time, location, and voice context.", style = MaterialTheme.typography.bodyMedium, color = MutedBlueGrey)
                    }
                }

                items(routines, key = { it.id }) { routine ->
                    GlassPanel(headerCode = "ROUTINE // ${routine.title.uppercase()}", modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(routine.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                                Spacer(Modifier.height(2.dp))
                                Text(routine.trigger, style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                                Spacer(Modifier.height(2.dp))
                                Text(routine.action, style = MaterialTheme.typography.bodyMedium, color = MutedBlueGrey)
                            }
                            StatusPill(if (routine.enabled) "ACTIVE" else "PAUSED", if (routine.enabled) VerifiedEmerald else MutedBlueGrey)
                        }
                    }
                }
            }
        }
    }
}
