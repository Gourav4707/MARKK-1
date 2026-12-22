package com.example.ui.components

import android.app.Activity
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AssistantOrbState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonDenied
import com.example.ui.theme.DeepSpace
import com.example.ui.theme.DimLabel
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.IceBlue
import com.example.ui.theme.MutedBlueGrey
import com.example.ui.theme.PanelElevated
import com.example.ui.theme.PanelGlass
import com.example.ui.theme.SteelBlue
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VoidNavy

/**
 * Dedicated Full-Screen Holographic Avatar HUD Overlay for Lock Screen & Background Wakeups.
 * Designed specifically for hands-free and lock-screen invocation:
 * - Keeps screen awake while user is interacting with FRIDAY.
 * - Shows ONLY the authentic 2D Holographic AI Avatar of FRIDAY, real-time waveform,
 *   subtle telemetry, and live vocal dialogue console without any distracting app tabs.
 * - Allows hands-free conversation or one-tap mic triggering.
 */
@Composable
fun LockscreenAvatarHudOverlay(
    visible: Boolean,
    orbState: AssistantOrbState,
    amplitude: Float,
    statusSubtitle: String,
    partialTranscript: String,
    streamingDraft: String,
    isSpeaking: Boolean,
    isDeviceLocked: Boolean,
    onMicTap: () -> Unit,
    onStopTap: () -> Unit,
    onDismiss: () -> Unit,
    onOpenFullApp: () -> Unit
) {
    val context = LocalContext.current

    // Keep screen on while this full-screen avatar HUD overlay is active
    DisposableEffect(visible) {
        val activity = context as? Activity
        if (visible && activity != null) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (activity != null) {
                activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(350)) + slideInVertically(initialOffsetY = { -it / 6 }),
        exit = fadeOut(tween(250)) + slideOutVertically(targetOffsetY = { it / 6 })
    ) {
        HudBackground(
            enableScanSweep = true,
            modifier = Modifier
                .fillMaxSize()
                .testTag("lockscreen_avatar_hud_overlay")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // ── 1. TOP STARK AEROSPACE HUD HEADER ──
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(
                                    when (orbState) {
                                        AssistantOrbState.LISTENING -> ElectricCyan
                                        AssistantOrbState.SPEAKING -> Color(0xFFFF2A6D)
                                        AssistantOrbState.PROCESSING -> Color(0xFFFFC048)
                                        AssistantOrbState.EXECUTING -> VerifiedEmerald
                                        AssistantOrbState.ERROR -> CrimsonDenied
                                        else -> SteelBlue
                                    },
                                    CircleShape
                                )
                        )
                        Column {
                            Text(
                                "FRIDAY AI",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "// HOLOGRAPHIC HUD OVERLAY",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isDeviceLocked) {
                            StatusPill("KEYGUARD SAFE", AmberWarning, showDot = true)
                        } else {
                            StatusPill("HUD ONLINE", VerifiedEmerald, showDot = true)
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("avatar_overlay_dismiss_btn")
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Dismiss HUD Overlay",
                                tint = MutedBlueGrey
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 0.75.dp, color = HairlineSlate)

                Spacer(Modifier.height(8.dp))

                // ── 2. CENTRAL PROJECTION STAGE: ONLY THE HOLOGRAPHIC AVATAR ──
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        FridayHolographicAvatar(
                            state = orbState,
                            amplitude = amplitude,
                            onClick = onMicTap,
                            width = 280.dp,
                            height = 360.dp,
                            modifier = Modifier.testTag("lockscreen_avatar_graphic")
                        )

                        Spacer(Modifier.height(10.dp))

                        // Sound-reactive audio oscilloscope ribbon framing avatar base
                        AudioWaveformRibbon(
                            state = orbState,
                            amplitude = amplitude,
                            modifier = Modifier
                                .fillMaxWidth(0.85f)
                                .height(32.dp)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // ── 3. LIVE HUD DIALOGUE & MONOSPACE CONSOLE BOX ──
                Surface(
                    shape = CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp),
                    color = VoidNavy.copy(alpha = 0.85f),
                    border = androidx.compose.foundation.BorderStroke(0.75.dp, HairlineSlate),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when (orbState) {
                                    AssistantOrbState.LISTENING -> "HEARING IN REAL-TIME"
                                    AssistantOrbState.SPEAKING -> "FRIDAY SPEAKING"
                                    AssistantOrbState.PROCESSING -> "AI REASONING"
                                    AssistantOrbState.EXECUTING -> "DISPATCHING ACTION"
                                    AssistantOrbState.ERROR -> "SYSTEM ALERT"
                                    else -> "STANDBY READY"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = when (orbState) {
                                    AssistantOrbState.LISTENING -> ElectricCyan
                                    AssistantOrbState.SPEAKING -> Color(0xFFFF2A6D)
                                    AssistantOrbState.PROCESSING -> Color(0xFFFFC048)
                                    AssistantOrbState.EXECUTING -> VerifiedEmerald
                                    AssistantOrbState.ERROR -> CrimsonDenied
                                    else -> SteelBlue
                                },
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "SAY \"FRIDAY SUN ...\"",
                                style = MaterialTheme.typography.labelSmall,
                                color = DimLabel
                            )
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = HairlineSlate)

                        val displayText = when {
                            partialTranscript.isNotBlank() && orbState == AssistantOrbState.LISTENING ->
                                "USER> \"$partialTranscript\""
                            streamingDraft.isNotBlank() ->
                                "FRIDAY> $streamingDraft"
                            statusSubtitle.isNotBlank() ->
                                "FRIDAY> $statusSubtitle"
                            else ->
                                "Standing by. Speak command or ask anything."
                        }

                        Text(
                            text = displayText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (orbState == AssistantOrbState.ERROR) CrimsonDenied else Color.White,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                // ── 4. TACTICAL HUD CONTROLS STRIP ──
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: Standby (keeps background wake-word listening and sleeps display)
                    TechKey(
                        label = "STANDBY",
                        subLabel = "SLEEP",
                        onClick = onDismiss,
                        accent = MutedBlueGrey,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("avatar_overlay_standby_btn")
                    )

                    Spacer(Modifier.width(12.dp))

                    // Center: Large glowing Stark Mic Button (48dp+ minimum target)
                    val isListeningOrSpeaking = orbState == AssistantOrbState.LISTENING || orbState == AssistantOrbState.SPEAKING
                    val micColor = if (isSpeaking) CrimsonDenied else ElectricCyan
                    Surface(
                        shape = CircleShape,
                        color = micColor.copy(alpha = 0.2f),
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, micColor),
                        modifier = Modifier
                            .size(64.dp)
                            .clickable {
                                if (isSpeaking) onStopTap() else onMicTap()
                            }
                            .testTag("avatar_overlay_center_mic")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Default.Stop else Icons.Default.Mic,
                                contentDescription = if (isSpeaking) "Stop Speaking" else "Activate Voice Capture",
                                tint = micColor,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }

                    Spacer(Modifier.width(12.dp))

                    // Right: Full App Console (unlocks/opens full app tabs if user wants full UI)
                    TechKey(
                        label = "CONSOLE",
                        subLabel = "FULL APP",
                        onClick = onOpenFullApp,
                        accent = ElectricCyan,
                        active = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("avatar_overlay_full_console_btn")
                    )
                }
            }
        }
    }
}
