package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.VoicePlayerController
import com.example.audio.formatDurationSec

@Composable
fun VoiceRecordingBar(
    elapsedMillis: Int,
    liveSamples: List<Int>,
    onCancel: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "voice_rec_pulse")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_alpha"
    )

    val displaySamples = if (liveSamples.isEmpty()) {
        List(18) { 18 }
    } else {
        val tail = liveSamples.takeLast(18)
        if (tail.size < 18) List(18 - tail.size) { 16 } + tail else tail
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        IconButton(
            onClick = onCancel,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("cancel_voice_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Delete,
                contentDescription = stringResource(R.string.cd_cancel_voice),
                tint = MaterialTheme.colorScheme.error
            )
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
            modifier = Modifier.weight(1f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .alpha(dotAlpha)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error)
                )

                Text(
                    text = formatDurationSec(elapsedMillis / 1000),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally)
                ) {
                    displaySamples.forEach { sample ->
                        val heightDp = (sample.coerceIn(12, 100) / 100f * 24f).dp
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(heightDp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.85f))
                        )
                    }
                }

                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = stringResource(R.string.voice_recording_label),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        FilledIconButton(
            onClick = onSend,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .size(50.dp)
                .testTag("send_voice_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Send,
                contentDescription = stringResource(R.string.cd_send_voice)
            )
        }
    }
}

@Composable
fun VoiceMessagePlayerContent(
    messageId: String,
    audioBase64: String,
    durationSec: Int,
    waveform: List<Long>,
    isFromMe: Boolean,
    contentColor: Color,
    playerController: VoicePlayerController,
    modifier: Modifier = Modifier
) {
    val isThisMessage = playerController.activeMessageId == messageId
    val isPlayingThis = isThisMessage && playerController.isPlaying
    val progress = if (isThisMessage) playerController.progress else 0f
    val shownSec = if (isThisMessage && (isPlayingThis || playerController.currentPositionSec > 0)) {
        playerController.currentPositionSec
    } else {
        durationSec
    }

    val bars = if (waveform.isNotEmpty()) {
        waveform.map { it.toInt().coerceIn(12, 100) }
    } else {
        List(24) { idx ->
            when (idx % 6) {
                0 -> 28
                1 -> 62
                2 -> 86
                3 -> 48
                4 -> 72
                else -> 36
            }
        }
    }

    val accentColor = if (isFromMe) contentColor else MaterialTheme.colorScheme.primary
    val inactiveBarColor = contentColor.copy(alpha = 0.28f)
    val playBtnBg = if (isFromMe) contentColor.copy(alpha = 0.20f) else MaterialTheme.colorScheme.primary
    val playBtnIcon = if (isFromMe) contentColor else MaterialTheme.colorScheme.onPrimary

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = playBtnBg,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .clickable { playerController.togglePlayPause(messageId, audioBase64) }
                .testTag("voice_play_button_$messageId")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isPlayingThis) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(
                        if (isPlayingThis) R.string.cd_pause_voice else R.string.cd_play_voice
                    ),
                    tint = playBtnIcon,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .pointerInput(messageId, isThisMessage) {
                        detectTapGestures { offset ->
                            if (isThisMessage && size.width > 0) {
                                val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                playerController.seekToFraction(messageId, fraction)
                            } else {
                                playerController.togglePlayPause(messageId, audioBase64)
                            }
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                bars.forEachIndexed { index, amp ->
                    val barFraction = (index + 0.5f) / bars.size.toFloat()
                    val played = isThisMessage && progress >= barFraction
                    val barHeight = (amp / 100f * 26f).dp
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(barHeight)
                            .clip(CircleShape)
                            .background(if (played) accentColor else inactiveBarColor)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDurationSec(shownSec),
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.85f)
                )

                if (isThisMessage) {
                    Surface(
                        shape = CircleShape,
                        color = contentColor.copy(alpha = 0.14f),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { playerController.cycleSpeed() }
                    ) {
                        val speedLabel = when {
                            playerController.playbackSpeed >= 1.9f -> "2x"
                            playerController.playbackSpeed >= 1.4f -> "1.5x"
                            else -> "1x"
                        }
                        Text(
                            text = speedLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = contentColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
            }
        }
    }
}
