package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.model.AssistantOrbState
import com.example.ui.components.FridayOrb
import com.example.ui.components.GlassPanel
import com.example.ui.components.HudBackground
import com.example.ui.components.StatusPill
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.MutedBlueGrey
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VoidNavy
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onboardingCompleted: Boolean,
    onContinue: (goToOnboarding: Boolean) -> Unit
) {
    LaunchedEffect(onboardingCompleted) {
        delay(1350L)
        onContinue(!onboardingCompleted)
    }

    HudBackground(modifier = Modifier.fillMaxSize(), enableScanSweep = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FridayOrb(
                state = AssistantOrbState.PROCESSING,
                amplitude = 0.25f,
                onClick = { onContinue(!onboardingCompleted) },
                size = 228.dp
            )
            Spacer(Modifier.height(28.dp))
            Text(
                text = "F.R.I.D.A.Y.",
                style = MaterialTheme.typography.displayLarge,
                color = ElectricCyan
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "AEROSPACE INTELLIGENCE CORE // v1.0",
                style = MaterialTheme.typography.labelLarge,
                color = MutedBlueGrey
            )
            Spacer(Modifier.height(20.dp))
            StatusPill(label = "INITIALIZING SYSTEMS", color = ElectricCyan)
        }
    }
}

private data class OnboardingStep(
    val title: String,
    val badge: String,
    val description: String,
    val highlights: List<String>,
    val icon: ImageVector
)

@Composable
fun OnboardingScreen(
    onComplete: () -> Unit
) {
    val steps = remember {
        listOf(
            OnboardingStep(
                title = "Voice First: Hey Friday",
                badge = "AUDIO ENGINE // 01",
                description = "Speak naturally in English, Hindi, or Hinglish. Optional local wake-word monitoring runs transparently with a visible notification and instant Stop control.",
                highlights = listOf("Echo suppression prevents self-triggering", "Audio is never streamed to cloud while idle", "Tap-to-talk always works offline & online"),
                icon = Icons.Default.GraphicEq
            ),
            OnboardingStep(
                title = "Hybrid Cloud + Local AI",
                badge = "INTELLIGENCE // 02",
                description = "Simple commands run locally with zero delay. Complex reasoning, vision, OCR, and documents use Gemini via Firebase AI Logic — no API keys stored in the APK.",
                highlights = listOf("Automatic failover for reliability", "Full Local-Only privacy mode toggle", "User-approved persistent Room memory"),
                icon = Icons.Default.Memory
            ),
            OnboardingStep(
                title = "Strict Default-Deny Security",
                badge = "ACCESS CONTROL // 03",
                description = "Every Android action passes a 3-level Permission Evaluator: App Access, Action Access, and Locked Device Access.",
                highlights = listOf("Allowlist: Spotify, YouTube, Google Maps only", "All other apps denied by default", "Never bypasses Android Keyguard or banking security"),
                icon = Icons.Default.Security
            )
        )
    }

    var page by remember { mutableIntStateOf(0) }
    val current = steps[page]

    HudBackground(modifier = Modifier.fillMaxSize(), enableScanSweep = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp)
                .widthIn(max = 560.dp)
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(label = current.badge, color = ElectricCyan)
                Text(
                    text = "0${page + 1} / 0${steps.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MutedBlueGrey
                )
            }

            AnimatedContent(targetState = current, label = "onboardingStep") { step ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = step.icon,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(56.dp)
                    )
                    Text(
                        text = step.title.uppercase(),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = step.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MutedBlueGrey,
                        textAlign = TextAlign.Center
                    )
                    GlassPanel(headerCode = "SPEC.VERIFIED", modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            step.highlights.forEach { item ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = VerifiedEmerald,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = item,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (page > 0) {
                    OutlinedButton(
                        onClick = { page-- },
                        shape = androidx.compose.foundation.shape.CutCornerShape(topEnd = 8.dp, bottomStart = 8.dp),
                        border = BorderStroke(0.75.dp, HairlineSlate),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("onboarding_back")
                    ) {
                        Text("PREV", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onBackground)
                    }
                }
                Button(
                    onClick = {
                        if (page < steps.lastIndex) page++ else onComplete()
                    },
                    shape = androidx.compose.foundation.shape.CutCornerShape(topEnd = 8.dp, bottomStart = 8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = androidx.compose.ui.graphics.Color.White),
                    modifier = Modifier
                        .weight(if (page > 0) 1.6f else 1f)
                        .height(52.dp)
                        .testTag("onboarding_next")
                ) {
                    Text(
                        text = if (page < steps.lastIndex) "CONTINUE →" else "ENGAGE CORE",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
