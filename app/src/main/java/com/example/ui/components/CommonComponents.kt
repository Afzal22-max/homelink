package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.LocationRecord
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

fun formatTimestamp(epochMs: Long): String {
    if (epochMs <= 0L) return "Pending"
    val fmt = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
    return fmt.format(Date(epochMs))
}

fun formatRelativeAge(epochMs: Long): String {
    if (epochMs <= 0L) return "Unknown"
    val diffSec = ((System.currentTimeMillis() - epochMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60 -> "Just now"
        diffSec < 3600 -> "${diffSec / 60}m ago"
        diffSec < 86400 -> "${diffSec / 3600}h ago"
        else -> "${diffSec / 86400}d ago"
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun HomeLinkCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    borderColor: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    if (onClick != null) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .clickable(onClick = onClick),
            shape = shape,
            color = containerColor,
            tonalElevation = 1.dp,
            border = BorderStroke(1.dp, borderColor)
        ) {
            Column(modifier = Modifier.padding(16.dp), content = content)
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = containerColor,
            tonalElevation = 1.dp,
            border = BorderStroke(1.dp, borderColor)
        ) {
            Column(modifier = Modifier.padding(16.dp), content = content)
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    backgroundColor: Color = color.copy(alpha = 0.12f),
    icon: ImageVector? = null
) {
    Surface(
        shape = RoundedCornerShape(99.dp),
        color = backgroundColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun MemberAvatar(
    name: String,
    isParent: Boolean = false,
    sizeDp: Int = 44,
    online: Boolean = true
) {
    val initials = name.trim().split(" ").filter { it.isNotBlank() }
        .take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "F" }
    val bg = if (isParent) {
        Brush.linearGradient(listOf(IndigoPrimary, BlueSecondary))
    } else {
        Brush.linearGradient(listOf(TealTertiary, BlueSecondary))
    }
    Box(modifier = Modifier.size(sizeDp.dp)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(bg),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
        Box(
            modifier = Modifier
                .size(12.dp)
                .align(Alignment.BottomEnd)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .padding(2.dp)
                .clip(CircleShape)
                .background(if (online) StatusEmerald else StatusSlate)
        )
    }
}

@Composable
fun DisclosureNotice(
    title: String,
    body: String,
    icon: ImageVector = Icons.Rounded.Info,
    tint: Color = BlueSecondary,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = tint.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp).padding(top = 1.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = tint)
                Text(
                    body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun QuickActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    HomeLinkCard(
        modifier = modifier,
        onClick = onClick
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Interactive radar coordinate map fallback rendered via Compose Canvas when MAPS_API_KEY
 * is not yet supplied in the AI Studio Secrets panel.
 */
@Composable
fun FamilyRadarMapCanvas(
    locations: List<LocationRecord>,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val outline = MaterialTheme.colorScheme.outline

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(250.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.radialGradient(
                    listOf(primary.copy(alpha = 0.08f), MaterialTheme.colorScheme.surfaceContainer)
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension * 0.44f
            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
            listOf(0.33f, 0.66f, 1.0f).forEach { factor ->
                drawCircle(
                    color = outline.copy(alpha = 0.6f),
                    radius = maxR * factor,
                    center = center,
                    style = Stroke(width = 2f, pathEffect = if (factor < 1f) dash else null)
                )
            }
            drawLine(outline.copy(alpha = 0.4f), Offset(0f, center.y), Offset(size.width, center.y), 1.5f)
            drawLine(outline.copy(alpha = 0.4f), Offset(center.x, 0f), Offset(center.x, size.height), 1.5f)

            if (locations.isNotEmpty()) {
                val latestPerUser = locations.distinctBy { it.userId }
                val avgLat = latestPerUser.map { it.latitude }.average()
                val avgLng = latestPerUser.map { it.longitude }.average()
                latestPerUser.forEachIndexed { idx, loc ->
                    val dLat = (loc.latitude - avgLat) * 4000.0
                    val dLng = (loc.longitude - avgLng) * 4000.0
                    val dx: Float
                    val dy: Float
                    if (latestPerUser.size == 1 || (dLat == 0.0 && dLng == 0.0)) {
                        val angle = idx * 1.4
                        dx = (cos(angle) * if (idx == 0) 0.0 else maxR * 0.42).toFloat()
                        dy = (sin(angle) * if (idx == 0) 0.0 else maxR * 0.42).toFloat()
                    } else {
                        dx = dLng.toFloat().coerceIn(-maxR * 0.78f, maxR * 0.78f)
                        dy = (-dLat).toFloat().coerceIn(-maxR * 0.78f, maxR * 0.78f)
                    }
                    val pin = Offset(center.x + dx, center.y + dy)
                    val isLive = (System.currentTimeMillis() - loc.recordedAtEpochMs) < 120_000L
                    val color = if (isLive) StatusEmerald else StatusAmber
                    drawCircle(color = color.copy(alpha = 0.18f), radius = 34f, center = pin)
                    drawCircle(color = Color.White, radius = 16f, center = pin)
                    drawCircle(color = color, radius = 11f, center = pin)
                }
            } else {
                drawCircle(color = secondary.copy(alpha = 0.15f), radius = 26f, center = center)
                drawCircle(color = secondary, radius = 8f, center = center)
            }
        }
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
        ) {
            Text(
                text = if (locations.isEmpty()) "Radar Preview • No Shared Fixes Yet" else "Radar Coordinate View • ${locations.distinctBy { it.userId }.size} Device(s)",
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
