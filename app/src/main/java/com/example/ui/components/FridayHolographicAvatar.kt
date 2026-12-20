package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AssistantOrbState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonDenied
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.IceBlue
import com.example.ui.theme.OfflineSlate
import com.example.ui.theme.SteelBlue
import com.example.ui.theme.VerifiedEmerald
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// FRIDAY Comic Holographic Palette tokens
private val HologramRuby = Color(0xFFFF2A6D)
private val HologramGold = Color(0xFFFFC048)
private val HologramCoral = Color(0xFFFF5E7E)

private val CALIBRATION_ARCS = listOf(15f to 60f, 135f to 50f, 240f to 75f)
private val CROSSHAIR_RATIOS = listOf(0.15f to 0.22f, 0.85f to 0.22f, 0.50f to 0.65f)

/**
 * Cinematic Holographic FRIDAY AI Avatar:
 * Displays the authentic comic holographic avatar of FRIDAY inside a Stark Industries
 * aerospace holographic projection field.
 *
 * State Behaviors:
 * - IDLE: Subtle holographic luminescence, particle oscillation, ambient breathing aura.
 * - LISTENING: Ice-cyan aura expansion, live sound-reactive acoustic waves framing the avatar.
 * - PROCESSING / THINKING: Precision vertical scanning laser beam sweeps down her form with coordinate reticles.
 * - SPEAKING: Rhythmic vocal energy pulses emanating from her chest & collar, harmonic wave ripples.
 * - EXECUTING: Emerald target lock brackets and active telemetry.
 * - ERROR: Diagnostic amber-crimson pulse.
 * - OFFLINE: Muted standby mode.
 */
@Composable
fun FridayHolographicAvatar(
    state: AssistantOrbState,
    amplitude: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 240.dp,
    height: Dp = 310.dp
) {
    val auraColor by animateColorAsState(
        targetValue = when (state) {
            AssistantOrbState.IDLE -> HologramCoral
            AssistantOrbState.LISTENING -> ElectricCyan
            AssistantOrbState.PROCESSING -> HologramGold
            AssistantOrbState.SPEAKING -> HologramRuby
            AssistantOrbState.EXECUTING -> VerifiedEmerald
            AssistantOrbState.ERROR -> CrimsonDenied
            AssistantOrbState.OFFLINE -> OfflineSlate
        },
        animationSpec = tween(300),
        label = "avatarAura"
    )

    val tempo = when (state) {
        AssistantOrbState.SPEAKING -> 0.65f
        AssistantOrbState.LISTENING -> 0.75f
        AssistantOrbState.PROCESSING -> 0.45f
        AssistantOrbState.EXECUTING -> 0.55f
        AssistantOrbState.OFFLINE -> 2.2f
        else -> 1.0f
    }

    val isAnimated = state != AssistantOrbState.IDLE && state != AssistantOrbState.OFFLINE
    val pulse: Float
    val scanBeamY: Float
    val ringRot: Float

    if (isAnimated) {
        val infinite = rememberInfiniteTransition(label = "fridayAvatar")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = when (state) {
                        AssistantOrbState.SPEAKING -> 540
                        AssistantOrbState.LISTENING -> 780
                        AssistantOrbState.PROCESSING -> 850
                        AssistantOrbState.EXECUTING -> 640
                        else -> 1200
                    },
                    easing = FastOutSlowInEasing
                ),
                repeatMode = RepeatMode.Reverse
            ),
            label = "avatarPulse"
        )
        val sy by infinite.animateFloat(
            initialValue = -0.1f,
            targetValue = 1.1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (state == AssistantOrbState.PROCESSING) 1400 else 3200,
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "scanBeamY"
        )
        val rr by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween((18000 * tempo).toInt().coerceAtLeast(3200), easing = LinearEasing)
            ),
            label = "ringRot"
        )
        pulse = p
        scanBeamY = sy
        ringRot = rr
    } else {
        pulse = 0.2f
        scanBeamY = -1f
        ringRot = 0f
    }

    val smoothAmp by animateFloatAsState(
        targetValue = if (state == AssistantOrbState.LISTENING || state == AssistantOrbState.SPEAKING) {
            amplitude.coerceIn(0f, 1f)
        } else 0f,
        animationSpec = tween(60),
        label = "smoothAmp"
    )

    val interaction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .semantics {
                val label = if (state == AssistantOrbState.PROCESSING) "THINKING" else state.hudLabel
                contentDescription = "FRIDAY holographic AI avatar, state $label. Tap to talk or interrupt."
            }
            .testTag("friday_avatar_button")
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = false, color = auraColor),
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        // ── 1. BACKGROUND HOLOGRAPHIC PROJECTION & ENERGY FIELD ──
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h * 0.44f
            val baseR = minOf(w, h) * 0.46f
            val ampBoost = if (state == AssistantOrbState.LISTENING) smoothAmp * 0.18f else 0f
            val speakBoost = if (state == AssistantOrbState.SPEAKING) pulse * 0.15f else 0f

            // Ambient Holographic Radiance
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        auraColor.copy(alpha = if (state == AssistantOrbState.OFFLINE) 0.12f else (0.28f + speakBoost + ampBoost)),
                        auraColor.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = baseR * (1.18f + ampBoost + speakBoost)
                ),
                radius = baseR * (1.18f + ampBoost + speakBoost),
                center = Offset(cx, cy)
            )

            // Floor holographic emitter disc (projector base)
            val floorY = h * 0.90f
            val floorW = w * 0.78f
            val floorH = 26.dp.toPx()
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        auraColor.copy(alpha = 0.35f),
                        ElectricCyan.copy(alpha = 0.15f),
                        Color.Transparent
                    ),
                    center = Offset(cx, floorY),
                    radius = floorW / 2f
                ),
                topLeft = Offset(cx - floorW / 2f, floorY - floorH / 2f),
                size = Size(floorW, floorH)
            )
            drawOval(
                color = auraColor.copy(alpha = 0.75f),
                topLeft = Offset(cx - floorW * 0.38f, floorY - floorH * 0.38f),
                size = Size(floorW * 0.76f, floorH * 0.76f),
                style = Stroke(width = 1.2f)
            )

            // Upward projector beam guide lines
            drawLine(
                color = auraColor.copy(alpha = 0.25f),
                start = Offset(cx - floorW * 0.38f, floorY),
                end = Offset(cx - baseR * 0.65f, cy + baseR * 0.3f),
                strokeWidth = 0.8f
            )
            drawLine(
                color = auraColor.copy(alpha = 0.25f),
                start = Offset(cx + floorW * 0.38f, floorY),
                end = Offset(cx + baseR * 0.65f, cy + baseR * 0.3f),
                strokeWidth = 0.8f
            )

            // Concentric Caliper Holographic Arc Rings (Surrounding FRIDAY's head & shoulders)
            val arcR = baseR * 0.88f
            rotate(degrees = ringRot, pivot = Offset(cx, cy)) {
                CALIBRATION_ARCS.forEach { (start, sweep) ->
                    drawArc(
                        color = auraColor.copy(alpha = 0.75f),
                        startAngle = start,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(cx - arcR, cy - arcR),
                        size = Size(arcR * 2, arcR * 2),
                        style = Stroke(width = 2.0f, cap = StrokeCap.Round)
                    )
                }
            }

            // Outer degree vernier ticks
            val tickCount = 40
            for (i in 0 until tickCount) {
                val deg = i * (360f / tickCount) - ringRot * 0.18f
                val rad = Math.toRadians(deg.toDouble())
                val isMajor = i % 5 == 0
                val inner = arcR * if (isMajor) 0.94f else 0.97f
                val outer = arcR * 1.01f
                drawLine(
                    color = if (isMajor) auraColor.copy(alpha = 0.8f) else SteelBlue.copy(alpha = 0.35f),
                    start = Offset(cx + cos(rad).toFloat() * inner, cy + sin(rad).toFloat() * inner),
                    end = Offset(cx + cos(rad).toFloat() * outer, cy + sin(rad).toFloat() * outer),
                    strokeWidth = if (isMajor) 1.6f else 0.8f
                )
            }

            // Audio-reactive voice wave expansion ring
            if (state == AssistantOrbState.LISTENING || state == AssistantOrbState.SPEAKING) {
                val waveRadius = baseR * (0.60f + (pulse * 0.32f) + ampBoost * 0.5f)
                drawCircle(
                    color = auraColor.copy(alpha = (1f - pulse) * 0.55f),
                    radius = waveRadius,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.6f)
                )
            }
        }

        // ── 2. THE FRIDAY AVATAR IMAGE WITH CORNER BRACKET RETICLE ──
        Box(
            modifier = Modifier
                .size(width = width * 0.78f, height = height * 0.76f)
                .offset(y = (-14).dp),
            contentAlignment = Alignment.Center
        ) {
            // Precision corner reticle brackets framing FRIDAY
            Canvas(modifier = Modifier.fillMaxSize()) {
                val bw = 16.dp.toPx()
                val sw = if (state == AssistantOrbState.EXECUTING) 2.4f else 1.4f
                val bc = if (state == AssistantOrbState.EXECUTING) VerifiedEmerald else auraColor.copy(alpha = 0.75f)

                // Top-left bracket
                drawLine(bc, Offset(0f, 0f), Offset(bw, 0f), sw)
                drawLine(bc, Offset(0f, 0f), Offset(0f, bw), sw)
                // Top-right bracket
                drawLine(bc, Offset(size.width, 0f), Offset(size.width - bw, 0f), sw)
                drawLine(bc, Offset(size.width, 0f), Offset(size.width, bw), sw)
                // Bottom-left bracket
                drawLine(bc, Offset(0f, size.height), Offset(bw, size.height), sw)
                drawLine(bc, Offset(0f, size.height), Offset(0f, size.height - bw), sw)
                // Bottom-right bracket
                drawLine(bc, Offset(size.width, size.height), Offset(size.width - bw, size.height), sw)
                drawLine(bc, Offset(size.width, size.height), Offset(size.width, size.height - bw), sw)
            }

            // Comic Avatar Image
            Image(
                painter = painterResource(id = R.drawable.friday_avatar),
                contentDescription = "FRIDAY AI holographic avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp)
                    .clip(CutCornerShape(topEnd = 12.dp, bottomStart = 12.dp))
                    .background(com.example.ui.theme.PanelSurface)
                    .border(
                        1.2.dp,
                        auraColor.copy(alpha = if (state == AssistantOrbState.OFFLINE) 0.4f else 0.85f),
                        CutCornerShape(topEnd = 12.dp, bottomStart = 12.dp)
                    )
            )

            // Scanning laser HUD sweep over FRIDAY's figure (Canvas overlay)
            Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                if (scanBeamY in 0f..1f) {
                    val y = scanBeamY * size.height
                    // Glowing scan beam
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                auraColor.copy(alpha = if (state == AssistantOrbState.PROCESSING) 0.28f else 0.12f),
                                Color.Transparent
                            ),
                            startY = y - 18.dp.toPx(),
                            endY = y + 18.dp.toPx()
                        ),
                        topLeft = Offset(0f, y - 18.dp.toPx()),
                        size = Size(size.width, 36.dp.toPx())
                    )
                    drawLine(
                        color = auraColor.copy(alpha = if (state == AssistantOrbState.PROCESSING) 0.85f else 0.45f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.2f
                    )
                }

                // Precision micro coordinate crosshairs on HUD
                val crossSize = 6.dp.toPx()
                CROSSHAIR_RATIOS.forEach { (rx, ry) ->
                    val px = size.width * rx
                    val py = size.height * ry
                    drawLine(auraColor.copy(alpha = 0.5f), Offset(px - crossSize, py), Offset(px + crossSize, py), 0.75f)
                    drawLine(auraColor.copy(alpha = 0.5f), Offset(px, py - crossSize), Offset(px, py + crossSize), 0.75f)
                }
            }
        }

        // ── 3. HOLOGRAPHIC SYSTEM IDENTIFIER / STATE TAG ──
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset(y = (-6).dp)
        ) {
            StatusPill(
                label = when (state) {
                    AssistantOrbState.IDLE -> "FRIDAY // STANDBY"
                    AssistantOrbState.LISTENING -> "FRIDAY // RECEIVING VOICE"
                    AssistantOrbState.PROCESSING -> "FRIDAY // COMPUTING GEMINI"
                    AssistantOrbState.SPEAKING -> "FRIDAY // VOCALIZING"
                    AssistantOrbState.EXECUTING -> "FRIDAY // EXECUTING TASK"
                    AssistantOrbState.ERROR -> "FRIDAY // SYSTEM ATTENTION"
                    AssistantOrbState.OFFLINE -> "FRIDAY // OFFLINE STANDBY"
                },
                color = auraColor
            )
        }
    }
}
