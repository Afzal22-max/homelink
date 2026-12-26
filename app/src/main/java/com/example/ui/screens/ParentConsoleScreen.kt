package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.platform.DeviceTelemetrySnapshot
import com.example.platform.QrCodeHelper
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun ParentConsoleScreen(
    household: Household,
    currentUserId: String,
    members: List<HouseholdMember>,
    pendingRequests: List<JoinRequest>,
    telemetry: DeviceTelemetrySnapshot,
    onApprove: (JoinRequest) -> Unit,
    onReject: (JoinRequest) -> Unit,
    onRotatePin: () -> Unit,
    onTogglePermission: (HouseholdMember, String, Boolean) -> Unit,
    onRevokeMember: (HouseholdMember) -> Unit,
    onLockDeviceNow: () -> Unit,
    onUpdateAutoPlay: (Boolean) -> Unit,
    onPostMessage: (String) -> Unit,
    onOpenQrPairing: () -> Unit = {}
) {
    val context = LocalContext.current
    val isParent = household.ownerId == currentUserId
    var selectedForPermissions by remember { mutableStateOf<HouseholdMember?>(null) }
    var showEnterpriseGuide by remember { mutableStateOf(false) }

    val qrBitmap = remember(household.inviteCode, household.pairingPin) {
        QrCodeHelper.generateQrBitmap("homelink://join?code=${household.inviteCode}&pin=${household.pairingPin}", 480)
    }

    if (showEnterpriseGuide) {
        AlertDialog(
            onDismissRequest = { showEnterpriseGuide = false },
            icon = { Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null) },
            title = { Text("Android Enterprise Device Owner Guide") },
            text = {
                Text(
                    "Standard APK installation NEVER prevents uninstalling or allows silent device control.\n\n" +
                        "For dedicated family-owned phones needing DevicePolicyManager features (lockNow, app allowlists, kiosk mode, screen-time rules):\n" +
                        "1. Back up and factory-reset the target device.\n" +
                        "2. During initial setup wizard, provision HomeLink as Device Owner using official Android Enterprise QR provisioning or ADB on a test device:\n" +
                        "   adb shell dpm set-device-owner com.aistudio.homelink.kqxmrw/.admin.HomeLinkDeviceAdminReceiver\n" +
                        "3. Disclose management status clearly to the device user.\n\n" +
                        "Current device status: ${if (telemetry.isDeviceOwner) "DEVICE OWNER ACTIVE" else if (telemetry.isDeviceAdmin) "DEVICE ADMIN ACTIVE" else "STANDARD PERSONAL DEVICE"}"
                )
            },
            confirmButton = {
                TextButton(onClick = { showEnterpriseGuide = false }) { Text("Got It") }
            }
        )
    }

    if (selectedForPermissions != null) {
        val liveTarget = members.firstOrNull { it.userId == selectedForPermissions!!.userId } ?: selectedForPermissions!!
        AlertDialog(
            onDismissRequest = { selectedForPermissions = null },
            title = { Text("Permissions • ${liveTarget.displayName}") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(PermissionLabels) { (key, label) ->
                        val enabled = liveTarget.hasPermission(key)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Switch(
                                checked = enabled,
                                enabled = isParent,
                                onCheckedChange = { onTogglePermission(liveTarget, key, it) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedForPermissions = null }) { Text("Done") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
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
                    Text(if (isParent) "Parent Console" else "Household & Pairing", style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (isParent) "Enrollment, permissions & device telemetry" else "View enrolled devices & your permissions",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = if (telemetry.isDeviceOwner) "MANAGED" else "STANDARD",
                    color = if (telemetry.isDeviceOwner) StatusEmerald else BlueSecondary
                )
            }
        }

        // QR Code & Invite Pairing Card
        item {
            HomeLinkCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Device Pairing Credentials", style = MaterialTheme.typography.titleMedium)
                    if (isParent) {
                        TextButton(onClick = onRotatePin, modifier = Modifier.testTag("rotate_pin_button")) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Rotate PIN")
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (qrBitmap != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            modifier = Modifier.size(116.dp)
                        ) {
                            Image(
                                bitmap = qrBitmap,
                                contentDescription = "Household pairing QR code",
                                modifier = Modifier.padding(6.dp).fillMaxSize()
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                        Text("Invite Code", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(household.inviteCode, style = MaterialTheme.typography.titleLarge, color = IndigoPrimary, fontWeight = FontWeight.Bold)
                        Text("6-Digit Pairing PIN", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(household.pairingPin, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("HomeLink Invite", "Code: ${household.inviteCode} | PIN: ${household.pairingPin}"))
                            onPostMessage("Pairing code copied!")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy")
                    }
                    Button(
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "Join ${household.name} on HomeLink!\nInvite Code: ${household.inviteCode}\nPairing PIN: ${household.pairingPin}")
                            }
                            context.startActivity(Intent.createChooser(send, "Share HomeLink Invite"))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }
                }
                Spacer(Modifier.height(8.dp))
                FilledTonalButton(
                    onClick = onOpenQrPairing,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_qr_pairing_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Open Full QR Pairing Screen")
                }
            }
        }

        // Pending Approvals (Parent only)
        if (isParent && pendingRequests.isNotEmpty()) {
            item { SectionHeader(title = "Pending Approvals", subtitle = "${pendingRequests.size} waiting") }
            items(pendingRequests, key = { it.id }) { req ->
                HomeLinkCard(containerColor = StatusAmberBg, borderColor = StatusAmber.copy(alpha = 0.4f)) {
                    Text("${req.displayName} • ${req.deviceName}", style = MaterialTheme.typography.titleSmall, color = Color(0xFF92400E))
                    Text("${req.deviceModel} • ${req.androidVersion}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF92400E))
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onApprove(req) },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusEmerald),
                            modifier = Modifier.weight(1f).testTag("approve_device_${req.id}")
                        ) { Text("Approve") }
                        OutlinedButton(
                            onClick = { onReject(req) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Reject") }
                    }
                }
            }
        }

        // Enrolled Devices List
        item { SectionHeader(title = "Enrolled Devices", subtitle = "${members.size} device(s)") }
        items(members, key = { it.userId }) { m ->
            HomeLinkCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MemberAvatar(m.displayName, m.role == MemberRole.PARENT.name, 44, m.networkStatus != "Offline")
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(m.displayName, style = MaterialTheme.typography.titleSmall)
                            StatusPill(
                                text = m.role,
                                color = if (m.role == MemberRole.PARENT.name) IndigoPrimary else TealTertiary
                            )
                        }
                        Text("${m.deviceName} • ${m.deviceModel}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "${m.androidVersion} • App ${m.appVersion} • Bat ${if (m.batteryLevel >= 0) "${m.batteryLevel}%" else "--"} • ${m.networkStatus}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { selectedForPermissions = m },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isParent) "Permissions" else "View Access")
                    }
                    if (isParent && m.userId != household.ownerId) {
                        OutlinedButton(
                            onClick = { onRevokeMember(m) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusRed)
                        ) {
                            Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Revoke")
                        }
                    }
                }
            }
        }

        // Device Policy Controls (Explicitly honest!)
        item {
            HomeLinkCard {
                Text("Device Policy & Household Rules", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Opt-in Auto-Play Announcements", style = MaterialTheme.typography.bodyMedium)
                        Text("Recipients still control Android volume & DND", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = household.autoPlayAnnouncements,
                        enabled = isParent,
                        onCheckedChange = onUpdateAutoPlay
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = onLockDeviceNow,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Lock (If Admin)")
                    }
                    OutlinedButton(
                        onClick = { showEnterpriseGuide = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Enterprise Guide")
                    }
                }
            }
        }

        item {
            DisclosureNotice(
                title = "Management Scope Transparency",
                body = "Lock, kiosk, and app restriction APIs only function on phones explicitly provisioned as Android Enterprise Device Owner (typically via factory reset setup). Standard installs cannot silently lock, monitor, or block uninstallation."
            )
        }
    }
}
