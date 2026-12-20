package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppUsageSlice
import com.example.domain.model.DailyActivityBucket
import com.example.domain.model.ExecutionAnalyticsSummary
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonDenied
import com.example.ui.theme.DimLabel
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.MutedBlueGrey
import com.example.ui.theme.OfflineSlate
import com.example.ui.theme.PanelElevated
import com.example.ui.theme.SteelDim
import com.example.ui.theme.VerifiedEmerald

/**
 * Animated radial donut gauge displaying FRIDAY's real command execution success rate
 * and outcome breakdown (Success, Denied/Failed, Locked, Cancelled).
 */
@Composable
fun SuccessRateDonutChart(
    summary: ExecutionAnalyticsSummary,
    modifier: Modifier = Modifier
) {
    var launched by remember { mutableStateOf(false) }
    LaunchedEffect(summary.totalCommands, summary.successCount) {
        launched = true
    }
    val animProgress by animateFloatAsState(
        targetValue = if (launched) 1f else 0f,
        animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
        label = "donutSweep"
    )

    val segments = remember(summary) {
        listOf(
            Triple("SUCCESS", summary.successCount, VerifiedEmerald),
            Triple("DENIED / FAIL", summary.blockedOrFailedCount, CrimsonDenied),
            Triple("LOCKED", summary.lockedCount, AmberWarning),
            Triple("CANCELLED", summary.cancelledCount, OfflineSlate)
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "Command success rate ${summary.successRatePercent} percent across ${summary.totalCommands} commands."
            }
            .testTag("analytics_success_donut"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier.size(132.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 14.dp.toPx()
                val inset = strokeW / 2f + 2.dp.toPx()
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                val topLeft = Offset(inset, inset)

                // Track ring
                drawArc(
                    color = SteelDim,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                )

                if (summary.totalCommands > 0) {
                    var startAngle = -90f
                    segments.forEach { (_, count, color) ->
                        if (count > 0) {
                            val sweep = (count.toFloat() / summary.totalCommands.toFloat()) * 360f * animProgress
                            val gap = if (segments.count { it.second > 0 } > 1) 2.5f else 0f
                            val drawnSweep = (sweep - gap).coerceAtLeast(1f)
                            drawArc(
                                color = color,
                                startAngle = startAngle,
                                sweepAngle = drawnSweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                            )
                            startAngle += sweep
                        }
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${summary.successRatePercent}%",
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (summary.totalCommands == 0) MutedBlueGrey else ElectricCyan,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "SUCCESS",
                    style = MaterialTheme.typography.labelSmall,
                    color = DimLabel
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            segments.forEach { (label, count, color) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(modifier = Modifier.size(8.dp).background(color))
                        Text(label, style = MaterialTheme.typography.labelSmall, color = MutedBlueGrey)
                    }
                    Text(
                        text = "$count",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (count > 0) MaterialTheme.colorScheme.onBackground else DimLabel
                    )
                }
            }
        }
    }
}

/**
 * Interactive 7-day stacked vertical bar chart built with Jetpack Compose Canvas.
 * Tap any day column to inspect that day's exact execution breakdown.
 */
@Composable
fun DailyActivityBarChart(
    buckets: List<DailyActivityBucket>,
    modifier: Modifier = Modifier
) {
    var selectedIndex by remember(buckets) { mutableIntStateOf(buckets.lastIndex.coerceAtLeast(0)) }
    var launched by remember { mutableStateOf(false) }
    LaunchedEffect(buckets) { launched = true }
    val heightProgress by animateFloatAsState(
        targetValue = if (launched) 1f else 0f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "barGrow"
    )

    val maxTotal = (buckets.maxOfOrNull { it.total } ?: 0).coerceAtLeast(1)
    val selected = buckets.getOrNull(selectedIndex)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("analytics_daily_bar_chart"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Legend row
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            LegendDot("SUCCESS", VerifiedEmerald)
            LegendDot("DENIED/FAIL", CrimsonDenied)
            LegendDot("LOCKED/CANCEL", AmberWarning)
        }

        // Chart canvas + tappable day columns
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
        ) {
            // Precision horizontal gridlines & baseline
            Canvas(modifier = Modifier.fillMaxSize().padding(bottom = 22.dp, top = 8.dp)) {
                val h = size.height
                val w = size.width
                listOf(0f, 0.5f, 1f).forEach { frac ->
                    val y = h * frac
                    drawLine(
                        color = if (frac == 1f) HairlineSlate else SteelDim,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = if (frac == 1f) 1.2f else 0.8f
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Bottom
            ) {
                buckets.forEachIndexed { idx, bucket ->
                    val isSelected = idx == selectedIndex
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { selectedIndex = idx }
                            .padding(horizontal = 3.dp)
                            .testTag("analytics_bar_$idx"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        // Stacked vertical bar
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .width(20.dp)
                                    .fillMaxHeight()
                            ) {
                                val chartH = size.height
                                if (bucket.total == 0) {
                                    // Zero-activity marker tick
                                    drawRect(
                                        color = if (isSelected) ElectricCyan.copy(alpha = 0.65f) else SteelDim,
                                        topLeft = Offset(0f, chartH - 3.dp.toPx()),
                                        size = Size(size.width, 3.dp.toPx())
                                    )
                                } else {
                                    val unitH = (chartH / maxTotal.toFloat()) * heightProgress
                                    var curBottom = chartH

                                    val segments = listOf(
                                        bucket.successCount to VerifiedEmerald,
                                        bucket.failedOrDeniedCount to CrimsonDenied,
                                        bucket.lockedOrCancelledCount to AmberWarning
                                    )
                                    segments.forEach { (count, col) ->
                                        if (count > 0) {
                                            val segH = (count * unitH).coerceAtLeast(3.dp.toPx())
                                            val topY = (curBottom - segH).coerceAtLeast(0f)
                                            drawRect(
                                                color = if (isSelected) col else col.copy(alpha = 0.78f),
                                                topLeft = Offset(0f, topY),
                                                size = Size(size.width, (curBottom - topY).coerceAtLeast(1f))
                                            )
                                            curBottom = topY - 1.dp.toPx()
                                        }
                                    }

                                    if (isSelected) {
                                        drawRect(
                                            color = ElectricCyan,
                                            topLeft = Offset(-2.dp.toPx(), (curBottom).coerceAtLeast(0f)),
                                            size = Size(size.width + 4.dp.toPx(), 2.dp.toPx())
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = bucket.dayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) ElectricCyan else DimLabel,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Interactive selected-day detail strip
        if (selected != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PanelElevated, CutCornerShape(topEnd = 6.dp, bottomStart = 6.dp))
                    .border(0.75.dp, HairlineSlate, CutCornerShape(topEnd = 6.dp, bottomStart = 6.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${selected.fullDateLabel.uppercase()} // ${selected.total} CMD",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan
                )
                Text(
                    text = "OK:${selected.successCount} · FAIL:${selected.failedOrDeniedCount} · HOLD:${selected.lockedOrCancelledCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedBlueGrey
                )
            }
        }
    }
}

/**
 * Horizontal distribution bars showing command volume per authorized app/subsystem.
 */
@Composable
fun AppUsageBreakdownBars(
    slices: List<AppUsageSlice>,
    modifier: Modifier = Modifier
) {
    if (slices.isEmpty()) {
        Text(
            text = "No app executions recorded yet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MutedBlueGrey
        )
        return
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        slices.take(5).forEach { slice ->
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(slice.displayName, style = MaterialTheme.typography.labelMedium)
                    Text(
                        text = "${slice.count} (${(slice.shareFraction * 100).toInt()}%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .background(SteelDim)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(slice.shareFraction.coerceIn(0.02f, 1f))
                            .fillMaxHeight()
                            .background(ElectricCyan)
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(7.dp).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = DimLabel)
    }
}
