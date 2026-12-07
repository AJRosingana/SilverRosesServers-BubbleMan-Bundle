package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.EnvironmentTelemetry
import com.example.core.model.IsolationPolicy

@Composable
fun HeroTopologyBanner(
    policy: IsolationPolicy,
    telemetry: EnvironmentTelemetry,
    runningJobs: Int,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_surface_hero_1796539397495),
                contentDescription = stringResource(R.string.cd_hero_topology),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0x55080C12),
                                Color(0xBB080C12),
                                Color(0xF0080C12),
                            ),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusPill(
                        label = if (policy.strictNonSupersedingGuard) {
                            "NON-SUPERSEDING GUARD ON"
                        } else {
                            "GUARD DISABLED"
                        },
                        dotColor = if (policy.strictNonSupersedingGuard) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                    StatusPill(
                        label = "API ${telemetry.apiLevel}",
                        dotColor = MaterialTheme.colorScheme.primary,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Bubble Isolation Arbiter",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color(0xFFEAF1FB),
                    )
                    Text(
                        text = "Quarantines lower-permissive Bubble tasks so Primary Split-Screen & $runningJobs Background Compute pipeline(s) never close.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB7C7DD),
                    )
                }
            }
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = Color(0xCC0D131D),
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFEAF1FB),
            )
        }
    }
}

@Composable
fun IsolationTopologyDiagram(
    policy: IsolationPolicy,
    telemetry: EnvironmentTelemetry,
    runningJobs: Int,
    totalOpsPerSec: Int,
    modifier: Modifier = Modifier,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val computeColor = MaterialTheme.colorScheme.secondary
    val bubbleColor = MaterialTheme.colorScheme.tertiary
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh

    val infiniteTransition = rememberInfiniteTransition(label = "topology_pulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_progress",
    )

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, outlineColor),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.section_topology),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "${telemetry.blockedSupersedes} blocked",
                    style = MaterialTheme.typography.labelMedium,
                    color = bubbleColor,
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp),
            ) {
                val w = size.width
                val h = size.height
                val nodeW = w * 0.27f
                val nodeH = h * 0.62f
                val topY = (h - nodeH) / 2f

                val primaryX = 4.dp.toPx()
                val computeX = (w - nodeW) / 2f
                val bubbleX = w - nodeW - 4.dp.toPx()

                // Connecting bus: Primary <-> Background Compute (trusted)
                val midY = h / 2f
                drawLine(
                    color = primaryColor.copy(alpha = 0.55f),
                    start = Offset(primaryX + nodeW, midY),
                    end = Offset(computeX, midY),
                    strokeWidth = 2.5.dp.toPx(),
                )
                val trustedPulseX = primaryX + nodeW + (computeX - (primaryX + nodeW)) * pulse
                drawCircle(
                    color = computeColor,
                    radius = 4.dp.toPx(),
                    center = Offset(trustedPulseX, midY),
                )

                // Connecting bus: Compute <-|-> Bubble (guarded barrier!)
                val barrierX = computeX + nodeW + (bubbleX - (computeX + nodeW)) * 0.5f
                drawLine(
                    color = bubbleColor.copy(alpha = 0.45f),
                    start = Offset(computeX + nodeW, midY),
                    end = Offset(bubbleX, midY),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                )

                if (policy.strictNonSupersedingGuard) {
                    // Glowing vertical isolation barrier
                    drawLine(
                        color = bubbleColor,
                        start = Offset(barrierX, 10.dp.toPx()),
                        end = Offset(barrierX, h - 10.dp.toPx()),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color = bubbleColor.copy(alpha = 0.22f),
                        radius = (11f + 4f * pulse).dp.toPx(),
                        center = Offset(barrierX, midY),
                    )
                    drawCircle(
                        color = bubbleColor,
                        radius = 5.dp.toPx(),
                        center = Offset(barrierX, midY),
                    )
                }

                // Draw the 3 rounded surface nodes
                listOf(
                    Triple(primaryX, primaryColor, 0.22f),
                    Triple(computeX, computeColor, 0.22f),
                    Triple(bubbleX, bubbleColor, 0.22f),
                ).forEach { (x, color, alpha) ->
                    drawRoundRect(
                        color = surfaceHigh,
                        topLeft = Offset(x, topY),
                        size = Size(nodeW, nodeH),
                        cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                    )
                    drawRoundRect(
                        color = color.copy(alpha = 0.7f),
                        topLeft = Offset(x, topY),
                        size = Size(nodeW, nodeH),
                        cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                    drawCircle(
                        color = color.copy(alpha = alpha),
                        radius = 12.dp.toPx(),
                        center = Offset(x + nodeW / 2f, topY + nodeH / 2f),
                    )
                    drawCircle(
                        color = color,
                        radius = 5.dp.toPx(),
                        center = Offset(x + nodeW / 2f, topY + nodeH / 2f),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TopologyCaption(
                    title = "Primary",
                    detail = "Task #${telemetry.primaryTaskId}",
                    color = primaryColor,
                    modifier = Modifier.weight(1f),
                )
                TopologyCaption(
                    title = "Compute",
                    detail = "$runningJobs jobs • $totalOpsPerSec/s",
                    color = computeColor,
                    modifier = Modifier.weight(1f),
                )
                TopologyCaption(
                    title = "Bubble",
                    detail = telemetry.bubbleState.label,
                    color = bubbleColor,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun TopologyCaption(
    title: String,
    detail: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = color,
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
fun ThroughputSparkline(
    samples: List<Float>,
    modifier: Modifier = Modifier,
) {
    val strokeColor = MaterialTheme.colorScheme.secondary
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp),
    ) {
        if (samples.size < 2) return@Canvas
        val w = size.width
        val h = size.height
        val padTop = 8.dp.toPx()
        val padBottom = 6.dp.toPx()
        val usableH = (h - padTop - padBottom).coerceAtLeast(1f)
        val maxVal = (samples.maxOrNull() ?: 1f).coerceAtLeast(10_000f)

        // Subtle horizontal reference grid
        for (i in 0..2) {
            val y = padTop + usableH * (i / 2f)
            drawLine(
                color = gridColor.copy(alpha = 0.5f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1.dp.toPx(),
            )
        }

        val stepX = w / (samples.size - 1).toFloat()
        val linePath = Path()
        val fillPath = Path()

        samples.forEachIndexed { index, value ->
            val x = index * stepX
            val normalized = (value / maxVal).coerceIn(0f, 1f)
            val y = padTop + usableH * (1f - normalized)
            if (index == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    strokeColor.copy(alpha = 0.34f),
                    strokeColor.copy(alpha = 0.02f),
                ),
            ),
        )
        drawPath(
            path = linePath,
            color = strokeColor,
            style = Stroke(
                width = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

@Composable
fun MetricTile(
    label: String,
    value: String,
    accent: Color,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
