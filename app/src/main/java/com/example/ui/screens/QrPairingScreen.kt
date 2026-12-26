package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.Household
import com.example.data.model.JoinRequest
import com.example.platform.PairingPinGenerator
import com.example.platform.QrCodeHelper
import com.example.ui.components.DisclosureNotice
import com.example.ui.components.HomeLinkCard
import com.example.ui.components.QrScannerDialog
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.*

@Composable
fun QrPairingScreen(
    household: Household,
    currentUserId: String,
    deviceModel: String,
    pendingRequests: List<JoinRequest>,
    onRotatePin: () -> Unit,
    onApprove: (JoinRequest) -> Unit,
    onReject: (JoinRequest) -> Unit,
    onJoinHousehold: (inviteCode: String, pin: String, deviceNickname: String) -> Unit,
    onPostMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val isParent = household.ownerId == currentUserId
    var tab by remember { mutableIntStateOf(0) } // 0 = Show QR, 1 = Enter Code/PIN
    var confirmRotate by remember { mutableStateOf(false) }
    var showScanner by remember { mutableStateOf(false) }

    // Manual join fields for enrolling into another household
    var joinCode by remember { mutableStateOf("") }
    var joinPin by remember { mutableStateOf("") }
    var joinDeviceName by remember { mutableStateOf(deviceModel) }

    if (showScanner) {
        QrScannerDialog(
            onScanned = { parsed ->
                joinCode = parsed.inviteCode
                joinPin = parsed.pairingPin
                showScanner = false
                tab = 1
                val nameSuffix = parsed.householdName?.let { " for $it" }.orEmpty()
                onPostMessage("QR scanned$nameSuffix! Review and tap Send Pairing Request.")
            },
            onDismiss = { showScanner = false }
        )
    }

    val pairingPayload = remember(household.inviteCode, household.pairingPin, household.name) {
        PairingPinGenerator.buildPairingUri(
            inviteCode = household.inviteCode,
            pairingPin = household.pairingPin,
            householdName = household.name
        )
    }
    val qrBitmap = remember(pairingPayload) {
        QrCodeHelper.generateQrBitmap(pairingPayload, 640)
    }

    if (confirmRotate) {
        AlertDialog(
            onDismissRequest = { confirmRotate = false },
            icon = { Icon(Icons.Rounded.Refresh, contentDescription = null, tint = IndigoPrimary) },
            title = { Text("Generate New 6-Digit PIN?") },
            text = {
                Text("Rotating the PIN invalidates the previous QR code and PIN immediately. Already enrolled devices stay connected.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmRotate = false
                        onRotatePin()
                    },
                    modifier = Modifier.testTag("confirm_rotate_pin_button")
                ) { Text("Generate New PIN") }
            },
            dismissButton = {
                TextButton(onClick = { confirmRotate = false }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("qr_pairing_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Column {
                            Text("QR Device Pairing", style = MaterialTheme.typography.titleLarge)
                            Text(household.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    StatusPill(
                        text = if (isParent) "ADMIN" else "MEMBER",
                        color = if (isParent) IndigoPrimary else TealTertiary
                    )
                }

                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    SegmentedButton(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        modifier = Modifier.testTag("qr_tab_show")
                    ) {
                        Text("Show QR & PIN")
                    }
                    SegmentedButton(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        modifier = Modifier.testTag("qr_tab_join")
                    ) {
                        Text("Enter Code")
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (tab == 0) {
                item {
                    HomeLinkCard {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                "Scan from Family Phone",
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                "This QR code encodes your household invite code and active six-digit pairing PIN. New devices still require explicit parent approval.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )

                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                tonalElevation = 2.dp,
                                modifier = Modifier.size(236.dp)
                            ) {
                                if (qrBitmap != null) {
                                    Image(
                                        bitmap = qrBitmap,
                                        contentDescription = "Household pairing QR code for ${household.name}",
                                        modifier = Modifier.padding(14.dp).fillMaxSize()
                                    )
                                } else {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.QrCode2,
                                            contentDescription = "QR unavailable",
                                            modifier = Modifier.size(72.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            // Household Invite Code Row
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = IndigoContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("Invite Code", style = MaterialTheme.typography.labelSmall, color = IndigoOnContainer.copy(alpha = 0.75f))
                                        Text(
                                            household.inviteCode,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = IndigoPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            copyText(context, "HomeLink Code", household.inviteCode)
                                            onPostMessage("Invite code copied")
                                        },
                                        modifier = Modifier.testTag("copy_invite_code_button")
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy invite code", tint = IndigoPrimary)
                                    }
                                }
                            }

                            // Individual 6-Digit PIN Tiles
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "Six-Digit Pairing PIN",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val digits = household.pairingPin.padEnd(6, '-')
                                    for (i in 0 until 6) {
                                        if (i == 3) Spacer(Modifier.width(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            border = BorderStroke(1.dp, IndigoPrimary.copy(alpha = 0.3f)),
                                            modifier = Modifier.size(width = 42.dp, height = 50.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = digits[i].toString(),
                                                    style = MaterialTheme.typography.headlineSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Action Buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        copyText(
                                            context,
                                            "HomeLink Pairing",
                                            "Code: ${household.inviteCode} | PIN: ${household.pairingPin}"
                                        )
                                        onPostMessage("Invite code and PIN copied")
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("copy_pairing_both_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy")
                                }
                                Button(
                                    onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                "Join ${household.name} on HomeLink\nInvite Code: ${household.inviteCode}\n6-Digit PIN: ${PairingPinGenerator.formatGrouped(household.pairingPin)}"
                                            )
                                        }
                                        context.startActivity(Intent.createChooser(share, "Share Pairing Invite"))
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("share_pairing_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Share")
                                }
                            }

                            if (isParent) {
                                FilledTonalButton(
                                    onClick = { confirmRotate = true },
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("generate_new_pin_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.Password, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Generate New 6-Digit PIN")
                                }
                            }
                        }
                    }
                }

                // Live Pending Requests directly on Pairing Screen
                if (isParent) {
                    item {
                        SectionHeader(
                            title = "Waiting for Approval",
                            subtitle = if (pendingRequests.isEmpty()) "Requests appear here instantly" else "${pendingRequests.size} device(s) waiting"
                        )
                    }
                    if (pendingRequests.isEmpty()) {
                        item {
                            HomeLinkCard {
                                Text(
                                    "No pending pairing requests right now. Share the QR code or 6-digit PIN with your family member's phone.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(pendingRequests, key = { it.id }) { req ->
                            HomeLinkCard(containerColor = StatusAmberBg, borderColor = StatusAmber.copy(alpha = 0.4f)) {
                                Text("${req.displayName} • ${req.deviceName}", style = MaterialTheme.typography.titleSmall, color = Color(0xFF92400E))
                                Text("${req.deviceModel} • ${req.androidVersion}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF92400E))
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onApprove(req) },
                                        colors = ButtonDefaults.buttonColors(containerColor = StatusEmerald),
                                        modifier = Modifier.weight(1f).testTag("qr_approve_${req.id}")
                                    ) { Text("Approve") }
                                    OutlinedButton(
                                        onClick = { onReject(req) },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Reject") }
                                }
                            }
                        }
                    }
                }
            } else {
                // Manual Enter Code & 6-Digit PIN tab
                item {
                    HomeLinkCard {
                        Text("Pair With Another Household", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Scan the QR code from the other household's Parent device, or enter the invite code and six-digit pairing PIN manually.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        FilledTonalButton(
                            onClick = { showScanner = true },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("qr_open_scanner_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Scan QR Code with Camera")
                        }
                        Spacer(Modifier.height(14.dp))
                        OutlinedTextField(
                            value = joinCode,
                            onValueChange = { joinCode = it.uppercase().take(16) },
                            label = { Text("Invite Code (e.g. HL4829XY)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                            modifier = Modifier.fillMaxWidth().testTag("qr_join_code_input")
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = joinPin,
                            onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) joinPin = it },
                            label = { Text("6-Digit Pairing PIN") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth().testTag("qr_join_pin_input")
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = joinDeviceName,
                            onValueChange = { joinDeviceName = it },
                            label = { Text("This Device Nickname") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("qr_join_device_input")
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = {
                                onJoinHousehold(joinCode, joinPin, joinDeviceName)
                                joinCode = ""
                                joinPin = ""
                            },
                            enabled = joinCode.trim().length >= 6 && joinPin.length == 6,
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("qr_join_submit_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Send Pairing Request")
                        }
                    }
                }
            }

            item {
                DisclosureNotice(
                    title = "Consent & Transparency Guarantee",
                    body = "Pairing never grants hidden surveillance. Camera, microphone, location, and screen-sharing sessions always require user authorization and display Android's system privacy indicators and notifications."
                )
            }
        }
    }
}

private fun copyText(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
}
