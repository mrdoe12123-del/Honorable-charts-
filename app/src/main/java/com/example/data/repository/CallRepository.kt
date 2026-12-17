package com.example.data.repository

import com.example.data.firebase.CallParticipant
import com.example.data.firebase.CallSignal
import com.example.data.firebase.DashboardCall
import com.example.data.firebase.OperationType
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
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CallRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    companion object {
        const val GLOBAL_CALL_ID = "global_room"
        const val MAX_PARTICIPANTS = 50L
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before joining calls.")
    }

    fun observeGlobalCall(): Flow<DashboardCall?> = flow {
        val uid = requireUserId()
        val path = "dashboard_calls/$GLOBAL_CALL_ID"
        emitAll(
            db.collection("dashboard_calls").document(GLOBAL_CALL_ID)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(DashboardCall::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    fun observeParticipants(callId: String = GLOBAL_CALL_ID): Flow<List<CallParticipant>> = flow {
        val uid = requireUserId()
        val path = "dashboard_calls/$callId/participants"
        emitAll(
            db.collection("dashboard_calls").document(callId)
                .collection("participants")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CallParticipant::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.joinedAt ?: Timestamp(Long.MAX_VALUE / 2, 0) }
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

    fun observeIncomingSignals(
        callId: String = GLOBAL_CALL_ID,
        myUid: String
    ): Flow<List<CallSignal>> = flow {
        val uid = requireUserId()
        check(uid == myUid) { "Signed-in user changed." }
        val path = "dashboard_calls/$callId/signals"
        emitAll(
            db.collection("dashboard_calls").document(callId)
                .collection("signals")
                .whereEqualTo("toUid", myUid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CallSignal::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    suspend fun startOrJoinGlobalCall(
        myProfile: UserProfile,
        requestedType: String,
        videoEnabled: Boolean
    ): Result<DashboardCall> {
        var logPath = "dashboard_calls/$GLOBAL_CALL_ID"
        return try {
            val uid = requireUserId()
            check(uid == myProfile.userId) { "Signed-in user changed." }
            val cleanType = if (requestedType == "VOICE") "VOICE" else "VIDEO"
            val cleanName = myProfile.displayName.trim().take(40).ifBlank { "Member" }
            val cleanColor = myProfile.avatarColorIndex.coerceIn(0L, 5L)

            val callRef = db.collection("dashboard_calls").document(GLOBAL_CALL_ID)
            val resultType = db.runTransaction { tx ->
                val snap = tx.get(callRef)
                if (!snap.exists()) {
                    val payload = mapOf(
                        "callId" to GLOBAL_CALL_ID,
                        "callType" to cleanType,
                        "status" to "ACTIVE",
                        "hostId" to uid,
                        "hostName" to cleanName,
                        "maxParticipants" to MAX_PARTICIPANTS,
                        "activeParticipantIds" to listOf(uid),
                        "startedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    tx.set(callRef, payload)
                    cleanType
                } else if (snap.getString("status") != "ACTIVE") {
                    val updates = mapOf(
                        "callType" to cleanType,
                        "status" to "ACTIVE",
                        "hostId" to uid,
                        "hostName" to cleanName,
                        "maxParticipants" to MAX_PARTICIPANTS,
                        "activeParticipantIds" to listOf(uid),
                        "startedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    tx.update(callRef, updates)
                    cleanType
                } else {
                    val existingIds = (snap.get("activeParticipantIds") as? List<*>)
                        ?.filterIsInstance<String>()
                        .orEmpty()
                    val maxP = (snap.get("maxParticipants") as? Number)?.toLong() ?: MAX_PARTICIPANTS
                    if (uid !in existingIds && existingIds.size >= maxP) {
                        throw IllegalStateException("This Dashboard call is currently full ($maxP/$maxP people).")
                    }
                    val updatedIds = (existingIds + uid).distinct()
                    tx.update(
                        callRef,
                        mapOf(
                            "status" to "ACTIVE",
                            "activeParticipantIds" to updatedIds,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    snap.getString("callType") ?: cleanType
                }
            }.await()

            val partRef = callRef.collection("participants").document(uid)
            logPath = partRef.path
            val existingPart = partRef.get().await()
            if (existingPart.exists()) {
                partRef.update(
                    mapOf(
                        "displayName" to cleanName,
                        "avatarColorIndex" to cleanColor,
                        "videoEnabled" to videoEnabled,
                        "micMuted" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                partRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to cleanName,
                        "avatarColorIndex" to cleanColor,
                        "videoEnabled" to videoEnabled,
                        "micMuted" to false,
                        "joinedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val latest = callRef.get().await()
                .toObject(DashboardCall::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: DashboardCall(
                    id = GLOBAL_CALL_ID,
                    callId = GLOBAL_CALL_ID,
                    callType = resultType,
                    status = "ACTIVE",
                    hostId = uid,
                    hostName = cleanName,
                    maxParticipants = MAX_PARTICIPANTS,
                    activeParticipantIds = listOf(uid)
                )
            Result.success(latest)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, logPath)
            Result.failure(e)
        }
    }

    suspend fun updateMyMediaState(
        myProfile: UserProfile,
        videoEnabled: Boolean,
        micMuted: Boolean
    ): Result<Unit> {
        val logPath = "dashboard_calls/$GLOBAL_CALL_ID/participants/${myProfile.userId}"
        return try {
            val uid = requireUserId()
            check(uid == myProfile.userId) { "Signed-in user changed." }
            val cleanName = myProfile.displayName.trim().take(40).ifBlank { "Member" }
            val cleanColor = myProfile.avatarColorIndex.coerceIn(0L, 5L)
            db.collection("dashboard_calls").document(GLOBAL_CALL_ID)
                .collection("participants").document(uid)
                .update(
                    mapOf(
                        "displayName" to cleanName,
                        "avatarColorIndex" to cleanColor,
                        "videoEnabled" to videoEnabled,
                        "micMuted" to micMuted,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, logPath)
            Result.failure(e)
        }
    }

    suspend fun leaveGlobalCall(endForAll: Boolean = false): Result<Unit> {
        val logPath = "dashboard_calls/$GLOBAL_CALL_ID"
        return try {
            val uid = requireUserId()
            val callRef = db.collection("dashboard_calls").document(GLOBAL_CALL_ID)
            runCatching {
                callRef.collection("participants").document(uid).delete().await()
            }
            db.runTransaction { tx ->
                val snap = tx.get(callRef)
                if (!snap.exists() || snap.getString("status") != "ACTIVE") return@runTransaction
                val existingIds = (snap.get("activeParticipantIds") as? List<*>)
                    ?.filterIsInstance<String>()
                    .orEmpty()
                val remaining = existingIds.filterNot { it == uid }
                val hostId = snap.getString("hostId").orEmpty()
                val shouldEnd = (endForAll && uid == hostId) || remaining.isEmpty()
                tx.update(
                    callRef,
                    mapOf(
                        "status" to (if (shouldEnd) "ENDED" else "ACTIVE"),
                        "activeParticipantIds" to (if (shouldEnd) emptyList<String>() else remaining),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, logPath)
            Result.failure(e)
        }
    }

    suspend fun sendSignal(
        toUid: String,
        signalType: String,
        payload: String,
        sessionTs: Long
    ): Result<Unit> {
        var logPath = "dashboard_calls/$GLOBAL_CALL_ID/signals"
        return try {
            val uid = requireUserId()
            if (toUid == uid || payload.isBlank()) return Result.success(Unit)
            val signalRef = db.collection("dashboard_calls").document(GLOBAL_CALL_ID)
                .collection("signals").document()
            logPath = signalRef.path
            signalRef.set(
                mapOf(
                    "fromUid" to uid,
                    "toUid" to toUid,
                    "signalType" to signalType,
                    "payload" to payload.take(32_000),
                    "callSessionTs" to sessionTs.coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, logPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSignal(signalId: String): Result<Unit> {
        val logPath = "dashboard_calls/$GLOBAL_CALL_ID/signals/$signalId"
        return try {
            requireUserId()
            if (signalId.isBlank()) return Result.success(Unit)
            db.collection("dashboard_calls").document(GLOBAL_CALL_ID)
                .collection("signals").document(signalId)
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
}
