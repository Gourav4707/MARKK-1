package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.ActionPermissionEntity
import com.example.data.db.AppPermissionEntity
import com.example.data.preferences.FridaySettings
import com.example.domain.model.AppAutomationRule
import com.example.domain.model.ControlMatrixPreset
import com.example.domain.model.DeviceExecutionState
import com.example.domain.model.FridayActionCatalog
import com.example.domain.model.FridayAutomationCatalog
import com.example.domain.model.InstalledAppInfo
import com.example.domain.model.RiskLevel
import com.example.ui.components.GlassPanel
import com.example.ui.components.HudBackground
import com.example.ui.components.HudTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.TechKey
import com.example.ui.components.TelemetryCell
import com.example.ui.components.riskColor
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonDenied
import com.example.ui.theme.DeepSpace
import com.example.ui.theme.DimLabel
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.MutedBlueGrey
import com.example.ui.theme.PanelElevated
import com.example.ui.theme.PanelGlass
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VoidNavy

private enum class MatrixCategoryFilter(val label: String, val categoryKey: String) {
    ALL("ALL APPS", "ALL"),
    GALLERY("GALLERY & PHOTOS", "GALLERY"),
    CAMERA("CAMERA & OPTICS", "CAMERA"),
    MESSAGING("MESSAGING & SMS", "MESSAGING"),
    MEDIA_SYSTEM("MEDIA & SYSTEM", "MEDIA_SYSTEM")
}

@Composable
fun AppControlMatrixScreen(
    settings: FridaySettings,
    appPermissions: List<AppPermissionEntity>,
    allActions: List<ActionPermissionEntity>,
    executionState: DeviceExecutionState,
    loadInstalledApps: suspend () -> List<InstalledAppInfo>,
    onAddInstalledApp: (InstalledAppInfo) -> Unit,
    onRemoveCustomApp: (AppPermissionEntity) -> Unit,
    onToggleApp: (AppPermissionEntity, Boolean) -> Unit,
    onToggleLocked: (AppPermissionEntity, Boolean) -> Unit,
    onRevokeAll: (AppPermissionEntity) -> Unit,
    onUpdateActionPermissionDetailed: (action: ActionPermissionEntity, enabled: Boolean, allowedWhenLocked: Boolean, requiresConfirmation: Boolean) -> Unit,
    onToggleAutomationRule: (ruleId: String, enable: Boolean) -> Unit,
    onApplyPreset: (ControlMatrixPreset) -> Unit,
    onOpenActionPermissions: (packageName: String) -> Unit,
    onBack: () -> Unit
) {
    var selectedFilter by remember { mutableStateOf(MatrixCategoryFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var showAppPicker by remember { mutableStateOf(false) }
    val expandedAppPackages = remember { mutableStateMapOf<String, Boolean>() }

    val activeRuleCount = settings.enabledAutomationRules.size
    val totalRuleCount = FridayAutomationCatalog.defaultRules.size
    val enabledAppCount = appPermissions.count { it.enabled }
    val totalAppCount = appPermissions.size

    // Determine current active preset badge
    val currentPresetBadge = when {
        !settings.lockedSafeModeEnabled && settings.requireConfirmForMedium -> ControlMatrixPreset.STRICT
        settings.lockedSafeModeEnabled && !settings.requireConfirmForMedium && activeRuleCount >= totalRuleCount -> ControlMatrixPreset.AUTONOMOUS
        else -> ControlMatrixPreset.BALANCED
    }

    // Helper to determine app category
    fun resolveCategory(pkg: String, name: String): String {
        return when {
            FridayActionCatalog.isGalleryApp(pkg, name) -> "GALLERY"
            FridayActionCatalog.isCameraApp(pkg, name) -> "CAMERA"
            FridayActionCatalog.isMessagingApp(pkg, name) -> "MESSAGING"
            pkg == FridayActionCatalog.PKG_SPOTIFY || pkg == FridayActionCatalog.PKG_YOUTUBE || pkg == FridayActionCatalog.PKG_MAPS -> "MEDIA_SYSTEM"
            pkg == FridayActionCatalog.PKG_SYSTEM -> "MEDIA_SYSTEM"
            else -> "OTHER"
        }
    }

    // Filter apps
    val filteredApps = remember(appPermissions, selectedFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        appPermissions.filter { app ->
            val cat = resolveCategory(app.packageName, app.displayName)
            val matchesFilter = when (selectedFilter) {
                MatrixCategoryFilter.ALL -> true
                MatrixCategoryFilter.GALLERY -> cat == "GALLERY"
                MatrixCategoryFilter.CAMERA -> cat == "CAMERA"
                MatrixCategoryFilter.MESSAGING -> cat == "MESSAGING"
                MatrixCategoryFilter.MEDIA_SYSTEM -> cat == "MEDIA_SYSTEM"
            }
            val matchesSearch = q.isBlank() ||
                app.displayName.lowercase().contains(q) ||
                app.packageName.lowercase().contains(q)
            matchesFilter && matchesSearch
        }
    }

    // Filter automation rules
    val filteredRules = remember(settings.enabledAutomationRules, selectedFilter) {
        FridayAutomationCatalog.defaultRules.filter { rule ->
            when (selectedFilter) {
                MatrixCategoryFilter.ALL -> true
                MatrixCategoryFilter.GALLERY -> rule.appCategory == "GALLERY"
                MatrixCategoryFilter.CAMERA -> rule.appCategory == "CAMERA"
                MatrixCategoryFilter.MESSAGING -> rule.appCategory == "MESSAGING"
                MatrixCategoryFilter.MEDIA_SYSTEM -> rule.appCategory == "MEDIA" || rule.appCategory == "SYSTEM"
            }
        }
    }

    HudBackground(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            HudTopBar(
                title = "App Control Matrix",
                subtitle = "GRANULAR PERMISSIONS & AUTOMATIONS",
                moduleCode = "MTX",
                onBack = onBack
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Matrix System Telemetry Header
                item {
                    GlassPanel(
                        headerCode = "TELEMETRY // MATRIX DEFENSE STATUS",
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TelemetryCell(
                                label = "AUTH APPS",
                                value = "$enabledAppCount / $totalAppCount",
                                valueColor = if (enabledAppCount > 0) VerifiedEmerald else CrimsonDenied,
                                modifier = Modifier.weight(1f)
                            )
                            TelemetryCell(
                                label = "RULES ACTIVE",
                                value = "$activeRuleCount / $totalRuleCount",
                                valueColor = ElectricCyan,
                                modifier = Modifier.weight(1f)
                            )
                            TelemetryCell(
                                label = "KEYGUARD",
                                value = if (executionState == DeviceExecutionState.UNLOCKED) "OPEN" else "SECURE",
                                valueColor = if (executionState == DeviceExecutionState.UNLOCKED) ElectricCyan else AmberWarning,
                                modifier = Modifier.weight(1f)
                            )
                            TelemetryCell(
                                label = "POLICY",
                                value = currentPresetBadge.name,
                                valueColor = if (currentPresetBadge == ControlMatrixPreset.STRICT) AmberWarning else ElectricCyan,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // 2. One-Tap Policy Presets
                item {
                    GlassPanel(
                        headerCode = "POLICY.PRESETS // ONE-TAP MATRIX PROFILES",
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Instantly configure defense postures across all installed apps and background automation rules.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedBlueGrey
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ControlMatrixPreset.entries.forEach { preset ->
                                val isSelected = currentPresetBadge == preset
                                PresetCard(
                                    preset = preset,
                                    isSelected = isSelected,
                                    onClick = { onApplyPreset(preset) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // 3. Category Filter Tabs & Add Installed App
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "// FILTER MATRIX SUBSYSTEMS",
                                style = MaterialTheme.typography.labelSmall,
                                color = DimLabel
                            )
                            TechKey(
                                label = "+ ADD APP",
                                subLabel = "INSTALLS",
                                onClick = { showAppPicker = true },
                                modifier = Modifier.testTag("matrix_add_app_btn"),
                                active = true
                            )
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(MatrixCategoryFilter.entries) { filter ->
                                val active = selectedFilter == filter
                                Surface(
                                    shape = CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp),
                                    color = if (active) ElectricCyan.copy(alpha = 0.2f) else PanelGlass,
                                    border = androidx.compose.foundation.BorderStroke(
                                        0.75.dp,
                                        if (active) ElectricCyan else HairlineSlate
                                    ),
                                    modifier = Modifier
                                        .clickable { selectedFilter = filter }
                                        .testTag("filter_tab_${filter.name}")
                                ) {
                                    Text(
                                        text = filter.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) ElectricCyan else MutedBlueGrey,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }

                        // Search Input
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Filter apps by name or package...") },
                            leadingIcon = {
                                Icon(Icons.Default.Search, contentDescription = null, tint = DimLabel)
                            },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear", tint = DimLabel)
                                    }
                                }
                            },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricCyan,
                                unfocusedBorderColor = HairlineSlate,
                                focusedContainerColor = PanelGlass,
                                unfocusedContainerColor = PanelGlass,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            shape = CutCornerShape(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("matrix_search_input")
                        )
                    }
                }

                // 4. Automation Rules Deck (Contextual for Selected Category)
                if (filteredRules.isNotEmpty()) {
                    item {
                        GlassPanel(
                            headerCode = "AUTOMATION.RULES // ${selectedFilter.name}",
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Configure intelligent background triggers and proactive autonomous handling for apps.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedBlueGrey
                            )
                            Spacer(Modifier.height(10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                filteredRules.forEach { rule ->
                                    val isEnabled = settings.enabledAutomationRules.contains(rule.ruleId)
                                    AutomationRuleItem(
                                        rule = rule,
                                        isEnabled = isEnabled,
                                        onToggle = { enable -> onToggleAutomationRule(rule.ruleId, enable) }
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. Installed App Matrix Header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "// APP TARGET MATRIX (${filteredApps.size} REGISTERED)",
                            style = MaterialTheme.typography.labelSmall,
                            color = DimLabel
                        )
                        Text(
                            "CLICK CARD FOR L2 ACTIONS",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                    }
                }

                // 6. Apps List
                if (filteredApps.isEmpty()) {
                    item {
                        GlassPanel(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        Icons.Default.Security,
                                        contentDescription = null,
                                        tint = DimLabel,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        "No apps found matching this filter or search query.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MutedBlueGrey
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    TechKey(
                                        label = "ADD INSTALLED APP",
                                        subLabel = "DEVICE SCAN",
                                        onClick = { showAppPicker = true }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    items(filteredApps, key = { it.packageName }) { appPerm ->
                        val isExpanded = expandedAppPackages[appPerm.packageName] == true
                        val appActions = allActions.filter { it.packageName == appPerm.packageName }
                        val category = resolveCategory(appPerm.packageName, appPerm.displayName)

                        MatrixAppCard(
                            app = appPerm,
                            category = category,
                            actions = appActions,
                            isExpanded = isExpanded,
                            onToggleExpand = {
                                expandedAppPackages[appPerm.packageName] = !isExpanded
                            },
                            onToggleApp = { onToggleApp(appPerm, it) },
                            onToggleLocked = { onToggleLocked(appPerm, it) },
                            onRevokeAll = { onRevokeAll(appPerm) },
                            onOpenActions = { onOpenActionPermissions(appPerm.packageName) },
                            onUpdateActionPermissionDetailed = onUpdateActionPermissionDetailed
                        )
                    }
                }
            }
        }
    }

    if (showAppPicker) {
        InstalledAppPickerDialog(
            alreadyAuthorizedPackages = appPermissions.map { it.packageName }.toSet(),
            loadInstalledApps = loadInstalledApps,
            onSelect = { selected ->
                onAddInstalledApp(selected)
                showAppPicker = false
            },
            onDismiss = { showAppPicker = false }
        )
    }
}

@Composable
private fun PresetCard(
    preset: ControlMatrixPreset,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isSelected) ElectricCyan else HairlineSlate
    val bgColor = if (isSelected) ElectricCyan.copy(alpha = 0.15f) else PanelGlass

    Surface(
        shape = CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp),
        color = bgColor,
        border = androidx.compose.foundation.BorderStroke(if (isSelected) 1.25.dp else 0.75.dp, borderColor),
        modifier = modifier
            .clickable { onClick() }
            .testTag("preset_${preset.name}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = preset.label.split(" ").first().uppercase(),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isSelected) ElectricCyan else Color.White,
                    fontWeight = FontWeight.Bold
                )
                if (isSelected) {
                    StatusPill("ACTIVE", ElectricCyan, showDot = false)
                }
            }
            Text(
                text = preset.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MutedBlueGrey,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AutomationRuleItem(
    rule: AppAutomationRule,
    isEnabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Surface(
        shape = CutCornerShape(6.dp),
        color = if (isEnabled) VoidNavy.copy(alpha = 0.7f) else DeepSpace,
        border = androidx.compose.foundation.BorderStroke(
            0.75.dp,
            if (isEnabled) ElectricCyan.copy(alpha = 0.6f) else HairlineSlate
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = rule.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isEnabled) Color.White else MutedBlueGrey
                    )
                    StatusPill(
                        label = rule.safetyBadge,
                        color = if (rule.safetyBadge == "SAFE") VerifiedEmerald else AmberWarning,
                        showDot = false
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = rule.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = DimLabel
                )
            }
            Switch(
                checked = isEnabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ElectricCyan,
                    checkedTrackColor = ElectricCyan.copy(alpha = 0.4f),
                    uncheckedThumbColor = DimLabel,
                    uncheckedTrackColor = DeepSpace
                ),
                modifier = Modifier.testTag("matrix_rule_${rule.ruleId}")
            )
        }
    }
}

@Composable
private fun MatrixAppCard(
    app: AppPermissionEntity,
    category: String,
    actions: List<ActionPermissionEntity>,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onToggleApp: (Boolean) -> Unit,
    onToggleLocked: (Boolean) -> Unit,
    onRevokeAll: () -> Unit,
    onOpenActions: () -> Unit,
    onUpdateActionPermissionDetailed: (action: ActionPermissionEntity, enabled: Boolean, allowedWhenLocked: Boolean, requiresConfirmation: Boolean) -> Unit
) {
    val categoryIcon = when (category) {
        "GALLERY" -> Icons.Default.PhotoLibrary
        "CAMERA" -> Icons.Default.CameraAlt
        "MESSAGING" -> Icons.Default.Chat
        "MEDIA_SYSTEM" -> if (app.packageName.contains("spotify")) Icons.Default.MusicNote else Icons.Default.Tune
        else -> Icons.Default.Security
    }

    val categoryColor = when (category) {
        "GALLERY" -> ElectricCyan
        "CAMERA" -> VerifiedEmerald
        "MESSAGING" -> AmberWarning
        "MEDIA_SYSTEM" -> ElectricCyan
        else -> MutedBlueGrey
    }

    GlassPanel(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("matrix_app_${app.packageName}"),
        borderColor = if (app.enabled) HairlineSlate else CrimsonDenied.copy(alpha = 0.5f),
        bracketColor = if (app.enabled) categoryColor else CrimsonDenied
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Header Row: Icon + Names + Master Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CutCornerShape(6.dp),
                    color = categoryColor.copy(alpha = 0.15f),
                    border = androidx.compose.foundation.BorderStroke(0.75.dp, categoryColor.copy(alpha = 0.5f)),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = categoryIcon,
                            contentDescription = null,
                            tint = if (app.enabled) categoryColor else CrimsonDenied,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = app.displayName.uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (app.enabled) Color.White else DimLabel
                        )
                        StatusPill(
                            label = category,
                            color = categoryColor,
                            showDot = false
                        )
                    }
                    Text(
                        text = app.packageName,
                        style = MaterialTheme.typography.labelSmall,
                        color = DimLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Switch(
                    checked = app.enabled,
                    onCheckedChange = onToggleApp,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = VerifiedEmerald,
                        checkedTrackColor = VerifiedEmerald.copy(alpha = 0.4f),
                        uncheckedThumbColor = CrimsonDenied,
                        uncheckedTrackColor = DeepSpace
                    ),
                    modifier = Modifier.testTag("switch_app_${app.packageName}")
                )
            }

            HorizontalDivider(thickness = 0.75.dp, color = HairlineSlate)

            // Locked-Mode Keyguard Access Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    Icon(
                        imageVector = if (app.lockedModeEnabled && app.enabled) Icons.Default.LockOpen else Icons.Default.Lock,
                        contentDescription = null,
                        tint = if (app.lockedModeEnabled && app.enabled) VerifiedEmerald else AmberWarning,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            "Keyguard Safe-Mode Access",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (app.enabled) Color.White else DimLabel
                        )
                        Text(
                            "Allow safe voice actions while phone is locked",
                            style = MaterialTheme.typography.bodySmall,
                            color = DimLabel
                        )
                    }
                }
                Switch(
                    checked = app.lockedModeEnabled && app.enabled,
                    onCheckedChange = onToggleLocked,
                    enabled = app.enabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = AmberWarning,
                        checkedTrackColor = AmberWarning.copy(alpha = 0.4f),
                        uncheckedThumbColor = DimLabel,
                        uncheckedTrackColor = DeepSpace
                    ),
                    modifier = Modifier.testTag("switch_lock_${app.packageName}")
                )
            }

            // Quick Actions & Expansion Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CutCornerShape(4.dp),
                    color = PanelGlass,
                    border = androidx.compose.foundation.BorderStroke(0.75.dp, HairlineSlate),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onToggleExpand() }
                        .testTag("expand_actions_${app.packageName}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "L2 ACTIONS (${actions.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                TechKey(
                    label = "REVOKE",
                    subLabel = "ALL",
                    onClick = onRevokeAll,
                    accent = CrimsonDenied,
                    modifier = Modifier.testTag("revoke_app_${app.packageName}")
                )
            }

            // Expandable Granular Actions Drawer
            AnimatedVisibility(visible = isExpanded) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                ) {
                    Text(
                        "// GRANULAR ACTION ENFORCEMENT",
                        style = MaterialTheme.typography.labelSmall,
                        color = DimLabel
                    )

                    if (actions.isEmpty()) {
                        Text(
                            "No explicit L2 actions declared for this package.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedBlueGrey
                        )
                    } else {
                        actions.forEach { action ->
                            GranularActionRow(
                                action = action,
                                onUpdateAction = { en, lock, conf ->
                                    onUpdateActionPermissionDetailed(action, en, lock, conf)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GranularActionRow(
    action: ActionPermissionEntity,
    onUpdateAction: (enabled: Boolean, allowedWhenLocked: Boolean, requiresConfirmation: Boolean) -> Unit
) {
    val risk = runCatching { RiskLevel.valueOf(action.riskLevel) }.getOrDefault(RiskLevel.MEDIUM)
    val riskCol = riskColor(risk)

    Surface(
        shape = CutCornerShape(6.dp),
        color = DeepSpace,
        border = androidx.compose.foundation.BorderStroke(0.75.dp, HairlineSlate),
        modifier = Modifier.fillMaxWidth().testTag("granular_action_${action.actionId}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = action.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (action.enabled) Color.White else DimLabel
                        )
                        StatusPill(label = risk.name, color = riskCol, showDot = false)
                    }
                    Text(
                        text = action.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = DimLabel
                    )
                }

                Switch(
                    checked = action.enabled,
                    onCheckedChange = { en ->
                        onUpdateAction(en, action.allowedWhenLocked, action.requiresConfirmation)
                    },
                    modifier = Modifier.testTag("action_switch_${action.actionId}")
                )
            }

            // Sub-toggles for Action
            if (action.enabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Lock Toggle Chip
                    ActionToggleChip(
                        label = "LOCKED OK",
                        active = action.allowedWhenLocked,
                        activeColor = VerifiedEmerald,
                        onClick = {
                            onUpdateAction(action.enabled, !action.allowedWhenLocked, action.requiresConfirmation)
                        },
                        modifier = Modifier.weight(1f)
                    )

                    // Confirmation Toggle Chip
                    ActionToggleChip(
                        label = "REQUIRE CONFIRM",
                        active = action.requiresConfirmation,
                        activeColor = AmberWarning,
                        onClick = {
                            onUpdateAction(action.enabled, action.allowedWhenLocked, !action.requiresConfirmation)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionToggleChip(
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CutCornerShape(4.dp),
        color = if (active) activeColor.copy(alpha = 0.15f) else PanelGlass,
        border = androidx.compose.foundation.BorderStroke(
            0.75.dp,
            if (active) activeColor else HairlineSlate
        ),
        modifier = modifier.clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) activeColor else DimLabel,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}
