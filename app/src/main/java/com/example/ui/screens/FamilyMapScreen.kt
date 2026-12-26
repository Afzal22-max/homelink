package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.local.OfflineLocationEntity
import com.example.data.model.AppStrings
import com.example.data.model.LocationRecord
import com.example.platform.DeviceTelemetrySnapshot
import com.example.platform.PermissionSnapshot
import com.example.ui.components.*
import com.example.ui.theme.*
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState

@Composable
fun FamilyMapScreen(
    locations: List<LocationRecord>,
    offlineQueue: List<OfflineLocationEntity>,
    sharingEnabled: Boolean,
    permissions: PermissionSnapshot,
    telemetry: DeviceTelemetrySnapshot,
    strings: AppStrings,
    onRefreshPermissions: () -> Unit,
    onToggleSharing: () -> Unit,
    onShareNow: () -> Unit,
    onSyncOfflineQueue: () -> Unit
) {
    val context = LocalContext.current
    val locLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { onRefreshPermissions() }

    val hasValidMapsKey = remember {
        val key = BuildConfig.MAPS_API_KEY
        key.isNotBlank() && key != "MY_MAPS_API_KEY"
    }
    val latestPerUser = remember(locations) { locations.distinctBy { it.userId } }
    val pendingCount = remember(offlineQueue) { offlineQueue.count { !it.synced } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Two-Way Family Map", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Equal mutual sharing • ${if (sharingEnabled) "Active" else "Paused"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = if (telemetry.online) telemetry.networkStatus else "OFFLINE",
                    color = if (telemetry.online) StatusEmerald else StatusAmber,
                    icon = if (telemetry.online) Icons.Rounded.Wifi else Icons.Rounded.WifiOff
                )
            }
        }

        if (!telemetry.gpsEnabled) {
            item {
                DisclosureNotice(
                    title = "Location Services (GPS) Disabled",
                    body = "Turn on device Location Services in Android Settings to capture new GPS fixes. Existing pins below are LAST KNOWN LOCATION only.",
                    icon = Icons.Rounded.LocationOff,
                    tint = StatusRed
                )
            }
        }

        // Google Maps SDK when API key configured, interactive Radar Canvas fallback otherwise
        item {
            if (hasValidMapsKey && latestPerUser.isNotEmpty()) {
                val focus = LatLng(latestPerUser.first().latitude, latestPerUser.first().longitude)
                val camState = rememberCameraPositionState {
                    position = CameraPosition.fromLatLngZoom(focus, 14f)
                }
                GoogleMap(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(20.dp)),
                    cameraPositionState = camState
                ) {
                    latestPerUser.forEach { loc ->
                        val isLive = (System.currentTimeMillis() - loc.recordedAtEpochMs) < 120_000L
                        Marker(
                            state = MarkerState(position = LatLng(loc.latitude, loc.longitude)),
                            title = "${loc.displayName} (${if (isLive) "LIVE" else "LAST KNOWN"})",
                            snippet = "±${loc.accuracyMeters.toInt()}m • ${formatRelativeAge(loc.recordedAtEpochMs)}"
                        )
                    }
                }
            } else {
                FamilyRadarMapCanvas(locations = latestPerUser)
                if (!hasValidMapsKey) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Add MAPS_API_KEY in AI Studio Secrets panel to enable Google Maps street tiles. Radar view displays real GPS coordinates now.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Primary Controls
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        if (!permissions.hasAnyLocation) {
                            locLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                )
                            )
                        } else {
                            onShareNow()
                        }
                    },
                    modifier = Modifier.weight(1f).height(50.dp).testTag("share_location_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (!permissions.hasAnyLocation) "Grant Location" else strings.shareLocation, maxLines = 1)
                }
                FilledTonalButton(
                    onClick = onToggleSharing,
                    modifier = Modifier.height(50.dp).testTag("toggle_location_sharing_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(if (sharingEnabled) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(if (sharingEnabled) "Pause" else "Resume")
                }
            }
        }

        if (pendingCount > 0) {
            item {
                HomeLinkCard(containerColor = StatusAmberBg, borderColor = StatusAmber.copy(alpha = 0.4f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("$pendingCount Pending Offline Record(s)", style = MaterialTheme.typography.titleSmall, color = Color(0xFF92400E))
                            Text("Cached safely in Room SQLite until synced.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF92400E))
                        }
                        Button(onClick = onSyncOfflineQueue, modifier = Modifier.testTag("sync_offline_locations_button")) {
                            Text("Sync Now")
                        }
                    }
                }
            }
        }

        // Latest Pins Per Member (with explicit LIVE vs LAST KNOWN LOCATION badge)
        item {
            SectionHeader(title = "Authorized Household Pins", subtitle = "Accuracy, battery & freshness")
        }
        if (latestPerUser.isEmpty()) {
            item {
                HomeLinkCard {
                    Text("No locations shared yet.", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Tap \"Share My Location\" above to capture your real GPS coordinate and publish it securely to your household.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(latestPerUser, key = { it.id }) { loc ->
                val isFresh = (System.currentTimeMillis() - loc.recordedAtEpochMs) < 120_000L
                HomeLinkCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${loc.displayName} • ${loc.deviceName}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                String.format("%.5f, %.5f", loc.latitude, loc.longitude),
                                style = MaterialTheme.typography.bodySmall,
                                color = IndigoPrimary,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "${formatTimestamp(loc.recordedAtEpochMs)} (${formatRelativeAge(loc.recordedAtEpochMs)}) • ±${loc.accuracyMeters.toInt()}m • ${loc.source} • Bat ${if (loc.batteryLevel >= 0) "${loc.batteryLevel}%" else "--"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            text = if (isFresh) strings.liveLabel else strings.lastKnown,
                            color = if (isFresh) StatusEmerald else StatusAmber
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            val uri = Uri.parse("geo:${loc.latitude},${loc.longitude}?q=${loc.latitude},${loc.longitude}(${Uri.encode(loc.displayName)})")
                            val intent = Intent(Intent.ACTION_VIEW, uri)
                            if (intent.resolveActivity(context.packageManager) != null) {
                                context.startActivity(intent)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Navigation")
                    }
                }
            }
        }

        // Nearby Offline Communication Card (Honest Android capability status)
        item {
            HomeLinkCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.BluetoothSearching, contentDescription = null, tint = BlueSecondary)
                        Text("Nearby Offline Exchange", style = MaterialTheme.typography.titleSmall)
                    }
                    StatusPill(
                        text = if (telemetry.bluetoothEnabled) "BT ON" else "BT OFF",
                        color = if (telemetry.bluetoothEnabled) StatusEmerald else StatusSlate
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Bluetooth Low Energy / Wi-Fi Direct / Nearby Connections API only work at short physical range (10–100m) when both phones enable permissions. Remote long-distance location updates always require an internet channel.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // History Preview
        item {
            SectionHeader(title = "Recent Location History", subtitle = "${locations.size} cloud record(s)")
        }
        items(locations.take(8), key = { "hist_${it.id}" }) { loc ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${loc.displayName} (${loc.source})", style = MaterialTheme.typography.labelMedium)
                    Text(formatTimestamp(loc.recordedAtEpochMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
