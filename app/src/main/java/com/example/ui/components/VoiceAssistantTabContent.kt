package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ai.AssistantSpeechPlayer
import com.example.ai.AssistantTurn
import com.example.ai.AssistantUiState
import com.example.ai.VoiceAssistantViewModel
import com.example.ai.rememberAssistantSpeechPlayer
import com.example.audio.rememberVoiceRecorderController
import com.example.ui.theme.LocalAirChatColors
import kotlinx.coroutines.launch

private val MIRA_STARTER_PROMPTS = listOf(
    "Give me a friendly morning greeting for the Dashboard",
    "What should I pack for a rainy weekend trip?",
    "Suggest a fun 24-hour status update",
    "Help me write a polite quick check-in message"
)

@Composable
fun VoiceAssistantTabContent(
    currentUserId: String,
    onCopyText: (String) -> Unit,
    modifier: Modifier = Modifier,
    assistantViewModel: VoiceAssistantViewModel = viewModel(key = "${currentUserId}_assistant")
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val extendedColors = LocalAirChatColors.current

    val turns by assistantViewModel.turns.collectAsStateWithLifecycle()
    val uiState by assistantViewModel.uiState.collectAsStateWithLifecycle()
    val autoSpeak by assistantViewModel.autoSpeak.collectAsStateWithLifecycle()

    val recorderController = rememberVoiceRecorderController()
    val speechPlayer = rememberAssistantSpeechPlayer()
    val listState = rememberLazyListState()

    var draftText by remember { mutableStateOf("") }
    var showPermissionHint by remember { mutableStateOf(false) }

    val isBusy = uiState is AssistantUiState.Loading || uiState is AssistantUiState.Streaming

    LaunchedEffect(assistantViewModel, speechPlayer) {
        assistantViewModel.speakEvents.collect { turn ->
            speechPlayer.speak(turn.id, turn.text)
        }
    }

    LaunchedEffect(turns.size, uiState) {
        val totalItems = turns.size + if (uiState is AssistantUiState.Loading || uiState is AssistantUiState.Streaming || uiState is AssistantUiState.Error) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    val beginVoiceCapture = {
        speechPlayer.stop()
        showPermissionHint = false
        recorderController.startRecording { clip ->
            assistantViewModel.askWithVoiceAudio(clip.base64Audio, clip.durationSec)
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            beginVoiceCapture()
        } else {
            showPermissionHint = true
        }
    }

    val startOrRequestVoice = {
        if (!isBusy) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                beginVoiceCapture()
            } else {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        AssistantHeaderBar(
            autoSpeak = autoSpeak,
            isSpeaking = speechPlayer.isSpeaking,
            hasTurns = turns.isNotEmpty(),
            onToggleAutoSpeak = {
                val next = !autoSpeak
                assistantViewModel.setAutoSpeak(next)
                if (!next) speechPlayer.stop()
            },
            onStopSpeaking = { speechPlayer.stop() },
            onClear = {
                speechPlayer.stop()
                assistantViewModel.clearConversation()
            }
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (turns.isEmpty() && uiState is AssistantUiState.Idle) {
                AssistantEmptyHero(
                    onTapSpeak = startOrRequestVoice,
                    onPickStarter = { prompt ->
                        speechPlayer.stop()
                        assistantViewModel.askWithText(prompt)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(items = turns, key = { it.id }) { turn ->
                        AssistantTurnBubble(
                            turn = turn,
                            speechPlayer = speechPlayer,
                            onCopy = { onCopyText(turn.text) }
                        )
                    }

                    when (val state = uiState) {
                        is AssistantUiState.Loading -> {
                            item(key = "assistant_loading") {
                                AssistantTypingBubble(streamingText = null)
                            }
                        }
                        is AssistantUiState.Streaming -> {
                            item(key = "assistant_streaming") {
                                AssistantTypingBubble(streamingText = state.text)
                            }
                        }
                        is AssistantUiState.Error -> {
                            item(key = "assistant_error") {
                                val canRetryText = turns.lastOrNull()?.let { it.isUser && !it.isVoiceInput } == true
                                AssistantErrorCard(
                                    message = state.message,
                                    canRetry = canRetryText,
                                    onRetry = { assistantViewModel.retryLastText() }
                                )
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            border = BorderStroke(0.5.dp, extendedColors.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                val voiceError = when {
                    showPermissionHint -> stringResource(R.string.voice_permission_needed)
                    recorderController.recorderError != null -> recorderController.recorderError
                    else -> null
                }

                AnimatedVisibility(visible = voiceError != null) {
                    if (voiceError != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = voiceError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        showPermissionHint = false
                                        recorderController.clearError()
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Dismiss",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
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
                                if (clip != null) {
                                    assistantViewModel.askWithVoiceAudio(clip.base64Audio, clip.durationSec)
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
                            onValueChange = { if (it.length <= 1500) draftText = it },
                            enabled = !isBusy,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.assistant_input_hint),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            },
                            shape = RoundedCornerShape(24.dp),
                            maxLines = 4,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                                imeAction = ImeAction.Send
                            ),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (draftText.isNotBlank() && !isBusy) {
                                        speechPlayer.stop()
                                        assistantViewModel.askWithText(draftText)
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
                                .testTag("assistant_text_input")
                        )

                        if (draftText.isBlank()) {
                            FilledIconButton(
                                onClick = startOrRequestVoice,
                                enabled = !isBusy,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .size(50.dp)
                                    .testTag("assistant_voice_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = stringResource(R.string.cd_assistant_speak)
                                )
                            }
                        } else {
                            FilledIconButton(
                                onClick = {
                                    if (draftText.isNotBlank() && !isBusy) {
                                        speechPlayer.stop()
                                        assistantViewModel.askWithText(draftText)
                                        draftText = ""
                                    }
                                },
                                enabled = !isBusy,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .size(50.dp)
                                    .testTag("assistant_send_button")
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
}

@Composable
private fun AssistantHeaderBar(
    autoSpeak: Boolean,
    isSpeaking: Boolean,
    hasTurns: Boolean,
    onToggleAutoSpeak: () -> Unit,
    onStopSpeaking: () -> Unit,
    onClear: () -> Unit
) {
    val extendedColors = LocalAirChatColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, extendedColors.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.RecordVoiceOver,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.assistant_name),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.assistant_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isSpeaking) {
                IconButton(
                    onClick = onStopSpeaking,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("assistant_stop_speaking_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = stringResource(R.string.cd_assistant_stop_tts),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = if (autoSpeak) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(onClick = onToggleAutoSpeak)
                    .testTag("assistant_auto_speak_toggle")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (autoSpeak) Icons.AutoMirrored.Rounded.VolumeUp
                        else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = if (autoSpeak) "Voice reply on" else "Voice reply muted",
                        tint = if (autoSpeak) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (autoSpeak) "Voice On" else "Muted",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (autoSpeak) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (hasTurns) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("assistant_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = stringResource(R.string.cd_assistant_clear),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistantEmptyHero(
    onTapSpeak: () -> Unit,
    onPickStarter: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val extendedColors = LocalAirChatColors.current
    val pulseTransition = rememberInfiniteTransition(label = "mira_mic_pulse")
    val ringScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ring_scale"
    )

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extendedColors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .scale(ringScale)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                        )
                        FilledIconButton(
                            onClick = onTapSpeak,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .size(72.dp)
                                .testTag("assistant_hero_mic_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = stringResource(R.string.cd_assistant_speak),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    Text(
                        text = "Tap to Speak to Mira",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Record a quick voice question or type below. Mira replies naturally and reads answers aloud when Voice On is active.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Try asking",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MIRA_STARTER_PROMPTS.forEachIndexed { index, prompt ->
                        AssistChip(
                            onClick = { onPickStarter(prompt) },
                            label = {
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("assistant_starter_$index")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistantTurnBubble(
    turn: AssistantTurn,
    speechPlayer: AssistantSpeechPlayer,
    onCopy: () -> Unit
) {
    val extendedColors = LocalAirChatColors.current
    val isSpeakingThis = !turn.isUser && speechPlayer.speakingTurnId == turn.id && speechPlayer.isSpeaking
    val bubbleShape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = if (turn.isUser) 20.dp else 4.dp,
        bottomEnd = if (turn.isUser) 4.dp else 20.dp
    )
    val bubbleBg = if (turn.isUser) extendedColors.outgoingBubble else MaterialTheme.colorScheme.surface
    val textColor = if (turn.isUser) extendedColors.onOutgoingBubble else MaterialTheme.colorScheme.onSurface

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (turn.isUser) Alignment.End else Alignment.Start
    ) {
        Text(
            text = if (turn.isUser) "You" else "Mira",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = if (turn.isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
        )

        Surface(
            shape = bubbleShape,
            color = bubbleBg,
            border = if (turn.isUser) null else BorderStroke(1.dp, extendedColors.cardBorder),
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (turn.isVoiceInput) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = textColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = turn.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = textColor
                    )
                }

                if (!turn.isUser) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (isSpeakingThis) MaterialTheme.colorScheme.errorContainer
                            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable {
                                    if (isSpeakingThis) speechPlayer.stop()
                                    else speechPlayer.speak(turn.id, turn.text)
                                }
                                .testTag("assistant_speak_turn_${turn.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSpeakingThis) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isSpeakingThis) "Stop" else "Listen",
                                    tint = if (isSpeakingThis) MaterialTheme.colorScheme.onErrorContainer
                                    else MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isSpeakingThis) "Stop" else "Listen",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isSpeakingThis) MaterialTheme.colorScheme.onErrorContainer
                                    else MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable(onClick = onCopy)
                                .testTag("assistant_copy_turn_${turn.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy reply",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Copy",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistantTypingBubble(streamingText: String?) {
    val extendedColors = LocalAirChatColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start
    ) {
        Text(
            text = "Mira",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
        )
        Surface(
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 4.dp, bottomEnd = 20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extendedColors.cardBorder),
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            if (streamingText.isNullOrBlank()) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(
                        text = "Mira is thinking…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Text(
                    text = streamingText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun AssistantErrorCard(
    message: String,
    canRetry: Boolean,
    onRetry: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.weight(1f)
            )
            if (canRetry) {
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("assistant_retry_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Retry")
                }
            }
        }
    }
}
