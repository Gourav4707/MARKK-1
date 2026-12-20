package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.db.MemoryEntity
import com.example.domain.model.MemoryCategory
import com.example.ui.components.GlassPanel
import com.example.ui.components.HudBackground
import com.example.ui.components.HudTopBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.DimLabel
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.MutedBlueGrey
import com.example.ui.theme.PanelElevated
import com.example.ui.theme.SteelBlue
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VoidNavy
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun MemoryDashboardScreen(
    memories: List<MemoryEntity>,
    onBack: () -> Unit,
    onSaveMemory: (MemoryEntity) -> Unit,
    onDeleteMemory: (Int) -> Unit,
    onExportJson: () -> String
) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var editingMemory by remember { mutableStateOf<MemoryEntity?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    val filtered = remember(memories, search) {
        if (search.isBlank()) memories
        else memories.filter {
            it.title.contains(search, true) ||
                it.content.contains(search, true) ||
                it.category.contains(search, true)
        }
    }

    HudBackground(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        editingMemory = null
                        showDialog = true
                    },
                    shape = CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp),
                    containerColor = ElectricCyan,
                    contentColor = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier.testTag("memory_add_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add memory")
                }
            }
        ) { inner ->
            Column(modifier = Modifier.fillMaxSize().padding(inner)) {
                HudTopBar(
                    title = "Memory Core",
                    subtitle = "KNOWLEDGE GRAPH // ${memories.count { it.approvedByUser }} ACTIVE NODES",
                    moduleCode = "MEM",
                    onBack = onBack,
                    actions = {
                        IconButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/json"
                                    putExtra(Intent.EXTRA_TEXT, onExportJson())
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Export FRIDAY Data"))
                            },
                            modifier = Modifier.testTag("memory_export_btn")
                        ) {
                            Icon(Icons.Default.IosShare, contentDescription = "Export memories JSON", tint = ElectricCyan)
                        }
                    }
                )

                LazyColumn(
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Interactive Knowledge Node Topology Canvas
                    item {
                        GlassPanel(headerCode = "KNOWLEDGE.TOPOLOGY // LIVE NODES", modifier = Modifier.fillMaxWidth()) {
                            MemoryKnowledgeGraphCanvas(
                                memories = memories,
                                modifier = Modifier.fillMaxWidth().height(154.dp)
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("NODES: ${memories.size}", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                                Text("APPROVED: ${memories.count { it.approvedByUser }}", style = MaterialTheme.typography.labelSmall, color = VerifiedEmerald)
                                Text("LOCAL ROOM DB", style = MaterialTheme.typography.labelSmall, color = DimLabel)
                            }
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MutedBlueGrey) },
                            placeholder = { Text("Query knowledge nodes…", style = MaterialTheme.typography.labelMedium, color = DimLabel) },
                            singleLine = true,
                            shape = CutCornerShape(4.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricCyan,
                                unfocusedBorderColor = HairlineSlate
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (filtered.isEmpty()) {
                        item {
                            GlassPanel(headerCode = "NO.RECORDS", modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    "FRIDAY never silently stores sensitive personal data. Tap + to link approved facts, preferences, or say \"Remember that ...\".",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MutedBlueGrey
                                )
                            }
                        }
                    }

                    items(filtered, key = { it.id }) { mem ->
                        GlassPanel(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                editingMemory = mem
                                showDialog = true
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusPill(
                                    label = mem.category.uppercase(),
                                    color = if (mem.approvedByUser) VerifiedEmerald else MutedBlueGrey
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(
                                        checked = mem.approvedByUser,
                                        onCheckedChange = { onSaveMemory(mem.copy(approvedByUser = it)) }
                                    )
                                    IconButton(onClick = { onDeleteMemory(mem.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete memory", tint = DimLabel)
                                    }
                                }
                            }
                            Text(mem.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                            Spacer(Modifier.height(2.dp))
                            Text(mem.content, style = MaterialTheme.typography.bodyMedium, color = MutedBlueGrey)
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        MemoryEditDialog(
            initial = editingMemory,
            onDismiss = { showDialog = false },
            onSave = {
                onSaveMemory(it)
                showDialog = false
            }
        )
    }
}

@Composable
private fun MemoryKnowledgeGraphCanvas(
    memories: List<MemoryEntity>,
    modifier: Modifier = Modifier
) {
    val hubCategories = listOf("Preferences", "Important Facts", "Projects", "Custom Instructions")
    Canvas(
        modifier = modifier
            .background(VoidNavy.copy(alpha = 0.6f))
            .border(0.75.dp, HairlineSlate)
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val hubRadius = minOf(size.width, size.height) * 0.34f

        // Background concentric coordinate rings
        drawCircle(HairlineSlate.copy(alpha = 0.45f), hubRadius * 0.65f, Offset(cx, cy), style = Stroke(0.8f))
        drawCircle(HairlineSlate.copy(alpha = 0.35f), hubRadius * 1.18f, Offset(cx, cy), style = Stroke(0.7f))

        val hubPoints = hubCategories.mapIndexed { idx, _ ->
            val angle = (idx * (360.0 / hubCategories.size) - 45.0) * (PI / 180.0)
            Offset(cx + cos(angle).toFloat() * hubRadius * 1.15f, cy + sin(angle).toFloat() * hubRadius)
        }

        // Hub links to central core
        hubPoints.forEachIndexed { idx, pt ->
            val count = memories.count { it.category.equals(hubCategories[idx], ignoreCase = true) }
            drawLine(
                color = if (count > 0) ElectricCyan.copy(alpha = 0.6f) else SteelBlue.copy(alpha = 0.3f),
                start = Offset(cx, cy),
                end = pt,
                strokeWidth = if (count > 0) 1.5f else 0.9f
            )
            // Memory satellite nodes around active hub
            val satNodes = memories.filter { it.category.equals(hubCategories[idx], ignoreCase = true) }.take(6)
            satNodes.forEachIndexed { sIdx, node ->
                val satAngle = (sIdx * 55.0 + idx * 30.0) * (PI / 180.0)
                val satPt = Offset(pt.x + cos(satAngle).toFloat() * 24.dp.toPx(), pt.y + sin(satAngle).toFloat() * 18.dp.toPx())
                drawLine(
                    color = (if (node.approvedByUser) VerifiedEmerald else MutedBlueGrey).copy(alpha = 0.55f),
                    start = pt,
                    end = satPt,
                    strokeWidth = 0.9f
                )
                drawCircle(
                    color = if (node.approvedByUser) VerifiedEmerald else MutedBlueGrey,
                    radius = 3.5.dp.toPx(),
                    center = satPt
                )
            }
            // Hub marker square
            drawRect(
                color = if (count > 0) ElectricCyan else SteelBlue,
                topLeft = Offset(pt.x - 4.5.dp.toPx(), pt.y - 4.5.dp.toPx()),
                size = androidx.compose.ui.geometry.Size(9.dp.toPx(), 9.dp.toPx())
            )
        }

        // Central core node
        drawCircle(ElectricCyan.copy(alpha = 0.22f), 11.dp.toPx(), Offset(cx, cy))
        drawCircle(ElectricCyan, 5.dp.toPx(), Offset(cx, cy))
    }
}

@Composable
private fun MemoryEditDialog(
    initial: MemoryEntity?,
    onDismiss: () -> Unit,
    onSave: (MemoryEntity) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var content by remember { mutableStateOf(initial?.content.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category ?: MemoryCategory.PREFERENCES.label) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = CutCornerShape(topEnd = 14.dp, bottomStart = 14.dp),
        containerColor = PanelElevated,
        title = { Text(if (initial == null) "LINK KNOWLEDGE NODE" else "EDIT NODE", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(MemoryCategory.PREFERENCES, MemoryCategory.FACTS, MemoryCategory.PROJECTS).forEach { cat ->
                        FilterChip(
                            selected = category == cat.label,
                            onClick = { category = cat.label },
                            label = { Text(cat.label.take(6).uppercase(), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Node Key") },
                    singleLine = true,
                    shape = CutCornerShape(4.dp),
                    modifier = Modifier.fillMaxWidth().testTag("memory_title_input")
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Payload") },
                    minLines = 2,
                    shape = CutCornerShape(4.dp),
                    modifier = Modifier.fillMaxWidth().testTag("memory_content_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank() && content.isNotBlank()) {
                        onSave(
                            (initial ?: MemoryEntity(category = category, title = title, content = content))
                                .copy(category = category, title = title.trim(), content = content.trim())
                        )
                    }
                },
                shape = CutCornerShape(4.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = androidx.compose.ui.graphics.Color.White),
                modifier = Modifier.testTag("memory_save_btn")
            ) { Text("COMMIT") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ABORT", color = MutedBlueGrey) }
        }
    )
}
