package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.AuditLog
import com.example.data.model.UserProfile
import com.example.platform.DeviceTelemetrySnapshot
import com.example.platform.PermissionSnapshot
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun SettingsAndPrivacyScreen(
    profile: UserProfile?,
    userEmail: String,
    darkTheme: Boolean,
    languageCode: String,
    permissions: PermissionSnapshot,
    telemetry: DeviceTelemetrySnapshot,
    auditLogs: List<AuditLog>,
    onToggleTheme: (Boolean) -> Unit,
    onChangeLanguage: (String) -> Unit,
    onRefreshPermissions: () -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text("Settings & Privacy", style = MaterialTheme.typography.titleLarge)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                HomeLinkCard {
                    Text(profile?.displayName ?: "Family Member", style = MaterialTheme.typography.titleMedium)
                    Text(userEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Text("${telemetry.deviceModel} • ${telemetry.androidVersion}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            item {
                HomeLinkCard {
                    Text("Appearance & Language", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Dark Theme", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = darkTheme, onCheckedChange = onToggleTheme, modifier = Modifier.testTag("dark_theme_switch"))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Language / भाषा", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = languageCode == "en",
                            onClick = { onChangeLanguage("en") },
                            label = { Text("English") }
                        )
                        FilterChip(
                            selected = languageCode == "hi",
                            onClick = { onChangeLanguage("hi") },
                            label = { Text("हिन्दी (Hindi)") }
                        )
                    }
                }
            }

            // Live Android Privacy & Permission Dashboard
            item {
                HomeLinkCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Privacy & Permission Dashboard", style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = onRefreshPermissions) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh permissions")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    PermRow("Location (Fine / Coarse)", permissions.hasAnyLocation)
                    PermRow("Microphone (Voice / PTT)", permissions.microphone)
                    PermRow("Camera (Consented Only)", permissions.camera)
                    PermRow("Notifications (Alerts)", permissions.notifications)
                    PermRow("GPS Location Services", telemetry.gpsEnabled)
                    PermRow("Device Owner Provisioned", telemetry.isDeviceOwner)
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                            context.startActivity(intent)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Android App Settings")
                    }
                }
            }

            item {
                DisclosureNotice(
                    title = "Additional Cloud Services Checklist",
                    body = "Cloud Firestore & Google Sign-In are live in this app. For full production deployment on two remote networks, configure in the Firebase Console: Firebase Cloud Messaging (background push), Firebase Storage (voice/photo/document blobs), Cloud Functions (server-side notifications), and a coturn WebRTC TURN relay server. See docs/ANDROID_ENTERPRISE_AND_SETUP.md."
                )
            }

            item { SectionHeader(title = "Immutable Audit Log", subtitle = "${auditLogs.size} event(s)") }
            items(auditLogs.take(15), key = { it.id }) { log ->
                HomeLinkCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(log.action, style = MaterialTheme.typography.labelLarge, color = IndigoPrimary)
                        Text(formatTimestamp(log.createdAt?.toDate()?.time ?: 0L), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("${log.actorName} → ${log.target}", style = MaterialTheme.typography.bodySmall)
                    if (log.detail.isNotBlank()) {
                        Text(log.detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            item {
                Button(
                    onClick = onSignOut,
                    colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("sign_out_button")
                ) {
                    Icon(Icons.Rounded.Logout, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Secure Sign Out")
                }
            }
        }
    }
}

@Composable
private fun PermRow(label: String, granted: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        StatusPill(
            text = if (granted) "GRANTED" else "OFF",
            color = if (granted) StatusEmerald else StatusSlate
        )
    }
}
