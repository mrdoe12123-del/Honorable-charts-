package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.VoicePlayerController
import com.example.audio.rememberVoicePlayerController
import com.example.audio.rememberVoiceRecorderController
import com.example.data.firebase.DashboardCall
import com.example.data.firebase.DashboardMessage
import com.example.data.firebase.UserProfile
import com.example.ui.UiState
import com.example.ui.theme.AvatarColors
import com.example.ui.theme.LocalAirChatColors
import com.google.firebase.Timestamp
import kotlinx.coroutines.launch

@Composable
fun DashboardTabContent(
    currentUserId: String,
    profile: UserProfile?,
    messagesState: UiState<List<DashboardMessage>>,
    replyTarget: DashboardMessage?,
    activeCall: DashboardCall?,
    isCallBusy: Boolean,
    isOnline: Boolean,
    onStartOrJoinCall: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onSendVoiceMessage: (audioBase64: String, durationSec: Int, waveform: List<Int>) -> Unit,
    onSetReplyTarget: (DashboardMessage?) -> Unit,
    onToggleReaction: (DashboardMessage, String) -> Unit,
    onCopyMessage: (String) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onOpenProfileEditor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extendedColors = LocalAirChatColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val recorderController = rememberVoiceRecorderController()
    val playerController = rememberVoicePlayerController()
    var draftText by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showEmojiBar by remember { mutableStateOf(false) }
    var showPermissionHint by remember { mutableStateOf(false) }
    var selectedMessage by remember { mutableStateOf<DashboardMessage?>(null) }
    val listState = rememberLazyListState()

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showPermissionHint = false
            recorderController.startRecording { clip ->
                if (profile != null) {
                    onSendVoiceMessage(clip.base64Audio, clip.durationSec, clip.waveform)
                }
            }
        } else {
            showPermissionHint = true
        }
    }

    val startOrRequestVoice = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            showPermissionHint = false
            recorderController.startRecording { clip ->
                if (profile != null) {
                    onSendVoiceMessage(clip.base64Audio, clip.durationSec, clip.waveform)
                }
            }
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val allMessages = (messagesState as? UiState.Success)?.data.orEmpty()
    val filteredMessages = remember(allMessages, showSearch, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (!showSearch || q.isBlank()) allMessages
        else allMessages.filter {
            it.text.lowercase().contains(q) || it.senderName.lowercase().contains(q)
        }
    }

    val showScrollToBottom by remember(filteredMessages.size) {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            filteredMessages.size > 3 && lastVisible < filteredMessages.lastIndex
        }
    }

    LaunchedEffect(filteredMessages.size, showSearch) {
        if (!showSearch && filteredMessages.isNotEmpty()) {
            listState.animateScrollToItem(filteredMessages.lastIndex)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Shared Dashboard identity bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.5.dp, extendedColors.cardBorder)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Global Dashboard",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1
                        )
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onOpenProfileEditor)
                                .testTag("dashboard_change_name_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Chatting as: ${profile?.displayName ?: "Member"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Change chatting name",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }

                    val callLive = activeCall?.isOngoing() == true
                    val callTint = if (callLive) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant

                    IconButton(
                        onClick = { onStartOrJoinCall("VOICE") },
                        enabled = !isCallBusy && profile != null,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("dashboard_voice_call_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = stringResource(R.string.cd_voice_call),
                            tint = callTint
                        )
                    }

                    IconButton(
                        onClick = { onStartOrJoinCall("VIDEO") },
                        enabled = !isCallBusy && profile != null,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("dashboard_video_call_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Videocam,
                            contentDescription = stringResource(R.string.cd_video_call),
                            tint = callTint
                        )
                    }

                    IconButton(
                        onClick = {
                            showSearch = !showSearch
                            if (!showSearch) searchQuery = ""
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("dashboard_search_toggle")
                    ) {
                        Icon(
                            imageVector = if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.label_search_messages)
                        )
                    }
                }

                AnimatedVisibility(visible = showSearch) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search messages or chatting names…") },
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(imageVector = Icons.Rounded.Close, contentDescription = "Clear")
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 8.dp)
                            .testTag("dashboard_search_input")
                    )
                }
            }
        }

        // Message stream + geometric wallpaper
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item(key = "dashboard_welcome_notice") {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                                ) {
                                    Text(
                                        text = if (isOnline) {
                                            "Everyone logged in is connected here • Names appear above every text"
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

                        if (filteredMessages.isEmpty()) {
                            item(key = "dashboard_empty") {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, extendedColors.cardBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 12.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(22.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = if (showSearch && searchQuery.isNotBlank()) {
                                                "No Dashboard messages matching \"$searchQuery\""
                                            } else {
                                                stringResource(R.string.empty_dashboard_title)
                                            },
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        if (!showSearch || searchQuery.isBlank()) {
                                            Text(
                                                text = stringResource(R.string.empty_dashboard_subtitle),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = filteredMessages,
                                key = { _, msg -> msg.id }
                            ) { index, msg ->
                                val currentDay = formatDayLabel(msg.createdAt ?: Timestamp.now())
                                val prevDay = filteredMessages.getOrNull(index - 1)?.let {
                                    formatDayLabel(it.createdAt ?: Timestamp.now())
                                }
                                if (currentDay != prevDay) {
                                    DayDividerPill(label = currentDay)
                                }

                                DashboardMessageBubble(
                                    message = msg,
                                    currentUserId = currentUserId,
                                    isFromMe = msg.senderId == currentUserId,
                                    isOnline = isOnline,
                                    playerController = playerController,
                                    onToggleReaction = { emoji -> onToggleReaction(msg, emoji) },
                                    onOpenActions = { selectedMessage = msg }
                                )
                            }
                        }
                    }
                }
            }

            androidx.compose.animation.AnimatedVisibility(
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
                    modifier = Modifier.testTag("dashboard_scroll_bottom")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Scroll to latest message",
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // Composer bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            border = BorderStroke(0.5.dp, extendedColors.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                AnimatedVisibility(visible = replyTarget != null) {
                    if (replyTarget != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .height(30.dp)
                                        .clip(CircleShape)
                                        .background(extendedColors.replyAccent)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Replying to ${replyTarget.senderName}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = extendedColors.replyAccent,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = replyTarget.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onSetReplyTarget(null) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.cd_clear_reply),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = showEmojiBar) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(COMPOSER_EMOJIS) { emoji ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        if (draftText.length + emoji.length <= 2000) {
                                            draftText += emoji
                                        }
                                    }
                            ) {
                                Text(
                                    text = emoji,
                                    fontSize = 20.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                if (allMessages.isEmpty() && profile != null) {
                    val starters = listOf("Hello everyone! 👋", "Glad to be here!")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(starters) { starter ->
                            AssistChip(
                                onClick = { onSendMessage(starter) },
                                label = { Text(starter, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }
                }

                val voiceStatusError = when {
                    showPermissionHint -> stringResource(R.string.voice_permission_needed)
                    recorderController.recorderError != null -> recorderController.recorderError
                    playerController.playerError != null -> playerController.playerError
                    else -> null
                }
                if (voiceStatusError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = voiceStatusError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    showPermissionHint = false
                                    recorderController.clearError()
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                if (recorderController.isRecording) {
                    VoiceRecordingBar(
                        elapsedMillis = recorderController.elapsedMillis,
                        liveSamples = recorderController.liveSamples,
                        onCancel = { recorderController.cancelRecording() },
                        onSend = {
                            scope.launch {
                                val clip = recorderController.stopAndFinalize()
                                if (clip != null && profile != null) {
                                    onSendVoiceMessage(clip.base64Audio, clip.durationSec, clip.waveform)
                                }
                            }
                        }
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = draftText,
                            onValueChange = { if (it.length <= 2000) draftText = it },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.label_dashboard_hint),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            },
                            leadingIcon = {
                                IconButton(
                                    onClick = { showEmojiBar = !showEmojiBar },
                                    modifier = Modifier.testTag("dashboard_emoji_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Mood,
                                        contentDescription = stringResource(R.string.cd_emoji_picker),
                                        tint = if (showEmojiBar) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            shape = RoundedCornerShape(24.dp),
                            maxLines = 4,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                                imeAction = ImeAction.Send
                            ),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (draftText.isNotBlank() && profile != null) {
                                        onSendMessage(draftText)
                                        draftText = ""
                                    }
                                }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = extendedColors.cardBorder,
                                focusedContainerColor = MaterialTheme.colorScheme.background,
                                unfocusedContainerColor = MaterialTheme.colorScheme.background
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_message_input")
                        )

                        if (draftText.isBlank()) {
                            FilledIconButton(
                                onClick = startOrRequestVoice,
                                enabled = profile != null,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .size(50.dp)
                                    .testTag("dashboard_voice_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = stringResource(R.string.cd_record_voice)
                                )
                            }
                        } else {
                            FilledIconButton(
                                onClick = {
                                    if (draftText.isNotBlank() && profile != null) {
                                        onSendMessage(draftText)
                                        draftText = ""
                                    }
                                },
                                enabled = profile != null,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .size(50.dp)
                                    .testTag("dashboard_send_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = stringResource(R.string.cd_send_message)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val activeMsg = selectedMessage
    if (activeMsg != null) {
        DashboardActionsSheet(
            isFromMe = activeMsg.senderId == currentUserId,
            isVoice = activeMsg.isVoiceMessage(),
            onDismiss = { selectedMessage = null },
            onReact = { emoji -> onToggleReaction(activeMsg, emoji) },
            onReply = { onSetReplyTarget(activeMsg) },
            onCopy = { onCopyMessage(activeMsg.text) },
            onDelete = { onDeleteMessage(activeMsg.id) }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun DashboardMessageBubble(
    message: DashboardMessage,
    currentUserId: String,
    isFromMe: Boolean,
    isOnline: Boolean,
    playerController: VoicePlayerController,
    onToggleReaction: (String) -> Unit,
    onOpenActions: () -> Unit
) {
    val extendedColors = LocalAirChatColors.current
    val senderColor = AvatarColors[message.senderColor.toInt().coerceIn(0, AvatarColors.lastIndex)]
    val bubbleShape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = if (isFromMe) 20.dp else 4.dp,
        bottomEnd = if (isFromMe) 4.dp else 20.dp
    )
    val bubbleBg = if (isFromMe) extendedColors.outgoingBubble else extendedColors.incomingBubble
    val textColor = if (isFromMe) extendedColors.onOutgoingBubble else extendedColors.onIncomingBubble
    val groupedReactions = message.parsedReactions().groupBy({ it.second }, { it.first })

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isFromMe) Alignment.End else Alignment.Start
    ) {
        // Sender's chatting name clearly shown ABOVE their text
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
        ) {
            if (!isFromMe) {
                PeerAvatar(
                    name = message.senderName,
                    colorIndex = message.senderColor.toInt(),
                    isOnline = false,
                    size = 20.dp
                )
            }
            Text(
                text = message.senderName.ifBlank { "Member" },
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (isFromMe) MaterialTheme.colorScheme.primary else senderColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("dashboard_sender_name")
            )
        }

        Surface(
            shape = bubbleShape,
            color = bubbleBg,
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(bubbleShape)
                .combinedClickable(
                    onClick = onOpenActions,
                    onLongClick = onOpenActions
                )
                .testTag("dashboard_message_bubble")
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
                                    .height(26.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isFromMe) extendedColors.outgoingTickRead
                                        else extendedColors.replyAccent
                                    )
                            )
                            Column {
                                Text(
                                    text = message.replyToSender?.ifBlank { "Member" } ?: "Member",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (isFromMe) extendedColors.outgoingTickRead else extendedColors.replyAccent,
                                    maxLines = 1
                                )
                                Text(
                                    text = message.replyToText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = textColor.copy(alpha = 0.85f),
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
                    Text(
                        text = formatBubbleTime(message.createdAt ?: Timestamp.now()),
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.72f)
                    )
                    if (isFromMe) {
                        val isQueued = !isOnline && message.createdAt == null
                        Icon(
                            imageVector = if (isQueued) Icons.Rounded.Schedule else Icons.Rounded.DoneAll,
                            contentDescription = if (isQueued) "Queued" else "Sent",
                            tint = if (isQueued) textColor.copy(alpha = 0.72f)
                            else extendedColors.outgoingTickRead,
                            modifier = Modifier.size(14.dp)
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
private fun DashboardActionsSheet(
    isFromMe: Boolean,
    isVoice: Boolean,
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
            )

            if (!isVoice) {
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
                )
            }

            if (isFromMe) {
                ListItem(
                    headlineContent = {
                        Text(text = "Delete message", color = MaterialTheme.colorScheme.error)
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
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
