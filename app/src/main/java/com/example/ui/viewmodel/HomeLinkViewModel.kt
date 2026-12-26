package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.HomeLinkRepository
import com.example.data.local.CachedMessageEntity
import com.example.data.local.OfflineLocationEntity
import com.example.data.model.*
import com.example.platform.AudioIntercomManager
import com.example.platform.DeviceTelemetry
import com.example.platform.DeviceTelemetrySnapshot
import com.example.platform.NotificationHelper
import com.example.platform.PermissionSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class HomeLinkViewModel(
    private val repository: HomeLinkRepository,
    val currentUserId: String,
    val userDisplayName: String,
    val userEmail: String,
    private val telemetry: DeviceTelemetry,
    val audioManager: AudioIntercomManager,
    private val appContext: Context
) : ViewModel() {

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _deviceSnapshot = MutableStateFlow(telemetry.readSnapshot())
    val deviceSnapshot: StateFlow<DeviceTelemetrySnapshot> = _deviceSnapshot.asStateFlow()

    private val _permissions = MutableStateFlow(telemetry.readPermissions())
    val permissions: StateFlow<PermissionSnapshot> = _permissions.asStateFlow()

    private val _locationSharingEnabled = MutableStateFlow(true)
    val locationSharingEnabled: StateFlow<Boolean> = _locationSharingEnabled.asStateFlow()

    private val _parentLockEnabled = MutableStateFlow(false)
    val parentLockEnabled: StateFlow<Boolean> = _parentLockEnabled.asStateFlow()

    private val _parentUnlocked = MutableStateFlow(true)
    val parentUnlocked: StateFlow<Boolean> = _parentUnlocked.asStateFlow()

    private val _activePttSessionId = MutableStateFlow<String?>(null)
    val activePttSessionId: StateFlow<String?> = _activePttSessionId.asStateFlow()

    val userProfile: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .wrapUiState("Unable to load profile")

    val households: StateFlow<UiState<List<Household>>> =
        repository.observeMyHouseholds(currentUserId)
            .wrapUiState("Unable to load household network")

    private val activeHouseholdFlow: Flow<Household?> =
        households.map { state ->
            (state as? UiState.Success)?.data?.firstOrNull()
        }.distinctUntilChanged { a, b -> a?.id == b?.id && a?.memberUids == b?.memberUids }

    val activeHousehold: StateFlow<Household?> =
        activeHouseholdFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val members: StateFlow<UiState<List<HouseholdMember>>> =
        activeHouseholdFlow.flatMapLatest { h ->
            if (h == null) flowOf(UiState.Success(emptyList()))
            else repository.observeMembers(h.id, currentUserId).map<List<HouseholdMember>, UiState<List<HouseholdMember>>> { UiState.Success(it) }
                .catchFirestore("Failed to load members")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val joinRequests: StateFlow<UiState<List<JoinRequest>>> =
        activeHouseholdFlow.flatMapLatest { h ->
            if (h == null || h.ownerId != currentUserId) flowOf(UiState.Success(emptyList()))
            else repository.observeJoinRequests(h.id, currentUserId).map<List<JoinRequest>, UiState<List<JoinRequest>>> { UiState.Success(it) }
                .catchFirestore("Failed to load approval requests")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val messages: StateFlow<UiState<List<ChatMessage>>> =
        activeHouseholdFlow.flatMapLatest { h ->
            if (h == null) flowOf(UiState.Success(emptyList()))
            else repository.observeMessages(h.id, currentUserId).map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                .catchFirestore("Failed to load messages")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val cachedMessages: StateFlow<List<CachedMessageEntity>> =
        activeHouseholdFlow.flatMapLatest { h ->
            if (h == null) flowOf(emptyList())
            else repository.observeCachedMessages(h.id)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val alerts: StateFlow<UiState<List<AlertRecord>>> =
        activeHouseholdFlow.flatMapLatest { h ->
            if (h == null) flowOf(UiState.Success(emptyList()))
            else repository.observeAlerts(h.id, currentUserId).map<List<AlertRecord>, UiState<List<AlertRecord>>> { UiState.Success(it) }
                .catchFirestore("Failed to load alerts")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val locations: StateFlow<UiState<List<LocationRecord>>> =
        activeHouseholdFlow.flatMapLatest { h ->
            if (h == null) flowOf(UiState.Success(emptyList()))
            else repository.observeLocations(h.id, currentUserId).map<List<LocationRecord>, UiState<List<LocationRecord>>> { UiState.Success(it) }
                .catchFirestore("Failed to load locations")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val offlineLocations: StateFlow<List<OfflineLocationEntity>> =
        activeHouseholdFlow.flatMapLatest { h ->
            if (h == null) flowOf(emptyList())
            else repository.observeOfflineLocations(h.id)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val sessions: StateFlow<UiState<List<CommSession>>> =
        activeHouseholdFlow.flatMapLatest { h ->
            if (h == null) flowOf(UiState.Success(emptyList()))
            else repository.observeSessions(h.id, currentUserId).map<List<CommSession>, UiState<List<CommSession>>> { UiState.Success(it) }
                .catchFirestore("Failed to load sessions")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val tasks: StateFlow<UiState<List<FamilyTask>>> =
        activeHouseholdFlow.flatMapLatest { h ->
            if (h == null) flowOf(emptyList<FamilyTask>()).map { UiState.Success(it) }
            else repository.observeTasks(h.id, currentUserId).map<List<FamilyTask>, UiState<List<FamilyTask>>> { UiState.Success(it) }
                .catchFirestore("Failed to load family hub")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val auditLogs: StateFlow<UiState<List<AuditLog>>> =
        activeHouseholdFlow.flatMapLatest { h ->
            if (h == null) flowOf(UiState.Success(emptyList()))
            else repository.observeAuditLogs(h.id, currentUserId).map<List<AuditLog>, UiState<List<AuditLog>>> { UiState.Success(it) }
                .catchFirestore("Failed to load audit log")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private var messagesSeeded = false
    private val seenMessageIds = mutableSetOf<String>()
    private var alertsSeeded = false
    private val seenAlertIds = mutableSetOf<String>()
    private var sessionsSeeded = false
    private val seenSessionIds = mutableSetOf<String>()

    init {
        NotificationHelper.ensureChannels(appContext)
        viewModelScope.launch {
            repository.ensureUserProfile(userDisplayName, userEmail)
        }
        // Real-time incoming message notifications (only for newly arriving items from other members)
        viewModelScope.launch {
            messages.collect { state ->
                val list = (state as? UiState.Success)?.data ?: return@collect
                if (!messagesSeeded) {
                    if (list.isNotEmpty()) {
                        seenMessageIds.addAll(list.map { it.id })
                        messagesSeeded = true
                    }
                    return@collect
                }
                list.filter { it.id.isNotBlank() && it.id !in seenMessageIds }.forEach { msg ->
                    seenMessageIds.add(msg.id)
                    if (msg.senderId != currentUserId && currentUserId !in msg.readBy) {
                        val isProminent = msg.msgType == MessageType.ANNOUNCEMENT.name ||
                            msg.body.equals("HELLO", ignoreCase = true)
                        NotificationHelper.showNotification(
                            appContext,
                            NotificationHelper.CHANNEL_MESSAGES,
                            msg.id.hashCode(),
                            if (isProminent) "Announcement • ${msg.senderName}" else msg.senderName,
                            msg.body,
                            urgent = isProminent
                        )
                    }
                }
            }
        }
        // Real-time incoming emergency & SOS alert notifications
        viewModelScope.launch {
            alerts.collect { state ->
                val list = (state as? UiState.Success)?.data ?: return@collect
                if (!alertsSeeded) {
                    if (list.isNotEmpty()) {
                        seenAlertIds.addAll(list.map { it.id })
                        alertsSeeded = true
                    }
                    return@collect
                }
                list.filter { it.id.isNotBlank() && it.id !in seenAlertIds }.forEach { alert ->
                    seenAlertIds.add(alert.id)
                    if (alert.senderId != currentUserId && alert.status == AlertStatus.ACTIVE.name) {
                        val isSos = alert.severity == AlertSeverity.SOS.name
                        NotificationHelper.showNotification(
                            appContext,
                            NotificationHelper.CHANNEL_EMERGENCY,
                            alert.id.hashCode(),
                            "${alert.severity}: ${alert.title}",
                            "${alert.senderName}: ${alert.message}",
                            urgent = isSos
                        )
                        if (isSos) {
                            audioManager.playEmergencyTonePreview(viewModelScope)
                        }
                    }
                }
            }
        }
        // Real-time incoming call, walkie-talkie, and assistance request notifications
        viewModelScope.launch {
            sessions.collect { state ->
                val list = (state as? UiState.Success)?.data ?: return@collect
                if (!sessionsSeeded) {
                    if (list.isNotEmpty()) {
                        seenSessionIds.addAll(list.map { it.id })
                        sessionsSeeded = true
                    }
                    return@collect
                }
                list.filter { it.id.isNotBlank() && it.id !in seenSessionIds }.forEach { s ->
                    seenSessionIds.add(s.id)
                    val addressedToMe = s.targetId == currentUserId || s.targetId == "GROUP"
                    if (s.initiatorId != currentUserId && addressedToMe &&
                        (s.status == SessionStatus.REQUESTED.name || s.status == SessionStatus.ACTIVE.name)
                    ) {
                        NotificationHelper.showNotification(
                            appContext,
                            NotificationHelper.CHANNEL_CALLS,
                            s.id.hashCode(),
                            "${s.kind.replace('_', ' ')} • ${s.initiatorName}",
                            s.note.ifBlank { "Open HomeLink to respond." },
                            urgent = s.kind == SessionKind.VOICE_CALL.name || s.kind == SessionKind.VIDEO_CALL.name
                        )
                    }
                }
            }
        }
    }

    fun refreshDeviceState() {
        val snap = telemetry.readSnapshot()
        _deviceSnapshot.value = snap
        _permissions.value = telemetry.readPermissions()
        val h = activeHousehold.value ?: return
        viewModelScope.launch {
            repository.updateMemberTelemetry(h.id, snap)
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun postMessage(msg: String) {
        _statusMessage.value = msg
    }

    fun setParentLockEnabled(enabled: Boolean) {
        _parentLockEnabled.value = enabled
        if (!enabled) _parentUnlocked.value = true
    }

    fun setParentUnlocked(unlocked: Boolean) {
        _parentUnlocked.value = unlocked
    }

    fun createHousehold(name: String, deviceNickname: String) {
        val snap = telemetry.readSnapshot()
        _deviceSnapshot.value = snap
        viewModelScope.launch {
            val res = repository.createHousehold(name, deviceNickname, userDisplayName, snap)
            _statusMessage.value = res.fold(
                onSuccess = { "Private household created!" },
                onFailure = { it.localizedMessage ?: "Failed to create household" }
            )
        }
    }

    fun joinHousehold(inviteCode: String, pin: String, deviceNickname: String) {
        val snap = telemetry.readSnapshot()
        _deviceSnapshot.value = snap
        viewModelScope.launch {
            val res = repository.requestJoinHousehold(inviteCode, pin, userDisplayName, deviceNickname, snap)
            _statusMessage.value = res.fold(
                onSuccess = { houseName -> "Enrollment request sent to $houseName. Awaiting parent approval." },
                onFailure = { it.localizedMessage ?: "Failed to send join request" }
            )
        }
    }

    fun approveRequest(req: JoinRequest) {
        val h = activeHousehold.value ?: return
        viewModelScope.launch {
            val res = repository.approveJoinRequest(h, req, userDisplayName)
            _statusMessage.value = res.fold(
                onSuccess = { "Approved ${req.displayName} (${req.deviceName})." },
                onFailure = { it.localizedMessage ?: "Approval failed" }
            )
        }
    }

    fun rejectRequest(req: JoinRequest) {
        val h = activeHousehold.value ?: return
        viewModelScope.launch {
            val res = repository.rejectJoinRequest(h, req)
            _statusMessage.value = res.fold(
                onSuccess = { "Request rejected." },
                onFailure = { it.localizedMessage ?: "Could not reject request" }
            )
        }
    }

    fun rotatePin() {
        val h = activeHousehold.value ?: return
        viewModelScope.launch {
            val res = repository.rotatePairingPin(h, userDisplayName)
            _statusMessage.value = res.fold(
                onSuccess = { "Pairing PIN rotated." },
                onFailure = { it.localizedMessage ?: "Could not rotate PIN" }
            )
        }
    }

    fun updatePresence(status: PresenceStatus) {
        val h = activeHousehold.value ?: return
        val snap = telemetry.readSnapshot()
        viewModelScope.launch {
            val res = repository.updateMemberTelemetry(h.id, snap, status)
            if (res.isSuccess) _statusMessage.value = "Presence set to ${status.name}"
        }
    }

    fun toggleMemberPermission(target: HouseholdMember, key: String, value: Boolean) {
        val h = activeHousehold.value ?: return
        val updated = target.permissions.toMutableMap().apply { put(key, value) }
        viewModelScope.launch {
            val res = repository.updateMemberPermissions(h, target, updated, userDisplayName)
            _statusMessage.value = res.fold(
                onSuccess = { "Updated permission '$key' for ${target.displayName}" },
                onFailure = { it.localizedMessage ?: "Permission update denied" }
            )
        }
    }

    fun revokeMember(target: HouseholdMember) {
        val h = activeHousehold.value ?: return
        viewModelScope.launch {
            val res = repository.revokeMember(h, target, userDisplayName)
            _statusMessage.value = res.fold(
                onSuccess = { "Revoked ${target.displayName}'s device." },
                onFailure = { it.localizedMessage ?: "Revoke failed" }
            )
        }
    }

    fun sendTextMessage(body: String, channel: String = "GROUP", msgType: MessageType = MessageType.TEXT, durationSec: Long = 0L, replyToId: String? = null) {
        val h = activeHousehold.value ?: return
        viewModelScope.launch {
            val res = repository.sendMessage(h, userDisplayName, body, channel, msgType, durationSec, replyToId)
            res.onSuccess {
                if (msgType == MessageType.ANNOUNCEMENT || body.equals("HELLO", ignoreCase = true)) {
                    NotificationHelper.showNotification(
                        appContext,
                        NotificationHelper.CHANNEL_MESSAGES,
                        (System.currentTimeMillis() % 10000).toInt(),
                        "HomeLink • $userDisplayName",
                        body
                    )
                }
            }.onFailure {
                _statusMessage.value = it.localizedMessage ?: "Failed to send message"
            }
        }
    }

    fun togglePin(message: ChatMessage) {
        val h = activeHousehold.value ?: return
        viewModelScope.launch {
            repository.togglePinMessage(h.id, message)
        }
    }

    fun deleteMessage(messageId: String) {
        val h = activeHousehold.value ?: return
        viewModelScope.launch {
            val res = repository.deleteMessage(h.id, messageId)
            if (res.isFailure) _statusMessage.value = "Cannot delete this message."
        }
    }

    fun markMessagesRead(unread: List<ChatMessage>) {
        val h = activeHousehold.value ?: return
        if (unread.isEmpty()) return
        viewModelScope.launch {
            repository.markMessagesRead(h.id, unread)
        }
    }

    fun forwardMessage(source: ChatMessage, targetChannel: String, targetLabel: String) {
        val h = activeHousehold.value ?: return
        val forwardedBody = "Forwarded from ${source.senderName}: ${source.body}".take(2000)
        val type = runCatching { MessageType.valueOf(source.msgType) }.getOrDefault(MessageType.TEXT)
        viewModelScope.launch {
            val res = repository.sendMessage(
                household = h,
                senderName = userDisplayName,
                body = forwardedBody,
                channel = targetChannel,
                msgType = if (type == MessageType.ANNOUNCEMENT) MessageType.TEXT else type,
                audioDurationSec = source.audioDurationSec
            )
            _statusMessage.value = res.fold(
                onSuccess = { "Message forwarded to $targetLabel." },
                onFailure = { it.localizedMessage ?: "Failed to forward message" }
            )
        }
    }

    fun sendEmergencyAlert(severity: AlertSeverity, title: String, message: String, includeLocation: Boolean) {
        val h = activeHousehold.value ?: return
        viewModelScope.launch {
            val loc = if (includeLocation) telemetry.fetchCurrentLocation() else null
            val res = repository.sendAlert(h, userDisplayName, severity, title, message, loc?.latitude, loc?.longitude)
            res.onSuccess {
                NotificationHelper.showNotification(
                    appContext,
                    NotificationHelper.CHANNEL_EMERGENCY,
                    2001,
                    "${severity.name}: $title",
                    message,
                    urgent = severity == AlertSeverity.SOS
                )
                if (severity == AlertSeverity.SOS) {
                    audioManager.playEmergencyTonePreview(viewModelScope)
                }
                _statusMessage.value = "${severity.name} alert sent to household."
            }.onFailure {
                _statusMessage.value = it.localizedMessage ?: "Failed to send alert"
            }
        }
    }

    fun updateAlertStatus(alert: AlertRecord, status: AlertStatus) {
        val h = activeHousehold.value ?: return
        viewModelScope.launch {
            val res = repository.updateAlertStatus(h.id, alert, status)
            res.onSuccess {
                if (status == AlertStatus.RESOLVED) audioManager.stopEmergencyTone()
                _statusMessage.value = "Alert marked ${status.name}"
            }.onFailure {
                _statusMessage.value = it.localizedMessage ?: "Update failed"
            }
        }
    }

    fun toggleLocationSharing() {
        _locationSharingEnabled.value = !_locationSharingEnabled.value
        _statusMessage.value = if (_locationSharingEnabled.value) {
            "Location sharing resumed."
        } else {
            "Location sharing paused on this device."
        }
    }

    fun captureAndShareLocation() {
        val h = activeHousehold.value ?: return
        if (!_locationSharingEnabled.value) {
            _statusMessage.value = "Location sharing is currently paused."
            return
        }
        val perms = telemetry.readPermissions()
        _permissions.value = perms
        if (!perms.hasAnyLocation) {
            _statusMessage.value = "Grant location permission first to share GPS coordinates."
            return
        }
        val snap = telemetry.readSnapshot()
        _deviceSnapshot.value = snap
        if (!snap.gpsEnabled) {
            _statusMessage.value = "Location services (GPS) are turned off on this device."
            return
        }
        viewModelScope.launch {
            val fix = telemetry.fetchCurrentLocation()
            if (fix == null) {
                _statusMessage.value = "No GPS fix available right now. Check outdoors or Location Services."
                return@launch
            }
            val member = (members.value as? UiState.Success)?.data?.firstOrNull { it.userId == currentUserId }
            val res = repository.recordLocation(
                household = h,
                displayName = userDisplayName,
                deviceName = member?.deviceName ?: snap.deviceModel,
                latitude = fix.latitude,
                longitude = fix.longitude,
                accuracyMeters = fix.accuracyMeters,
                source = fix.source,
                batteryLevel = snap.batteryLevel,
                online = snap.online,
                liveMode = snap.online,
                epochMs = fix.epochMs
            )
            _statusMessage.value = res.fold(
                onSuccess = {
                    if (snap.online) "Shared live location (${fix.source}, ±${fix.accuracyMeters.toInt()}m)."
                    else "Offline: saved to local queue. Will sync when online."
                },
                onFailure = { it.localizedMessage ?: "Failed to save location" }
            )
        }
    }

    fun syncOfflineLocations() {
        val h = activeHousehold.value ?: return
        viewModelScope.launch {
            val res = repository.syncPendingLocations(h)
            _statusMessage.value = res.fold(
                onSuccess = { "Offline location queue synchronized." },
                onFailure = { it.localizedMessage ?: "Sync failed" }
            )
        }
    }

    fun startPttFloor(targetId: String = "GROUP") {
        val h = activeHousehold.value ?: return
        if (!telemetry.readPermissions().microphone) {
            _statusMessage.value = "Grant Microphone permission for Walkie-Talkie."
            return
        }
        audioManager.startPttMicMeter(viewModelScope)
        viewModelScope.launch {
            val res = repository.createSession(
                household = h,
                initiatorName = userDisplayName,
                targetId = targetId,
                kind = SessionKind.WALKIE_TALKIE,
                note = "Push-to-talk transmission active",
                initialStatus = SessionStatus.ACTIVE
            )
            res.onSuccess { _activePttSessionId.value = it }
        }
    }

    fun stopPttFloor() {
        audioManager.stopPttMicMeter()
        val id = _activePttSessionId.value ?: return
        _activePttSessionId.value = null
        val h = activeHousehold.value ?: return
        val session = (sessions.value as? UiState.Success)?.data?.firstOrNull { it.id == id } ?: return
        viewModelScope.launch {
            repository.updateSessionStatus(h, session, SessionStatus.ENDED, "Transmission completed")
        }
    }

    fun requestSession(targetId: String, kind: SessionKind, note: String) {
        val h = activeHousehold.value ?: return
        viewModelScope.launch {
            val res = repository.createSession(h, userDisplayName, targetId, kind, note, SessionStatus.REQUESTED)
            _statusMessage.value = res.fold(
                onSuccess = {
                    NotificationHelper.showNotification(
                        appContext,
                        NotificationHelper.CHANNEL_CALLS,
                        3001,
                        "HomeLink Request: ${kind.name.replace('_', ' ')}",
                        note
                    )
                    "Request sent to family device."
                },
                onFailure = { it.localizedMessage ?: "Failed to create request" }
            )
        }
    }

    fun updateSession(session: CommSession, status: SessionStatus, note: String = session.note) {
        val h = activeHousehold.value ?: return
        viewModelScope.launch {
            val res = repository.updateSessionStatus(h, session, status, note)
            if (res.isFailure) _statusMessage.value = "Could not update session."
        }
    }

    fun addTask(category: TaskCategory, title: String, details: String, dueDateLabel: String) {
        val h = activeHousehold.value ?: return
        viewModelScope.launch {
            val res = repository.addFamilyTask(h, userDisplayName, category, title, details, dueDateLabel)
            _statusMessage.value = res.fold(
                onSuccess = { "Added to Family Hub." },
                onFailure = { it.localizedMessage ?: "Failed to add item" }
            )
        }
    }

    fun toggleTask(task: FamilyTask) {
        val h = activeHousehold.value ?: return
        viewModelScope.launch { repository.toggleTaskCompleted(h.id, task) }
    }

    fun deleteTask(taskId: String) {
        val h = activeHousehold.value ?: return
        viewModelScope.launch { repository.deleteFamilyTask(h.id, taskId) }
    }

    fun updatePreferences(languageCode: String? = null, darkTheme: Boolean? = null, displayName: String? = null) {
        viewModelScope.launch {
            repository.updateUserPreferences(languageCode, darkTheme, displayName)
        }
    }

    fun updateHouseholdPolicy(autoPlay: Boolean? = null, retentionHours: Long? = null) {
        val h = activeHousehold.value ?: return
        viewModelScope.launch {
            val res = repository.updateHouseholdSettings(h, autoPlay, retentionHours)
            _statusMessage.value = res.fold(
                onSuccess = { "Household policy updated." },
                onFailure = { it.localizedMessage ?: "Only Parent/Owner can edit policy" }
            )
        }
    }

    fun tryLockDeviceNow() {
        val locked = telemetry.tryLockDeviceIfAllowed()
        _statusMessage.value = if (locked) {
            "Device locked via Android DevicePolicyManager."
        } else {
            "Lock unavailable: HomeLink is not provisioned as Device Owner or active Device Admin on this phone."
        }
    }

    override fun onCleared() {
        audioManager.release()
        super.onCleared()
    }

    private fun <T> Flow<T>.wrapUiState(defaultError: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catchFirestore(defaultError)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private fun <T> Flow<UiState<T>>.catchFirestore(defaultError: String): Flow<UiState<T>> =
        catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(UiState.Error((fsErr ?: error).message ?: defaultError))
        }
}
