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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import com.example.data.db.ActionPermissionEntity
import com.example.data.db.AppPermissionEntity
import com.example.data.preferences.FridaySettings
import com.example.domain.model.DeviceExecutionState
import com.example.domain.model.FridayActionCatalog
import com.example.domain.model.InstalledAppInfo
import com.example.domain.model.RiskLevel
import com.example.ui.theme.PanelElevated
import com.example.ui.components.GlassPanel
import com.example.ui.components.HudBackground
import com.example.ui.components.HudTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.TechKey
import com.example.ui.components.riskColor
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonDenied
import com.example.ui.theme.DimLabel
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.MutedBlueGrey
import com.example.ui.theme.VerifiedEmerald

@Composable
fun AccessControlHubScreen(
    appPermissions: List<AppPermissionEntity>,
    executionState: DeviceExecutionState,
    onBack: () -> Unit,
    onOpenAppPermissions: () -> Unit,
    onOpenActionPermissions: (String) -> Unit,
    onOpenLockedMode: () -> Unit,
    onOpenControlMatrix: () -> Unit = {}
) {
    val enabledCount = appPermissions.count { it.enabled }
    HudBackground(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            HudTopBar(title = "Access Control", subtitle = "AUTHORIZATION MATRIX // DEFAULT DENY", moduleCode = "SEC", onBack = onBack)
            LazyColumn(
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    GlassPanel(headerCode = "POLICY.CHAIN // 3-TIER GATE", modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill("L1: APP", ElectricCyan, showDot = false)
                            Text("→", style = MaterialTheme.typography.labelSmall, color = DimLabel)
                            StatusPill("L2: ACTION", ElectricCyan, showDot = false)
                            Text("→", style = MaterialTheme.typography.labelSmall, color = DimLabel)
                            StatusPill("L3: LOCK", VerifiedEmerald, showDot = false)
                        }
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(thickness = 0.75.dp, color = HairlineSlate)
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("STATE: ${executionState.displayName}", style = MaterialTheme.typography.labelSmall, color = VerifiedEmerald)
                            Text("ALLOW: $enabledCount/${appPermissions.size}", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Any app outside your authorized list is HARD DENIED. Use L1 Apps or the Control Matrix to grant Gallery, Camera, Messaging or phone apps.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedBlueGrey
                        )
                    }
                }
                item {
                    GlassPanel(
                        headerCode = "MATRIX.CONSOLE // PRESETS & AUTOMATIONS",
                        modifier = Modifier.fillMaxWidth().testTag("ac_control_matrix_banner"),
                        borderColor = ElectricCyan.copy(alpha = 0.7f),
                        bracketColor = ElectricCyan,
                        onClick = onOpenControlMatrix
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Apps,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(26.dp)
                            )
                            Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(
                                    "APP CONTROL MATRIX",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ElectricCyan
                                )
                                Text(
                                    "Granular rules for Gallery, Camera, Messaging + 1-tap Security Presets",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MutedBlueGrey
                                )
                            }
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = ElectricCyan)
                        }
                    }
                }
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TechKey("L1 APPS", "ALLOWLIST", onOpenAppPermissions, modifier = Modifier.weight(1f).testTag("ac_app_permissions_card"))
                        TechKey("L3 LOCK", "KEYGUARD", onOpenLockedMode, modifier = Modifier.weight(1f).testTag("ac_locked_mode_card"), accent = AmberWarning)
                    }
                }
                item {
                    Text("// AUTHORIZED TARGET REGISTRY (L2 ACTIONS)", style = MaterialTheme.typography.labelSmall, color = DimLabel)
                }
                items(appPermissions, key = { it.packageName }) { perm ->
                    GlassPanel(
                        modifier = Modifier.fillMaxWidth().testTag("ac_app_${perm.packageName}"),
                        borderColor = if (perm.enabled) HairlineSlate else CrimsonDenied.copy(alpha = 0.5f),
                        bracketColor = if (perm.enabled) VerifiedEmerald else CrimsonDenied,
                        onClick = { onOpenActionPermissions(perm.packageName) }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Security,
                                contentDescription = null,
                                tint = if (perm.enabled) VerifiedEmerald else CrimsonDenied
                            )
                            Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(perm.displayName.uppercase(), style = MaterialTheme.typography.titleMedium)
                                Text(perm.packageName, style = MaterialTheme.typography.labelSmall, color = DimLabel)
                            }
                            StatusPill(
                                label = if (perm.enabled) "AUTH" else "DENY",
                                color = if (perm.enabled) VerifiedEmerald else CrimsonDenied
                            )
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MutedBlueGrey)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppPermissionsScreen(
    appPermissions: List<AppPermissionEntity>,
    isAppInstalled: (String) -> Boolean,
    loadInstalledApps: suspend () -> List<InstalledAppInfo>,
    onAddInstalledApp: (InstalledAppInfo) -> Unit,
    onRemoveCustomApp: (AppPermissionEntity) -> Unit,
    onBack: () -> Unit,
    onToggleApp: (AppPermissionEntity, Boolean) -> Unit,
    onToggleLocked: (AppPermissionEntity, Boolean) -> Unit,
    onRevokeAll: (AppPermissionEntity) -> Unit,
    onOpenActions: (String) -> Unit
) {
    var showPicker by remember { mutableStateOf(false) }

    HudBackground(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            HudTopBar(
                title = "App Registry",
                subtitle = "LEVEL 1 // ALLOWLIST CONTROL",
                moduleCode = "L1",
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = { showPicker = true },
                        modifier = Modifier.testTag("btn_add_installed_app_icon")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add installed app", tint = ElectricCyan)
                    }
                }
            )
            LazyColumn(
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    TechKey(
                        label = "ADD INSTALLED APP",
                        subLabel = "GRANT GALLERY OR ANY PHONE APP",
                        onClick = { showPicker = true },
                        active = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_add_installed_app")
                    )
                }
                items(appPermissions, key = { it.packageName }) { perm ->
                    val installed = isAppInstalled(perm.packageName)
                    val isCustom = perm.packageName !in FridayActionCatalog.corePackageNames
                    val isGallery = FridayActionCatalog.isGalleryApp(perm.packageName, perm.displayName)
                    GlassPanel(
                        headerCode = perm.packageName.uppercase(),
                        bracketColor = if (perm.enabled) VerifiedEmerald else CrimsonDenied,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(perm.displayName.uppercase(), style = MaterialTheme.typography.titleLarge)
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StatusPill(
                                        label = if (installed) "INSTALLED" else "MISSING",
                                        color = if (installed) VerifiedEmerald else AmberWarning
                                    )
                                    if (isGallery) {
                                        StatusPill(label = "PHOTO SEARCH", color = ElectricCyan, showDot = false)
                                    }
                                }
                            }
                            if (isCustom) {
                                IconButton(
                                    onClick = { onRemoveCustomApp(perm) },
                                    modifier = Modifier.testTag("remove_app_${perm.packageName}")
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Remove ${perm.displayName}",
                                        tint = CrimsonDenied
                                    )
                                }
                            }
                            Switch(
                                checked = perm.enabled,
                                onCheckedChange = { onToggleApp(perm, it) },
                                modifier = Modifier.testTag("switch_app_${perm.packageName}")
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        ToggleRow(
                            title = "Locked-Mode Authorization",
                            subtitle = "Allow permitted safe controls while Keyguard is locked",
                            checked = perm.lockedModeEnabled && perm.enabled,
                            onChange = { onToggleLocked(perm, it) },
                            testTag = "switch_lock_${perm.packageName}"
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TechKey("L2 ACTIONS", "CONFIGURE", { onOpenActions(perm.packageName) }, modifier = Modifier.weight(1f), active = true)
                            TechKey("REVOKE ALL", "DENY", { onRevokeAll(perm) }, modifier = Modifier.weight(1f), accent = CrimsonDenied)
                        }
                    }
                }
            }
        }
    }

    if (showPicker) {
        InstalledAppPickerDialog(
            alreadyAuthorizedPackages = appPermissions.map { it.packageName }.toSet(),
            loadInstalledApps = loadInstalledApps,
            onSelect = { selected ->
                onAddInstalledApp(selected)
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}

@Composable
internal fun InstalledAppPickerDialog(
    alreadyAuthorizedPackages: Set<String>,
    loadInstalledApps: suspend () -> List<InstalledAppInfo>,
    onSelect: (InstalledAppInfo) -> Unit,
    onDismiss: () -> Unit
) {
    var loading by remember { mutableStateOf(true) }
    var apps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    var search by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        loading = true
        apps = runCatching { loadInstalledApps() }.getOrDefault(emptyList())
            .filter { it.packageName !in alreadyAuthorizedPackages }
        loading = false
    }

    val filtered = remember(apps, search) {
        val q = search.trim().lowercase()
        if (q.isBlank()) apps
        else apps.filter {
            it.displayName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = CutCornerShape(topEnd = 14.dp, bottomStart = 14.dp),
        containerColor = PanelElevated,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("AUTHORIZE INSTALLED APP", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Grant FRIDAY access to Gallery or any app on this phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedBlueGrey
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search Gallery, Photos, Notes…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("installed_app_search_input")
                )
                when {
                    loading -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = ElectricCyan)
                    }
                    filtered.isEmpty() -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (apps.isEmpty()) "All visible launchable apps are already added."
                            else "No apps match \"$search\".",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedBlueGrey
                        )
                    }
                    else -> LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filtered, key = { it.packageName }) { app ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(0.75.dp, HairlineSlate, CutCornerShape(6.dp))
                                    .clickable { onSelect(app) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("pick_app_${app.packageName}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        app.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        app.packageName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DimLabel,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (app.isGallery) {
                                    StatusPill(label = "GALLERY", color = ElectricCyan, showDot = false)
                                } else {
                                    Icon(Icons.Default.Apps, contentDescription = null, tint = MutedBlueGrey)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("CLOSE", color = ElectricCyan)
            }
        }
    )
}

@Composable
fun ActionPermissionsScreen(
    packageName: String,
    appDisplayName: String,
    actions: List<ActionPermissionEntity>,
    onBack: () -> Unit,
    onUpdateAction: (ActionPermissionEntity) -> Unit
) {
    HudBackground(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            HudTopBar(title = appDisplayName, subtitle = "LEVEL 2 // $packageName", moduleCode = "L2", onBack = onBack)
            LazyColumn(
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(actions, key = { it.id }) { action ->
                    val risk = runCatching { RiskLevel.valueOf(action.riskLevel) }.getOrDefault(RiskLevel.MEDIUM)
                    GlassPanel(
                        headerCode = "${action.actionId.uppercase()} // ${risk.displayName}",
                        bracketColor = if (action.enabled) riskColor(risk) else CrimsonDenied,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(action.displayName.uppercase(), style = MaterialTheme.typography.titleMedium)
                                Text(action.description, style = MaterialTheme.typography.bodyMedium, color = MutedBlueGrey)
                            }
                            Switch(
                                checked = action.enabled,
                                onCheckedChange = { onUpdateAction(action.copy(enabled = it)) },
                                modifier = Modifier.testTag("switch_action_${action.actionId}")
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        HorizontalDivider(thickness = 0.5.dp, color = HairlineSlate)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Allow when device locked", style = MaterialTheme.typography.labelMedium, color = MutedBlueGrey)
                            Switch(
                                checked = action.allowedWhenLocked,
                                enabled = action.enabled,
                                onCheckedChange = { onUpdateAction(action.copy(allowedWhenLocked = it)) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Require confirmation", style = MaterialTheme.typography.labelMedium, color = MutedBlueGrey)
                            Switch(
                                checked = action.requiresConfirmation,
                                enabled = action.enabled,
                                onCheckedChange = { onUpdateAction(action.copy(requiresConfirmation = it)) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LockedModeScreen(
    settings: FridaySettings,
    onBack: () -> Unit,
    onToggleLockedSafeMode: (Boolean) -> Unit,
    onToggleRequireConfirmMedium: (Boolean) -> Unit,
    onToggleSimulateLocked: (Boolean) -> Unit
) {
    HudBackground(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            HudTopBar(title = "Locked Policy", subtitle = "LEVEL 3 // KEYGUARD BOUNDARY", moduleCode = "L3", onBack = onBack)
            LazyColumn(
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    GlassPanel(
                        headerCode = "SYS.SECURITY // BOUNDARY",
                        borderColor = AmberWarning.copy(alpha = 0.6f),
                        bracketColor = AmberWarning,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = AmberWarning)
                            Text("ANDROID KEYGUARD INTEGRITY", style = MaterialTheme.typography.labelLarge, color = AmberWarning)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Locked-mode switches are internal FRIDAY policy gates, NOT OS overrides. Keyguard, biometrics, banking apps, and authentication walls are never bypassed.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedBlueGrey
                        )
                    }
                }
                item {
                    GlassPanel(modifier = Modifier.fillMaxWidth()) {
                        ToggleRow("Locked Safe Mode", "Permit approved low-risk MediaSession controls while locked", settings.lockedSafeModeEnabled, onToggleLockedSafeMode, "locked_safe_mode_switch")
                    }
                }
                item {
                    GlassPanel(modifier = Modifier.fillMaxWidth()) {
                        ToggleRow("Confirm Medium-Risk Actions", "Require authorization before opening apps or starting navigation", settings.requireConfirmForMedium, onToggleRequireConfirmMedium, "confirm_medium_switch")
                    }
                }
                item {
                    GlassPanel(modifier = Modifier.fillMaxWidth()) {
                        ToggleRow("Preview Locked Enforcement", "Simulate Keyguard lock to verify restricted refusal behavior", settings.simulateLockedModeForTesting, onToggleSimulateLocked, "simulate_locked_switch")
                    }
                }
            }
        }
    }
}

@Composable
internal fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MutedBlueGrey)
        }
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.testTag(testTag))
    }
}
