package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.VoicePlayerController
import com.example.data.firebase.ChatMessage
import com.example.data.firebase.ChatThread
import com.example.ui.theme.LocalAirChatColors
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

val QUICK_REACTIONS = listOf("❤️", "😂", "👍", "😮", "😢", "🙏")
val COMPOSER_EMOJIS = listOf("😊", "😂", "❤️", "👍", "🙏", "🔥", "🎉", "😍", "😢", "😮", "👏", "💯")

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun MessageBubble(
    message: ChatMessage,
    chat: ChatThread?,
    currentUserId: String,
    isFromMe: Boolean,
    isOnline: Boolean,
    playerController: VoicePlayerController,
    onToggleReaction: (String) -> Unit,
    onOpenActions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extendedColors = LocalAirChatColors.current

    val bubbleShape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = if (isFromMe) 20.dp else 4.dp,
        bottomEnd = if (isFromMe) 4.dp else 20.dp
    )

    val bubbleBg = if (isFromMe) extendedColors.outgoingBubble else extendedColors.incomingBubble
    val textColor = if (isFromMe) extendedColors.onOutgoingBubble else extendedColors.onIncomingBubble
    val isReadByFriend = isFromMe && (chat?.isMessageReadByFriend(currentUserId, message.createdAt) == true)

    val parsed = message.parsedReactions()
    val groupedReactions = parsed.groupBy({ it.second }, { it.first })

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = if (isFromMe) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = bubbleShape,
            color = bubbleBg,
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(bubbleShape)
                .combinedClickable(
                    onClick = onOpenActions,
                    onLongClick = onOpenActions
                )
                .testTag("message_bubble")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (!message.replyToText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isFromMe) {
                            textColor.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(28.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isFromMe) extendedColors.outgoingTickRead
                                        else extendedColors.replyAccent
                                    )
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = message.replyToSender?.ifBlank { "Friend" } ?: "Friend",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (isFromMe) extendedColors.outgoingTickRead else extendedColors.replyAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = message.replyToText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = textColor.copy(alpha = 0.84f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (message.isVoiceMessage()) {
                    VoiceMessagePlayerContent(
                        messageId = message.id,
                        audioBase64 = message.audioBase64.orEmpty(),
                        durationSec = message.audioDurationSec.toInt().coerceAtLeast(1),
                        waveform = message.audioWaveform,
                        isFromMe = isFromMe,
                        contentColor = textColor,
                        playerController = playerController,
                        modifier = Modifier.widthIn(min = 210.dp)
                    )
                } else {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = textColor
                    )
                }

                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val ts = message.createdAt ?: Timestamp.now()
                    Text(
                        text = formatBubbleTime(ts),
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.72f)
                    )

                    if (isFromMe) {
                        val isQueued = !isOnline && message.createdAt == null
                        Icon(
                            imageVector = if (isQueued) Icons.Rounded.Schedule else Icons.Rounded.DoneAll,
                            contentDescription = when {
                                isQueued -> "Queued"
                                isReadByFriend -> "Read"
                                else -> "Delivered"
                            },
                            tint = when {
                                isQueued -> textColor.copy(alpha = 0.72f)
                                isReadByFriend -> extendedColors.outgoingTickRead
                                else -> textColor.copy(alpha = 0.75f)
                            },
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        if (groupedReactions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(3.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                groupedReactions.forEach { (emoji, users) ->
                    val mine = users.contains(currentUserId)
                    Surface(
                        shape = CircleShape,
                        color = if (mine) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (mine) MaterialTheme.colorScheme.primary else extendedColors.cardBorder
                        ),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onToggleReaction(emoji) }
                            .testTag("reaction_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(text = emoji, fontSize = 13.sp)
                            if (users.size > 1) {
                                Text(
                                    text = users.size.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageActionsSheet(
    message: ChatMessage,
    isFromMe: Boolean,
    onDismiss: () -> Unit,
    onReact: (String) -> Unit,
    onReply: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                QUICK_REACTIONS.forEach { emoji ->
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable {
                                onReact(emoji)
                                onDismiss()
                            }
                            .testTag("quick_react_$emoji")
                    ) {
                        Box(
                            modifier = Modifier.size(44.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = emoji, fontSize = 22.sp)
                        }
                    }
                }
            }

            ListItem(
                headlineContent = { Text("Reply") },
                leadingContent = {
                    Icon(imageVector = Icons.AutoMirrored.Rounded.Reply, contentDescription = null)
                },
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        onReply()
                        onDismiss()
                    }
                    .testTag("action_reply_message")
            )

            if (!message.isVoiceMessage()) {
                ListItem(
                    headlineContent = { Text("Copy text") },
                    leadingContent = {
                        Icon(imageVector = Icons.Rounded.ContentCopy, contentDescription = null)
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onCopy()
                            onDismiss()
                        }
                        .testTag("action_copy_message")
                )
            }

            if (isFromMe) {
                ListItem(
                    headlineContent = {
                        Text(
                            text = "Delete message",
                            color = MaterialTheme.colorScheme.error
                        )
                    },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onDelete()
                            onDismiss()
                        }
                        .testTag("action_delete_message")
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

fun formatBubbleTime(timestamp: Timestamp): String {
    return SimpleDateFormat("h:mm a", Locale.getDefault()).format(timestamp.toDate())
}

fun formatDayLabel(timestamp: Timestamp): String {
    val msgCal = java.util.Calendar.getInstance().apply { time = timestamp.toDate() }
    val today = java.util.Calendar.getInstance()
    val yesterday = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_YEAR, -1) }
    return when {
        msgCal.get(java.util.Calendar.YEAR) == today.get(java.util.Calendar.YEAR) &&
            msgCal.get(java.util.Calendar.DAY_OF_YEAR) == today.get(java.util.Calendar.DAY_OF_YEAR) -> "Today"
        msgCal.get(java.util.Calendar.YEAR) == yesterday.get(java.util.Calendar.YEAR) &&
            msgCal.get(java.util.Calendar.DAY_OF_YEAR) == yesterday.get(java.util.Calendar.DAY_OF_YEAR) -> "Yesterday"
        else -> SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(timestamp.toDate())
    }
}

@Composable
fun DayDividerPill(label: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            border = BorderStroke(0.5.dp, LocalAirChatColors.current.cardBorder)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun ContactInfoDialog(
    friendName: String,
    friendColor: Int,
    statusLabel: String,
    isOnline: Boolean,
    messageCount: Int,
    onSearchChat: () -> Unit,
    onDeleteChat: () -> Unit,
    onDismiss: () -> Unit
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = null,
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PeerAvatar(
                    name = friendName,
                    colorIndex = friendColor,
                    isOnline = isOnline,
                    size = 72.dp
                )
                Text(
                    text = friendName,
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isOnline) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "$messageCount messages synced via Honorables Charts cloud",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(
                onClick = {
                    onDismiss()
                    onSearchChat()
                }
            ) {
                Text("Search Chat")
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(
                onClick = {
                    onDismiss()
                    onDeleteChat()
                }
            ) {
                Text("Delete Chat", color = MaterialTheme.colorScheme.error)
            }
        }
    )
}
