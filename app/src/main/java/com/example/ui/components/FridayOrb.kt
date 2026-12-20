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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.model.AssistantOrbState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonDenied
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.IceBlue
import com.example.ui.theme.OfflineSlate
import com.example.ui.theme.SteelBlue
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VoidNavy
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Original FRIDAY Intelligence Core built with precision Compose Canvas instrumentation:
 * - Outer 72-tick vernier azimuth ring
 * - Sound-reactive 36-bar radial acoustic spectrum
 * - Dual counter-rotating caliper bearing arcs
 * - Sweeping radar sector active during THINKING / PROCESSING
 * - Corner lock-on reticle brackets active during EXECUTING
 * - Multi-facet octagonal iris aperture & inner signal pulse
 *
 * Strictly restrained glow (zero generic purple/soft blob look). Optimized for 60 FPS.
 */
@Composable
fun FridayOrb(
    state: AssistantOrbState,
    amplitude: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 264.dp
) {
    val accent by animateColorAsState(
        targetValue = when (state) {
            AssistantOrbState.IDLE -> ElectricCyan
            AssistantOrbState.LISTENING -> IceBlue
            AssistantOrbState.PROCESSING -> ElectricCyan
            AssistantOrbState.SPEAKING -> ElectricCyan
            AssistantOrbState.EXECUTING -> VerifiedEmerald
            AssistantOrbState.ERROR -> CrimsonDenied
            AssistantOrbState.OFFLINE -> OfflineSlate
        },
        animationSpec = tween(280),
        label = "coreAccent"
    )

    val secondaryAccent by animateColorAsState(
        targetValue = when (state) {
            AssistantOrbState.ERROR -> AmberWarning
            AssistantOrbState.EXECUTING -> ElectricCyan
            AssistantOrbState.PROCESSING -> AmberWarning
            else -> SteelBlue
        },
        animationSpec = tween(280),
        label = "coreSecondary"
    )

    val tempo = when (state) {
        AssistantOrbState.PROCESSING -> 0.36f
        AssistantOrbState.LISTENING -> 0.58f
        AssistantOrbState.SPEAKING -> 0.62f
        AssistantOrbState.EXECUTING -> 0.42f
        AssistantOrbState.OFFLINE -> 2.1f
        else -> 1.0f
    }

    val infinite = rememberInfiniteTransition(label = "fridayCore")
    val outerRot by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween((24000 * tempo).toInt().coerceAtLeast(4200), easing = LinearEasing)
        ),
        label = "outerRot"
    )
    val midRot by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween((14000 * tempo).toInt().coerceAtLeast(2400), easing = LinearEasing)
        ),
        label = "midRot"
    )
    val scanRot by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing)
        ),
        label = "scanRot"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    AssistantOrbState.SPEAKING -> 560
                    AssistantOrbState.LISTENING -> 820
                    AssistantOrbState.PROCESSING -> 950
                    AssistantOrbState.EXECUTING -> 620
                    else -> 2400
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "corePulse"
    )

    val smoothAmp by animateFloatAsState(
        targetValue = amplitude.coerceIn(0f, 1f),
        animationSpec = tween(70),
        label = "smoothAmp"
    )

    val interaction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .size(size)
            .semantics {
                val label = if (state == AssistantOrbState.PROCESSING) "THINKING" else state.hudLabel
                contentDescription = "FRIDAY intelligence core, state $label. Tap to talk or interrupt."
            }
            .testTag("friday_orb_button")
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = false, radius = size / 2, color = accent),
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            val r = (minOf(w, h) / 2f) * 0.90f
            val ampFactor = if (state == AssistantOrbState.LISTENING) smoothAmp else if (state == AssistantOrbState.SPEAKING) 0.35f + pulse * 0.45f else 0f

            // Subtle technical crosshair axes extending to perimeter
            drawLine(
                color = HairlineSlate.copy(alpha = 0.5f),
                start = Offset(cx - r * 1.04f, cy),
                end = Offset(cx + r * 1.04f, cy),
                strokeWidth = 0.8f
            )
            drawLine(
                color = HairlineSlate.copy(alpha = 0.5f),
                start = Offset(cx, cy - r * 1.04f),
                end = Offset(cx, cy + r * 1.04f),
                strokeWidth = 0.8f
            )

            // Outer frame hairline ring
            drawCircle(
                color = HairlineSlate.copy(alpha = 0.8f),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = 1.0f)
            )

            // 72-tick vernier degree ring
            val ticks = 72
            for (i in 0 until ticks) {
                val deg = i * (360f / ticks) + outerRot * 0.12f
                val rad = deg * (PI / 180.0)
                val isMajor = i % 9 == 0
                val isMid = i % 3 == 0
                val inner = r * when {
                    isMajor -> 0.88f
                    isMid -> 0.92f
                    else -> 0.95f
                }
                val outer = r * 0.99f
                drawLine(
                    color = if (isMajor) accent.copy(alpha = 0.85f) else SteelBlue.copy(alpha = if (isMid) 0.65f else 0.32f),
                    start = Offset(cx + cos(rad).toFloat() * inner, cy + sin(rad).toFloat() * inner),
                    end = Offset(cx + cos(rad).toFloat() * outer, cy + sin(rad).toFloat() * outer),
                    strokeWidth = if (isMajor) 2.0f else if (isMid) 1.2f else 0.8f,
                    cap = StrokeCap.Butt
                )
            }

            // Sound-reactive 36-bar radial acoustic ring
            val bars = 36
            val barInnerBase = r * 0.72f
            for (i in 0 until bars) {
                val deg = i * (360f / bars) - midRot * 0.25f
                val rad = deg * (PI / 180.0)
                val harmonic = abs(sin(i * 0.7f + outerRot * 0.08f) * 0.6f + cos(i * 1.1f - midRot * 0.06f) * 0.4f)
                val extra = when (state) {
                    AssistantOrbState.LISTENING -> (0.04f + smoothAmp * 0.16f) * harmonic
                    AssistantOrbState.SPEAKING -> (0.05f + (0.4f + pulse * 0.6f) * 0.12f) * harmonic
                    AssistantOrbState.PROCESSING -> 0.08f * harmonic
                    AssistantOrbState.EXECUTING -> 0.09f * harmonic
                    AssistantOrbState.ERROR -> 0.04f * harmonic
                    else -> 0.025f * harmonic
                }
                val p1 = Offset(cx + cos(rad).toFloat() * barInnerBase, cy + sin(rad).toFloat() * barInnerBase)
                val p2 = Offset(cx + cos(rad).toFloat() * (barInnerBase + r * extra), cy + sin(rad).toFloat() * (barInnerBase + r * extra))
                drawLine(
                    color = accent.copy(alpha = if (state == AssistantOrbState.OFFLINE) 0.25f else (0.35f + harmonic * 0.55f)),
                    start = p1,
                    end = p2,
                    strokeWidth = 2.0f,
                    cap = StrokeCap.Butt
                )
            }

            // Scanning radar sector during PROCESSING / THINKING or LISTENING
            if (state == AssistantOrbState.PROCESSING || state == AssistantOrbState.LISTENING || state == AssistantOrbState.EXECUTING) {
                val scanR = r * 0.85f
                rotate(degrees = scanRot, pivot = Offset(cx, cy)) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            0f to Color.Transparent,
                            0.72f to Color.Transparent,
                            0.92f to accent.copy(alpha = 0.22f),
                            1f to accent.copy(alpha = 0.52f),
                            center = Offset(cx, cy)
                        ),
                        startAngle = 0f,
                        sweepAngle = 72f,
                        useCenter = true,
                        topLeft = Offset(cx - scanR, cy - scanR),
                        size = Size(scanR * 2, scanR * 2)
                    )
                }
            }

            // Bearing caliper ring 1 (clockwise)
            val caliperR = r * 0.66f
            rotate(degrees = outerRot, pivot = Offset(cx, cy)) {
                val rectSize = Size(caliperR * 2, caliperR * 2)
                val tl = Offset(cx - caliperR, cy - caliperR)
                listOf(10f to 62f, 130f to 48f, 225f to 86f).forEach { (start, sweep) ->
                    drawArc(
                        color = accent.copy(alpha = 0.88f),
                        startAngle = start,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = tl,
                        size = rectSize,
                        style = Stroke(width = 3.2f, cap = StrokeCap.Butt)
                    )
                }
                // Caliper index notches
                listOf(0.0, 120.0, 240.0).forEach { deg ->
                    val rad = deg * (PI / 180.0)
                    drawLine(
                        color = secondaryAccent.copy(alpha = 0.9f),
                        start = Offset(cx + cos(rad).toFloat() * (caliperR - 6f), cy + sin(rad).toFloat() * (caliperR - 6f)),
                        end = Offset(cx + cos(rad).toFloat() * (caliperR + 7f), cy + sin(rad).toFloat() * (caliperR + 7f)),
                        strokeWidth = 2.0f
                    )
                }
            }

            // Bearing caliper ring 2 (counter-clockwise)
            val innerArcR = r * (0.52f + ampFactor * 0.04f)
            rotate(degrees = midRot, pivot = Offset(cx, cy)) {
                val rectSize = Size(innerArcR * 2, innerArcR * 2)
                val tl = Offset(cx - innerArcR, cy - innerArcR)
                listOf(0f to 42f, 90f to 42f, 180f to 42f, 270f to 42f).forEach { (start, sweep) ->
                    drawArc(
                        color = secondaryAccent.copy(alpha = 0.82f),
                        startAngle = start,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = tl,
                        size = rectSize,
                        style = Stroke(width = 2.0f, cap = StrokeCap.Butt)
                    )
                }
            }

            // Signal expansion pulse ring (state-driven)
            if (state != AssistantOrbState.OFFLINE) {
                val waveR = r * (0.36f + pulse * 0.28f + ampFactor * 0.08f)
                drawCircle(
                    color = accent.copy(alpha = (1f - pulse) * 0.42f),
                    radius = waveR,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.4f)
                )
            }

            // Recessed dark optics chamber
            val chamberR = r * 0.39f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.26f), VoidNavy.copy(alpha = 0.96f)),
                    center = Offset(cx, cy),
                    radius = chamberR
                ),
                radius = chamberR,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = accent.copy(alpha = 0.78f),
                radius = chamberR,
                center = Offset(cx, cy),
                style = Stroke(width = 1.5f)
            )

            // Rotating octagonal precision iris aperture
            val sides = 8
            val octR = chamberR * (0.64f + pulse * 0.06f + ampFactor * 0.08f)
            val irisPath = Path()
            for (i in 0 until sides) {
                val rad = Math.toRadians((i * 360.0 / sides) + midRot * 0.4)
                val px = cx + cos(rad).toFloat() * octR
                val py = cy + sin(rad).toFloat() * octR
                if (i == 0) irisPath.moveTo(px, py) else irisPath.lineTo(px, py)
            }
            irisPath.close()
            drawPath(
                path = irisPath,
                color = accent.copy(alpha = 0.75f),
                style = Stroke(width = 1.6f)
            )

            // Inner glowing precision nucleus diamond
            val nR = chamberR * (0.28f + pulse * 0.06f + ampFactor * 0.12f)
            val coreDiamond = Path().apply {
                moveTo(cx, cy - nR)
                lineTo(cx + nR, cy)
                lineTo(cx, cy + nR)
                lineTo(cx - nR, cy)
                close()
            }
            drawPath(
                path = coreDiamond,
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.95f), accent),
                    center = Offset(cx, cy),
                    radius = nR * 1.1f
                )
            )

            // Outer corner lock-on reticle brackets (sharper during EXECUTING / LISTENING)
            val brkDist = r * 1.01f
            val brkLen = r * if (state == AssistantOrbState.EXECUTING) 0.14f else 0.09f
            val brkColor = if (state == AssistantOrbState.EXECUTING) VerifiedEmerald else accent.copy(alpha = 0.55f)
            val sw = if (state == AssistantOrbState.EXECUTING) 2.4f else 1.4f
            // Top-left
            drawLine(brkColor, Offset(cx - brkDist, cy - brkDist), Offset(cx - brkDist + brkLen, cy - brkDist), sw)
            drawLine(brkColor, Offset(cx - brkDist, cy - brkDist), Offset(cx - brkDist, cy - brkDist + brkLen), sw)
            // Top-right
            drawLine(brkColor, Offset(cx + brkDist, cy - brkDist), Offset(cx + brkDist - brkLen, cy - brkDist), sw)
            drawLine(brkColor, Offset(cx + brkDist, cy - brkDist), Offset(cx + brkDist, cy - brkDist + brkLen), sw)
            // Bottom-left
            drawLine(brkColor, Offset(cx - brkDist, cy + brkDist), Offset(cx - brkDist + brkLen, cy + brkDist), sw)
            drawLine(brkColor, Offset(cx - brkDist, cy + brkDist), Offset(cx - brkDist, cy + brkDist - brkLen), sw)
            // Bottom-right
            drawLine(brkColor, Offset(cx + brkDist, cy + brkDist), Offset(cx + brkDist - brkLen, cy + brkDist), sw)
            drawLine(brkColor, Offset(cx + brkDist, cy + brkDist), Offset(cx + brkDist, cy + brkDist - brkLen), sw)
        }
    }
}
