package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.*
import com.example.platform.AudioIntercomManager
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun IntercomAndCallsScreen(
    currentUserId: String,
    members: List<HouseholdMember>,
    sessions: List<CommSession>,
    audioManager: AudioIntercomManager,
    hasMicPermission: Boolean,
    hasCameraPermission: Boolean = false,
    networkLabel: String,
    onRefreshPermissions: () -> Unit,
    onStartPtt: (String) -> Unit,
    onStopPtt: () -> Unit,
    onRequestCall: (targetId: String, kind: SessionKind, note: String) -> Unit,
    onUpdateSession: (CommSession, SessionStatus) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    var tab by remember { mutableIntStateOf(0) } // 0 = Walkie-Talkie, 1 = Calls
    var isHolding by remember { mutableStateOf(false) }
    var targetId by remember { mutableStateOf("GROUP") }
    var isCallMuted by remember { mutableStateOf(false) }
    var useFrontCamera by remember { mutableStateOf(true) }

    val micLevel by audioManager.pttMicLevel.collectAsStateWithLifecycle()
    val speakerOn by audioManager.isSpeakerphone.collectAsStateWithLifecycle()
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onRefreshPermissions()
    }
    val camLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onRefreshPermissions()
    }

    val activeCall = sessions.firstOrNull {
        (it.kind == SessionKind.VOICE_CALL.name || it.kind == SessionKind.VIDEO_CALL.name) &&
            (it.status == SessionStatus.REQUESTED.name || it.status == SessionStatus.ACCEPTED.name || it.status == SessionStatus.ACTIVE.name)
    }

    var callSeconds by remember(activeCall?.id, activeCall?.status) { mutableIntStateOf(0) }
    LaunchedEffect(activeCall?.id, activeCall?.status) {
        if (activeCall?.status == SessionStatus.ACTIVE.name || activeCall?.status == SessionStatus.ACCEPTED.name) {
            while (true) {
                delay(1000L)
                callSeconds++
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Text("Intercom & Calls", style = MaterialTheme.typography.titleLarge)
                }
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    SegmentedButton(selected = tab == 0, onClick = { tab = 0 }, shape = SegmentedButtonDefaults.itemShape(0, 2)) {
                        Text("Walkie-Talkie")
                    }
                    SegmentedButton(selected = tab == 1, onClick = { tab = 1 }, shape = SegmentedButtonDefaults.itemShape(1, 2)) {
                        Text("Voice & Video")
                    }
                }
            }
        }

        if (tab == 0) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                HomeLinkCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = if (isHolding) "TRANSMITTING" else "STANDBY",
                            color = if (isHolding) StatusRed else StatusEmerald,
                            icon = Icons.Rounded.Mic
                        )
                        StatusPill(text = networkLabel, color = BlueSecondary, icon = Icons.Rounded.Wifi)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Channel Target", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = targetId == "GROUP",
                                onClick = { targetId = "GROUP" },
                                label = { Text("Family Group") }
                            )
                        }
                        items(members.filter { it.userId != currentUserId }, key = { it.userId }) { m ->
                            FilterChip(
                                selected = targetId == m.userId,
                                onClick = { targetId = m.userId },
                                label = { Text(m.displayName) }
                            )
                        }
                    }
                }

                Spacer(Modifier.weight(0.5f))

                // Hold-to-Talk Button with live AudioRecord RMS ring
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(220.dp)
                ) {
                    val pulseScale = 140.dp + (micLevel * 76f).dp
                    Box(
                        modifier = Modifier
                            .size(pulseScale)
                            .clip(CircleShape)
                            .background((if (isHolding) StatusRed else IndigoPrimary).copy(alpha = 0.16f))
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(164.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    if (isHolding) listOf(StatusRed, Color(0xFFEF4444))
                                    else listOf(IndigoPrimary, BlueSecondary)
                                )
                            )
                            .pointerInput(hasMicPermission, targetId) {
                                detectTapGestures(
                                    onPress = {
                                        if (!hasMicPermission) {
                                            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            return@detectTapGestures
                                        }
                                        isHolding = true
                                        onStartPtt(targetId)
                                        tryAwaitRelease()
                                        isHolding = false
                                        onStopPtt()
                                    }
                                )
                            }
                            .testTag("ptt_hold_button")
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                if (isHolding) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                                contentDescription = "Hold to talk",
                                tint = Color.White,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (!hasMicPermission) "TAP FOR MIC" else if (isHolding) "TALKING…" else "HOLD TO TALK",
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                LinearProgressIndicator(
                    progress = { micLevel },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp))
                )

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilledTonalButton(onClick = { audioManager.toggleSpeakerphone() }) {
                        Icon(if (speakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.Hearing, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (speakerOn) "Speakerphone" else "Earpiece")
                    }
                }

                Spacer(Modifier.weight(1f))

                DisclosureNotice(
                    title = "WebRTC Relay Notice",
                    body = "Floor control and live mic amplitude metering work now using Firestore signaling and Android AudioRecord. Full cross-network real-time voice transport requires deploying a WebRTC ICE/TURN relay server (e.g., coturn) — see docs/ANDROID_ENTERPRISE_AND_SETUP.md for setup and cost notes."
                )
            }
        } else {
            // Calls Tab
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (activeCall != null) {
                    val incoming = activeCall.initiatorId != currentUserId && activeCall.status == SessionStatus.REQUESTED.name
                    item {
                        HomeLinkCard(
                            containerColor = IndigoContainer,
                            borderColor = IndigoPrimary.copy(alpha = 0.4f)
                        ) {
                            Text(
                                "${if (incoming) "Incoming" else "Active"} ${activeCall.kind.replace('_', ' ')}",
                                style = MaterialTheme.typography.titleMedium,
                                color = IndigoOnContainer
                            )
                            Text(
                                "From: ${activeCall.initiatorName} • Status: ${activeCall.status}" +
                                    if (callSeconds > 0) " • ${callSeconds / 60}:${(callSeconds % 60).toString().padStart(2, '0')}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = IndigoOnContainer
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (incoming) {
                                    Button(
                                        onClick = { onUpdateSession(activeCall, SessionStatus.ACTIVE) },
                                        colors = ButtonDefaults.buttonColors(containerColor = StatusEmerald)
                                    ) {
                                        Icon(Icons.Rounded.Call, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Accept")
                                    }
                                    Button(
                                        onClick = { onUpdateSession(activeCall, SessionStatus.REJECTED) },
                                        colors = ButtonDefaults.buttonColors(containerColor = StatusRed)
                                    ) {
                                        Icon(Icons.Rounded.CallEnd, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Reject")
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                        if (activeCall.kind == SessionKind.VIDEO_CALL.name &&
                                            (activeCall.status == SessionStatus.ACTIVE.name || activeCall.status == SessionStatus.ACCEPTED.name)
                                        ) {
                                            if (hasCameraPermission) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(190.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(Color.Black)
                                                ) {
                                                    LocalCallCameraPreview(useFrontCamera = useFrontCamera)
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth().padding(8.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        StatusPill(text = "LOCAL CAMERA", color = StatusRed, icon = Icons.Rounded.Videocam)
                                                        FilledTonalIconButton(onClick = { useFrontCamera = !useFrontCamera }) {
                                                            Icon(Icons.Rounded.Cameraswitch, contentDescription = "Switch camera")
                                                        }
                                                    }
                                                }
                                            } else {
                                                OutlinedButton(
                                                    onClick = { camLauncher.launch(Manifest.permission.CAMERA) },
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Icon(Icons.Rounded.Videocam, contentDescription = null)
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Enable Camera Preview")
                                                }
                                            }
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            FilledTonalIconButton(
                                                onClick = { isCallMuted = !isCallMuted },
                                                modifier = Modifier.testTag("call_mute_button")
                                            ) {
                                                Icon(
                                                    if (isCallMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                                    contentDescription = if (isCallMuted) "Unmute microphone" else "Mute microphone"
                                                )
                                            }
                                            FilledTonalIconButton(
                                                onClick = { audioManager.toggleSpeakerphone() },
                                                modifier = Modifier.testTag("call_speaker_button")
                                            ) {
                                                Icon(
                                                    if (speakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.Hearing,
                                                    contentDescription = if (speakerOn) "Switch to earpiece" else "Switch to speakerphone"
                                                )
                                            }
                                            Button(
                                                onClick = {
                                                    isCallMuted = false
                                                    onUpdateSession(activeCall, SessionStatus.ENDED)
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                                                modifier = Modifier.weight(1f).testTag("end_call_button")
                                            ) {
                                                Icon(Icons.Rounded.CallEnd, contentDescription = null)
                                                Spacer(Modifier.width(6.dp))
                                                Text("End Call")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    SectionHeader(title = "Call Family Members", subtitle = "Firebase-backed call signaling")
                }

                val peers = members.filter { it.userId != currentUserId }
                if (peers.isEmpty()) {
                    item {
                        HomeLinkCard {
                            Text("Enroll a second phone to place voice or video calls.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    items(peers, key = { it.userId }) { m ->
                        HomeLinkCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                MemberAvatar(m.displayName, m.role == MemberRole.PARENT.name, 42, m.networkStatus != "Offline")
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text(m.deviceName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(
                                    onClick = { onRequestCall(m.userId, SessionKind.VOICE_CALL, "Voice call request to ${m.displayName}") },
                                    modifier = Modifier.testTag("voice_call_${m.userId}")
                                ) {
                                    Icon(Icons.Rounded.Call, contentDescription = "Voice call ${m.displayName}", tint = StatusEmerald)
                                }
                                IconButton(
                                    onClick = { onRequestCall(m.userId, SessionKind.VIDEO_CALL, "Video call request to ${m.displayName}") },
                                    modifier = Modifier.testTag("video_call_${m.userId}")
                                ) {
                                    Icon(Icons.Rounded.Videocam, contentDescription = "Video call ${m.displayName}", tint = BlueSecondary)
                                }
                            }
                        }
                    }
                }

                item {
                    SectionHeader(title = "Call & PTT History")
                }
                val history = sessions.filter {
                    it.kind in listOf(SessionKind.VOICE_CALL.name, SessionKind.VIDEO_CALL.name, SessionKind.WALKIE_TALKIE.name)
                }.take(15)
                items(history, key = { it.id }) { s ->
                    HomeLinkCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("${s.kind.replace('_', ' ')} • ${s.initiatorName}", style = MaterialTheme.typography.labelLarge)
                                Text(formatTimestamp(s.createdAt?.toDate()?.time ?: 0L), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusPill(
                                text = s.status,
                                color = if (s.status == SessionStatus.ACTIVE.name) StatusEmerald else StatusSlate
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalCallCameraPreview(useFrontCamera: Boolean) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }

    DisposableEffect(useFrontCamera, lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            try {
                val provider = future.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val selector = if (useFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, selector, preview)
            } catch (_: Exception) {
            }
        }
        future.addListener(listener, ContextCompat.getMainExecutor(context))
        onDispose {
            runCatching { future.get().unbindAll() }
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = Modifier.fillMaxSize()
    )
}

