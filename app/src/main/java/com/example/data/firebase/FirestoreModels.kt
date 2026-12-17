package com.example.data.firebase

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val about: String = "Hey there! I am using Honorables Charts.",
    val shareCode: String = "",
    val avatarColorIndex: Long = 0L,
    val chatNameChosen: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DirectoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val about: String = "Hey there! I am using Honorables Charts.",
    val shareCode: String = "",
    val avatarColorIndex: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DashboardMessage(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderColor: Long = 0L,
    val text: String = "",
    val reactions: List<String> = emptyList(),
    val replyToId: String? = null,
    val replyToSender: String? = null,
    val replyToText: String? = null,
    val messageType: String = "TEXT",
    val audioBase64: String? = null,
    val audioDurationSec: Long = 0L,
    val audioWaveform: List<Long> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun isVoiceMessage(): Boolean = messageType == "VOICE" && !audioBase64.isNullOrBlank()

    fun parsedReactions(): List<Pair<String, String>> =
        reactions.mapNotNull { entry ->
            val sep = entry.indexOf(':')
            if (sep in 1 until entry.lastIndex) {
                entry.substring(0, sep) to entry.substring(sep + 1)
            } else {
                null
            }
        }
}

@Keep
@IgnoreExtraProperties
data class ChatThread(
    @DocumentId val id: String = "",
    val userAId: String = "",
    val userAName: String = "",
    val userAColor: Long = 0L,
    val userBId: String = "",
    val userBName: String = "",
    val userBColor: Long = 0L,
    val participantUids: List<String> = emptyList(),
    val lastMessagePreview: String = "",
    val lastSenderId: String = "",
    val userAUnread: Long = 0L,
    val userBUnread: Long = 0L,
    val userATyping: Boolean = false,
    val userBTyping: Boolean = false,
    @ServerTimestamp val userAReadAt: Timestamp? = null,
    @ServerTimestamp val userBReadAt: Timestamp? = null,
    @ServerTimestamp val userAActiveAt: Timestamp? = null,
    @ServerTimestamp val userBActiveAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun friendId(myUid: String): String = if (myUid == userAId) userBId else userAId

    fun friendName(myUid: String): String =
        (if (myUid == userAId) userBName else userAName).ifBlank { "Friend" }

    fun friendColor(myUid: String): Int =
        (if (myUid == userAId) userBColor else userAColor).toInt().coerceIn(0, 5)

    fun myUnreadCount(myUid: String): Int =
        (if (myUid == userAId) userAUnread else userBUnread).toInt().coerceAtLeast(0)

    fun isFriendTyping(myUid: String): Boolean =
        if (myUid == userAId) userBTyping else userATyping

    fun friendReadAt(myUid: String): Timestamp? =
        if (myUid == userAId) userBReadAt else userAReadAt

    fun friendActiveAt(myUid: String): Timestamp? =
        if (myUid == userAId) userBActiveAt else userAActiveAt

    fun isFriendRecentlyActive(myUid: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val activeAt = friendActiveAt(myUid) ?: return false
        return (nowMillis - activeAt.toDate().time) in -60_000L..120_000L
    }

    fun isMessageReadByFriend(myUid: String, messageCreatedAt: Timestamp?): Boolean {
        val msgTime = messageCreatedAt ?: return false
        val readTime = friendReadAt(myUid) ?: return false
        return readTime.toDate().time >= msgTime.toDate().time
    }
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val participantUids: List<String> = emptyList(),
    val reactions: List<String> = emptyList(),
    val replyToId: String? = null,
    val replyToSender: String? = null,
    val replyToText: String? = null,
    val messageType: String = "TEXT",
    val audioBase64: String? = null,
    val audioDurationSec: Long = 0L,
    val audioWaveform: List<Long> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun isVoiceMessage(): Boolean = messageType == "VOICE" && !audioBase64.isNullOrBlank()

    fun parsedReactions(): List<Pair<String, String>> =
        reactions.mapNotNull { entry ->
            val sep = entry.indexOf(':')
            if (sep in 1 until entry.lastIndex) {
                entry.substring(0, sep) to entry.substring(sep + 1)
            } else {
                null
            }
        }
}

@Keep
@IgnoreExtraProperties
data class StatusUpdate(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorColor: Long = 0L,
    val text: String = "",
    val bgColorIndex: Long = 0L,
    val viewerUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DashboardCall(
    @DocumentId val id: String = "",
    val callId: String = "",
    val callType: String = "VIDEO",
    val status: String = "ENDED",
    val hostId: String = "",
    val hostName: String = "",
    val maxParticipants: Long = 50L,
    val activeParticipantIds: List<String> = emptyList(),
    @ServerTimestamp val startedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isOngoing(): Boolean = status == "ACTIVE"
    fun isVideoCall(): Boolean = callType == "VIDEO"
}

@Keep
@IgnoreExtraProperties
data class CallParticipant(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val avatarColorIndex: Long = 0L,
    val videoEnabled: Boolean = false,
    val micMuted: Boolean = false,
    @ServerTimestamp val joinedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallSignal(
    @DocumentId val id: String = "",
    val fromUid: String = "",
    val toUid: String = "",
    val signalType: String = "",
    val payload: String = "",
    val callSessionTs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)
