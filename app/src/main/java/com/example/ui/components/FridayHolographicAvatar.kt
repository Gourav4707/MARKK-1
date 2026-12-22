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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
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

    val isAnimated = state != AssistantOrbState.OFFLINE
    val pulse: Float
    val scanBeamY: Float
    val ringRot: Float
    val breathScale: Float
    val torsoSway: Float
    val headTilt: Float

    val infinite = rememberInfiniteTransition(label = "fridayAvatar")
    val p by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    AssistantOrbState.SPEAKING -> 420
                    AssistantOrbState.LISTENING -> 650
                    AssistantOrbState.PROCESSING -> 850
                    AssistantOrbState.EXECUTING -> 640
                    else -> 1800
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
    val bs by infinite.animateFloat(
        initialValue = 0.985f,
        targetValue = 1.018f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (state == AssistantOrbState.SPEAKING) 380 else 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathScale"
    )
    val ts by infinite.animateFloat(
        initialValue = -1.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (state == AssistantOrbState.SPEAKING) 520 else 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "torsoSway"
    )
    val ht by infinite.animateFloat(
        initialValue = -1.0f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (state == AssistantOrbState.SPEAKING) 460 else 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "headTilt"
    )
    pulse = p
    scanBeamY = sy
    ringRot = rr
    breathScale = bs
    torsoSway = ts
    headTilt = ht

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
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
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

            // Optimized outer degree vernier ticks (reduced vertex count for 60 FPS)
            val tickCount = 24
            for (i in 0 until tickCount) {
                val deg = i * (360f / tickCount) - ringRot * 0.18f
                val rad = Math.toRadians(deg.toDouble())
                val isMajor = i % 4 == 0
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

        // ── 2. THE FRIDAY AVATAR IMAGE WITH FIXED FRAME & ISOLATED BODY MOVEMENT ──
        Box(
            modifier = Modifier
                .size(width = width * 0.78f, height = height * 0.76f)
                .offset(y = (-14).dp)
                .clip(CutCornerShape(topEnd = 12.dp, bottomStart = 12.dp))
                .background(com.example.ui.theme.PanelSurface)
                .border(
                    1.2.dp,
                    auraColor.copy(alpha = if (state == AssistantOrbState.OFFLINE) 0.4f else 0.85f),
                    CutCornerShape(topEnd = 12.dp, bottomStart = 12.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            // Exact User-Provided Reference Image as Live Holographic Model with Bounded Body Movement & Viseme Phoneme Sync
            val currentTime = System.currentTimeMillis()
            val phonemeScale = com.example.voice.RealTimePhonemeExtractor.calculatePhonemeScale(
                smoothAmp,
                currentTime
            )
            val expression = com.example.voice.FacialMorphTargets.resolveExpression(state, currentTime)
            Image(
                painter = painterResource(id = R.drawable.friday_avatar),
                contentDescription = "FRIDAY live holographic talking model",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = (breathScale + (smoothAmp * 0.05f) + (expression.smileIntensity * 0.015f)) * phonemeScale,
                        scaleY = (breathScale + (smoothAmp * 0.05f) + (expression.concentrationIntensity * 0.01f)) * phonemeScale,
                        translationX = torsoSway,
                        rotationZ = headTilt + (expression.browTilt * 2.5f),
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.42f)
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
