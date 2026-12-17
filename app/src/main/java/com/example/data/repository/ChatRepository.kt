package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.ChatMessage
import com.example.data.firebase.ChatThread
import com.example.data.firebase.DashboardMessage
import com.example.data.firebase.DirectoryEntry
import com.example.data.firebase.OperationType
import com.example.data.firebase.StatusUpdate
import com.example.data.firebase.UserProfile
import com.example.data.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import kotlin.math.abs

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        const val DEFAULT_ABOUT = "Hey there! I am using Honorables Charts."
        private const val STATUS_TTL_MILLIS = 24L * 60L * 60L * 1000L
        private const val DASHBOARD_LIMIT = 150L
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeMyProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed." }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeDashboardMessages(): Flow<List<DashboardMessage>> = flow {
        val uid = requireUserId()
        val path = "dashboard_messages"
        emitAll(
            db.collection("dashboard_messages")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(DASHBOARD_LIMIT)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(DashboardMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(Long.MAX_VALUE / 2, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeChats(userId: String): Flow<List<ChatThread>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed." }
        val path = "chats"
        emitAll(
            db.collection("chats")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeChat(chatId: String): Flow<ChatThread?> = flow {
        val uid = requireUserId()
        val path = "chats/$chatId"
        emitAll(
            db.collection("chats").document(chatId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(ChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(chatId: String, userId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed." }
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats").document(chatId)
                .collection("messages")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(Long.MAX_VALUE / 2, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeStatuses(userId: String): Flow<List<StatusUpdate>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed." }
        val path = "statuses"
        emitAll(
            db.collection("statuses")
                .whereArrayContains("viewerUids", userId)
                .snapshots()
                .map { snapshot ->
                    val cutoffMillis = System.currentTimeMillis() - STATUS_TTL_MILLIS
                    snapshot.toObjects(StatusUpdate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { status ->
                            val ts = status.createdAt ?: return@filter true
                            ts.toDate().time >= cutoffMillis
                        }
                        .sortedByDescending { it.createdAt ?: Timestamp.now() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(defaultDisplayName: String?): Result<UserProfile> {
        var logPath = "users"
        return try {
            val uid = requireUserId()
            logPath = "users/$uid"
            val userRef = db.collection("users").document(uid)
            val existingSnap = userRef.get().await()
            val existing = existingSnap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (existing != null && existing.shareCode.isNotBlank()) {
                val missingAbout = !existingSnap.contains("about") || existingSnap.get("about") == null
                val missingChatNameFlag = !existingSnap.contains("chatNameChosen") || existingSnap.get("chatNameChosen") == null
                if (missingAbout || missingChatNameFlag) {
                    val dirRef = db.collection("directory").document(existing.shareCode)
                    val userPatch = mapOf(
                        "about" to existing.about.ifBlank { DEFAULT_ABOUT },
                        "chatNameChosen" to (existingSnap.getBoolean("chatNameChosen") ?: false),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    val batch = db.batch()
                    batch.update(userRef, userPatch)
                    if (missingAbout) {
                        batch.update(
                            dirRef,
                            mapOf(
                                "about" to DEFAULT_ABOUT,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    batch.commit().await()
                }
                return Result.success(existing)
            }

            val cleanName = (defaultDisplayName ?: auth.currentUser?.displayName ?: "Member")
                .trim()
                .take(40)
                .ifBlank { "Member" }
            val colorIndex = (abs(uid.hashCode()) % 6).toLong()
            val shareCode = generateShareCode(uid)

            val userPayload = mapOf(
                "userId" to uid,
                "displayName" to cleanName,
                "about" to DEFAULT_ABOUT,
                "shareCode" to shareCode,
                "avatarColorIndex" to colorIndex,
                "chatNameChosen" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val directoryPayload = mapOf(
                "userId" to uid,
                "displayName" to cleanName,
                "about" to DEFAULT_ABOUT,
                "shareCode" to shareCode,
                "avatarColorIndex" to colorIndex,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val directoryRef = db.collection("directory").document(shareCode)
            val batch = db.batch()
            batch.set(userRef, userPayload)
            batch.set(directoryRef, directoryPayload)
            batch.commit().await()

            val created = UserProfile(
                id = uid,
                userId = uid,
                displayName = cleanName,
                about = DEFAULT_ABOUT,
                shareCode = shareCode,
                avatarColorIndex = colorIndex,
                chatNameChosen = false
            )
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, logPath)
            Result.failure(e)
        }
    }

    suspend fun updateMyProfile(
        currentProfile: UserProfile,
        newDisplayName: String,
        newAbout: String,
        newColorIndex: Int
    ): Result<Unit> {
        var logPath = "users/${currentProfile.userId}"
        return try {
            val uid = requireUserId()
            check(uid == currentProfile.userId) { "Signed-in user changed." }
            val trimmedName = newDisplayName.trim().take(40)
            require(trimmedName.isNotEmpty()) { "Chatting name cannot be empty." }
            val trimmedAbout = newAbout.trim().take(140)
            val clampedColor = newColorIndex.coerceIn(0, 5).toLong()

            val userRef = db.collection("users").document(uid)
            logPath = userRef.path
            val directoryRef = db.collection("directory").document(currentProfile.shareCode)
            val userUpdates = mapOf(
                "displayName" to trimmedName,
                "about" to trimmedAbout,
                "avatarColorIndex" to clampedColor,
                "chatNameChosen" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val dirUpdates = mapOf(
                "displayName" to trimmedName,
                "about" to trimmedAbout,
                "avatarColorIndex" to clampedColor,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val batch = db.batch()
            batch.update(userRef, userUpdates)
            batch.update(directoryRef, dirUpdates)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, logPath)
            Result.failure(e)
        }
    }

    suspend fun sendDashboardMessage(
        myProfile: UserProfile,
        rawText: String,
        replyTo: DashboardMessage? = null
    ): Result<Unit> {
        var logPath = "dashboard_messages"
        return try {
            val uid = requireUserId()
            check(uid == myProfile.userId) { "Signed-in user changed." }
            val text = rawText.trim()
            require(text.isNotEmpty() && text.length <= 2000) {
                "Message must be between 1 and 2000 characters."
            }

            val msgRef = db.collection("dashboard_messages").document()
            logPath = msgRef.path

            val validReply = replyTo?.takeIf { it.id.isNotBlank() && it.text.isNotBlank() }
            val payload = mapOf(
                "senderId" to uid,
                "senderName" to myProfile.displayName.take(40).ifBlank { "Member" },
                "senderColor" to myProfile.avatarColorIndex.coerceIn(0L, 5L),
                "text" to text,
                "reactions" to emptyList<String>(),
                "replyToId" to validReply?.id?.take(128),
                "replyToSender" to validReply?.senderName?.take(40)?.ifBlank { "Member" },
                "replyToText" to validReply?.text?.take(200)?.ifBlank { "Message" },
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            msgRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, logPath)
            Result.failure(e)
        }
    }

    suspend fun sendDashboardVoiceMessage(
        myProfile: UserProfile,
        audioBase64: String,
        durationSec: Int,
        waveform: List<Int>,
        replyTo: DashboardMessage? = null
    ): Result<Unit> {
        var logPath = "dashboard_messages"
        return try {
            val uid = requireUserId()
            check(uid == myProfile.userId) { "Signed-in user changed." }
            val cleanBase64 = audioBase64.trim()
            require(cleanBase64.length in 16..600_000) {
                "Voice recording is empty or exceeds the maximum duration."
            }
            val clampedDuration = durationSec.coerceIn(1, 180).toLong()
            val cleanWave = waveform.take(40).map { it.coerceIn(5, 100).toLong() }
            val previewText = "🎤 Voice message (${formatVoiceDuration(clampedDuration)})"

            val msgRef = db.collection("dashboard_messages").document()
            logPath = msgRef.path

            val validReply = replyTo?.takeIf { it.id.isNotBlank() && it.text.isNotBlank() }
            val payload = mapOf(
                "senderId" to uid,
                "senderName" to myProfile.displayName.take(40).ifBlank { "Member" },
                "senderColor" to myProfile.avatarColorIndex.coerceIn(0L, 5L),
                "text" to previewText,
                "reactions" to emptyList<String>(),
                "messageType" to "VOICE",
                "audioBase64" to cleanBase64,
                "audioDurationSec" to clampedDuration,
                "audioWaveform" to cleanWave,
                "replyToId" to validReply?.id?.take(128),
                "replyToSender" to validReply?.senderName?.take(40)?.ifBlank { "Member" },
                "replyToText" to validReply?.text?.take(200)?.ifBlank { "Message" },
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            msgRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, logPath)
            Result.failure(e)
        }
    }

    suspend fun toggleDashboardReaction(
        message: DashboardMessage,
        myUid: String,
        emoji: String
    ): Result<Unit> {
        val logPath = "dashboard_messages/${message.id}"
        return try {
            val uid = requireUserId()
            check(uid == myUid) { "Signed-in user changed." }
            val token = "$uid:$emoji"
            val hadExact = message.reactions.contains(token)
            val withoutMine = message.reactions.filterNot { it.startsWith("$uid:") }
            val updated = if (hadExact) {
                withoutMine
            } else {
                (withoutMine + token).take(20)
            }
            db.collection("dashboard_messages").document(message.id)
                .update("reactions", updated)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, logPath)
            Result.failure(e)
        }
    }

    suspend fun deleteDashboardMessage(messageId: String): Result<Unit> {
        val logPath = "dashboard_messages/$messageId"
        return try {
            requireUserId()
            db.collection("dashboard_messages").document(messageId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, logPath)
            Result.failure(e)
        }
    }

    suspend fun startChatByShareCode(rawCode: String, myProfile: UserProfile): Result<String> {
        var logPath = "directory"
        return try {
            val uid = requireUserId()
            check(uid == myProfile.userId) { "Signed-in user changed." }
            val code = rawCode.trim().uppercase().replace("-", "").replace(" ", "")
            require(code.matches(Regex("^[A-Z0-9]{4,16}$"))) {
                "Enter a valid 6-character friend code (letters and numbers)."
            }
            if (code == myProfile.shareCode) {
                return Result.failure(IllegalArgumentException("That is your own friend code! Share it with a friend so they can add you."))
            }

            val dirRef = db.collection("directory").document(code)
            logPath = dirRef.path
            val dirSnap = dirRef.get().await()
            val friend = dirSnap.toObject(DirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalArgumentException("No Honorables Charts user found with code $code."))

            if (friend.userId == uid) {
                return Result.failure(IllegalArgumentException("You cannot start a chat with yourself."))
            }

            val (userAId, userAName, userAColor, userBId, userBName, userBColor) = if (uid < friend.userId) {
                ChatParticipants(
                    uid, myProfile.displayName, myProfile.avatarColorIndex,
                    friend.userId, friend.displayName, friend.avatarColorIndex
                )
            } else {
                ChatParticipants(
                    friend.userId, friend.displayName, friend.avatarColorIndex,
                    uid, myProfile.displayName, myProfile.avatarColorIndex
                )
            }

            val chatId = "${userAId}_${userBId}"
            val chatRef = db.collection("chats").document(chatId)
            logPath = chatRef.path
            val existingChat = chatRef.get().await()
            if (!existingChat.exists()) {
                val chatPayload = mapOf(
                    "userAId" to userAId,
                    "userAName" to userAName.take(40).ifBlank { "Friend" },
                    "userAColor" to userAColor.coerceIn(0L, 5L),
                    "userBId" to userBId,
                    "userBName" to userBName.take(40).ifBlank { "Friend" },
                    "userBColor" to userBColor.coerceIn(0L, 5L),
                    "participantUids" to listOf(userAId, userBId),
                    "lastMessagePreview" to "",
                    "lastSenderId" to "",
                    "userAUnread" to 0L,
                    "userBUnread" to 0L,
                    "userATyping" to false,
                    "userBTyping" to false,
                    "userAReadAt" to FieldValue.serverTimestamp(),
                    "userBReadAt" to FieldValue.serverTimestamp(),
                    "userAActiveAt" to FieldValue.serverTimestamp(),
                    "userBActiveAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                chatRef.set(chatPayload).await()
            } else if (!existingChat.contains("userAUnread") || existingChat.get("userAReadAt") == null) {
                chatRef.update(
                    mapOf(
                        "userAUnread" to 0L,
                        "userBUnread" to 0L,
                        "userATyping" to false,
                        "userBTyping" to false,
                        "userAReadAt" to FieldValue.serverTimestamp(),
                        "userBReadAt" to FieldValue.serverTimestamp(),
                        "userAActiveAt" to FieldValue.serverTimestamp(),
                        "userBActiveAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, logPath)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        chat: ChatThread,
        myProfile: UserProfile,
        rawText: String,
        replyTo: ChatMessage? = null
    ): Result<Unit> {
        var logPath = "chats/${chat.id}/messages"
        return try {
            val uid = requireUserId()
            check(uid == myProfile.userId) { "Signed-in user changed." }
            val text = rawText.trim()
            require(text.isNotEmpty() && text.length <= 2000) {
                "Message must be between 1 and 2000 characters."
            }

            val chatRef = db.collection("chats").document(chat.id)
            val msgRef = chatRef.collection("messages").document()
            logPath = msgRef.path

            val validReply = replyTo?.takeIf { it.id.isNotBlank() && it.text.isNotBlank() }
            val msgPayload = mapOf(
                "senderId" to uid,
                "senderName" to myProfile.displayName.take(40).ifBlank { "Member" },
                "text" to text,
                "participantUids" to chat.participantUids,
                "reactions" to emptyList<String>(),
                "replyToId" to validReply?.id?.take(128),
                "replyToSender" to validReply?.senderName?.take(40)?.ifBlank { "Friend" },
                "replyToText" to validReply?.text?.take(200)?.ifBlank { "Message" },
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val isUserA = uid == chat.userAId
            val chatUpdates = buildMap<String, Any> {
                put("lastMessagePreview", text.take(200))
                put("lastSenderId", uid)
                if (chat.userAReadAt == null) put("userAReadAt", FieldValue.serverTimestamp())
                if (chat.userBReadAt == null) put("userBReadAt", FieldValue.serverTimestamp())
                if (chat.userAActiveAt == null) put("userAActiveAt", FieldValue.serverTimestamp())
                if (chat.userBActiveAt == null) put("userBActiveAt", FieldValue.serverTimestamp())
                if (isUserA) {
                    put("userAUnread", 0L)
                    put("userBUnread", FieldValue.increment(1L))
                    put("userATyping", false)
                    put("userAReadAt", FieldValue.serverTimestamp())
                    put("userAActiveAt", FieldValue.serverTimestamp())
                } else {
                    put("userBUnread", 0L)
                    put("userAUnread", FieldValue.increment(1L))
                    put("userBTyping", false)
                    put("userBReadAt", FieldValue.serverTimestamp())
                    put("userBActiveAt", FieldValue.serverTimestamp())
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }

            val batch = db.batch()
            batch.set(msgRef, msgPayload)
            batch.update(chatRef, chatUpdates)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, logPath)
            Result.failure(e)
        }
    }

    suspend fun sendVoiceMessage(
        chat: ChatThread,
        myProfile: UserProfile,
        audioBase64: String,
        durationSec: Int,
        waveform: List<Int>,
        replyTo: ChatMessage? = null
    ): Result<Unit> {
        var logPath = "chats/${chat.id}/messages"
        return try {
            val uid = requireUserId()
            check(uid == myProfile.userId) { "Signed-in user changed." }
            val cleanBase64 = audioBase64.trim()
            require(cleanBase64.length in 16..600_000) {
                "Voice recording is empty or exceeds the maximum duration."
            }
            val clampedDuration = durationSec.coerceIn(1, 180).toLong()
            val cleanWave = waveform.take(40).map { it.coerceIn(5, 100).toLong() }
            val previewText = "🎤 Voice message (${formatVoiceDuration(clampedDuration)})"

            val chatRef = db.collection("chats").document(chat.id)
            val msgRef = chatRef.collection("messages").document()
            logPath = msgRef.path

            val validReply = replyTo?.takeIf { it.id.isNotBlank() && it.text.isNotBlank() }
            val msgPayload = mapOf(
                "senderId" to uid,
                "senderName" to myProfile.displayName.take(40).ifBlank { "Member" },
                "text" to previewText,
                "participantUids" to chat.participantUids,
                "reactions" to emptyList<String>(),
                "messageType" to "VOICE",
                "audioBase64" to cleanBase64,
                "audioDurationSec" to clampedDuration,
                "audioWaveform" to cleanWave,
                "replyToId" to validReply?.id?.take(128),
                "replyToSender" to validReply?.senderName?.take(40)?.ifBlank { "Friend" },
                "replyToText" to validReply?.text?.take(200)?.ifBlank { "Message" },
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val isUserA = uid == chat.userAId
            val chatUpdates = buildMap<String, Any> {
                put("lastMessagePreview", previewText.take(200))
                put("lastSenderId", uid)
                if (chat.userAReadAt == null) put("userAReadAt", FieldValue.serverTimestamp())
                if (chat.userBReadAt == null) put("userBReadAt", FieldValue.serverTimestamp())
                if (chat.userAActiveAt == null) put("userAActiveAt", FieldValue.serverTimestamp())
                if (chat.userBActiveAt == null) put("userBActiveAt", FieldValue.serverTimestamp())
                if (isUserA) {
                    put("userAUnread", 0L)
                    put("userBUnread", FieldValue.increment(1L))
                    put("userATyping", false)
                    put("userAReadAt", FieldValue.serverTimestamp())
                    put("userAActiveAt", FieldValue.serverTimestamp())
                } else {
                    put("userBUnread", 0L)
                    put("userAUnread", FieldValue.increment(1L))
                    put("userBTyping", false)
                    put("userBReadAt", FieldValue.serverTimestamp())
                    put("userBActiveAt", FieldValue.serverTimestamp())
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }

            val batch = db.batch()
            batch.set(msgRef, msgPayload)
            batch.update(chatRef, chatUpdates)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, logPath)
            Result.failure(e)
        }
    }

    suspend fun markChatReadAndActive(chat: ChatThread, myUid: String): Result<Unit> {
        val logPath = "chats/${chat.id}"
        return try {
            val uid = requireUserId()
            check(uid == myUid) { "Signed-in user changed." }
            val isUserA = uid == chat.userAId
            val updates = buildMap<String, Any> {
                if (chat.userAReadAt == null) put("userAReadAt", FieldValue.serverTimestamp())
                if (chat.userBReadAt == null) put("userBReadAt", FieldValue.serverTimestamp())
                if (chat.userAActiveAt == null) put("userAActiveAt", FieldValue.serverTimestamp())
                if (chat.userBActiveAt == null) put("userBActiveAt", FieldValue.serverTimestamp())
                if (isUserA) {
                    put("userAUnread", 0L)
                    put("userAReadAt", FieldValue.serverTimestamp())
                    put("userAActiveAt", FieldValue.serverTimestamp())
                } else {
                    put("userBUnread", 0L)
                    put("userBReadAt", FieldValue.serverTimestamp())
                    put("userBActiveAt", FieldValue.serverTimestamp())
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("chats").document(chat.id).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, logPath)
            Result.failure(e)
        }
    }

    suspend fun setTyping(chat: ChatThread, myUid: String, typing: Boolean): Result<Unit> {
        val logPath = "chats/${chat.id}"
        return try {
            val uid = requireUserId()
            check(uid == myUid) { "Signed-in user changed." }
            if (chat.userAReadAt == null || chat.userBReadAt == null ||
                chat.userAActiveAt == null || chat.userBActiveAt == null
            ) {
                return Result.success(Unit)
            }
            val isUserA = uid == chat.userAId
            val updates = mapOf(
                (if (isUserA) "userATyping" else "userBTyping") to typing,
                (if (isUserA) "userAActiveAt" else "userBActiveAt") to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("chats").document(chat.id).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, logPath)
            Result.failure(e)
        }
    }

    suspend fun toggleReaction(
        chatId: String,
        message: ChatMessage,
        myUid: String,
        emoji: String
    ): Result<Unit> {
        val logPath = "chats/$chatId/messages/${message.id}"
        return try {
            val uid = requireUserId()
            check(uid == myUid) { "Signed-in user changed." }
            val token = "$uid:$emoji"
            val hadExact = message.reactions.contains(token)
            val withoutMine = message.reactions.filterNot { it.startsWith("$uid:") }
            val updated = if (hadExact) {
                withoutMine
            } else {
                (withoutMine + token).take(20)
            }
            db.collection("chats").document(chatId)
                .collection("messages").document(message.id)
                .update("reactions", updated)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, logPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(chatId: String, messageId: String): Result<Unit> {
        val logPath = "chats/$chatId/messages/$messageId"
        return try {
            requireUserId()
            db.collection("chats").document(chatId)
                .collection("messages").document(messageId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, logPath)
            Result.failure(e)
        }
    }

    suspend fun postStatus(
        myProfile: UserProfile,
        friendUids: List<String>,
        rawText: String,
        bgColorIndex: Int
    ): Result<Unit> {
        var logPath = "statuses"
        return try {
            val uid = requireUserId()
            check(uid == myProfile.userId) { "Signed-in user changed." }
            val cleanText = rawText.trim()
            require(cleanText.isNotEmpty() && cleanText.length <= 280) {
                "Status must be between 1 and 280 characters."
            }
            val viewers = (listOf(uid) + friendUids).distinct().take(50)
            val statusRef = db.collection("statuses").document()
            logPath = statusRef.path
            val payload = mapOf(
                "authorId" to uid,
                "authorName" to myProfile.displayName.take(40).ifBlank { "Member" },
                "authorColor" to myProfile.avatarColorIndex.coerceIn(0L, 5L),
                "text" to cleanText,
                "bgColorIndex" to bgColorIndex.coerceIn(0, 5).toLong(),
                "viewerUids" to viewers,
                "createdAt" to FieldValue.serverTimestamp()
            )
            statusRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, logPath)
            Result.failure(e)
        }
    }

    suspend fun deleteStatus(statusId: String): Result<Unit> {
        val logPath = "statuses/$statusId"
        return try {
            requireUserId()
            db.collection("statuses").document(statusId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, logPath)
            Result.failure(e)
        }
    }

    suspend fun deleteChat(chatId: String): Result<Unit> {
        val logPath = "chats/$chatId"
        return try {
            requireUserId()
            db.collection("chats").document(chatId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, logPath)
            Result.failure(e)
        }
    }

    private fun formatVoiceDuration(seconds: Long): String {
        val mins = seconds / 60
        val secs = seconds % 60
        return "$mins:${secs.toString().padStart(2, '0')}"
    }

    private fun generateShareCode(uid: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(uid.toByteArray())
        val alphabet = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
        return buildString(6) {
            for (i in 0 until 6) {
                val idx = (digest[i].toInt() and 0xFF) % alphabet.length
                append(alphabet[idx])
            }
        }
    }

    private data class ChatParticipants(
        val userAId: String,
        val userAName: String,
        val userAColor: Long,
        val userBId: String,
        val userBName: String,
        val userBColor: Long
    )
}
