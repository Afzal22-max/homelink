package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.local.CachedMessageDao
import com.example.data.local.CachedMessageEntity
import com.example.data.local.OfflineLocationDao
import com.example.data.local.OfflineLocationEntity
import com.example.data.model.*
import com.example.platform.DeviceTelemetrySnapshot
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

class HomeLinkRepository(
    private val db: FirebaseFirestore,
    private val offlineLocationDao: OfflineLocationDao,
    private val cachedMessageDao: CachedMessageDao
) {
    private val auth = Firebase.auth
    private val rng = SecureRandom()

    constructor(
        context: Context,
        offlineLocationDao: OfflineLocationDao,
        cachedMessageDao: CachedMessageDao
    ) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        offlineLocationDao = offlineLocationDao,
        cachedMessageDao = cachedMessageDao
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before accessing HomeLink.")
    }

    private fun generateInviteCode(): String = com.example.platform.PairingPinGenerator.generateInviteCode()

    private fun generatePin(excludePin: String? = null): String =
        com.example.platform.PairingPinGenerator.generateSixDigitPin(excludePin)

    // --- Real-time Observers (all query-aligned with firestore.rules) ---

    fun observeUserProfile(uid: String): Flow<UserProfile?> =
        db.collection("users").document(uid)
            .snapshots()
            .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error -> logFlowError(error, OperationType.GET, "users/$uid", uid); throw error }

    fun observeMyHouseholds(uid: String): Flow<List<Household>> =
        db.collection("households")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap -> snap.toObjects(Household::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error -> logFlowError(error, OperationType.LIST, "households", uid); throw error }

    fun observeMembers(householdId: String, uid: String): Flow<List<HouseholdMember>> =
        db.collection("households").document(householdId).collection("members")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(HouseholdMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(compareByDescending<HouseholdMember> { it.role == MemberRole.PARENT.name }.thenBy { it.displayName })
            }
            .catch { error -> logFlowError(error, OperationType.LIST, "households/$householdId/members", uid); throw error }

    fun observeJoinRequests(householdId: String, ownerUid: String): Flow<List<JoinRequest>> =
        db.collection("households").document(householdId).collection("joinRequests")
            .whereEqualTo("ownerId", ownerUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(JoinRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.status == JoinStatus.PENDING.name }
            }
            .catch { error -> logFlowError(error, OperationType.LIST, "households/$householdId/joinRequests", ownerUid); throw error }

    fun observeMessages(householdId: String, uid: String): Flow<List<ChatMessage>> =
        db.collection("households").document(householdId).collection("messages")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                val list = snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                // Cache locally for offline history viewing
                runCatching {
                    cachedMessageDao.upsertAll(
                        list.map {
                            CachedMessageEntity(
                                messageId = it.id,
                                householdId = it.householdId,
                                senderName = it.senderName,
                                channel = it.channel,
                                msgType = it.msgType,
                                body = it.body,
                                createdAtEpochMs = it.createdAt?.toDate()?.time ?: 0L
                            )
                        }
                    )
                }
                list
            }
            .catch { error -> logFlowError(error, OperationType.LIST, "households/$householdId/messages", uid); throw error }

    fun observeCachedMessages(householdId: String): Flow<List<CachedMessageEntity>> =
        cachedMessageDao.observeCached(householdId)

    fun observeAlerts(householdId: String, uid: String): Flow<List<AlertRecord>> =
        db.collection("households").document(householdId).collection("alerts")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(AlertRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error -> logFlowError(error, OperationType.LIST, "households/$householdId/alerts", uid); throw error }

    fun observeLocations(householdId: String, uid: String): Flow<List<LocationRecord>> =
        db.collection("households").document(householdId).collection("locations")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(LocationRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.recordedAtEpochMs }
            }
            .catch { error -> logFlowError(error, OperationType.LIST, "households/$householdId/locations", uid); throw error }

    fun observeOfflineLocations(householdId: String): Flow<List<OfflineLocationEntity>> =
        offlineLocationDao.observeLocations(householdId)

    fun observeSessions(householdId: String, uid: String): Flow<List<CommSession>> =
        db.collection("households").document(householdId).collection("sessions")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(CommSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error -> logFlowError(error, OperationType.LIST, "households/$householdId/sessions", uid); throw error }

    fun observeTasks(householdId: String, uid: String): Flow<List<FamilyTask>> =
        db.collection("households").document(householdId).collection("tasks")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(FamilyTask::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(compareBy<FamilyTask> { it.completed }.thenByDescending { it.createdAt?.toDate()?.time ?: 0L })
            }
            .catch { error -> logFlowError(error, OperationType.LIST, "households/$householdId/tasks", uid); throw error }

    fun observeAuditLogs(householdId: String, uid: String): Flow<List<AuditLog>> =
        db.collection("households").document(householdId).collection("auditLogs")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error -> logFlowError(error, OperationType.LIST, "households/$householdId/auditLogs", uid); throw error }

    private fun logFlowError(error: Throwable, op: OperationType, path: String, uid: String) {
        val fsErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsErr == null && error is CancellationException) return
        if (auth.currentUser?.uid == uid) {
            handleFirestoreError(fsErr ?: error, op, path)
        }
    }

    // --- User Profile Mutations ---

    suspend fun ensureUserProfile(displayName: String, email: String): Result<Unit> = runMutation(OperationType.WRITE, "users") {
        val uid = requireUserId()
        val ref = db.collection("users").document(uid)
        val snap = ref.get().await()
        if (!snap.exists()) {
            val cleanName = displayName.trim().ifBlank { "Family Member" }.take(80)
            val payload = mapOf(
                "userId" to uid,
                "displayName" to cleanName,
                "email" to email.take(160),
                "activeHouseholdId" to "",
                "languageCode" to "en",
                "darkTheme" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
        }
    }

    suspend fun updateUserPreferences(languageCode: String? = null, darkTheme: Boolean? = null, displayName: String? = null): Result<Unit> =
        runMutation(OperationType.UPDATE, "users") {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            languageCode?.let { if (it in listOf("en", "hi")) updates["languageCode"] = it }
            darkTheme?.let { updates["darkTheme"] = it }
            displayName?.trim()?.takeIf { it.isNotEmpty() }?.let { updates["displayName"] = it.take(80) }
            ref.update(updates).await()
        }

    // --- Household Enrollment & Pairing ---

    suspend fun createHousehold(
        householdName: String,
        deviceNickname: String,
        displayName: String,
        telemetry: DeviceTelemetrySnapshot
    ): Result<String> {
        var path = "households"
        return try {
            val uid = requireUserId()
            val cleanHouse = householdName.trim().take(80)
            require(cleanHouse.length >= 2) { "Household name must be at least 2 characters." }
            val cleanDevice = deviceNickname.trim().ifBlank { telemetry.deviceModel }.take(80)
            val cleanName = displayName.trim().ifBlank { "Parent" }.take(80)
            // Guarantee users/{uid} exists before the batch updates activeHouseholdId
            ensureUserProfile(cleanName, auth.currentUser?.email.orEmpty())
            val inviteCode = generateInviteCode()
            val pin = generatePin()
            val houseRef = db.collection("households").document()
            val hid = houseRef.id
            path = houseRef.path

            val batch = db.batch()
            batch.set(
                houseRef,
                mapOf(
                    "name" to cleanHouse,
                    "ownerId" to uid,
                    "inviteCode" to inviteCode,
                    "pairingPin" to pin,
                    "memberUids" to listOf(uid),
                    "autoPlayAnnouncements" to false,
                    "locationRetentionHours" to 48L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("inviteIndex").document(inviteCode),
                mapOf(
                    "householdId" to hid,
                    "ownerId" to uid,
                    "householdName" to cleanHouse,
                    "pairingPin" to pin,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                houseRef.collection("members").document(uid),
                mapOf(
                    "householdId" to hid,
                    "ownerId" to uid,
                    "userId" to uid,
                    "memberUids" to listOf(uid),
                    "displayName" to cleanName,
                    "role" to MemberRole.PARENT.name,
                    "status" to MemberStatus.APPROVED.name,
                    "deviceName" to cleanDevice,
                    "deviceModel" to telemetry.deviceModel.take(80),
                    "androidVersion" to telemetry.androidVersion.take(40),
                    "appVersion" to "1.0",
                    "batteryLevel" to telemetry.batteryLevel.toLong(),
                    "networkStatus" to telemetry.networkStatus.take(40),
                    "presenceStatus" to PresenceStatus.HOME.name,
                    "managementMode" to if (telemetry.isDeviceOwner) ManagementMode.DEVICE_OWNER.name else ManagementMode.STANDARD.name,
                    "permissions" to defaultMemberPermissions(parent = true),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("users").document(uid),
                mapOf("activeHouseholdId" to hid, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.set(
                houseRef.collection("auditLogs").document(),
                mapOf(
                    "householdId" to hid,
                    "memberUids" to listOf(uid),
                    "actorId" to uid,
                    "actorName" to cleanName,
                    "action" to "HOUSEHOLD_CREATED",
                    "target" to cleanHouse,
                    "detail" to "Created private network with invite code $inviteCode",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(hid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun requestJoinHousehold(
        inviteCodeRaw: String,
        pairingPinRaw: String,
        displayName: String,
        deviceNickname: String,
        telemetry: DeviceTelemetrySnapshot
    ): Result<String> {
        var path = "inviteIndex"
        return try {
            val uid = requireUserId()
            val code = inviteCodeRaw.trim().uppercase()
            val pin = pairingPinRaw.trim()
            require(code.length in 6..16) { "Enter a valid invite code (6-16 chars)." }
            require(pin.length == 6 && pin.all { it.isDigit() }) { "Enter the 6-digit pairing PIN." }

            path = "inviteIndex/$code"
            val indexSnap = db.collection("inviteIndex").document(code).get().await()
            if (!indexSnap.exists()) return Result.failure(IllegalArgumentException("Invite code not found."))
            val index = indexSnap.toObject(InviteIndex::class.java)
                ?: return Result.failure(IllegalArgumentException("Invalid invite record."))
            if (index.pairingPin != pin) return Result.failure(IllegalArgumentException("Incorrect 6-digit pairing PIN."))

            val reqPath = "households/${index.householdId}/joinRequests/$uid"
            path = reqPath
            db.collection("households").document(index.householdId)
                .collection("joinRequests").document(uid)
                .set(
                    mapOf(
                        "householdId" to index.householdId,
                        "ownerId" to index.ownerId,
                        "userId" to uid,
                        "displayName" to displayName.trim().ifBlank { "Family Member" }.take(80),
                        "deviceName" to deviceNickname.trim().ifBlank { telemetry.deviceModel }.take(80),
                        "deviceModel" to telemetry.deviceModel.take(80),
                        "androidVersion" to telemetry.androidVersion.take(40),
                        "inviteCode" to code,
                        "pairingPin" to pin,
                        "status" to JoinStatus.PENDING.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(index.householdName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun approveJoinRequest(household: Household, request: JoinRequest, actorName: String): Result<Unit> =
        runMutation(OperationType.UPDATE, "households/${household.id}/joinRequests/${request.id}") {
            val uid = requireUserId()
            require(household.ownerId == uid) { "Only the Parent/Owner can approve devices." }
            val updatedMemberUids = (household.memberUids + request.userId).distinct().take(20)
            val houseRef = db.collection("households").document(household.id)
            val batch = db.batch()
            batch.update(
                houseRef.collection("joinRequests").document(request.id),
                mapOf("status" to JoinStatus.APPROVED.name, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                houseRef,
                mapOf("memberUids" to updatedMemberUids, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.set(
                houseRef.collection("members").document(request.userId),
                mapOf(
                    "householdId" to household.id,
                    "ownerId" to uid,
                    "userId" to request.userId,
                    "memberUids" to updatedMemberUids,
                    "displayName" to request.displayName.take(80),
                    "role" to MemberRole.MEMBER.name,
                    "status" to MemberStatus.APPROVED.name,
                    "deviceName" to request.deviceName.take(80),
                    "deviceModel" to request.deviceModel.take(80),
                    "androidVersion" to request.androidVersion.take(40),
                    "appVersion" to "1.0",
                    "batteryLevel" to -1L,
                    "networkStatus" to "Pending",
                    "presenceStatus" to PresenceStatus.ONLINE.name,
                    "managementMode" to ManagementMode.STANDARD.name,
                    "permissions" to defaultMemberPermissions(parent = false),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            // Keep existing members' memberUids synchronized
            household.memberUids.forEach { existingUid ->
                batch.update(
                    houseRef.collection("members").document(existingUid),
                    mapOf("memberUids" to updatedMemberUids, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.set(
                houseRef.collection("auditLogs").document(),
                mapOf(
                    "householdId" to household.id,
                    "memberUids" to updatedMemberUids,
                    "actorId" to uid,
                    "actorName" to actorName.take(80),
                    "action" to "DEVICE_APPROVED",
                    "target" to request.deviceName.take(120),
                    "detail" to "Approved enrollment for ${request.displayName}",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }

    suspend fun rejectJoinRequest(household: Household, request: JoinRequest): Result<Unit> =
        runMutation(OperationType.UPDATE, "households/${household.id}/joinRequests/${request.id}") {
            val uid = requireUserId()
            require(household.ownerId == uid) { "Only the Parent/Owner can reject devices." }
            db.collection("households").document(household.id)
                .collection("joinRequests").document(request.id)
                .update(mapOf("status" to JoinStatus.REJECTED.name, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
        }

    suspend fun rotatePairingPin(household: Household, actorName: String): Result<Unit> =
        runMutation(OperationType.UPDATE, "households/${household.id}") {
            val uid = requireUserId()
            require(household.ownerId == uid) { "Only the Parent/Owner can rotate pairing credentials." }
            val newPin = generatePin(excludePin = household.pairingPin)
            val batch = db.batch()
            batch.update(
                db.collection("households").document(household.id),
                mapOf("pairingPin" to newPin, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                db.collection("inviteIndex").document(household.inviteCode),
                mapOf("pairingPin" to newPin)
            )
            batch.set(
                db.collection("households").document(household.id).collection("auditLogs").document(),
                mapOf(
                    "householdId" to household.id,
                    "memberUids" to household.memberUids,
                    "actorId" to uid,
                    "actorName" to actorName.take(80),
                    "action" to "PAIRING_PIN_ROTATED",
                    "target" to household.inviteCode,
                    "detail" to "Generated a fresh 6-digit pairing PIN",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }

    suspend fun updateMemberTelemetry(
        householdId: String,
        telemetry: DeviceTelemetrySnapshot,
        presence: PresenceStatus? = null
    ): Result<Unit> = runMutation(OperationType.UPDATE, "households/$householdId/members") {
        val uid = requireUserId()
        val updates = mutableMapOf<String, Any>(
            "deviceModel" to telemetry.deviceModel.take(80),
            "androidVersion" to telemetry.androidVersion.take(40),
            "batteryLevel" to telemetry.batteryLevel.toLong(),
            "networkStatus" to telemetry.networkStatus.take(40),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        presence?.let { updates["presenceStatus"] = it.name }
        db.collection("households").document(householdId)
            .collection("members").document(uid)
            .update(updates).await()
    }

    suspend fun updateMemberPermissions(
        household: Household,
        target: HouseholdMember,
        newPermissions: Map<String, Boolean>,
        actorName: String
    ): Result<Unit> = runMutation(OperationType.UPDATE, "households/${household.id}/members/${target.id}") {
        val uid = requireUserId()
        require(household.ownerId == uid) { "Only the Parent/Owner can modify household permissions." }
        val houseRef = db.collection("households").document(household.id)
        val batch = db.batch()
        batch.update(
            houseRef.collection("members").document(target.userId),
            mapOf("permissions" to newPermissions, "updatedAt" to FieldValue.serverTimestamp())
        )
        batch.set(
            houseRef.collection("auditLogs").document(),
            mapOf(
                "householdId" to household.id,
                "memberUids" to household.memberUids,
                "actorId" to uid,
                "actorName" to actorName.take(80),
                "action" to "PERMISSIONS_UPDATED",
                "target" to target.displayName.take(120),
                "detail" to "Updated mutual communication permissions",
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
    }

    suspend fun revokeMember(household: Household, target: HouseholdMember, actorName: String): Result<Unit> =
        runMutation(OperationType.UPDATE, "households/${household.id}/members/${target.id}") {
            val uid = requireUserId()
            require(household.ownerId == uid) { "Only the Parent/Owner can revoke devices." }
            require(target.userId != household.ownerId) { "Owner account cannot be revoked." }
            val updatedUids = household.memberUids.filter { it != target.userId }
            val houseRef = db.collection("households").document(household.id)
            val batch = db.batch()
            batch.update(houseRef, mapOf("memberUids" to updatedUids, "updatedAt" to FieldValue.serverTimestamp()))
            batch.update(
                houseRef.collection("members").document(target.userId),
                mapOf(
                    "status" to MemberStatus.REVOKED.name,
                    "memberUids" to listOf(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                houseRef.collection("auditLogs").document(),
                mapOf(
                    "householdId" to household.id,
                    "memberUids" to updatedUids,
                    "actorId" to uid,
                    "actorName" to actorName.take(80),
                    "action" to "DEVICE_REVOKED",
                    "target" to target.deviceName.take(120),
                    "detail" to "Revoked access for ${target.displayName}",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }

    // --- Messaging & Voice Notes ---

    suspend fun sendMessage(
        household: Household,
        senderName: String,
        body: String,
        channel: String = "GROUP",
        msgType: MessageType = MessageType.TEXT,
        audioDurationSec: Long = 0L,
        replyToId: String? = null
    ): Result<Unit> = runMutation(OperationType.CREATE, "households/${household.id}/messages") {
        val uid = requireUserId()
        val cleanBody = body.trim().take(2000)
        require(cleanBody.isNotEmpty()) { "Message cannot be empty." }
        val payload = mapOf(
            "householdId" to household.id,
            "memberUids" to household.memberUids,
            "senderId" to uid,
            "senderName" to senderName.trim().ifBlank { "Member" }.take(80),
            "channel" to channel.take(160),
            "msgType" to msgType.name,
            "body" to cleanBody,
            "audioDurationSec" to audioDurationSec.coerceIn(0L, 600L),
            "replyToId" to replyToId?.takeIf { it.isNotBlank() }?.take(128),
            "pinned" to false,
            "readBy" to listOf(uid),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
        db.collection("households").document(household.id)
            .collection("messages").document()
            .set(payload).await()
    }

    suspend fun togglePinMessage(householdId: String, message: ChatMessage): Result<Unit> =
        runMutation(OperationType.UPDATE, "households/$householdId/messages/${message.id}") {
            requireUserId()
            db.collection("households").document(householdId)
                .collection("messages").document(message.id)
                .update(mapOf("pinned" to !message.pinned, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
        }

    suspend fun deleteMessage(householdId: String, messageId: String): Result<Unit> =
        runMutation(OperationType.DELETE, "households/$householdId/messages/$messageId") {
            requireUserId()
            db.collection("households").document(householdId)
                .collection("messages").document(messageId)
                .delete().await()
        }

    suspend fun markMessagesRead(householdId: String, unreadMessages: List<ChatMessage>): Result<Unit> =
        runMutation(OperationType.UPDATE, "households/$householdId/messages") {
            val uid = requireUserId()
            val toUpdate = unreadMessages
                .filter { it.id.isNotBlank() && it.senderId != uid && uid !in it.readBy && it.readBy.size < 20 }
                .take(25)
            if (toUpdate.isEmpty()) return@runMutation
            val col = db.collection("households").document(householdId).collection("messages")
            val batch = db.batch()
            toUpdate.forEach { msg ->
                val updatedReaders = (msg.readBy + uid).distinct().take(20)
                batch.update(
                    col.document(msg.id),
                    mapOf(
                        "readBy" to updatedReaders,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }

    // --- Emergency Alerts & Notifications ---

    suspend fun sendAlert(
        household: Household,
        senderName: String,
        severity: AlertSeverity,
        title: String,
        message: String,
        latitude: Double? = null,
        longitude: Double? = null
    ): Result<Unit> = runMutation(OperationType.CREATE, "households/${household.id}/alerts") {
        val uid = requireUserId()
        val houseRef = db.collection("households").document(household.id)
        val payload = mapOf(
            "householdId" to household.id,
            "memberUids" to household.memberUids,
            "senderId" to uid,
            "senderName" to senderName.take(80),
            "severity" to severity.name,
            "title" to title.trim().ifBlank { severity.name }.take(120),
            "message" to message.trim().ifBlank { "Household alert issued." }.take(1000),
            "status" to AlertStatus.ACTIVE.name,
            "acknowledgedBy" to listOf(uid),
            "latitude" to latitude,
            "longitude" to longitude,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
        val batch = db.batch()
        batch.set(houseRef.collection("alerts").document(), payload)
        batch.set(
            houseRef.collection("auditLogs").document(),
            mapOf(
                "householdId" to household.id,
                "memberUids" to household.memberUids,
                "actorId" to uid,
                "actorName" to senderName.take(80),
                "action" to "ALERT_${severity.name}",
                "target" to title.take(120),
                "detail" to message.take(200),
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
    }

    suspend fun updateAlertStatus(householdId: String, alert: AlertRecord, newStatus: AlertStatus): Result<Unit> =
        runMutation(OperationType.UPDATE, "households/$householdId/alerts/${alert.id}") {
            val uid = requireUserId()
            val ack = (alert.acknowledgedBy + uid).distinct().take(20)
            db.collection("households").document(householdId)
                .collection("alerts").document(alert.id)
                .update(
                    mapOf(
                        "status" to newStatus.name,
                        "acknowledgedBy" to ack,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }

    // --- Two-Way Location Sharing + Offline Room Queue ---

    suspend fun recordLocation(
        household: Household,
        displayName: String,
        deviceName: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        source: String,
        batteryLevel: Int,
        online: Boolean,
        liveMode: Boolean = true,
        epochMs: Long = System.currentTimeMillis()
    ): Result<Unit> {
        val uid = requireUserId()
        // Always persist locally in Room first so offline coordinates are never lost
        offlineLocationDao.insert(
            OfflineLocationEntity(
                householdId = household.id,
                userId = uid,
                displayName = displayName,
                deviceName = deviceName,
                latitude = latitude,
                longitude = longitude,
                accuracyMeters = accuracyMeters,
                source = source,
                batteryLevel = batteryLevel,
                recordedAtEpochMs = epochMs,
                synced = false
            )
        )
        if (!online) {
            return Result.success(Unit)
        }
        return syncPendingLocations(household)
    }

    suspend fun syncPendingLocations(household: Household): Result<Unit> =
        runMutation(OperationType.WRITE, "households/${household.id}/locations") {
            val uid = requireUserId()
            val pending = offlineLocationDao.getPending(household.id)
            if (pending.isEmpty()) return@runMutation
            val locCol = db.collection("households").document(household.id).collection("locations")
            pending.forEach { entry ->
                val payload = mapOf(
                    "householdId" to household.id,
                    "memberUids" to household.memberUids,
                    "userId" to uid,
                    "displayName" to entry.displayName.take(80),
                    "deviceName" to entry.deviceName.take(80),
                    "latitude" to entry.latitude.coerceIn(-90.0, 90.0),
                    "longitude" to entry.longitude.coerceIn(-180.0, 180.0),
                    "accuracyMeters" to entry.accuracyMeters.coerceIn(0.0, 50000.0),
                    "source" to if (entry.source in listOf("GPS", "FUSED", "NETWORK", "NEARBY")) entry.source else "FUSED",
                    "batteryLevel" to entry.batteryLevel.toLong().coerceIn(-1L, 100L),
                    "sharingEnabled" to true,
                    "liveMode" to ((System.currentTimeMillis() - entry.recordedAtEpochMs) < 120_000L),
                    "recordedAtEpochMs" to entry.recordedAtEpochMs,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                locCol.document().set(payload).await()
                offlineLocationDao.markSynced(entry.id)
            }
            // Enforce configured retention cleanup on local Room cache
            val cutoff = System.currentTimeMillis() - (household.locationRetentionHours * 3600_000L)
            offlineLocationDao.purgeOlderThan(cutoff)
        }

    // --- Signaling Sessions (Calls, Walkie-Talkie, Screen Share, Camera Share, Device Assistance) ---

    suspend fun createSession(
        household: Household,
        initiatorName: String,
        targetId: String,
        kind: SessionKind,
        note: String,
        initialStatus: SessionStatus = SessionStatus.REQUESTED
    ): Result<String> {
        val path = "households/${household.id}/sessions"
        return try {
            val uid = requireUserId()
            val ref = db.collection("households").document(household.id).collection("sessions").document()
            val payload = mapOf(
                "householdId" to household.id,
                "memberUids" to household.memberUids,
                "initiatorId" to uid,
                "initiatorName" to initiatorName.take(80),
                "targetId" to targetId.take(128),
                "kind" to kind.name,
                "status" to initialStatus.name,
                "note" to note.take(300),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            logAudit(household, uid, initiatorName, "SESSION_${kind.name}", targetId, note)
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSessionStatus(
        household: Household,
        session: CommSession,
        newStatus: SessionStatus,
        note: String = session.note
    ): Result<Unit> = runMutation(OperationType.UPDATE, "households/${household.id}/sessions/${session.id}") {
        requireUserId()
        db.collection("households").document(household.id)
            .collection("sessions").document(session.id)
            .update(
                mapOf(
                    "status" to newStatus.name,
                    "note" to note.take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
    }

    // --- Shared Family Hub (Tasks, Groceries, Reminders, Notes, Events) ---

    suspend fun addFamilyTask(
        household: Household,
        authorName: String,
        category: TaskCategory,
        title: String,
        details: String,
        dueDateLabel: String
    ): Result<Unit> = runMutation(OperationType.CREATE, "households/${household.id}/tasks") {
        val uid = requireUserId()
        val cleanTitle = title.trim().take(120)
        require(cleanTitle.isNotEmpty()) { "Title cannot be empty." }
        db.collection("households").document(household.id).collection("tasks").document()
            .set(
                mapOf(
                    "householdId" to household.id,
                    "memberUids" to household.memberUids,
                    "authorId" to uid,
                    "authorName" to authorName.take(80),
                    "category" to category.name,
                    "title" to cleanTitle,
                    "details" to details.trim().take(600),
                    "completed" to false,
                    "dueDateLabel" to dueDateLabel.trim().take(60),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
    }

    suspend fun toggleTaskCompleted(householdId: String, task: FamilyTask): Result<Unit> =
        runMutation(OperationType.UPDATE, "households/$householdId/tasks/${task.id}") {
            requireUserId()
            db.collection("households").document(householdId)
                .collection("tasks").document(task.id)
                .update(mapOf("completed" to !task.completed, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
        }

    suspend fun deleteFamilyTask(householdId: String, taskId: String): Result<Unit> =
        runMutation(OperationType.DELETE, "households/$householdId/tasks/$taskId") {
            requireUserId()
            db.collection("households").document(householdId)
                .collection("tasks").document(taskId)
                .delete().await()
        }

    suspend fun updateHouseholdSettings(
        household: Household,
        autoPlayAnnouncements: Boolean? = null,
        locationRetentionHours: Long? = null
    ): Result<Unit> = runMutation(OperationType.UPDATE, "households/${household.id}") {
        val uid = requireUserId()
        require(household.ownerId == uid) { "Only the Parent/Owner can edit household policies." }
        val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
        autoPlayAnnouncements?.let { updates["autoPlayAnnouncements"] = it }
        locationRetentionHours?.let { updates["locationRetentionHours"] = it.coerceIn(1L, 720L) }
        db.collection("households").document(household.id).update(updates).await()
    }

    private suspend fun logAudit(
        household: Household,
        actorId: String,
        actorName: String,
        action: String,
        target: String,
        detail: String
    ) {
        runCatching {
            db.collection("households").document(household.id).collection("auditLogs").document()
                .set(
                    mapOf(
                        "householdId" to household.id,
                        "memberUids" to household.memberUids,
                        "actorId" to actorId,
                        "actorName" to actorName.take(80),
                        "action" to action.take(80),
                        "target" to target.take(120),
                        "detail" to detail.take(400),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }

    private suspend fun runMutation(
        op: OperationType,
        path: String,
        block: suspend () -> Unit
    ): Result<Unit> {
        return try {
            block()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, op, path)
            Result.failure(e)
        }
    }
}
