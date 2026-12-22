package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.db.ChatMessageEntity
import com.example.data.db.TaskHistoryEntity
import com.example.data.preferences.FridaySettings
import com.example.domain.model.AssistantOrbState
import com.example.ui.components.AudioWaveformRibbon
import com.example.ui.components.FridayHolographicAvatar
import com.example.ui.components.GlassPanel
import com.example.ui.components.HudBackground
import com.example.ui.components.StatusPill
import com.example.ui.components.TechKey
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonDenied
import com.example.ui.theme.DimLabel
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.MutedBlueGrey
import com.example.ui.theme.PanelElevated
import com.example.ui.theme.PanelSurface
import com.example.ui.theme.SteelBlue
import com.example.ui.theme.VerifiedEmerald
import com.example.voice.AudioRoutingMode
import com.example.voice.WakeWordServiceStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Main FRIDAY Command Deck featuring the authentic comic holographic AI avatar of FRIDAY
 * as the living speaking intelligence, surrounded by real-time telemetry, audio-reactive
 * waveform oscilloscope, wake-word controls, and quick action consoles.
 */
@Composable
fun HomeVoiceScreen(
    orbState: AssistantOrbState,
    amplitude: Float,
    statusSubtitle: String,
    partialTranscript: String,
    isSpeaking: Boolean,
    isOnline: Boolean,
    wakeWordStatus: WakeWordServiceStatus,
    audioRoutingMode: AudioRoutingMode = AudioRoutingMode.NORMAL,
    settings: FridaySettings,
    recentMessages: List<ChatMessageEntity>,
    recentTasks: List<TaskHistoryEntity>,
    onMicTap: () -> Unit,
    onSystemMicTap: () -> Unit = {},
    onStopTap: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onAudioRouteTap: () -> Unit = {},
    onOpenCommandCenter: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenVision: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenAccessControl: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenAvatarOverlay: () -> Unit = {}
) {
    val context = LocalContext.current
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) onMicTap() }

    val wakePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results[Manifest.permission.RECORD_AUDIO] == true) onToggleWakeWord(true)
    }

    fun triggerVoice() {
        if (orbState == AssistantOrbState.LISTENING || isSpeaking) {
            onStopTap()
            return
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) onMicTap() else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    fun toggleWake() {
        if (wakeWordStatus == WakeWordServiceStatus.LISTENING) {
            onToggleWakeWord(false)
            return
        }
        val perms = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (perms.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }) {
            onToggleWakeWord(true)
        } else {
            wakePermLauncher.launch(perms.toTypedArray())
        }
    }

    val stateDisplay = when (orbState) {
        AssistantOrbState.PROCESSING -> "THINKING"
        else -> orbState.hudLabel
    }
    val stateColor = when (orbState) {
        AssistantOrbState.EXECUTING -> VerifiedEmerald
        AssistantOrbState.ERROR -> CrimsonDenied
        AssistantOrbState.OFFLINE -> MutedBlueGrey
        AssistantOrbState.PROCESSING -> AmberWarning
        else -> ElectricCyan
    }

    val isActiveState = orbState != AssistantOrbState.IDLE && orbState != AssistantOrbState.OFFLINE
    HudBackground(modifier = Modifier.fillMaxSize(), enableScanSweep = isActiveState) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter)
        ) {
            // ── TOP AEROSPACE INSTRUMENT HEADER ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(32.dp)
                            .background(ElectricCyan)
                    )
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("FRIDAY", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                            Text("// MK.IV AI", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                        }
                        Text(
                            text = "${settings.voiceLanguage.shortTag} · ${if (isOnline && !settings.localOnlyPrivacyMode) "HYB.GEMINI" else "LOC.ONLY"} · TOK:${settings.totalTokensUsed}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedBlueGrey
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onOpenAvatarOverlay, modifier = Modifier.testTag("home_hud_mode_btn")) {
                        Icon(Icons.Default.OpenInFull, contentDescription = "Avatar HUD Mode", tint = ElectricCyan)
                    }
                    IconButton(onClick = onOpenHistory, modifier = Modifier.testTag("home_history_btn")) {
                        Icon(Icons.Default.History, contentDescription = "Task History", tint = MutedBlueGrey)
                    }
                    IconButton(onClick = onOpenAccessControl, modifier = Modifier.testTag("home_security_btn")) {
                        Icon(Icons.Default.Security, contentDescription = "Access Control", tint = ElectricCyan)
                    }
                    IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("home_settings_btn")) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = MutedBlueGrey)
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(top = 4.dp), thickness = 0.75.dp, color = HairlineSlate)

            // ── MICRO TELEMETRY STATUS BAR ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(label = stateDisplay, color = stateColor)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (isOnline) "NET:ONLINE" else "NET:OFFLINE",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isOnline) VerifiedEmerald else AmberWarning
                    )
                    Text("|", style = MaterialTheme.typography.labelSmall, color = HairlineSlate)
                    Text(
                        text = if (settings.simulateLockedModeForTesting) "SAFE.LOCK" else "OPEN.KEY",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (settings.simulateLockedModeForTesting) AmberWarning else SteelBlue
                    )
                    Text("|", style = MaterialTheme.typography.labelSmall, color = HairlineSlate)
                    Text(
                        text = audioRoutingMode.shortTag,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (audioRoutingMode == AudioRoutingMode.BLUETOOTH_SCO) ElectricCyan else SteelBlue,
                        modifier = Modifier
                            .clickable { onAudioRouteTap() }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                            .testTag("home_audio_route_chip")
                    )
                    Text("|", style = MaterialTheme.typography.labelSmall, color = HairlineSlate)
                    Row(
                        modifier = Modifier
                            .clickable { toggleWake() }
                            .padding(vertical = 2.dp, horizontal = 4.dp)
                            .testTag("wake_word_status_pill"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = if (wakeWordStatus == WakeWordServiceStatus.LISTENING) VerifiedEmerald else DimLabel,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (wakeWordStatus == WakeWordServiceStatus.LISTENING) "WAKE:ON" else "WAKE:OFF",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (wakeWordStatus == WakeWordServiceStatus.LISTENING) VerifiedEmerald else MutedBlueGrey
                        )
                    }
                }
            }

            // ── CENTRAL HOLOGRAPHIC FRIDAY PROJECTION STAGE ──
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                FridayHolographicAvatar(
                    state = orbState,
                    amplitude = amplitude,
                    onClick = { triggerVoice() },
                    width = 250.dp,
                    height = 310.dp
                )
            }

            // ── SOUND-REACTIVE ACOUSTIC WAVEFORM RIBBON ──
            AudioWaveformRibbon(
                state = orbState,
                amplitude = amplitude,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            // ── MONOSPACE TELEMETRY DIALOGUE CONSOLE ──
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .background(PanelSurface, CutCornerShape(topEnd = 6.dp, bottomStart = 6.dp))
                    .border(0.75.dp, HairlineSlate, CutCornerShape(topEnd = 6.dp, bottomStart = 6.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Text(
                    text = if (partialTranscript.isNotBlank() && orbState == AssistantOrbState.LISTENING) {
                        "VOCAL.IN> \"$partialTranscript\""
                    } else {
                        "FRIDAY> $statusSubtitle"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (orbState == AssistantOrbState.ERROR) CrimsonDenied else MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // ── PRIMARY VOICE ACTION & TACTICAL CONSOLE STRIP ──
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Primary Voice Engage Button
                    Row(
                        modifier = Modifier
                            .weight(1.55f)
                            .height(52.dp)
                            .background(
                                if (orbState == AssistantOrbState.LISTENING || isSpeaking) AmberWarning.copy(alpha = 0.18f)
                                else ElectricCyan.copy(alpha = 0.14f),
                                CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp)
                            )
                            .border(
                                1.2.dp,
                                if (orbState == AssistantOrbState.LISTENING || isSpeaking) AmberWarning else ElectricCyan,
                                CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp)
                            )
                            .clickable { triggerVoice() }
                            .padding(horizontal = 14.dp)
                            .testTag("home_mic_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                    ) {
                        Icon(
                            imageVector = if (orbState == AssistantOrbState.LISTENING || isSpeaking) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = stringResource(if (isSpeaking) R.string.cd_stop_speaking else R.string.cd_mic),
                            tint = if (orbState == AssistantOrbState.LISTENING || isSpeaking) AmberWarning else ElectricCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (orbState == AssistantOrbState.LISTENING) "HALT MIC"
                            else if (isSpeaking) "STOP AUDIO"
                            else "TALK TO FRIDAY",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (orbState == AssistantOrbState.LISTENING || isSpeaking) AmberWarning else ElectricCyan,
                            maxLines = 1
                        )
                    }

                    TechKey(
                        label = "HD MIC",
                        subLabel = "GOOGLE VOICE",
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                PackageManager.PERMISSION_GRANTED
                            if (granted) onSystemMicTap() else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        accent = VerifiedEmerald,
                        active = true,
                        modifier = Modifier.weight(0.95f).height(52.dp).testTag("home_hd_mic_btn")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TechKey(
                        label = "OPS",
                        subLabel = "CONSOLE",
                        onClick = onOpenCommandCenter,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("home_ops_btn")
                    )
                    TechKey(
                        label = "OPTICS",
                        subLabel = "VISION",
                        onClick = onOpenVision,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("home_vision_btn")
                    )
                    TechKey(
                        label = "MEMORY",
                        subLabel = "NODES",
                        onClick = onOpenMemory,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("home_memory_btn")
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // ── COMPACT SYSTEM EVENT LEDGER ──
            GlassPanel(
                headerCode = "TELEMETRY.LOG // LIVE EVENTS",
                onClick = onOpenHistory,
                modifier = Modifier.fillMaxWidth().testTag("recent_convo_card")
            ) {
                val displayRows = recentTasks.take(3)
                if (displayRows.isNotEmpty()) {
                    displayRows.forEachIndexed { idx, row ->
                        val outcomeColor = when (row.outcome) {
                            "SUCCESS" -> VerifiedEmerald
                            "LOCKED" -> AmberWarning
                            "DENIED", "FAILED" -> CrimsonDenied
                            else -> MutedBlueGrey
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(timeFmt.format(Date(row.timestamp)), style = MaterialTheme.typography.labelSmall, color = DimLabel)
                            Text(row.outcome.take(4), style = MaterialTheme.typography.labelSmall, color = outcomeColor)
                            Text(
                                text = row.commandText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (idx < displayRows.lastIndex) {
                            HorizontalDivider(thickness = 0.5.dp, color = HairlineSlate.copy(alpha = 0.6f))
                        }
                    }
                } else {
                    val lastMsg = recentMessages.lastOrNull()
                    if (lastMsg != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (lastMsg.role == "user") "USR>" else "FRY>",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan
                            )
                            Text(
                                text = lastMsg.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Text(
                            text = "NO EVENTS LOGGED. TAP 'TALK TO FRIDAY' OR SAY \"HEY FRIDAY\".",
                            style = MaterialTheme.typography.labelSmall,
                            color = DimLabel
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "WAKE STATUS: ${wakeWordStatus.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (wakeWordStatus == WakeWordServiceStatus.LISTENING) VerifiedEmerald else DimLabel
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.clickable { onOpenChat() }.testTag("home_chat_btn")
                    ) {
                        Icon(Icons.Default.Terminal, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(14.dp))
                        Text("OPEN TRANSCRIPT →", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
