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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.data.db.PermissionAuditEntity
import com.example.data.db.TaskHistoryEntity
import com.example.domain.model.FridayAnalyticsCalculator
import com.example.ui.components.AppUsageBreakdownBars
import com.example.ui.components.DailyActivityBarChart
import com.example.ui.components.GlassPanel
import com.example.ui.components.HudBackground
import com.example.ui.components.HudTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.SuccessRateDonutChart
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonDenied
import com.example.ui.theme.DimLabel
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MutedBlueGrey
import com.example.ui.theme.VerifiedEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class AuditTab { CHARTS, ACTIONS, PERMISSIONS }

@Composable
fun TaskHistoryScreen(
    tasks: List<TaskHistoryEntity>,
    auditLog: List<PermissionAuditEntity>,
    onBack: () -> Unit,
    onClearTasks: () -> Unit,
    onClearAudit: () -> Unit
) {
    var activeTab by remember { mutableStateOf(AuditTab.CHARTS) }
    val formatter = remember { SimpleDateFormat("MMM dd · HH:mm", Locale.getDefault()) }
    val analytics = remember(tasks, auditLog) {
        FridayAnalyticsCalculator.compute(tasks, auditLog)
    }

    HudBackground(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            HudTopBar(
                title = "Analytics & Logs",
                subtitle = when (activeTab) {
                    AuditTab.CHARTS -> "EXECUTION SUCCESS & 7-DAY TELEMETRY"
                    AuditTab.ACTIONS -> "ACTION EXECUTION LEDGER"
                    AuditTab.PERMISSIONS -> "PERMISSION EVALUATOR LEDGER"
                },
                moduleCode = "AUD",
                onBack = onBack,
                actions = {
                    if (activeTab != AuditTab.CHARTS) {
                        IconButton(
                            onClick = {
                                if (activeTab == AuditTab.PERMISSIONS) onClearAudit() else onClearTasks()
                            }
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear log", tint = MutedBlueGrey)
                        }
                    }
                }
            )
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = activeTab == AuditTab.CHARTS,
                    onClick = { activeTab = AuditTab.CHARTS },
                    label = { Text("Charts") },
                    modifier = Modifier.testTag("audit_tab_charts")
                )
                FilterChip(
                    selected = activeTab == AuditTab.ACTIONS,
                    onClick = { activeTab = AuditTab.ACTIONS },
                    label = { Text("Actions (${tasks.size})") },
                    modifier = Modifier.testTag("audit_tab_actions")
                )
                FilterChip(
                    selected = activeTab == AuditTab.PERMISSIONS,
                    onClick = { activeTab = AuditTab.PERMISSIONS },
                    label = { Text("Perms (${auditLog.size})") },
                    modifier = Modifier.testTag("audit_tab_permissions")
                )
            }

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (activeTab) {
                    AuditTab.CHARTS -> {
                        // KPI Overview Row
                        item {
                            GlassPanel(headerCode = "TELEMETRY.SUMMARY // LIVE ROOM DATA", modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    AnalyticsStatTile("TOTAL CMD", "${analytics.totalCommands}", ElectricCyan, Modifier.weight(1f))
                                    AnalyticsStatTile("SUCCESS RATE", "${analytics.successRatePercent}%", VerifiedEmerald, Modifier.weight(1f))
                                    AnalyticsStatTile("BLOCKED", "${analytics.blockedOrFailedCount}", CrimsonDenied, Modifier.weight(1f))
                                    AnalyticsStatTile("AUDIT", "${analytics.totalAuditEvents}", AmberWarning, Modifier.weight(1f))
                                }
                            }
                        }

                        // Execution Success Rate Donut Gauge
                        item {
                            GlassPanel(headerCode = "EXECUTION.RATE // OUTCOME SPLIT", modifier = Modifier.fillMaxWidth()) {
                                SuccessRateDonutChart(summary = analytics)
                                if (analytics.totalCommands == 0) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = "Run a voice command or Command Center control to populate live success metrics.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MutedBlueGrey
                                    )
                                }
                            }
                        }

                        // 7-Day Daily Activity Stacked Bar Chart
                        item {
                            GlassPanel(headerCode = "DAILY.ACTIVITY // LAST 7 DAYS", modifier = Modifier.fillMaxWidth()) {
                                DailyActivityBarChart(buckets = analytics.dailyActivity)
                            }
                        }

                        // Target App / Subsystem Distribution
                        item {
                            GlassPanel(headerCode = "MODULE.DISTRIBUTION // BY APP", modifier = Modifier.fillMaxWidth()) {
                                AppUsageBreakdownBars(slices = analytics.appUsage)
                            }
                        }

                        // Honest platform note about Recharts vs native Jetpack Compose Canvas
                        item {
                            Text(
                                text = "Rendered natively with Jetpack Compose Canvas (60 FPS, offline-ready). Recharts is a React web library and cannot run directly in native Android Compose.",
                                style = MaterialTheme.typography.labelSmall,
                                color = DimLabel,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }

                    AuditTab.ACTIONS -> {
                        if (tasks.isEmpty()) {
                            item {
                                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                                    Text("No executed commands recorded yet.", color = MutedBlueGrey)
                                }
                            }
                        } else {
                            items(tasks, key = { it.id }) { item ->
                                val color = when (item.outcome) {
                                    "SUCCESS" -> VerifiedEmerald
                                    "LOCKED" -> AmberWarning
                                    "DENIED", "FAILED" -> CrimsonDenied
                                    else -> MutedBlueGrey
                                }
                                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        StatusPill(label = item.outcome, color = color)
                                        Text(formatter.format(Date(item.timestamp)), style = MaterialTheme.typography.labelSmall, color = MutedBlueGrey)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(item.commandText, style = MaterialTheme.typography.titleMedium)
                                    Text(item.reason, style = MaterialTheme.typography.bodyMedium, color = MutedBlueGrey)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "${item.targetPackage} · ${item.actionId} · locked=${item.deviceLocked}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan.copy(alpha = 0.8f)
                                    )
                                }
                            }
                        }
                    }

                    AuditTab.PERMISSIONS -> {
                        if (auditLog.isEmpty()) {
                            item {
                                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                                    Text("No permission events logged yet.", color = MutedBlueGrey)
                                }
                            }
                        } else {
                            items(auditLog, key = { it.id }) { log ->
                                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        StatusPill(
                                            label = log.event,
                                            color = if ("DENIED" in log.event || "REVOKED" in log.event) CrimsonDenied else ElectricCyan
                                        )
                                        Text(formatter.format(Date(log.timestamp)), style = MaterialTheme.typography.labelSmall, color = MutedBlueGrey)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(log.detail, style = MaterialTheme.typography.bodyMedium)
                                    Text("${log.packageName} · ${log.actionId}", style = MaterialTheme.typography.labelSmall, color = MutedBlueGrey)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyticsStatTile(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.Start) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = DimLabel, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, color = color, maxLines = 1)
    }
}
