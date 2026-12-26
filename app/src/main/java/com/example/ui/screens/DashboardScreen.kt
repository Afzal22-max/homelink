package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.*
import com.example.platform.DeviceTelemetrySnapshot
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun DashboardScreen(
    household: Household,
    currentUserId: String,
    members: List<HouseholdMember>,
    pendingRequests: List<JoinRequest>,
    messages: List<ChatMessage>,
    alerts: List<AlertRecord>,
    locations: List<LocationRecord>,
    offlinePendingCount: Int,
    telemetry: DeviceTelemetrySnapshot,
    strings: AppStrings,
    onNavigate: (String) -> Unit,
    onUpdatePresence: (PresenceStatus) -> Unit,
    onQuickHello: () -> Unit
) {
    val isParent = household.ownerId == currentUserId
    val activeAlerts = alerts.filter { it.status == AlertStatus.ACTIVE.name }
    val latestLocations = locations.distinctBy { it.userId }
    val myMember = members.firstOrNull { it.userId == currentUserId }
    val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_empty_family) else null

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = IndigoPrimary
            ) {
                Box(
                    modifier = Modifier
                        .background(Brush.linearGradient(listOf(IndigoPrimary, BlueSecondary)))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                StatusPill(
                                    text = if (isParent) "PARENT ADMIN" else "FAMILY MEMBER",
                                    color = Color.White,
                                    backgroundColor = Color.White.copy(alpha = 0.2f),
                                    icon = if (isParent) Icons.Rounded.AdminPanelSettings else Icons.Rounded.FamilyRestroom
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = household.name,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${members.size} enrolled • ${telemetry.networkStatus} • Battery ${if (telemetry.batteryLevel >= 0) "${telemetry.batteryLevel}%" else "N/A"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                            IconButton(
                                onClick = { onNavigate("settings") },
                                modifier = Modifier.testTag("dashboard_settings_button")
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Color.White)
                            }
                        }

                        // Presence Selector
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val options = listOf(PresenceStatus.HOME, PresenceStatus.AWAY, PresenceStatus.BUSY)
                            items(options) { status ->
                                val selected = myMember?.presenceStatus == status.name
                                Surface(
                                    shape = RoundedCornerShape(99.dp),
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.16f),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(99.dp))
                                        .clickable { onUpdatePresence(status) }
                                ) {
                                    Text(
                                        text = status.name.lowercase().replaceFirstChar { it.uppercase() },
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) IndigoPrimary else Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Emergency Alert Banner
        if (activeAlerts.isNotEmpty()) {
            val top = activeAlerts.first()
            item {
                HomeLinkCard(
                    onClick = { onNavigate("alerts") },
                    containerColor = StatusRedBg,
                    borderColor = StatusRed.copy(alpha = 0.4f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = StatusRed, modifier = Modifier.size(28.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${top.severity}: ${top.title}", style = MaterialTheme.typography.titleSmall, color = StatusRed)
                            Text(top.message, style = MaterialTheme.typography.bodySmall, color = Color(0xFF7F1D1D), maxLines = 2)
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Open alerts", tint = StatusRed)
                    }
                }
            }
        }

        // Pending Device Approvals Banner (Parent only)
        if (isParent && pendingRequests.isNotEmpty()) {
            item {
                HomeLinkCard(
                    onClick = { onNavigate("console") },
                    containerColor = StatusAmberBg,
                    borderColor = StatusAmber.copy(alpha = 0.4f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.PhonelinkSetup, contentDescription = null, tint = StatusAmber, modifier = Modifier.size(26.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${pendingRequests.size} Device Approval Waiting",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color(0xFF92400E)
                            )
                            Text(
                                "Review and approve ${pendingRequests.first().displayName}'s ${pendingRequests.first().deviceName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF92400E)
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Review", tint = StatusAmber)
                    }
                }
            }
        }

        // Offline queue chip if unsynced GPS items exist
        if (offlinePendingCount > 0) {
            item {
                DisclosureNotice(
                    title = "$offlinePendingCount Offline Location(s) Queued",
                    body = "Open Family Map to synchronize cached coordinates to Firestore.",
                    icon = Icons.Rounded.CloudOff,
                    tint = StatusAmber
                )
            }
        }

        // Quick Actions Grid (2x3 symmetrical for BOTH Parent & Member)
        item {
            SectionHeader(title = "Quick Actions", subtitle = "Symmetrical family tools")
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickActionTile(
                        title = strings.sos,
                        subtitle = "Alert household",
                        icon = Icons.Rounded.Emergency,
                        accent = StatusRed,
                        onClick = { onNavigate("alerts") },
                        modifier = Modifier.weight(1f).testTag("tile_sos")
                    )
                    QuickActionTile(
                        title = strings.walkieTalkie,
                        subtitle = "Push-to-talk",
                        icon = Icons.Rounded.Mic,
                        accent = IndigoPrimary,
                        onClick = { onNavigate("intercom") },
                        modifier = Modifier.weight(1f).testTag("tile_intercom")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickActionTile(
                        title = strings.map,
                        subtitle = "${latestLocations.size} shared pin(s)",
                        icon = Icons.Rounded.Map,
                        accent = TealTertiary,
                        onClick = { onNavigate("map") },
                        modifier = Modifier.weight(1f).testTag("tile_map")
                    )
                    QuickActionTile(
                        title = strings.assist,
                        subtitle = "Screen & camera",
                        icon = Icons.Rounded.ScreenShare,
                        accent = BlueSecondary,
                        onClick = { onNavigate("assist") },
                        modifier = Modifier.weight(1f).testTag("tile_assist")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickActionTile(
                        title = "Send \"HELLO\"",
                        subtitle = "Instant ping",
                        icon = Icons.Rounded.WavingHand,
                        accent = StatusEmerald,
                        onClick = onQuickHello,
                        modifier = Modifier.weight(1f).testTag("tile_quick_hello")
                    )
                    QuickActionTile(
                        title = strings.hub,
                        subtitle = "Tasks & notes",
                        icon = Icons.Rounded.Checklist,
                        accent = StatusAmber,
                        onClick = { onNavigate("hub") },
                        modifier = Modifier.weight(1f).testTag("tile_hub")
                    )
                }
            }
        }

        // Enrolled Family Devices Row
        item {
            SectionHeader(
                title = "Family Devices",
                subtitle = "Live household status",
                actionLabel = if (isParent) "Manage" else "Pair Info",
                onAction = { onNavigate("console") }
            )
        }
        item {
            if (members.size <= 1) {
                HomeLinkCard(onClick = { onNavigate("console") }) {
                    AsyncImage(
                        model = R.drawable.img_empty_family,
                        contentDescription = "Add family devices illustration",
                        placeholder = previewPainter,
                        error = previewPainter,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("Invite another family phone", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Share code ${household.inviteCode} & PIN ${household.pairingPin} from Console to enroll your second Android phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(members, key = { it.userId }) { m ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                            modifier = Modifier.width(156.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MemberAvatar(
                                        name = m.displayName,
                                        isParent = m.role == MemberRole.PARENT.name,
                                        sizeDp = 36,
                                        online = m.networkStatus != "Offline"
                                    )
                                    Column {
                                        Text(m.displayName, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(m.presenceStatus, style = MaterialTheme.typography.labelSmall, color = StatusEmerald)
                                    }
                                }
                                Text(m.deviceName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "Bat: ${if (m.batteryLevel >= 0) "${m.batteryLevel}%" else "--"} • ${m.networkStatus}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Messages Preview
        item {
            SectionHeader(
                title = "Recent Activity",
                actionLabel = "Open Chat",
                onAction = { onNavigate("chat") }
            )
        }
        item {
            HomeLinkCard(onClick = { onNavigate("chat") }) {
                val recent = messages.takeLast(3).reversed()
                if (recent.isEmpty()) {
                    Text(
                        "No messages yet. Tap \"Send HELLO\" above to ping the household!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    recent.forEachIndexed { idx, msg ->
                        if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(msg.senderName, style = MaterialTheme.typography.labelLarge)
                                Text(msg.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                formatRelativeAge(msg.createdAt?.toDate()?.time ?: 0L),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
