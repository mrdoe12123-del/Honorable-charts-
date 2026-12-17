package com.example.ui.components

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.firebase.CallParticipant
import com.example.data.firebase.DashboardCall
import com.example.ui.theme.AvatarColors
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

@Composable
fun OngoingCallBanner(
    call: DashboardCall,
    isBusy: Boolean,
    onJoinCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "call_pulse")
    val pulseDotColor by infiniteTransition.animateColor(
        initialValue = Color(0xFF22C55E),
        targetValue = Color(0xFF86EFAC),
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_dot"
    )

    val count = call.activeParticipantIds.size.coerceAtLeast(1)
    val capacity = call.maxParticipants.toInt().coerceAtLeast(50)
    val isVideo = call.isVideoCall()

    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ongoing_call_banner")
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
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(pulseDotColor)
                    )
                    Text(
                        text = if (isVideo) "Ongoing Video Call" else "Ongoing Voice Call",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${call.hostName.ifBlank { "Member" }} • $count/$capacity joined • Tap Join",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Button(
                onClick = onJoinCall,
                enabled = !isBusy,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF15803D),
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("banner_join_call_button")
            ) {
                Text(
                    text = stringResource(R.string.action_join_call),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
fun DashboardOngoingCallCard(
    call: DashboardCall,
    isBusy: Boolean,
    onJoinCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val count = call.activeParticipantIds.size.coerceAtLeast(1)
    val capacity = call.maxParticipants.toInt().coerceAtLeast(50)
    val isVideo = call.isVideoCall()

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, Color(0xFF16A34A)),
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("dashboard_ongoing_call_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF16A34A).copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                    contentDescription = null,
                    tint = Color(0xFF15803D),
                    modifier = Modifier.size(24.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isVideo) "Live Dashboard Video Call" else "Live Dashboard Voice Call",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "$count of $capacity spots • Host: ${call.hostName.ifBlank { "Member" }}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Button(
                onClick = onJoinCall,
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF15803D),
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("dashboard_card_join_call_button")
            ) {
                Text(
                    text = if (isVideo) "Join Video" else "Join Voice",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
fun WebRtcVideoSurface(
    videoTrack: VideoTrack?,
    eglContext: EglBase.Context?,
    mirror: Boolean,
    modifier: Modifier = Modifier
) {
    if (videoTrack == null || eglContext == null) return

    val context = LocalContext.current
    key(eglContext) {
        val renderer = remember(eglContext) {
            SurfaceViewRenderer(context).apply {
                init(eglContext, null)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setEnableHardwareScaler(true)
            }
        }

        DisposableEffect(renderer) {
            onDispose {
                runCatching { renderer.release() }
            }
        }

        DisposableEffect(renderer, videoTrack) {
            runCatching { videoTrack.addSink(renderer) }
            onDispose {
                runCatching { videoTrack.removeSink(renderer) }
            }
        }

        AndroidView(
            factory = { renderer },
            update = { view ->
                view.setMirror(mirror)
            },
            modifier = modifier
        )
    }
}

@Composable
fun ParticipantCallTile(
    participant: CallParticipant,
    isMe: Boolean,
    isHost: Boolean,
    videoTrack: VideoTrack?,
    eglContext: EglBase.Context?,
    showVideo: Boolean,
    modifier: Modifier = Modifier
) {
    val accent = AvatarColors[participant.avatarColorIndex.toInt().coerceIn(0, AvatarColors.lastIndex)]
    val cardGradient = remember(accent) {
        Brush.verticalGradient(
            colors = listOf(
                accent.copy(alpha = 0.28f),
                Color(0xFF141B29)
            )
        )
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF141B29),
        border = BorderStroke(
            width = if (isMe) 2.dp else 1.dp,
            color = if (isMe) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.14f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(0.82f)
            .testTag("call_participant_tile_${participant.userId}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (showVideo && videoTrack != null && eglContext != null) {
                WebRtcVideoSurface(
                    videoTrack = videoTrack,
                    eglContext = eglContext,
                    mirror = isMe,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(cardGradient),
                    contentAlignment = Alignment.Center
                ) {
                    PeerAvatar(
                        name = participant.displayName.ifBlank { "Member" },
                        colorIndex = participant.avatarColorIndex.toInt(),
                        isOnline = true,
                        size = 72.dp
                    )
                }
            }

            // Top badges: Host + Camera off
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isHost) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.88f)
                    ) {
                        Text(
                            text = "Host",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(1.dp))
                }

                if (!showVideo) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VideocamOff,
                            contentDescription = "Camera off",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier
                                .padding(6.dp)
                                .size(14.dp)
                        )
                    }
                }
            }

            // Bottom name + mic indicator bar
            Surface(
                shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
                color = Color.Black.copy(alpha = 0.62f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isMe) "${participant.displayName.ifBlank { "Me" }} (You)"
                        else participant.displayName.ifBlank { "Member" },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (participant.micMuted) {
                        Icon(
                            imageVector = Icons.Rounded.MicOff,
                            contentDescription = "Muted",
                            tint = Color(0xFFF87171),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
