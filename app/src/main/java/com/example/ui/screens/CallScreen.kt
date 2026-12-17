package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firebase.CallParticipant
import com.example.data.firebase.DashboardCall
import com.example.data.firebase.UserProfile
import com.example.ui.UiState
import com.example.ui.components.ParticipantCallTile
import kotlinx.coroutines.delay
import org.webrtc.EglBase
import org.webrtc.VideoTrack

@Composable
fun CallScreen(
    currentUserId: String,
    myProfile: UserProfile?,
    call: DashboardCall?,
    participantsState: UiState<List<CallParticipant>>,
    eglContext: EglBase.Context?,
    localVideoTrack: VideoTrack?,
    remoteVideoTracks: Map<String, VideoTrack>,
    isMicMuted: Boolean,
    isVideoOn: Boolean,
    isSpeakerOn: Boolean,
    onToggleMic: () -> Unit,
    onToggleVideo: () -> Unit,
    onSwitchCamera: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onLeaveCall: (endForAll: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler {
        onLeaveCall(false)
    }

    var elapsedSeconds by remember(call?.startedAt?.seconds) { mutableLongStateOf(0L) }
    LaunchedEffect(call?.startedAt?.seconds) {
        val startedMs = call?.startedAt?.toDate()?.time ?: System.currentTimeMillis()
        while (true) {
            elapsedSeconds = ((System.currentTimeMillis() - startedMs) / 1000L).coerceAtLeast(0L)
            delay(1000L)
        }
    }

    val participants = remember(participantsState, currentUserId, myProfile, isMicMuted, isVideoOn) {
        val remoteList = (participantsState as? UiState.Success)?.data.orEmpty()
        val hasSelf = remoteList.any { it.userId == currentUserId }
        val combined = if (hasSelf || myProfile == null) {
            remoteList
        } else {
            listOf(
                CallParticipant(
                    id = currentUserId,
                    userId = currentUserId,
                    displayName = myProfile.displayName,
                    avatarColorIndex = myProfile.avatarColorIndex,
                    videoEnabled = isVideoOn,
                    micMuted = isMicMuted
                )
            ) + remoteList
        }
        combined.sortedWith(
            compareByDescending<CallParticipant> { it.userId == currentUserId }
                .thenByDescending { it.videoEnabled }
                .thenBy { it.displayName.lowercase() }
        )
    }

    val maxCapacity = call?.maxParticipants?.toInt()?.coerceAtLeast(50) ?: 50
    val isHost = call?.hostId == currentUserId
    val isVideoRoom = call?.isVideoCall() ?: isVideoOn

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("call_screen"),
        containerColor = Color(0xFF0B111E),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Surface(
                color = Color(0xFF11192C),
                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.1f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF22C55E))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isVideoRoom) "Dashboard Video Call" else "Dashboard Voice Call",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Live • ${formatCallDuration(elapsedSeconds)} • Up to $maxCapacity people",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.12f),
                        modifier = Modifier.testTag("call_participant_count")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Groups,
                                contentDescription = "Participants joined",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${participants.size}/$maxCapacity",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    }

                    if (isHost) {
                        OutlinedButton(
                            onClick = { onLeaveCall(true) },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, Color(0xFFEF4444)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = Color(0xFFFCA5A5)
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("end_call_for_all_button")
                        ) {
                            Text(
                                text = stringResource(R.string.action_end_call_all),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                color = Color(0xFF11192C),
                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.1f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallControlButton(
                        icon = if (isMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        label = if (isMicMuted) "Unmute" else "Mute",
                        contentDescription = stringResource(R.string.cd_toggle_mic),
                        containerColor = if (isMicMuted) Color(0xFFEF4444) else Color.White.copy(alpha = 0.14f),
                        onClick = onToggleMic,
                        testTag = "call_mic_toggle"
                    )

                    CallControlButton(
                        icon = if (isVideoOn) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                        label = if (isVideoOn) "Cam On" else "Cam Off",
                        contentDescription = stringResource(R.string.cd_toggle_camera),
                        containerColor = if (isVideoOn) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.14f),
                        onClick = onToggleVideo,
                        testTag = "call_video_toggle"
                    )

                    if (isVideoOn) {
                        CallControlButton(
                            icon = Icons.Rounded.Cameraswitch,
                            label = "Flip",
                            contentDescription = stringResource(R.string.cd_switch_camera),
                            containerColor = Color.White.copy(alpha = 0.14f),
                            onClick = onSwitchCamera,
                            testTag = "call_switch_camera_button"
                        )
                    }

                    CallControlButton(
                        icon = if (isSpeakerOn) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        label = if (isSpeakerOn) "Speaker" else "Earpiece",
                        contentDescription = stringResource(R.string.cd_toggle_speaker),
                        containerColor = if (isSpeakerOn) MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                        else Color.White.copy(alpha = 0.14f),
                        onClick = onToggleSpeaker,
                        testTag = "call_speaker_toggle"
                    )

                    CallControlButton(
                        icon = Icons.Rounded.CallEnd,
                        label = stringResource(R.string.action_leave_call),
                        contentDescription = stringResource(R.string.action_leave_call),
                        containerColor = Color(0xFFDC2626),
                        onClick = { onLeaveCall(false) },
                        testTag = "leave_call_button"
                    )
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val columns = when {
                maxWidth >= 900.dp -> 4
                maxWidth >= 600.dp -> 3
                participants.size <= 1 -> 1
                else -> 2
            }

            if (participantsState is UiState.Loading && participants.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(
                        items = participants,
                        key = { it.userId }
                    ) { participant ->
                        val isMe = participant.userId == currentUserId
                        val track = if (isMe) localVideoTrack else remoteVideoTracks[participant.userId]
                        val showVideo = if (isMe) {
                            isVideoOn && localVideoTrack != null
                        } else {
                            participant.videoEnabled && track != null
                        }
                        ParticipantCallTile(
                            participant = participant.copy(
                                micMuted = if (isMe) isMicMuted else participant.micMuted,
                                videoEnabled = if (isMe) isVideoOn else participant.videoEnabled
                            ),
                            isMe = isMe,
                            isHost = participant.userId == call?.hostId,
                            videoTrack = track,
                            eglContext = eglContext,
                            showVideo = showVideo
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CallControlButton(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    containerColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        FilledIconButton(
            onClick = onClick,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = containerColor,
                contentColor = Color.White
            ),
            modifier = Modifier
                .size(54.dp)
                .testTag(testTag)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.85f),
            maxLines = 1
        )
    }
}

private fun formatCallDuration(totalSeconds: Long): String {
    val hrs = totalSeconds / 3600L
    val mins = (totalSeconds % 3600L) / 60L
    val secs = totalSeconds % 60L
    return if (hrs > 0L) {
        "%d:%02d:%02d".format(hrs, mins, secs)
    } else {
        "%02d:%02d".format(mins, secs)
    }
}
