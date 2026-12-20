package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.db.ChatMessageEntity
import com.example.domain.model.VoiceLanguage
import com.example.ui.components.HudBackground
import com.example.ui.components.HudTopBar
import com.example.ui.theme.CrimsonDenied
import com.example.ui.theme.DeepSpace
import com.example.ui.theme.DimLabel
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.MutedBlueGrey
import com.example.ui.theme.PanelElevated
import com.example.ui.theme.SteelBlue
import com.example.ui.theme.VerifiedEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Secondary compact technical conversation log (NOT a conventional messaging bubble app).
 */
@Composable
fun ChatScreen(
    messages: List<ChatMessageEntity>,
    streamingDraft: String,
    isSpeaking: Boolean,
    isOnline: Boolean,
    selectedLanguage: VoiceLanguage,
    onLanguageChange: (VoiceLanguage) -> Unit,
    onSend: (String) -> Unit,
    onMicTap: () -> Unit,
    onSpeak: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onClearChat: () -> Unit
) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) onMicTap() }

    LaunchedEffect(messages.size, streamingDraft.length) {
        val total = messages.size + if (streamingDraft.isNotBlank()) 1 else 0
        if (total > 0) listState.animateScrollToItem(total - 1)
    }

    HudBackground(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            HudTopBar(
                title = "Transcript",
                subtitle = if (isOnline) "SECONDARY TERMINAL // STREAM ONLINE" else "OFFLINE LOCAL DISPATCH",
                moduleCode = "LOG",
                actions = {
                    if (isSpeaking) {
                        IconButton(onClick = onStopSpeaking) {
                            Icon(Icons.Default.Stop, contentDescription = "Stop speaking", tint = ElectricCyan)
                        }
                    }
                    IconButton(onClick = onClearChat, modifier = Modifier.testTag("chat_clear_btn")) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear conversation", tint = MutedBlueGrey)
                    }
                }
            )

            // Compact language telemetry bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DeepSpace)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("LOCALE:", style = MaterialTheme.typography.labelSmall, color = DimLabel)
                VoiceLanguage.entries.forEach { lang ->
                    val active = selectedLanguage == lang
                    Box(
                        modifier = Modifier
                            .background(if (active) ElectricCyan.copy(alpha = 0.16f) else PanelElevated, CutCornerShape(3.dp))
                            .border(0.75.dp, if (active) ElectricCyan else HairlineSlate, CutCornerShape(3.dp))
                            .clickable { onLanguageChange(lang) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("lang_chip_${lang.name}")
                    ) {
                        Text(
                            text = lang.shortTag,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) ElectricCyan else MutedBlueGrey
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 0.75.dp, color = HairlineSlate)

            // Technical ledger transcript
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (messages.isEmpty() && streamingDraft.isBlank()) {
                    item {
                        Column(modifier = Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("// TRANSCRIPT CHANNEL IDLE", style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
                            Text(
                                "Primary interaction runs on the Core screen. Use this compact log for text queries, Hindi/English/Hinglish follow-ups, or reviewing past outputs.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedBlueGrey
                            )
                        }
                    }
                }

                items(messages, key = { it.id }) { msg ->
                    TranscriptEntry(
                        timestamp = timeFmt.format(Date(msg.timestamp)),
                        isUser = msg.role == "user",
                        sourceTag = msg.modelUsed.ifBlank { if (msg.role == "user") "VOICE/TXT" else "FRIDAY" }.uppercase(),
                        text = msg.text,
                        isError = msg.isError,
                        onSpeak = if (msg.role == "model" && !msg.isError) ({ onSpeak(msg.text) }) else null
                    )
                }

                if (streamingDraft.isNotBlank()) {
                    item(key = "streaming_draft") {
                        TranscriptEntry(
                            timestamp = timeFmt.format(Date()),
                            isUser = false,
                            sourceTag = "STREAMING",
                            text = "$streamingDraft▌",
                            isError = false,
                            onSpeak = null
                        )
                    }
                }
            }

            // Sharp command-line input strip
            HorizontalDivider(thickness = 0.75.dp, color = HairlineSlate)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DeepSpace)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = {
                        val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                        if (ok) onMicTap() else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    modifier = Modifier.testTag("chat_mic_btn")
                ) {
                    Icon(Icons.Default.Mic, contentDescription = stringResource(R.string.cd_mic), tint = ElectricCyan)
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Enter directive…", style = MaterialTheme.typography.labelMedium, color = DimLabel) },
                    modifier = Modifier.weight(1f).testTag("chat_input_field"),
                    maxLines = 3,
                    shape = CutCornerShape(4.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = HairlineSlate,
                        focusedTextColor = MaterialTheme.colorScheme.onBackground,
                        unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
                        cursorColor = ElectricCyan
                    )
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(ElectricCyan.copy(alpha = 0.16f), CutCornerShape(topEnd = 6.dp, bottomStart = 6.dp))
                        .border(0.9.dp, ElectricCyan, CutCornerShape(topEnd = 6.dp, bottomStart = 6.dp))
                        .clickable {
                            if (input.isNotBlank()) {
                                onSend(input)
                                input = ""
                            }
                        }
                        .testTag("chat_send_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.cd_send), tint = ElectricCyan, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun TranscriptEntry(
    timestamp: String,
    isUser: Boolean,
    sourceTag: String,
    text: String,
    isError: Boolean,
    onSpeak: (() -> Unit)?
) {
    val barColor = when {
        isError -> CrimsonDenied
        isUser -> SteelBlue
        else -> ElectricCyan
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isUser) PanelElevated.copy(alpha = 0.35f) else DeepSpace.copy(alpha = 0.65f))
            .padding(vertical = 8.dp, horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .width(2.dp)
                .height(34.dp)
                .background(barColor)
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "[$timestamp] ${if (isUser) "USR" else "FRY"} // $sourceTag",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isError) CrimsonDenied else if (isUser) MutedBlueGrey else VerifiedEmerald
                )
                if (onSpeak != null) {
                    IconButton(onClick = onSpeak, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Read aloud",
                            tint = ElectricCyan,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isError) CrimsonDenied else MaterialTheme.colorScheme.onBackground
            )
        }
    }
}
