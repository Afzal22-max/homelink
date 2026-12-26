package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.*
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun AssistanceScreen(
    currentUserId: String,
    members: List<HouseholdMember>,
    sessions: List<CommSession>,
    hasCameraPermission: Boolean,
    onRefreshPermissions: () -> Unit,
    onRequestSession: (targetId: String, kind: SessionKind, note: String) -> Unit,
    onUpdateSession: (CommSession, SessionStatus, String) -> Unit,
    onPostMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    var cameraPreviewActive by remember { mutableStateOf(false) }
    var useFrontCamera by remember { mutableStateOf(false) }
    var screenCaptureConsentGranted by remember { mutableStateOf(false) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        onRefreshPermissions()
        if (granted) cameraPreviewActive = true
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            screenCaptureConsentGranted = true
            onPostMessage("Screen-capture consent granted by Android MediaProjection. Live streaming requires a WebRTC TURN server.")
        } else {
            screenCaptureConsentGranted = false
            onPostMessage("Screen-sharing consent cancelled.")
        }
    }

    val assistSessions = remember(sessions) {
        sessions.filter {
            it.kind in listOf(
                SessionKind.SCREEN_SHARE.name,
                SessionKind.CAMERA_SHARE.name,
                SessionKind.DEVICE_ASSIST.name
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text("Screen & Camera Assistance", style = MaterialTheme.typography.titleLarge)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (screenCaptureConsentGranted) {
                item {
                    HomeLinkCard(containerColor = StatusRedBg, borderColor = StatusRed.copy(alpha = 0.4f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.ScreenShare, contentDescription = null, tint = StatusRed)
                                Text("Screen Share Active (View-Only)", style = MaterialTheme.typography.titleSmall, color = StatusRed)
                            }
                            Button(
                                onClick = { screenCaptureConsentGranted = false },
                                colors = ButtonDefaults.buttonColors(containerColor = StatusRed)
                            ) { Text("Stop") }
                        }
                    }
                }
            }

            if (cameraPreviewActive && hasCameraPermission) {
                item {
                    HomeLinkCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(text = "CAMERA ACTIVE", color = StatusRed, icon = Icons.Rounded.Videocam)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = { useFrontCamera = !useFrontCamera }) {
                                    Text(if (useFrontCamera) "Rear" else "Front")
                                }
                                TextButton(onClick = { cameraPreviewActive = false }) {
                                    Text("Stop", color = StatusRed)
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        ConsentedCameraPreview(useFrontCamera = useFrontCamera)
                    }
                }
            }

            item {
                HomeLinkCard {
                    Text("Local Consent Controls", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Test official Android MediaProjection screen-share permission and live CameraX preview (front/rear) directly on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
                                mpm?.createScreenCaptureIntent()?.let { mediaProjectionLauncher.launch(it) }
                            },
                            modifier = Modifier.weight(1f).testTag("start_screen_consent_button")
                        ) {
                            Icon(Icons.Rounded.ScreenShare, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Screen Consent", maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = {
                                if (!hasCameraPermission) cameraLauncher.launch(Manifest.permission.CAMERA)
                                else cameraPreviewActive = !cameraPreviewActive
                            },
                            modifier = Modifier.weight(1f).testTag("toggle_camera_preview_button")
                        ) {
                            Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (cameraPreviewActive) "Stop Cam" else "Camera Test", maxLines = 1)
                        }
                    }
                }
            }

            // Mutual Request Sender (Equal for Parent & Member!)
            item {
                SectionHeader(title = "Mutual Remote Requests", subtitle = "Either device may request consent-based help")
            }
            val peers = members.filter { it.userId != currentUserId }
            if (peers.isEmpty()) {
                item {
                    HomeLinkCard {
                        Text("Enroll another family phone to send screen or camera assistance requests.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else {
                items(peers, key = { it.userId }) { m ->
                    HomeLinkCard {
                        Text("${m.displayName} • ${m.deviceName}", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onRequestSession(m.userId, SessionKind.SCREEN_SHARE, "View-only screen share assistance requested") },
                                modifier = Modifier.weight(1f)
                            ) { Text("Screen", maxLines = 1) }
                            OutlinedButton(
                                onClick = { onRequestSession(m.userId, SessionKind.CAMERA_SHARE, "Consent-based camera sharing requested") },
                                modifier = Modifier.weight(1f)
                            ) { Text("Camera", maxLines = 1) }
                            OutlinedButton(
                                onClick = { onRequestSession(m.userId, SessionKind.DEVICE_ASSIST, "Mutual device help requested") },
                                modifier = Modifier.weight(1f)
                            ) { Text("Assist", maxLines = 1) }
                        }
                    }
                }
            }

            item { SectionHeader(title = "Session Requests & History") }
            items(assistSessions, key = { it.id }) { s ->
                val isIncoming = s.initiatorId != currentUserId && s.status == SessionStatus.REQUESTED.name
                HomeLinkCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${s.kind.replace('_', ' ')} • ${s.initiatorName}", style = MaterialTheme.typography.labelLarge)
                            Text(s.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(formatTimestamp(s.createdAt?.toDate()?.time ?: 0L), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusPill(text = s.status, color = if (s.status == SessionStatus.ACTIVE.name) StatusEmerald else StatusSlate)
                    }
                    if (isIncoming) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onUpdateSession(s, SessionStatus.ACCEPTED, "Approved by recipient") },
                                colors = ButtonDefaults.buttonColors(containerColor = StatusEmerald)
                            ) { Text("Approve") }
                            OutlinedButton(onClick = { onUpdateSession(s, SessionStatus.REJECTED, "Declined by recipient") }) {
                                Text("Decline")
                            }
                        }
                    } else if (s.status == SessionStatus.ACCEPTED.name || s.status == SessionStatus.ACTIVE.name) {
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { onUpdateSession(s, SessionStatus.ENDED, "Session ended") },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusRed)
                        ) { Text("End Session") }
                    }
                }
            }

            item {
                DisclosureNotice(
                    title = "View-Only & Zero Covert Access Policy",
                    body = "HomeLink never hides screen-capture indicators, never silently activates the camera or microphone, and never injects taps or keystrokes. Remote screen interaction is labeled view-only until an optional user-enabled AccessibilityService is configured. Cross-device live video streaming requires a WebRTC TURN server."
                )
            }
        }
    }
}

@Composable
private fun ConsentedCameraPreview(useFrontCamera: Boolean) {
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
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(14.dp))
    )
}
