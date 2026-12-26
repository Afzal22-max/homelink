package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.*
import com.example.platform.AudioIntercomManager
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun EmergencyAlertsScreen(
    alerts: List<AlertRecord>,
    audioManager: AudioIntercomManager,
    onSendAlert: (AlertSeverity, String, String, Boolean) -> Unit,
    onUpdateAlertStatus: (AlertRecord, AlertStatus) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val alarmActive by audioManager.isAlarmActive.collectAsStateWithLifecycle()
    var severity by remember { mutableStateOf(AlertSeverity.URGENT) }
    var customTitle by remember { mutableStateOf("") }
    var customMessage by remember { mutableStateOf("") }
    var attachLocation by remember { mutableStateOf(true) }
    var showConfirmSos by remember { mutableStateOf(false) }

    if (showConfirmSos) {
        AlertDialog(
            onDismissRequest = { showConfirmSos = false },
            icon = { Icon(Icons.Rounded.Warning, contentDescription = null, tint = StatusRed) },
            title = { Text("Trigger Emergency SOS?") },
            text = { Text("This immediately broadcasts a high-priority emergency alert to all enrolled household devices and logs the event.") },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmSos = false
                        onSendAlert(AlertSeverity.SOS, "Emergency SOS", "Immediate assistance requested by family member.", attachLocation)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusRed)
                ) { Text("Send SOS Now") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmSos = false }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
    ) {
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text("Emergency & Alerts", style = MaterialTheme.typography.titleLarge)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // SOS Button Card
            item {
                HomeLinkCard(containerColor = StatusRedBg, borderColor = StatusRed.copy(alpha = 0.35f)) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = { showConfirmSos = true },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                            shape = CircleShape,
                            modifier = Modifier.size(136.dp).testTag("sos_trigger_button")
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.Emergency, contentDescription = "Emergency SOS", modifier = Modifier.size(36.dp))
                                Text("SOS", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Checkbox(checked = attachLocation, onCheckedChange = { attachLocation = it })
                            Text("Attach GPS coordinates if permitted", style = MaterialTheme.typography.bodySmall, color = Color(0xFF7F1D1D))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    onSendAlert(AlertSeverity.TEST, "Test Alert", "Safe household test alert — no emergency.", false)
                                },
                                modifier = Modifier.testTag("test_alert_button")
                            ) {
                                Text("Test Alert")
                            }
                            if (alarmActive) {
                                Button(
                                    onClick = { audioManager.stopEmergencyTone() },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F2937))
                                ) {
                                    Icon(Icons.Rounded.VolumeOff, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Stop Alarm")
                                }
                            }
                        }
                    }
                }
            }

            // Custom Notification / Announcement Composer
            item {
                HomeLinkCard {
                    Text("Send Custom Notification / Announcement", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(AlertSeverity.URGENT, AlertSeverity.ANNOUNCEMENT, AlertSeverity.REMINDER).forEach { s ->
                            FilterChip(
                                selected = severity == s,
                                onClick = { severity = s },
                                label = { Text(s.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = customTitle,
                        onValueChange = { customTitle = it },
                        label = { Text("Alert Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = customMessage,
                        onValueChange = { customMessage = it },
                        label = { Text("Message") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (customTitle.isNotBlank() && customMessage.isNotBlank()) {
                                onSendAlert(severity, customTitle, customMessage, false)
                                customTitle = ""
                                customMessage = ""
                            }
                        },
                        enabled = customTitle.isNotBlank() && customMessage.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().testTag("send_custom_alert_button")
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Broadcast Alert")
                    }
                }
            }

            item {
                DisclosureNotice(
                    title = "Android Notification Honesty Notice",
                    body = "Emergency alerts use Android high-priority notification channels where permitted. Android does not allow ordinary apps to bypass every silent-mode, Do Not Disturb, or force-stop system restriction."
                )
            }

            item { SectionHeader(title = "Alert History", subtitle = "${alerts.size} recorded") }

            if (alerts.isEmpty()) {
                item {
                    HomeLinkCard {
                        Text("No emergency alerts recorded.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                items(alerts, key = { it.id }) { a ->
                    val statusColor = when (a.status) {
                        AlertStatus.ACTIVE.name -> StatusRed
                        AlertStatus.ACKNOWLEDGED.name -> StatusAmber
                        else -> StatusEmerald
                    }
                    HomeLinkCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${a.severity} • ${a.title}", style = MaterialTheme.typography.titleSmall)
                            StatusPill(text = a.status, color = statusColor)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(a.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "By ${a.senderName} • ${formatTimestamp(a.createdAt?.toDate()?.time ?: 0L)}" +
                                if (a.latitude != null && a.longitude != null) " • GPS ${String.format("%.4f, %.4f", a.latitude, a.longitude)}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (a.status != AlertStatus.RESOLVED.name) {
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (a.status == AlertStatus.ACTIVE.name) {
                                    OutlinedButton(onClick = { onUpdateAlertStatus(a, AlertStatus.ACKNOWLEDGED) }) {
                                        Text("Acknowledge")
                                    }
                                }
                                Button(
                                    onClick = { onUpdateAlertStatus(a, AlertStatus.RESOLVED) },
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusEmerald)
                                ) {
                                    Text("Resolve")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
