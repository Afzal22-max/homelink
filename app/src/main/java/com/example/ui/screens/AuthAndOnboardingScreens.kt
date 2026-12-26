package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.R
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.onGoogleSignInClicked
import com.example.ui.components.DisclosureNotice
import com.example.ui.components.HomeLinkCard
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.StatusEmerald

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = {},
            scope = scope
        )
    }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_auth_hero)
    } else null

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(IndigoPrimary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = "HomeLink logo",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    text = "HomeLink",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = "Private Family Network",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(22.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                tonalElevation = 2.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                AsyncImage(
                    model = R.drawable.img_auth_hero,
                    contentDescription = "Connected private family household network illustration",
                    placeholder = previewPainter,
                    error = previewPainter,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f),
                    contentScale = ContentScale.Crop
                )
            }

            Spacer(Modifier.height(24.dp))

            Text(
                text = "Your household, connected privately",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Encrypted family messaging, voice notes, intercom, emergency SOS, two-way location sharing, and consent-based remote assistance.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(20.dp))

            HomeLinkCard {
                FeatureBullet(Icons.Rounded.VerifiedUser, "Invite-only household access with 6-digit PIN & parent approval")
                Spacer(Modifier.height(10.dp))
                FeatureBullet(Icons.Rounded.LocationOn, "Mutual two-way GPS sharing with offline Room cache & queue sync")
                Spacer(Modifier.height(10.dp))
                FeatureBullet(Icons.Rounded.Security, "Zero hidden tracking — explicit consent for camera, screen & mic")
            }

            if (errorMessage != null) {
                Spacer(Modifier.height(14.dp))
                DisclosureNotice(
                    title = "Sign-In Notice",
                    body = errorMessage ?: "",
                    icon = Icons.Rounded.ErrorOutline,
                    tint = MaterialTheme.colorScheme.error
                )
            }

            Spacer(Modifier.height(24.dp))

            Button(
                onClick = {
                    isLoading = true
                    errorMessage = null
                    onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        onAuthSuccess = {
                            isLoading = false
                            onAuthSuccess()
                        },
                        onAuthError = { msg ->
                            isLoading = false
                            errorMessage = msg
                        },
                        scope = scope,
                        onAuthCancelled = { isLoading = false }
                    )
                },
                enabled = !isLoading,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("google_sign_in_button")
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(Icons.Rounded.AccountCircle, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Sign in with Google", style = MaterialTheme.typography.labelLarge)
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = "Secured by Firebase Authentication & Cloud Firestore zero-trust rules.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun FeatureBullet(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = StatusEmerald, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun HouseholdOnboardingScreen(
    userDisplayName: String,
    deviceModel: String,
    onCreateHousehold: (name: String, deviceNickname: String) -> Unit,
    onJoinHousehold: (inviteCode: String, pin: String, deviceNickname: String) -> Unit,
    onSignOut: () -> Unit
) {
    var mode by remember { mutableIntStateOf(0) } // 0 = Create (Parent), 1 = Join (Member)
    var householdName by remember { mutableStateOf("") }
    var deviceNickname by remember { mutableStateOf(deviceModel) }
    var inviteCode by remember { mutableStateOf("") }
    var pairingPin by remember { mutableStateOf("") }
    var showScanner by remember { mutableStateOf(false) }

    if (showScanner) {
        com.example.ui.components.QrScannerDialog(
            onScanned = { parsed ->
                inviteCode = parsed.inviteCode
                pairingPin = parsed.pairingPin
                showScanner = false
                mode = 1
            },
            onDismiss = { showScanner = false }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "Welcome, $userDisplayName",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Create a private network or join with an invite code",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onSignOut, modifier = Modifier.testTag("onboarding_sign_out_button")) {
                    Icon(Icons.Rounded.Logout, contentDescription = "Sign out")
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = mode == 0,
                    onClick = { mode = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    modifier = Modifier.testTag("tab_create_household")
                ) {
                    Text("Parent / Create")
                }
                SegmentedButton(
                    selected = mode == 1,
                    onClick = { mode = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    modifier = Modifier.testTag("tab_join_household")
                ) {
                    Text("Join Device")
                }
            }

            if (mode == 0) {
                HomeLinkCard {
                    Text("Create Household Network", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "This phone becomes the Parent / Super Administrator device. You will get an invite code, QR code, and 6-digit pairing PIN.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = householdName,
                        onValueChange = { householdName = it },
                        label = { Text("Household Name (e.g. Sharma Family)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("household_name_input")
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = deviceNickname,
                        onValueChange = { deviceNickname = it },
                        label = { Text("This Device Nickname") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("parent_device_nickname_input")
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { onCreateHousehold(householdName, deviceNickname) },
                        enabled = householdName.trim().length >= 2,
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("create_household_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.AddHome, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Create Private Household")
                    }
                }
            } else {
                HomeLinkCard {
                    Text("Enroll Family Device", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Scan the Parent device's QR code or enter the invite code and 6-digit pairing PIN manually. Access activates once approved.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    FilledTonalButton(
                        onClick = { showScanner = true },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("onboarding_scan_qr_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Scan QR Code with Camera")
                    }
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = inviteCode,
                        onValueChange = { inviteCode = it.uppercase().take(16) },
                        label = { Text("Invite Code (e.g. HL4829XY)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.fillMaxWidth().testTag("invite_code_input")
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = pairingPin,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pairingPin = it },
                        label = { Text("6-Digit Pairing PIN") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth().testTag("pairing_pin_input")
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = deviceNickname,
                        onValueChange = { deviceNickname = it },
                        label = { Text("This Device Nickname") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("member_device_nickname_input")
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { onJoinHousehold(inviteCode, pairingPin, deviceNickname) },
                        enabled = inviteCode.trim().length >= 6 && pairingPin.length == 6,
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("join_household_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Request Enrollment")
                    }
                }
            }

            DisclosureNotice(
                title = "Transparent Device Enrollment",
                body = "Ordinary app installation does not prevent a user from uninstalling HomeLink. Fully managed Android Enterprise Device Owner setup requires dedicated initial provisioning and user disclosure — see the Parent Console guide after creating a household."
            )
        }
    }
}
