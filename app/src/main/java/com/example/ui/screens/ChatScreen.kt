package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.rememberVoicePlayerController
import com.example.data.firebase.ChatMessage
import com.example.data.firebase.ChatThread
import com.example.ui.UiState
import com.example.ui.components.ChatComposerBar
import com.example.ui.components.ChatTopBar
import com.example.ui.components.ContactInfoDialog
import com.example.ui.components.DayDividerPill
import com.example.ui.components.MessageActionsSheet
import com.example.ui.components.MessageBubble
import com.example.ui.components.formatBubbleTime
import com.example.ui.components.formatDayLabel
import com.example.ui.theme.LocalAirChatColors
import com.google.firebase.Timestamp
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(
    currentUserId: String,
    chatState: UiState<ChatThread?>,
    messagesState: UiState<List<ChatMessage>>,
    replyTarget: ChatMessage?,
    isOnline: Boolean,
    notificationSoundEnabled: Boolean,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onToggleNotificationSound: () -> Unit,
    onSendMessage: (ChatThread, String) -> Unit,
    onSendVoiceMessage: (ChatThread, String, Int, List<Int>) -> Unit,
    onDraftChanged: (ChatThread, String) -> Unit,
    onClearTyping: (ChatThread) -> Unit,
    onMarkChatRead: (ChatThread) -> Unit,
    onSetReplyTarget: (ChatMessage?) -> Unit,
    onToggleReaction: (String, ChatMessage, String) -> Unit,
    onCopyMessage: (String) -> Unit,
    onDeleteMessage: (String, String) -> Unit,
    onDeleteChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extendedColors = LocalAirChatColors.current
    val scope = rememberCoroutineScope()
    val playerController = rememberVoicePlayerController()
    var draftText by remember { mutableStateOf("") }
    var menuExpanded by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var messageSearchQuery by remember { mutableStateOf("") }
    var showEmojiBar by remember { mutableStateOf(false) }
    var showContactInfo by remember { mutableStateOf(false) }
    var selectedMessage by remember { mutableStateOf<ChatMessage?>(null) }
    val listState = rememberLazyListState()

    val chat = (chatState as? UiState.Success)?.data
    val allMessages = (messagesState as? UiState.Success)?.data.orEmpty()
    val filteredMessages = remember(allMessages, showSearch, messageSearchQuery) {
        val q = messageSearchQuery.trim().lowercase()
        if (!showSearch || q.isBlank()) allMessages
        else allMessages.filter { it.text.lowercase().contains(q) }
    }

    val friendName = chat?.friendName(currentUserId) ?: "Friend"
    val friendColor = chat?.friendColor(currentUserId) ?: 0
    val isFriendTyping = chat?.isFriendTyping(currentUserId) == true
    val isFriendActive = isOnline && (chat?.isFriendRecentlyActive(currentUserId) == true)

    val subtitle = when {
        !isOnline -> stringResource(R.string.status_cloud_offline)
        isFriendTyping -> "typing…"
        isFriendActive -> "online"
        chat?.friendActiveAt(currentUserId) != null ->
            "last seen ${formatBubbleTime(chat.friendActiveAt(currentUserId)!!)}"
        else -> stringResource(R.string.status_cloud_online)
    }

    val showScrollToBottom by remember(filteredMessages.size) {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            filteredMessages.size > 3 && lastVisible < filteredMessages.lastIndex
        }
    }

    LaunchedEffect(chat?.id, allMessages.size, chat?.myUnreadCount(currentUserId)) {
        if (chat != null) {
            val latestIncoming = allMessages.lastOrNull { it.senderId != currentUserId }
            val myUnread = chat.myUnreadCount(currentUserId)
            val myReadAt = if (currentUserId == chat.userAId) chat.userAReadAt else chat.userBReadAt
            val latestIncomingTime = latestIncoming?.createdAt?.toDate()?.time ?: 0L
            val myReadTime = myReadAt?.toDate()?.time ?: 0L
            if (myUnread > 0 || myReadAt == null || latestIncomingTime > myReadTime) {
                onMarkChatRead(chat)
            }
        }
    }

    DisposableEffect(chat?.id) {
        onDispose {
            if (chat != null) {
                onClearTyping(chat)
            }
        }
    }

    LaunchedEffect(filteredMessages.size, showSearch) {
        if (!showSearch && filteredMessages.isNotEmpty()) {
            listState.animateScrollToItem(filteredMessages.lastIndex)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ChatTopBar(
                friendName = friendName,
                friendColor = friendColor,
                subtitle = subtitle,
                isFriendActive = isFriendActive,
                isSubtitleHighlighted = isFriendTyping || isFriendActive,
                showBackButton = showBackButton,
                showSearch = showSearch,
                messageSearchQuery = messageSearchQuery,
                menuExpanded = menuExpanded,
                notificationSoundEnabled = notificationSoundEnabled,
                onBack = onBack,
                onHeaderClick = { showContactInfo = true },
                onToggleNotificationSound = onToggleNotificationSound,
                onToggleSearch = {
                    showSearch = !showSearch
                    if (!showSearch) messageSearchQuery = ""
                },
                onSearchQueryChange = { messageSearchQuery = it },
                onMenuExpandedChange = { menuExpanded = it },
                onOpenContactInfo = { showContactInfo = true },
                onDeleteChat = onDeleteChat
            )
        },
        bottomBar = {
            ChatComposerBar(
                chat = chat,
                currentUserId = currentUserId,
                draftText = draftText,
                showEmptyStarters = allMessages.isEmpty(),
                showEmojiBar = showEmojiBar,
                replyTarget = replyTarget,
                onDraftChange = {
                    if (it.length <= 2000) {
                        draftText = it
                        if (chat != null) onDraftChanged(chat, it)
                    }
                },
                onToggleEmojiBar = { showEmojiBar = !showEmojiBar },
                onAppendEmoji = { emoji ->
                    if (draftText.length + emoji.length <= 2000) {
                        val updated = draftText + emoji
                        draftText = updated
                        if (chat != null) onDraftChanged(chat, updated)
                    }
                },
                onClearReply = { onSetReplyTarget(null) },
                onSendText = { text ->
                    if (chat != null) {
                        onSendMessage(chat, text)
                        if (text == draftText) draftText = ""
                    }
                },
                onSendVoice = { base64, durationSec, waveform ->
                    if (chat != null) {
                        onSendVoiceMessage(chat, base64, durationSec, waveform)
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val patternColor = extendedColors.wallpaperTint
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 76.dp.toPx()
                val radius = 12.dp.toPx()
                var y = step / 2f
                var row = 0
                while (y < size.height + step) {
                    var x = if (row % 2 == 0) step / 2f else step
                    while (x < size.width + step) {
                        drawCircle(
                            color = patternColor,
                            radius = radius,
                            center = Offset(x, y),
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                        x += step
                    }
                    y += step * 0.85f
                    row++
                }
            }

            when (messagesState) {
                UiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                text = messagesState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        item(key = "cloud_notice") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)
                                ) {
                                    Text(
                                        text = if (isOnline) {
                                            "Honorables Charts • Tap any message to reply or react"
                                        } else {
                                            "Offline mode • Messages send automatically once internet returns"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        itemsIndexed(
                            items = filteredMessages,
                            key = { _, msg -> msg.id }
                        ) { index, msg ->
                            val currentDay = formatDayLabel(msg.createdAt ?: Timestamp.now())
                            val prevMsg = filteredMessages.getOrNull(index - 1)
                            val prevDay = prevMsg?.let { formatDayLabel(it.createdAt ?: Timestamp.now()) }
                            if (currentDay != prevDay) {
                                DayDividerPill(label = currentDay)
                            } else if (prevMsg.senderId != msg.senderId) {
                                Box(modifier = Modifier.padding(top = 6.dp))
                            }

                            MessageBubble(
                                message = msg,
                                chat = chat,
                                currentUserId = currentUserId,
                                isFromMe = msg.senderId == currentUserId,
                                isOnline = isOnline,
                                playerController = playerController,
                                onToggleReaction = { emoji ->
                                    if (chat != null) onToggleReaction(chat.id, msg, emoji)
                                },
                                onOpenActions = { selectedMessage = msg }
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showScrollToBottom,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(14.dp)
            ) {
                SmallFloatingActionButton(
                    onClick = {
                        scope.launch {
                            if (filteredMessages.isNotEmpty()) {
                                listState.animateScrollToItem(filteredMessages.lastIndex)
                            }
                        }
                    },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("scroll_to_bottom_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Scroll to latest message",
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }

    val activeMsg = selectedMessage
    if (activeMsg != null && chat != null) {
        MessageActionsSheet(
            message = activeMsg,
            isFromMe = activeMsg.senderId == currentUserId,
            onDismiss = { selectedMessage = null },
            onReact = { emoji -> onToggleReaction(chat.id, activeMsg, emoji) },
            onReply = { onSetReplyTarget(activeMsg) },
            onCopy = { onCopyMessage(activeMsg.text) },
            onDelete = { onDeleteMessage(chat.id, activeMsg.id) }
        )
    }

    if (showContactInfo && chat != null) {
        ContactInfoDialog(
            friendName = friendName,
            friendColor = friendColor,
            statusLabel = subtitle,
            isOnline = isFriendActive,
            messageCount = allMessages.size,
            onSearchChat = { showSearch = true },
            onDeleteChat = onDeleteChat,
            onDismiss = { showContactInfo = false }
        )
    }
}
