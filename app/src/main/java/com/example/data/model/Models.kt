package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class MemberRole { PARENT, MEMBER }
enum class MemberStatus { APPROVED, REVOKED }
enum class PresenceStatus { HOME, AWAY, BUSY, ONLINE, OFFLINE }
enum class ManagementMode { STANDARD, DEVICE_OWNER }
enum class MessageType { TEXT, VOICE, ANNOUNCEMENT, IMAGE_REF, DOC_REF }
enum class AlertSeverity { SOS, URGENT, ANNOUNCEMENT, REMINDER, TEST }
enum class AlertStatus { ACTIVE, ACKNOWLEDGED, RESOLVED }
enum class LocationSource { GPS, FUSED, NETWORK, NEARBY }
enum class SessionKind { VOICE_CALL, VIDEO_CALL, WALKIE_TALKIE, SCREEN_SHARE, CAMERA_SHARE, DEVICE_ASSIST }
enum class SessionStatus { REQUESTED, ACCEPTED, ACTIVE, REJECTED, ENDED }
enum class TaskCategory { TASK, GROCERY, REMINDER, NOTE, EVENT }
enum class JoinStatus { PENDING, APPROVED, REJECTED }

inline fun <reified T : Enum<T>> safeEnum(raw: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == raw } ?: default

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val activeHouseholdId: String = "",
    val languageCode: String = "en",
    val darkTheme: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Household(
    @DocumentId val id: String = "",
    val name: String = "",
    val ownerId: String = "",
    val inviteCode: String = "",
    val pairingPin: String = "",
    val memberUids: List<String> = emptyList(),
    val autoPlayAnnouncements: Boolean = false,
    val locationRetentionHours: Long = 48L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InviteIndex(
    @DocumentId val id: String = "",
    val householdId: String = "",
    val ownerId: String = "",
    val householdName: String = "",
    val pairingPin: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class JoinRequest(
    @DocumentId val id: String = "",
    val householdId: String = "",
    val ownerId: String = "",
    val userId: String = "",
    val displayName: String = "",
    val deviceName: String = "",
    val deviceModel: String = "",
    val androidVersion: String = "",
    val inviteCode: String = "",
    val pairingPin: String = "",
    val status: String = JoinStatus.PENDING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HouseholdMember(
    @DocumentId val id: String = "",
    val householdId: String = "",
    val ownerId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val displayName: String = "",
    val role: String = MemberRole.MEMBER.name,
    val status: String = MemberStatus.APPROVED.name,
    val deviceName: String = "",
    val deviceModel: String = "",
    val androidVersion: String = "",
    val appVersion: String = "1.0",
    val batteryLevel: Long = -1L,
    val networkStatus: String = "Unknown",
    val presenceStatus: String = PresenceStatus.ONLINE.name,
    val managementMode: String = ManagementMode.STANDARD.name,
    val permissions: Map<String, Boolean> = defaultMemberPermissions(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun hasPermission(key: String): Boolean = permissions[key] == true
}

fun defaultMemberPermissions(parent: Boolean = false): Map<String, Boolean> = mapOf(
    "messaging" to true,
    "voice" to true,
    "walkieTalkie" to true,
    "calls" to true,
    "emergency" to true,
    "locationSharing" to true,
    "cameraRequest" to true,
    "screenRequest" to true,
    "deviceAssist" to true,
    "restrictions" to parent
)

val PermissionLabels = listOf(
    "messaging" to "Messaging",
    "voice" to "Voice Broadcasting",
    "walkieTalkie" to "Walkie-Talkie",
    "calls" to "Voice & Video Calls",
    "emergency" to "Emergency Alerts",
    "locationSharing" to "Location Sharing",
    "cameraRequest" to "Camera Share Requests",
    "screenRequest" to "Screen Share Requests",
    "deviceAssist" to "Mutual Assistance",
    "restrictions" to "Policy Management"
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val householdId: String = "",
    val memberUids: List<String> = emptyList(),
    val senderId: String = "",
    val senderName: String = "",
    val channel: String = "GROUP",
    val msgType: String = MessageType.TEXT.name,
    val body: String = "",
    val audioDurationSec: Long = 0L,
    val replyToId: String = "",
    val pinned: Boolean = false,
    val readBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AlertRecord(
    @DocumentId val id: String = "",
    val householdId: String = "",
    val memberUids: List<String> = emptyList(),
    val senderId: String = "",
    val senderName: String = "",
    val severity: String = AlertSeverity.URGENT.name,
    val title: String = "",
    val message: String = "",
    val status: String = AlertStatus.ACTIVE.name,
    val acknowledgedBy: List<String> = emptyList(),
    val latitude: Double? = null,
    val longitude: Double? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LocationRecord(
    @DocumentId val id: String = "",
    val householdId: String = "",
    val memberUids: List<String> = emptyList(),
    val userId: String = "",
    val displayName: String = "",
    val deviceName: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val source: String = LocationSource.FUSED.name,
    val batteryLevel: Long = -1L,
    val sharingEnabled: Boolean = true,
    val liveMode: Boolean = true,
    val recordedAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CommSession(
    @DocumentId val id: String = "",
    val householdId: String = "",
    val memberUids: List<String> = emptyList(),
    val initiatorId: String = "",
    val initiatorName: String = "",
    val targetId: String = "",
    val kind: String = SessionKind.VOICE_CALL.name,
    val status: String = SessionStatus.REQUESTED.name,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FamilyTask(
    @DocumentId val id: String = "",
    val householdId: String = "",
    val memberUids: List<String> = emptyList(),
    val authorId: String = "",
    val authorName: String = "",
    val category: String = TaskCategory.TASK.name,
    val title: String = "",
    val details: String = "",
    val completed: Boolean = false,
    val dueDateLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val householdId: String = "",
    val memberUids: List<String> = emptyList(),
    val actorId: String = "",
    val actorName: String = "",
    val action: String = "",
    val target: String = "",
    val detail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

/** Runtime bilingual UI strings (English & Hindi) for instant switching without restarting activity. */
data class AppStrings(
    val languageCode: String,
    val home: String,
    val chat: String,
    val map: String,
    val console: String,
    val more: String,
    val sos: String,
    val walkieTalkie: String,
    val calls: String,
    val assist: String,
    val hub: String,
    val settings: String,
    val alerts: String,
    val shareLocation: String,
    val stopSharing: String,
    val lastKnown: String,
    val liveLabel: String
)

fun stringsFor(code: String): AppStrings = if (code == "hi") {
    AppStrings(
        languageCode = "hi",
        home = "होम",
        chat = "चैट",
        map = "मैप",
        console = "प्रबंधन",
        more = "अधिक",
        sos = "आपातकालीन SOS",
        walkieTalkie = "वॉकी-टॉकी",
        calls = "कॉल",
        assist = "सहायता",
        hub = "परिवार कार्य",
        settings = "सेटिंग्स",
        alerts = "अलर्ट",
        shareLocation = "लोकेशन साझा करें",
        stopSharing = "साझा रोकें",
        lastKnown = "अंतिम ज्ञात स्थान",
        liveLabel = "लाइव"
    )
} else {
    AppStrings(
        languageCode = "en",
        home = "Home",
        chat = "Chat",
        map = "Map",
        console = "Console",
        more = "Hub",
        sos = "Emergency SOS",
        walkieTalkie = "Walkie-Talkie",
        calls = "Calls",
        assist = "Assist",
        hub = "Family Hub",
        settings = "Settings",
        alerts = "Alerts",
        shareLocation = "Share My Location",
        stopSharing = "Stop Sharing",
        lastKnown = "LAST KNOWN LOCATION",
        liveLabel = "LIVE"
    )
}
