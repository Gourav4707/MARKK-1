package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.preferences.FridaySettings
import com.example.domain.model.AiModelOption
import com.example.domain.model.AppThemeMode
import com.example.domain.model.IntelligenceDepth
import com.example.domain.model.SpeakingPersona
import com.example.domain.model.VoiceLanguage
import com.example.ui.components.GlassPanel
import com.example.ui.components.HudBackground
import com.example.ui.components.HudTopBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonDenied
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MutedBlueGrey
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VoidNavy
import com.example.voice.AudioDiagnostics
import com.example.voice.WakeWordServiceStatus

@Composable
fun SettingsHubScreen(
    settings: FridaySettings,
    wakeWordStatus: WakeWordServiceStatus,
    onBack: () -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onOpenModelSettings: () -> Unit,
    onOpenPrivacySettings: () -> Unit,
    onOpenAccessControl: () -> Unit
) {
    HudBackground(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            HudTopBar(title = "System Config", subtitle = "HARDWARE // AI // PRIVACY", moduleCode = "CFG", onBack = onBack)
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    GlassPanel(headerCode = "DISPLAY.THEME // MODE", modifier = Modifier.fillMaxWidth()) {
                        Text("App Appearance", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Switch between luminous Light Lab, midnight Dark HUD, or system default.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedBlueGrey
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    onClick = { onSetThemeMode(mode) },
                                    label = { Text(mode.shortTag) },
                                    modifier = Modifier.testTag("theme_chip_${mode.name}")
                                )
                            }
                        }
                    }
                }
                item {
                    SettingsNavCard("Voice & Wake Word", "${settings.speakingPersona.label} · ${wakeWordStatus.label}", Icons.Default.GraphicEq, onOpenVoiceSettings, "nav_voice_settings")
                }
                item {
                    SettingsNavCard("AI Model Settings", "${settings.selectedModel.label} · ${settings.intelligenceDepth.shortTag} · ${settings.totalTokensUsed} tok", Icons.Default.Memory, onOpenModelSettings, "nav_model_settings")
                }
                item {
                    SettingsNavCard("FRIDAY Access Control", "App allowlist, action & locked-mode rules", Icons.Default.Security, onOpenAccessControl, "nav_access_control")
                }
                item {
                    SettingsNavCard("Privacy & Security", if (settings.localOnlyPrivacyMode) "Local-Only Mode ACTIVE" else "Hybrid Cloud + Local Memory", Icons.Default.PrivacyTip, onOpenPrivacySettings, "nav_privacy_settings")
                }
            }
        }
    }
}

@Composable
private fun SettingsNavCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    tag: String
) {
    GlassPanel(modifier = Modifier.fillMaxWidth().testTag(tag), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = ElectricCyan)
            Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MutedBlueGrey)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MutedBlueGrey)
        }
    }
}

@Composable
fun VoiceSettingsScreen(
    settings: FridaySettings,
    wakeWordStatus: WakeWordServiceStatus,
    wakeWordDiagnostic: String,
    audioDiagnostics: AudioDiagnostics = AudioDiagnostics(),
    micTestResult: String? = null,
    availableVoices: List<String>,
    onBack: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onSetLanguage: (VoiceLanguage) -> Unit,
    onSetSpeechRate: (Float) -> Unit,
    onSetPitch: (Float) -> Unit,
    onSetAutoSpeak: (Boolean) -> Unit,
    onSetAutoListenFollowUp: (Boolean) -> Unit = {},
    onSelectPersona: (SpeakingPersona) -> Unit = {},
    onRefreshAudioRouting: () -> Unit = {},
    onRunMicTest: () -> Unit = {},
    onSelectVoice: (String) -> Unit,
    onTestSpeak: () -> Unit
) {
    val context = LocalContext.current
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { res ->
        if (res[Manifest.permission.RECORD_AUDIO] == true) onToggleWakeWord(true)
    }

    HudBackground(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            HudTopBar(title = "Voice & Wake Word", subtitle = "HEY FRIDAY AUDIO ENGINE", onBack = onBack)
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    GlassPanel(modifier = Modifier.fillMaxWidth()) {
                        ToggleRow(
                            title = "Always-Active Background Wake Word",
                            subtitle = "Say \"Hey Friday\", \"Friday\", \"Friday sun\", or \"सुनो फ्राइडे\" even when locked or in background to summon HUD Avatar",
                            checked = wakeWordStatus == WakeWordServiceStatus.LISTENING || settings.wakeWordEnabled,
                            onChange = { enable ->
                                if (!enable) {
                                    onToggleWakeWord(false)
                                } else {
                                    val needed = buildList {
                                        add(Manifest.permission.RECORD_AUDIO)
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            add(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }
                                    val ok = needed.all {
                                        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
                                    }
                                    if (ok) onToggleWakeWord(true) else permLauncher.launch(needed.toTypedArray())
                                }
                            },
                            testTag = "voice_wake_toggle"
                        )
                        Spacer(Modifier.height(8.dp))
                        StatusPill(
                            label = wakeWordStatus.label,
                            color = if (wakeWordStatus == WakeWordServiceStatus.LISTENING) VerifiedEmerald else MutedBlueGrey
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(wakeWordDiagnostic, style = MaterialTheme.typography.bodyMedium, color = MutedBlueGrey)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Tip: Keep Battery Optimization set to Unrestricted for FRIDAY so background & lockscreen wake-up stays responsive in recent apps.",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberWarning
                        )
                    }
                }

                item {
                    GlassPanel(modifier = Modifier.fillMaxWidth()) {
                        Text("LANGUAGE MODE", style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VoiceLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = settings.voiceLanguage == lang,
                                    onClick = { onSetLanguage(lang) },
                                    label = { Text(lang.shortTag) }
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        ToggleRow(
                            title = "Auto-Speak Replies",
                            subtitle = "Automatically read FRIDAY responses aloud with echo suppression",
                            checked = settings.autoSpeakReplies,
                            onChange = onSetAutoSpeak,
                            testTag = "voice_autospeak_switch"
                        )
                        Spacer(Modifier.height(6.dp))
                        ToggleRow(
                            title = "Hands-Free Follow-Up Loop",
                            subtitle = "Auto-open microphone after FRIDAY finishes speaking for multi-turn chat",
                            checked = settings.autoListenFollowUp,
                            onChange = onSetAutoListenFollowUp,
                            testTag = "voice_followup_switch"
                        )
                    }
                }

                item {
                    GlassPanel(headerCode = "HUMAN.VOICE // SPEAKING STYLE", modifier = Modifier.fillMaxWidth()) {
                        Text("CONVERSATIONAL PERSONA", style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            settings.speakingPersona.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedBlueGrey
                        )
                        Spacer(Modifier.height(8.dp))
                        SpeakingPersona.entries.forEach { persona ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                RadioButton(
                                    selected = settings.speakingPersona == persona,
                                    onClick = { onSelectPersona(persona) },
                                    modifier = Modifier.testTag("persona_radio_${persona.name}")
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(persona.label, style = MaterialTheme.typography.titleMedium)
                                    Text(persona.subtitle, style = MaterialTheme.typography.bodyMedium, color = MutedBlueGrey)
                                }
                            }
                        }
                    }
                }

                item {
                    GlassPanel(headerCode = "AUDIO.DIAGNOSTICS // LIVE", modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(
                                label = "ROUTE: ${audioDiagnostics.routingMode.label}",
                                color = ElectricCyan
                            )
                            StatusPill(
                                label = if (audioDiagnostics.ttsReady) "TTS READY" else "TTS INIT",
                                color = if (audioDiagnostics.ttsReady) VerifiedEmerald else AmberWarning
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "STT: ${if (audioDiagnostics.sttAvailable) "Available" else "Unavailable"} (${audioDiagnostics.recognizerServiceName}) · Locale: ${audioDiagnostics.activeLocaleTag} · Mic: ${if (audioDiagnostics.micMuted) "MUTED" else "LIVE"}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (audioDiagnostics.micMuted) CrimsonDenied else MutedBlueGrey
                        )
                        if (!audioDiagnostics.lastError.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Last error: ${audioDiagnostics.lastError}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CrimsonDenied
                            )
                        }
                        if (!micTestResult.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Mic Test: $micTestResult",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (micTestResult.contains("healthy") || micTestResult.contains("great")) VerifiedEmerald else AmberWarning
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                        PackageManager.PERMISSION_GRANTED
                                    if (ok) onRunMicTest() else permLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = VerifiedEmerald, contentColor = androidx.compose.ui.graphics.Color.White),
                                modifier = Modifier.weight(1f).testTag("voice_mic_test_btn")
                            ) {
                                Text("Test Mic Signal")
                            }
                            Button(
                                onClick = onRefreshAudioRouting,
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = androidx.compose.ui.graphics.Color.White),
                                modifier = Modifier.weight(1f).testTag("voice_refresh_route_btn")
                            ) {
                                Text("Refresh Route")
                            }
                        }
                    }
                }

                item {
                    GlassPanel(modifier = Modifier.fillMaxWidth()) {
                        Text("TEXT-TO-SPEECH TUNING", style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
                        Spacer(Modifier.height(8.dp))
                        Text("Speaking Speed: ${String.format("%.2fx", settings.ttsSpeechRate)}", style = MaterialTheme.typography.bodyMedium)
                        Slider(value = settings.ttsSpeechRate, onValueChange = onSetSpeechRate, valueRange = 0.7f..1.6f)
                        Text("Voice Pitch: ${String.format("%.2f", settings.ttsPitch)}", style = MaterialTheme.typography.bodyMedium)
                        Slider(value = settings.ttsPitch, onValueChange = onSetPitch, valueRange = 0.7f..1.4f)
                        Button(
                            onClick = onTestSpeak,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = androidx.compose.ui.graphics.Color.White),
                            modifier = Modifier.fillMaxWidth().testTag("voice_test_tts_btn")
                        ) {
                            Text("Test Voice Output")
                        }
                    }
                }

                item {
                    GlassPanel(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }
                        }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Default.BatteryChargingFull, contentDescription = null, tint = ElectricCyan)
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Battery Optimization Guidance", style = MaterialTheme.typography.titleMedium)
                                Text("Open Android settings if wake-word pauses while idle", style = MaterialTheme.typography.bodyMedium, color = MutedBlueGrey)
                            }
                        }
                    }
                }

                if (availableVoices.isNotEmpty()) {
                    item {
                        GlassPanel(modifier = Modifier.fillMaxWidth()) {
                            Text("OFFLINE DEVICE VOICES", style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
                            Spacer(Modifier.height(6.dp))
                            availableVoices.take(5).forEach { voice ->
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    RadioButton(
                                        selected = settings.selectedVoiceName == voice,
                                        onClick = { onSelectVoice(voice) }
                                    )
                                    Text(voice, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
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
fun AiModelSettingsScreen(
    settings: FridaySettings,
    isOnline: Boolean,
    onBack: () -> Unit,
    onSelectModel: (AiModelOption) -> Unit,
    onSelectIntelligenceDepth: (IntelligenceDepth) -> Unit = {},
    onToggleAutoLearnMemories: (Boolean) -> Unit = {},
    onTogglePreferLocal: (Boolean) -> Unit
) {
    HudBackground(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            HudTopBar(title = "AI Model Engine", subtitle = "HYBRID ROUTING & TELEMETRY", onBack = onBack)
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    GlassPanel(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(
                                label = if (isOnline) "NETWORK ONLINE" else "OFFLINE",
                                color = if (isOnline) VerifiedEmerald else AmberWarning
                            )
                            Text("EST. TOKENS: ${settings.totalTokensUsed}", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Requests handled via Firebase AI Logic with App Check attestation. Zero Gemini API keys are stored in the APK. Automatic failover switches to Flash-Lite on timeouts or transient overload.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedBlueGrey
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("Cloud AI calls logged: ${settings.totalAiRequests}", style = MaterialTheme.typography.labelSmall, color = MutedBlueGrey)
                    }
                }
                item {
                    GlassPanel(headerCode = "COGNITIVE.ENGINE // DEPTH", modifier = Modifier.fillMaxWidth()) {
                        Text("THINKING DEPTH", style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            settings.intelligenceDepth.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedBlueGrey
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IntelligenceDepth.entries.forEach { depth ->
                                FilterChip(
                                    selected = settings.intelligenceDepth == depth,
                                    onClick = { onSelectIntelligenceDepth(depth) },
                                    label = { Text(depth.shortTag) },
                                    modifier = Modifier.testTag("depth_chip_${depth.name}")
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        ToggleRow(
                            title = "Auto-Remember Personal Context",
                            subtitle = "Silently learn your name, preferences, and ongoing projects from conversation",
                            checked = settings.autoLearnMemories,
                            onChange = onToggleAutoLearnMemories,
                            testTag = "ai_autolearn_switch"
                        )
                    }
                }
                item {
                    GlassPanel(modifier = Modifier.fillMaxWidth()) {
                        ToggleRow(
                            title = "Prefer Local Intent Routing",
                            subtitle = "Process Spotify, YouTube, Maps, timers, and alarms locally before calling Gemini",
                            checked = settings.preferLocalForSimple,
                            onChange = onTogglePreferLocal,
                            testTag = "ai_prefer_local_switch"
                        )
                    }
                }
                AiModelOption.entries.forEach { option ->
                    item(key = option.name) {
                        GlassPanel(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onSelectModel(option) }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = settings.selectedModel == option,
                                    onClick = { onSelectModel(option) }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(option.label, style = MaterialTheme.typography.titleMedium)
                                    Text(option.subtitle, style = MaterialTheme.typography.bodyMedium, color = MutedBlueGrey)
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
fun PrivacySecuritySettingsScreen(
    settings: FridaySettings,
    onBack: () -> Unit,
    onToggleLocalOnly: (Boolean) -> Unit,
    onClearChat: () -> Unit,
    onClearMemories: () -> Unit,
    onClearHistory: () -> Unit,
    onClearAudit: () -> Unit
) {
    HudBackground(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            HudTopBar(title = "Privacy & Security", subtitle = "DATA MINIMIZATION & CONTROLS", onBack = onBack)
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    GlassPanel(modifier = Modifier.fillMaxWidth()) {
                        ToggleRow(
                            title = "Strict Local-Only Mode",
                            subtitle = "Block all cloud Gemini requests and process only on-device intents",
                            checked = settings.localOnlyPrivacyMode,
                            onChange = onToggleLocalOnly,
                            testTag = "privacy_local_only_switch"
                        )
                    }
                }
                item {
                    GlassPanel(modifier = Modifier.fillMaxWidth()) {
                        Text("DATA CONTROLS", style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
                        Spacer(Modifier.height(10.dp))
                        DangerButton("Clear Conversation History", onClearChat)
                        Spacer(Modifier.height(8.dp))
                        DangerButton("Delete All Saved Memories", onClearMemories)
                        Spacer(Modifier.height(8.dp))
                        DangerButton("Clear Action Task History", onClearHistory)
                        Spacer(Modifier.height(8.dp))
                        DangerButton("Clear Permission Audit Log", onClearAudit)
                    }
                }
                item {
                    GlassPanel(modifier = Modifier.fillMaxWidth()) {
                        Text("SECURITY GUARANTEES", style = MaterialTheme.typography.labelLarge, color = VerifiedEmerald)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "• android:allowBackup=false prevents unintended cloud backup of private memories.\n" +
                                "• No READ_EXTERNAL_STORAGE / READ_MEDIA_IMAGES / QUERY_ALL_PACKAGES.\n" +
                                "• Uses Android Photo Picker and Storage Access Framework.\n" +
                                "• Never performs financial transfers or bypasses Keyguard.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedBlueGrey
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DangerButton(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = CrimsonDenied.copy(alpha = 0.16f), contentColor = CrimsonDenied),
        modifier = Modifier.fillMaxWidth().height(48.dp)
    ) {
        Icon(Icons.Default.DeleteForever, contentDescription = null)
        Spacer(Modifier.padding(horizontal = 4.dp))
        Text(label)
    }
}
