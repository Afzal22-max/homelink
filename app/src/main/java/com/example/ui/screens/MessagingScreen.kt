package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.CachedMessageEntity
import com.example.data.model.*
import com.example.platform.AudioIntercomManager
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun MessagingScreen(
    household: Household,
    currentUserId: String,
    members: List<HouseholdMember>,
    messages: List<ChatMessage>,
    cachedMessages: List<CachedMessageEntity>,
    audioManager: AudioIntercomManager,
    hasMicPermission: Boolean,
    online: Boolean,
    onRefreshPermissions: () -> Unit,
    onSendMessage: (body: String, channel: String, msgType: MessageType, durationSec: Long, replyToId: String?) -> Unit,
    onTogglePin: (ChatMessage) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onMarkMessagesRead: (List<ChatMessage>) -> Unit = {},
    onForwardMessage: (ChatMessage, targetChannel: String, targetLabel: String) -> Unit = { _, _, _ -> },
    onPostMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) } // 0 = Chat, 1 = Voice Notes
    var draft by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var showEmojiBar by remember { mutableStateOf(false) }
    var replyTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var forwardTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedChannel by remember { mutableStateOf("GROUP") }
    var isAnnouncement by remember { mutableStateOf(false) }

    val isRecording by audioManager.isRecording.collectAsStateWithLifecycle()
    val recDuration by audioManager.recordingDurationSec.collectAsStateWithLifecycle()
    val liveWaveform by audioManager.liveWaveform.collectAsStateWithLifecycle()
    val lastClip by audioManager.lastRecordedClip.collectAsStateWithLifecycle()
    val isPlaying by audioManager.isPlaying.collectAsStateWithLifecycle()
    val speed by audioManager.playbackSpeed.collectAsStateWithLifecycle()
    val volume by audioManager.playbackVolume.collectAsStateWithLifecycle()
    val isMuted by audioManager.isMuted.collectAsStateWithLifecycle()

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onRefreshPermissions()
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            onSendMessage("Shared photo attachment: ${uri.lastPathSegment ?: "image"} (requires Firebase Storage for binary upload)", selectedChannel, MessageType.IMAGE_REF, 0L, null)
        }
    }
    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            onSendMessage("Shared document: ${uri.lastPathSegment ?: "file"} (requires Firebase Storage for binary upload)", selectedChannel, MessageType.DOC_REF, 0L, null)
        }
    }

    val channelOptions = remember(members, currentUserId) {
        listOf("GROUP" to "Family Group") + members
            .filter { it.userId != currentUserId }
            .map { m ->
                val pairKey = listOf(currentUserId, m.userId).sorted().joinToString("_")
                pairKey to m.displayName
            }
    }

    val filteredMessages = remember(messages, selectedChannel, search) {
        messages.filter { it.channel == selectedChannel }
            .filter { search.isBlank() || it.body.contains(search, ignoreCase = true) || it.senderName.contains(search, ignoreCase = true) }
    }
    val messagesById = remember(messages) { messages.associateBy { it.id } }
    val pinnedMessages = remember(filteredMessages) { filteredMessages.filter { it.pinned } }

    // Automatically record read receipts for messages visible in the active channel
    LaunchedEffect(tab, selectedChannel, filteredMessages, currentUserId) {
        if (tab == 0) {
            val unread = filteredMessages.filter { it.senderId != currentUserId && currentUserId !in it.readBy }
            if (unread.isNotEmpty()) {
                onMarkMessagesRead(unread)
            }
        }
    }

    if (forwardTarget != null) {
        val targetMsg = forwardTarget!!
        AlertDialog(
            onDismissRequest = { forwardTarget = null },
            icon = { Icon(Icons.AutoMirrored.Rounded.Forward, contentDescription = null, tint = IndigoPrimary) },
            title = { Text("Forward Message") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "\"${targetMsg.body.take(90)}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    channelOptions.forEach { (key, label) ->
                        FilledTonalButton(
                            onClick = {
                                onForwardMessage(targetMsg, key, label)
                                forwardTarget = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { forwardTarget = null }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Messaging & Voice", style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = { showSearch = !showSearch }, modifier = Modifier.testTag("toggle_message_search")) {
                        Icon(if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search, contentDescription = "Search messages")
                    }
                }
                if (showSearch) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Search messages…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    )
                }
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(selected = tab == 0, onClick = { tab = 0 }, shape = SegmentedButtonDefaults.itemShape(0, 2)) {
                        Text("Messages")
                    }
                    SegmentedButton(selected = tab == 1, onClick = { tab = 1 }, shape = SegmentedButtonDefaults.itemShape(1, 2)) {
                        Text("Voice Studio")
                    }
                }
                if (tab == 0) {
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(channelOptions, key = { it.first }) { (key, label) ->
                            val unreadCount = messages.count {
                                it.channel == key && it.senderId != currentUserId && currentUserId !in it.readBy
                            }
                            FilterChip(
                                selected = selectedChannel == key,
                                onClick = { selectedChannel = key },
                                label = {
                                    Text(
                                        if (unreadCount > 0 && selectedChannel != key) "$label ($unreadCount)" else label,
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        if (!online) {
            Surface(color = StatusAmberBg, modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Offline • Viewing ${cachedMessages.size} locally cached message(s). Firestore syncs when back online.",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF92400E)
                )
            }
        }

        if (tab == 0) {
            // Pinned Strip
            if (pinnedMessages.isNotEmpty()) {
                val latestPinned = pinnedMessages.last()
                Surface(color = IndigoContainer, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.PushPin, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(16.dp))
                            Text(
                                latestPinned.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = IndigoOnContainer,
                                maxLines = 1
                            )
                        }
                        TextButton(onClick = { onTogglePin(latestPinned) }) {
                            Text("Unpin", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filteredMessages.isEmpty()) {
                    item {
                        HomeLinkCard {
                            Text("No messages in this channel yet.", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Send \"HELLO\" or toggle Announcement mode to alert household members.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                items(filteredMessages, key = { it.id }) { msg ->
                    val isMine = msg.senderId == currentUserId
                    val isVoice = msg.msgType == MessageType.VOICE.name
                    val isAnn = msg.msgType == MessageType.ANNOUNCEMENT.name
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 16.dp,
                                topEnd = 16.dp,
                                bottomStart = if (isMine) 16.dp else 4.dp,
                                bottomEnd = if (isMine) 4.dp else 16.dp
                            ),
                            color = when {
                                isAnn -> StatusAmberBg
                                isMine -> IndigoPrimary
                                else -> MaterialTheme.colorScheme.surface
                            },
                            tonalElevation = 1.dp,
                            modifier = Modifier.widthIn(max = 300.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (isAnn) "📢 ${msg.senderName}" else msg.senderName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = when {
                                            isAnn -> Color(0xFF92400E)
                                            isMine -> Color.White.copy(alpha = 0.85f)
                                            else -> IndigoPrimary
                                        }
                                    )
                                    if (msg.pinned) {
                                        Icon(
                                            Icons.Rounded.PushPin,
                                            contentDescription = "Pinned",
                                            modifier = Modifier.size(12.dp),
                                            tint = if (isMine) Color.White else IndigoPrimary
                                        )
                                    }
                                }
                                if (!msg.replyToId.isNullOrBlank()) {
                                    val quoted = messagesById[msg.replyToId]
                                    if (quoted != null) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isMine) Color.White.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                            modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)
                                        ) {
                                            Text(
                                                "↳ ${quoted.senderName}: ${quoted.body.take(60)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isMine) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                maxLines = 2
                                            )
                                        }
                                    }
                                }
                                if (isVoice) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(
                                            Icons.Rounded.GraphicEq,
                                            contentDescription = null,
                                            tint = if (isMine) Color.White else IndigoPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            "Voice Note (${msg.audioDurationSec}s)",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                                Text(
                                    text = msg.body,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = when {
                                        isAnn -> Color(0xFF78350F)
                                        isMine -> Color.White
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            formatTimestamp(msg.createdAt?.toDate()?.time ?: 0L),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when {
                                                isAnn -> Color(0xFF92400E)
                                                isMine -> Color.White.copy(alpha = 0.72f)
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                        if (isMine) {
                                            val seenCount = (msg.readBy.size - 1).coerceAtLeast(0)
                                            Icon(
                                                if (seenCount > 0) Icons.Rounded.DoneAll else Icons.Rounded.Done,
                                                contentDescription = if (seenCount > 0) "Read by $seenCount" else "Sent",
                                                modifier = Modifier.size(14.dp),
                                                tint = if (seenCount > 0) Color(0xFFA7F3D0) else Color.White.copy(alpha = 0.72f)
                                            )
                                        }
                                    }
                                    Row {
                                        IconButton(onClick = { replyTarget = msg }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                            Icon(
                                                Icons.Rounded.Reply,
                                                contentDescription = "Reply",
                                                modifier = Modifier.size(16.dp),
                                                tint = if (isMine) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { forwardTarget = msg }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.Forward,
                                                contentDescription = "Forward message",
                                                modifier = Modifier.size(16.dp),
                                                tint = if (isMine) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(ClipData.newPlainText("HomeLink Message", msg.body))
                                                onPostMessage("Message copied")
                                            },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                Icons.Rounded.ContentCopy,
                                                contentDescription = "Copy message",
                                                modifier = Modifier.size(15.dp),
                                                tint = if (isMine) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { onTogglePin(msg) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                            Icon(
                                                Icons.Rounded.PushPin,
                                                contentDescription = "Toggle pin",
                                                modifier = Modifier.size(16.dp),
                                                tint = if (msg.pinned) StatusAmber else if (isMine) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (isMine) {
                                            IconButton(onClick = { onDeleteMessage(msg.id) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                                Icon(
                                                    Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Delete message",
                                                    modifier = Modifier.size(16.dp),
                                                    tint = Color.White.copy(alpha = 0.85f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Composer Bar
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    if (replyTarget != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Replying to ${replyTarget!!.senderName}: ${replyTarget!!.body.take(36)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = IndigoPrimary
                            )
                            IconButton(onClick = { replyTarget = null }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Cancel reply", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    if (showEmojiBar) {
                        val quickEmojis = listOf("👍", "❤️", "😊", "🎉", "🙏", "🏠", "✅", "📍")
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
                        ) {
                            items(quickEmojis) { emoji ->
                                TextButton(
                                    onClick = { draft += emoji },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(emoji, style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(onClick = { showEmojiBar = !showEmojiBar }, modifier = Modifier.testTag("toggle_emoji_bar")) {
                            Icon(Icons.Rounded.Mood, contentDescription = "Quick emoji")
                        }
                        IconButton(onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) {
                            Icon(Icons.Rounded.Image, contentDescription = "Attach photo via Photo Picker")
                        }
                        IconButton(onClick = { docPicker.launch(arrayOf("*/*")) }) {
                            Icon(Icons.Rounded.AttachFile, contentDescription = "Attach document")
                        }
                        FilterChip(
                            selected = isAnnouncement,
                            onClick = { isAnnouncement = !isAnnouncement },
                            label = { Text("Announce") }
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            placeholder = { Text(if (isAnnouncement) "Household announcement…" else "Type a message…") },
                            modifier = Modifier.weight(1f).testTag("message_input"),
                            maxLines = 3
                        )
                        FilledIconButton(
                            onClick = {
                                if (draft.isNotBlank()) {
                                    onSendMessage(
                                        draft,
                                        selectedChannel,
                                        if (isAnnouncement) MessageType.ANNOUNCEMENT else MessageType.TEXT,
                                        0L,
                                        replyTarget?.id
                                    )
                                    draft = ""
                                    replyTarget = null
                                }
                            },
                            modifier = Modifier.size(48.dp).testTag("send_message_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send message")
                        }
                    }
                }
            }
        } else {
            // Voice Notes Studio Tab (Real MediaRecorder + Waveform + Speed + Mute + Volume)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    HomeLinkCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Voice Note Recorder", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    if (isRecording) "Recording • ${recDuration}s" else "Real AAC audio capture via Android MediaRecorder",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isRecording) StatusRed else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                text = if (isRecording) "LIVE MIC" else "READY",
                                color = if (isRecording) StatusRed else StatusEmerald
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        WaveformBar(
                            samples = if (isRecording) liveWaveform else lastClip?.waveformSamples.orEmpty(),
                            activeColor = if (isRecording) StatusRed else IndigoPrimary
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    if (!hasMicPermission) {
                                        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    } else if (isRecording) {
                                        audioManager.stopRecordingVoiceNote()
                                    } else {
                                        audioManager.startRecordingVoiceNote(scope)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isRecording) StatusRed else IndigoPrimary
                                ),
                                modifier = Modifier.weight(1f).height(50.dp).testTag("record_voice_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(if (!hasMicPermission) "Grant Mic" else if (isRecording) "Stop Recording" else "Record Note")
                            }
                        }
                    }
                }

                if (lastClip != null) {
                    val clip = lastClip!!
                    item {
                        HomeLinkCard {
                            Text("Latest Recorded Clip (${clip.durationSec}s)", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        if (isPlaying) audioManager.stopPlayback()
                                        else audioManager.playVoiceClip(clip.filePath)
                                    },
                                    modifier = Modifier.weight(1f).testTag("play_voice_button")
                                ) {
                                    Icon(if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isPlaying) "Stop" else "Play")
                                }
                                IconButton(onClick = { audioManager.toggleMute() }) {
                                    Icon(if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp, contentDescription = "Toggle mute")
                                }
                                FilledTonalButton(
                                    onClick = {
                                        onSendMessage(
                                            "Voice announcement recorded (${clip.durationSec}s). Binary audio sync requires Firebase Storage.",
                                            selectedChannel,
                                            MessageType.VOICE,
                                            clip.durationSec,
                                            null
                                        )
                                    },
                                    modifier = Modifier.testTag("broadcast_voice_button")
                                ) {
                                    Icon(Icons.Rounded.Campaign, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Broadcast")
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text("Playback Speed: ${speed}x", style = MaterialTheme.typography.labelSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(1.0f, 1.25f, 1.5f, 2.0f).forEach { s ->
                                    FilterChip(
                                        selected = speed == s,
                                        onClick = { audioManager.setPlaybackSpeed(s) },
                                        label = { Text("${s}x") }
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("In-App Playback Volume: ${(volume * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                            Slider(value = volume, onValueChange = { audioManager.setPlaybackVolume(it) })
                        }
                    }
                }

                item {
                    DisclosureNotice(
                        title = "Auto-Play & Volume Policy",
                        body = "Automatic announcement playback only runs when explicitly enabled by the recipient and allowed by Android audio focus. HomeLink never silently overrides system volume or bypasses Do Not Disturb. Cross-device audio file uploads require enabling Firebase Storage in the Firebase Console."
                    )
                }
            }
        }
    }
}

@Composable
private fun WaveformBar(samples: List<Float>, activeColor: Color) {
    val barBg = MaterialTheme.colorScheme.surfaceVariant
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(barBg, RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        val count = 32
        val gap = 4.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
        val data = if (samples.isEmpty()) List(count) { 0.14f } else samples.takeLast(count)
        val startOffset = count - data.size
        data.forEachIndexed { idx, amp ->
            val h = (amp.coerceIn(0.1f, 1f) * size.height)
            val x = (idx + startOffset) * (barWidth + gap)
            val y = (size.height - h) / 2f
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(4f, 4f)
            )
        }
    }
}
