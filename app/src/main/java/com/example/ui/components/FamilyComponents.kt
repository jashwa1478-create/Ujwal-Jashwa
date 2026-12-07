package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ChildDevice
import com.example.data.model.FamilySafetyEngine
import com.example.data.model.GeofenceZone
import com.example.ui.theme.AmberGold
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MintSage
import com.example.ui.theme.PetrolTeal
import com.example.ui.theme.WarmCoral
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

fun avatarColorForKey(key: String): Color = when (key.uppercase()) {
    "CORAL" -> WarmCoral
    "AMBER" -> AmberGold
    "MINT" -> MintSage
    else -> PetrolTeal
}

fun formatMinutesCompact(totalMinutes: Int): String {
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}

fun formatRelativeTimestamp(ts: Timestamp?): String {
    if (ts == null) return "Just now"
    val diffSec = ((System.currentTimeMillis() - ts.toDate().time) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60 -> "Just now"
        diffSec < 3600 -> "${diffSec / 60}m ago"
        diffSec < 86400 -> "${diffSec / 3600}h ago"
        else -> SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(ts.toDate().time))
    }
}

@Composable
fun ScreenTimeArcGauge(
    usedMinutes: Int,
    totalAllowedMinutes: Int,
    locked: Boolean,
    modifier: Modifier = Modifier,
) {
    val rawProgress = if (totalAllowedMinutes <= 0) 1f else (usedMinutes.toFloat() / totalAllowedMinutes.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
        label = "screenTimeArc"
    )

    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val activeColor = when {
        locked || rawProgress >= 0.95f -> MaterialTheme.colorScheme.tertiary
        rawProgress >= 0.75f -> AmberGold
        else -> MaterialTheme.colorScheme.secondary
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(164.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            val strokeWidth = 14.dp.toPx()
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)

            drawArc(
                color = trackColor,
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            drawArc(
                color = activeColor,
                startAngle = 140f,
                sweepAngle = 260f * animatedProgress,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = formatMinutesCompact(usedMinutes),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "of ${formatMinutesCompact(totalAllowedMinutes)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            val rem = (totalAllowedMinutes - usedMinutes).coerceAtLeast(0)
            Text(
                text = if (locked) "PAUSED" else "${formatMinutesCompact(rem)} left",
                style = MaterialTheme.typography.labelSmall,
                color = activeColor
            )
        }
    }
}

@Composable
fun SafeZoneRadarCanvas(
    child: ChildDevice,
    zones: List<GeofenceZone>,
    modifier: Modifier = Modifier,
) {
    val bgTop = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    val bgBottom = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.25f)
    val ringColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    val zoneFill = MintSage.copy(alpha = 0.22f)
    val zoneStroke = MintSage
    val pinColor = WarmCoral
    val centerPinColor = PetrolTeal

    Surface(
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(listOf(bgTop, bgBottom)))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val maxR = min(size.width, size.height) * 0.42f

                // Concentric radar rings
                listOf(0.35f, 0.68f, 1.0f).forEach { factor ->
                    drawCircle(
                        color = ringColor,
                        radius = maxR * factor,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
                // Crosshair grid lines
                drawLine(ringColor, Offset(cx - maxR, cy), Offset(cx + maxR, cy), strokeWidth = 1.dp.toPx())
                drawLine(ringColor, Offset(cx, cy - maxR), Offset(cx, cy + maxR), strokeWidth = 1.dp.toPx())

                val childLat = child.lastLatitude
                val childLng = child.lastLongitude

                // Plot geofences relative to child or first zone
                val refLat = childLat ?: zones.firstOrNull()?.latitude
                val refLng = childLng ?: zones.firstOrNull()?.longitude

                if (refLat != null && refLng != null) {
                    val activeZones = zones.filter { it.enabled }
                    val maxDist = activeZones.maxOfOrNull {
                        FamilySafetyEngine.distanceMeters(refLat, refLng, it.latitude, it.longitude) + it.radiusMeters
                    }?.coerceAtLeast(500.0) ?: 1000.0

                    activeZones.forEachIndexed { idx, zone ->
                        val dLat = (zone.latitude - refLat) * 111_000.0
                        val dLng = (zone.longitude - refLng) * 111_000.0 * cos(Math.toRadians(refLat))
                        val pxX = cx + ((dLng / maxDist) * maxR).toFloat().coerceIn(-maxR * 0.8f, maxR * 0.8f)
                        val pxY = cy - ((dLat / maxDist) * maxR).toFloat().coerceIn(-maxR * 0.8f, maxR * 0.8f)
                        val zonePxR = ((zone.radiusMeters / maxDist) * maxR).toFloat().coerceIn(18.dp.toPx(), maxR * 0.65f)

                        drawCircle(color = zoneFill, radius = zonePxR, center = Offset(pxX, pxY))
                        drawCircle(
                            color = zoneStroke,
                            radius = zonePxR,
                            center = Offset(pxX, pxY),
                            style = Stroke(width = 2.dp.toPx())
                        )
                        drawCircle(color = centerPinColor, radius = 4.dp.toPx(), center = Offset(pxX, pxY))
                    }

                    // Child live beacon in center
                    if (childLat != null && childLng != null) {
                        drawCircle(color = pinColor.copy(alpha = 0.25f), radius = 18.dp.toPx(), center = Offset(cx, cy))
                        drawCircle(color = Color.White, radius = 9.dp.toPx(), center = Offset(cx, cy))
                        drawCircle(color = pinColor, radius = 6.dp.toPx(), center = Offset(cx, cy))
                    }
                } else {
                    // Decorative orbital dots when no GPS fix yet
                    val angle = 0.8
                    val dx = (cos(angle) * maxR * 0.55f).toFloat()
                    val dy = (sin(angle) * maxR * 0.55f).toFloat()
                    drawCircle(color = zoneFill, radius = 26.dp.toPx(), center = Offset(cx + dx, cy - dy))
                    drawCircle(color = centerPinColor, radius = 6.dp.toPx(), center = Offset(cx, cy))
                }
            }

            // Bottom HUD bar inside radar
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = child.lastLocationLabel ?: "Awaiting first GPS check-in",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val coords = if (child.lastLatitude != null && child.lastLongitude != null) {
                            "%.4f, %.4f • ±%dm".format(
                                child.lastLatitude,
                                child.lastLongitude,
                                (child.lastAccuracyMeters ?: 0.0).toInt()
                            )
                        } else {
                            "Open Child Mode and tap Sync or Check-In"
                        }
                        Text(
                            text = coords,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = CircleShape
                    ) {
                        Text(
                            text = "${zones.count { it.enabled }} zones",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StatusChip(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = contentColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
