package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AssistantOrbState
import com.example.domain.model.PendingActionRequest
import com.example.domain.model.RiskLevel
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BgBottomStop
import com.example.ui.theme.CrimsonDenied
import com.example.ui.theme.DeepSpace
import com.example.ui.theme.DimLabel
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GridMajorAlpha
import com.example.ui.theme.GridMinorAlpha
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.MutedBlueGrey
import com.example.ui.theme.OfflineSlate
import com.example.ui.theme.PanelElevated
import com.example.ui.theme.PanelGlass
import com.example.ui.theme.SteelBlue
import com.example.ui.theme.SteelDim
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VoidNavy
import kotlin.math.PI
import kotlin.math.sin

/**
 * Aerospace HUD blueprint background with ultra-subtle coordinate grid, crosshair nodes,
 * and optional calm vertical scan sweep. Drawn strictly behind UI for 60 FPS efficiency.
 */
@Composable
fun HudBackground(
    modifier: Modifier = Modifier,
    enableScanSweep: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val scanY = if (enableScanSweep) {
        val infinite = rememberInfiniteTransition(label = "hudScan")
        val y by infinite.animateFloat(
            initialValue = -0.1f,
            targetValue = 1.1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 7200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "scanY"
        )
        y
    } else -1f

    Box(
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    colors = listOf(DeepSpace, VoidNavy, BgBottomStop)
                )
            )
            .drawBehind {
                val step = 36.dp.toPx()
                val minorColor = SteelDim.copy(alpha = GridMinorAlpha)
                val majorColor = HairlineSlate.copy(alpha = GridMajorAlpha)

                var x = 0f
                var xi = 0
                while (x <= size.width) {
                    drawLine(
                        color = if (xi % 4 == 0) majorColor else minorColor,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = if (xi % 4 == 0) 0.9f else 0.5f
                    )
                    x += step
                    xi++
                }
                var y = 0f
                var yi = 0
                while (y <= size.height) {
                    drawLine(
                        color = if (yi % 4 == 0) majorColor else minorColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = if (yi % 4 == 0) 0.9f else 0.5f
                    )
                    y += step
                    yi++
                }

                // Subtle technical scan beam for primary command deck
                if (scanY in 0f..1f) {
                    val beamY = scanY * size.height
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                ElectricCyan.copy(alpha = 0.06f),
                                Color.Transparent
                            ),
                            startY = beamY - 40.dp.toPx(),
                            endY = beamY + 40.dp.toPx()
                        ),
                        topLeft = Offset(0f, beamY - 40.dp.toPx()),
                        size = androidx.compose.ui.geometry.Size(size.width, 80.dp.toPx())
                    )
                    drawLine(
                        color = ElectricCyan.copy(alpha = 0.28f),
                        start = Offset(0f, beamY),
                        end = Offset(size.width, beamY),
                        strokeWidth = 0.9f
                    )
                }
            },
        content = content
    )
}

/**
 * Sharp technical instrumentation module frame with L-shaped corner registration brackets,
 * thin hairline perimeter, and optional index label header. Replaces generic rounded cards.
 */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    borderColor: Color = HairlineSlate,
    bracketColor: Color = ElectricCyan.copy(alpha = 0.65f),
    cornerCut: Dp = 8.dp,
    headerCode: String? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = CutCornerShape(topEnd = cornerCut, bottomStart = cornerCut)
    val bracketLenDp = 9.dp
    val innerModifier = Modifier
        .fillMaxWidth()
        .drawBehind {
            val bl = bracketLenDp.toPx()
            val sw = 1.6f
            // Top-left corner bracket
            drawLine(bracketColor, Offset(0f, 0f), Offset(bl, 0f), sw)
            drawLine(bracketColor, Offset(0f, 0f), Offset(0f, bl), sw)
            // Bottom-right corner bracket
            drawLine(bracketColor, Offset(size.width, size.height), Offset(size.width - bl, size.height), sw)
            drawLine(bracketColor, Offset(size.width, size.height), Offset(size.width, size.height - bl), sw)
        }
        .padding(horizontal = 14.dp, vertical = 12.dp)

    val panelContent: @Composable () -> Unit = {
        Column(modifier = innerModifier) {
            if (!headerCode.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = headerCode,
                        style = MaterialTheme.typography.labelSmall,
                        color = SteelBlue
                    )
                    HorizontalDivider(
                        modifier = Modifier.weight(1f).padding(start = 10.dp),
                        thickness = 0.75.dp,
                        color = HairlineSlate
                    )
                }
            }
            content()
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = PanelGlass,
            border = BorderStroke(0.75.dp, borderColor),
            content = panelContent
        )
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = PanelGlass,
            border = BorderStroke(0.75.dp, borderColor),
            content = panelContent
        )
    }
}

/**
 * Sharp instrumentation header bar with thin cyan index marker, coordinate breadcrumb,
 * and hairline bottom rule.
 */
@Composable
fun HudTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    moduleCode: String = "FRY",
    actions: @Composable () -> Unit = {}
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("top_bar_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = ElectricCyan
                    )
                }
            } else {
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(26.dp)
                        .background(ElectricCyan)
                )
                Spacer(Modifier.width(10.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title.uppercase(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "[$moduleCode]",
                        style = MaterialTheme.typography.labelSmall,
                        color = DimLabel
                    )
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            actions()
        }
        HorizontalDivider(thickness = 0.75.dp, color = HairlineSlate)
    }
}

/**
 * Angular telemetry status tag (no oversized rounded pills).
 */
@Composable
fun StatusPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    showDot: Boolean = true
) {
    val shape = CutCornerShape(3.dp)
    Row(
        modifier = modifier
            .background(color.copy(alpha = 0.10f), shape)
            .border(0.75.dp, color.copy(alpha = 0.55f), shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .background(color)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

/**
 * Crisp 48dp-minimum tactical key button for console operations.
 */
@Composable
fun TechKey(
    label: String,
    subLabel: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = ElectricCyan,
    active: Boolean = false
) {
    val shape = CutCornerShape(topEnd = 6.dp, bottomStart = 6.dp)
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .height(48.dp)
            .background(
                if (active) accent.copy(alpha = 0.16f) else PanelElevated,
                shape
            )
            .border(0.9.dp, if (active) accent else HairlineSlate, shape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = accent),
                onClick = onClick
            )
            .padding(horizontal = 10.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            color = if (active) accent else MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!subLabel.isNullOrBlank()) {
            Text(
                text = subLabel.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = DimLabel,
                maxLines = 1
            )
        }
    }
}

/**
 * Real-time sound-reactive aerospace oscilloscope waveform ribbon.
 * Directly visualizes live microphone RMS amplitude and state-driven harmonics.
 */
@Composable
fun AudioWaveformRibbon(
    state: AssistantOrbState,
    amplitude: Float,
    modifier: Modifier = Modifier
) {
    val isAnimated = state == AssistantOrbState.LISTENING ||
        state == AssistantOrbState.SPEAKING ||
        state == AssistantOrbState.PROCESSING ||
        state == AssistantOrbState.EXECUTING

    val phase = if (isAnimated) {
        val infinite = rememberInfiniteTransition(label = "waveformPhase")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = when (state) {
                        AssistantOrbState.LISTENING -> 650
                        AssistantOrbState.SPEAKING -> 580
                        AssistantOrbState.PROCESSING -> 1100
                        AssistantOrbState.EXECUTING -> 900
                        else -> 2400
                    },
                    easing = LinearEasing
                )
            ),
            label = "wavePhase"
        )
        p
    } else 0f

    val color = when (state) {
        AssistantOrbState.LISTENING, AssistantOrbState.SPEAKING, AssistantOrbState.PROCESSING -> ElectricCyan
        AssistantOrbState.EXECUTING -> VerifiedEmerald
        AssistantOrbState.ERROR -> CrimsonDenied
        AssistantOrbState.OFFLINE -> OfflineSlate
        AssistantOrbState.IDLE -> SteelBlue
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
    ) {
        val midY = size.height / 2f
        val barCount = 44
        val step = size.width / barCount
        val energy = when (state) {
            AssistantOrbState.LISTENING -> (0.28f + amplitude.coerceIn(0f, 1f) * 0.72f)
            AssistantOrbState.SPEAKING -> 0.58f
            AssistantOrbState.PROCESSING -> 0.42f
            AssistantOrbState.EXECUTING -> 0.52f
            AssistantOrbState.ERROR -> 0.35f
            AssistantOrbState.OFFLINE -> 0.08f
            AssistantOrbState.IDLE -> 0.14f
        }

        // Baseline reticle
        drawLine(
            color = HairlineSlate.copy(alpha = 0.7f),
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 0.75f
        )

        for (i in 0 until barCount) {
            val t = i.toFloat() / (barCount - 1)
            // Taper envelope at edges for precision instrumentation feel
            val envelope = sin(t * PI).toFloat()
            val harmonic = kotlin.math.abs(
                sin(t * 14f + phase * (if (state == AssistantOrbState.PROCESSING) 2f else 1f)) * 0.65f +
                    sin(t * 27f - phase * 1.3f) * 0.35f
            )
            val halfH = (harmonic * energy * envelope * (size.height * 0.44f)).coerceAtLeast(1.5f)
            val x = i * step + step * 0.5f
            drawLine(
                color = color.copy(alpha = (0.35f + envelope * 0.65f)),
                start = Offset(x, midY - halfH),
                end = Offset(x, midY + halfH),
                strokeWidth = 2.0f,
                cap = StrokeCap.Square
            )
        }
    }
}

fun riskColor(riskLevel: RiskLevel): Color = when (riskLevel) {
    RiskLevel.LOW -> VerifiedEmerald
    RiskLevel.MEDIUM -> ElectricCyan
    RiskLevel.HIGH -> AmberWarning
    RiskLevel.CRITICAL -> CrimsonDenied
}

@Composable
fun ActionConfirmationDialog(
    request: PendingActionRequest,
    onApprove: () -> Unit,
    onCancel: () -> Unit
) {
    val accent = riskColor(request.riskLevel)
    AlertDialog(
        onDismissRequest = onCancel,
        shape = CutCornerShape(topEnd = 14.dp, bottomStart = 14.dp),
        containerColor = PanelElevated,
        icon = {
            Icon(Icons.Default.Security, contentDescription = null, tint = accent)
        },
        title = {
            Text(
                text = "AUTHORIZATION REQUIRED",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusPill(label = "${request.riskLevel.displayName} RISK", color = accent)
                Text(
                    text = "${request.appDisplayName.uppercase()} // ${request.actionDisplayName.uppercase()}",
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricCyan
                )
                if (request.query.isNotBlank()) {
                    Text(
                        text = "ARG: \"${request.query}\"",
                        style = MaterialTheme.typography.labelMedium,
                        color = MutedBlueGrey
                    )
                }
                HorizontalDivider(thickness = 0.75.dp, color = HairlineSlate)
                Text(
                    text = request.spokenPrompt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onApprove,
                shape = CutCornerShape(4.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color.White),
                modifier = Modifier.testTag("confirm_action_approve")
            ) {
                Text("AUTHORIZE")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onCancel,
                shape = CutCornerShape(4.dp),
                border = BorderStroke(0.75.dp, HairlineSlate),
                modifier = Modifier.testTag("confirm_action_cancel")
            ) {
                Text("ABORT", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

@Composable
fun TelemetryCell(
    label: String,
    value: String,
    valueColor: Color = ElectricCyan,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = DimLabel)
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.labelLarge, color = valueColor)
    }
}

