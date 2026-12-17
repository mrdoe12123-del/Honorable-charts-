package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.os.Build
import android.util.Base64
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

data class RecordedVoiceClip(
    val base64Audio: String,
    val durationSec: Int,
    val waveform: List<Int>
)

@Stable
class VoiceRecorderController(
    private val context: Context,
    private val scope: CoroutineScope
) {
    companion object {
        private const val TAG = "VoiceRecorder"
        private const val MAX_DURATION_MS = 120_000
        private const val WAVEFORM_BARS = 24
    }

    var isRecording by mutableStateOf(false)
        private set

    var elapsedMillis by mutableIntStateOf(0)
        private set

    var recorderError by mutableStateOf<String?>(null)
        private set

    val liveSamples = mutableStateListOf<Int>()

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var tickerJob: Job? = null
    private var startedAtMs: Long = 0L

    fun startRecording(onMaxDurationReached: (RecordedVoiceClip) -> Unit = {}) {
        if (isRecording) return
        recorderError = null
        liveSamples.clear()

        val dir = File(context.cacheDir, "voice_drafts").apply { mkdirs() }
        val file = File(dir, "voice_${System.currentTimeMillis()}.m4a")
        outputFile = file

        val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        try {
            mediaRecorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16000)
                setAudioEncodingBitRate(24000)
                setMaxDuration(MAX_DURATION_MS)
                setOutputFile(file.absolutePath)
                setOnInfoListener { _, what, _ ->
                    if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                        scope.launch {
                            stopAndFinalize()?.let(onMaxDurationReached)
                        }
                    }
                }
                prepare()
                start()
            }
            recorder = mediaRecorder
            startedAtMs = System.currentTimeMillis()
            elapsedMillis = 0
            isRecording = true

            tickerJob?.cancel()
            tickerJob = scope.launch {
                while (isActive && isRecording) {
                    elapsedMillis = (System.currentTimeMillis() - startedAtMs).toInt().coerceAtLeast(0)
                    val amp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                    val normalized = ((amp.coerceIn(0, 24000) / 24000f) * 88f + 12f).roundToInt()
                    liveSamples.add(normalized.coerceIn(12, 100))
                    if (liveSamples.size > 600) {
                        liveSamples.removeAt(0)
                    }
                    delay(100L)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start voice recording", e)
            runCatching { mediaRecorder.release() }
            runCatching { file.delete() }
            recorder = null
            outputFile = null
            isRecording = false
            recorderError = "Could not access microphone on this device."
        }
    }

    suspend fun stopAndFinalize(): RecordedVoiceClip? {
        if (!isRecording) return null
        tickerJob?.cancel()
        tickerJob = null
        val durationMs = (System.currentTimeMillis() - startedAtMs).toInt().coerceAtLeast(0)
        isRecording = false

        val activeRecorder = recorder
        recorder = null
        val file = outputFile
        outputFile = null

        val samplesSnapshot = liveSamples.toList()
        liveSamples.clear()
        elapsedMillis = 0

        val stoppedOk = withContext(Dispatchers.IO) {
            var success = false
            if (activeRecorder != null) {
                try {
                    activeRecorder.stop()
                    success = true
                } catch (e: Exception) {
                    Log.w(TAG, "MediaRecorder stop failed (likely too short)", e)
                } finally {
                    runCatching { activeRecorder.release() }
                }
            }
            success
        }

        if (!stoppedOk || file == null || !file.exists() || durationMs < 600) {
            runCatching { file?.delete() }
            recorderError = "Hold or speak for at least 1 second to send a voice note."
            return null
        }

        val clip = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = file.readBytes()
                file.delete()
                if (bytes.size < 64) return@runCatching null
                val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                if (encoded.length > 600_000) {
                    return@runCatching null
                }
                val durationSec = ((durationMs + 500) / 1000).coerceIn(1, 180)
                val waveform = downsampleWaveform(samplesSnapshot, WAVEFORM_BARS)
                RecordedVoiceClip(
                    base64Audio = encoded,
                    durationSec = durationSec,
                    waveform = waveform
                )
            }.getOrNull()
        }

        if (clip == null) {
            recorderError = "Voice note could not be saved. Please try a shorter recording."
        }
        return clip
    }

    fun cancelRecording() {
        tickerJob?.cancel()
        tickerJob = null
        isRecording = false
        elapsedMillis = 0
        liveSamples.clear()
        val activeRecorder = recorder
        recorder = null
        val file = outputFile
        outputFile = null

        if (activeRecorder != null) {
            runCatching { activeRecorder.stop() }
            runCatching { activeRecorder.release() }
        }
        runCatching { file?.delete() }
    }

    fun clearError() {
        recorderError = null
    }

    private fun downsampleWaveform(samples: List<Int>, targetBars: Int): List<Int> {
        if (samples.isEmpty()) return List(targetBars) { 25 }
        if (samples.size <= targetBars) {
            val out = samples.toMutableList()
            while (out.size < targetBars) {
                out.add(samples[out.size % samples.size])
            }
            return out
        }
        return List(targetBars) { i ->
            val start = (i * samples.size) / targetBars
            val end = (((i + 1) * samples.size) / targetBars).coerceAtLeast(start + 1).coerceAtMost(samples.size)
            val slice = samples.subList(start, end)
            slice.maxOrNull()?.coerceIn(10, 100) ?: 25
        }
    }
}

@Stable
class VoicePlayerController(
    private val context: Context,
    private val scope: CoroutineScope
) {
    companion object {
        private const val TAG = "VoicePlayer"
    }

    var activeMessageId by mutableStateOf<String?>(null)
        private set

    var isPlaying by mutableStateOf(false)
        private set

    var progress by mutableFloatStateOf(0f)
        private set

    var currentPositionSec by mutableIntStateOf(0)
        private set

    var playbackSpeed by mutableFloatStateOf(1f)
        private set

    var playerError by mutableStateOf<String?>(null)
        private set

    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    fun togglePlayPause(messageId: String, base64Audio: String) {
        if (activeMessageId == messageId && mediaPlayer != null) {
            val player = mediaPlayer ?: return
            if (isPlaying) {
                runCatching { player.pause() }
                isPlaying = false
                progressJob?.cancel()
            } else {
                applyPlaybackSpeed(player, playbackSpeed)
                runCatching { player.start() }
                isPlaying = true
                startProgressLoop()
            }
            return
        }

        stopPlayback()
        playerError = null
        activeMessageId = messageId

        scope.launch {
            val audioFile = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.cacheDir, "voice_cache").apply { mkdirs() }
                    val safeName = messageId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                    val cached = File(dir, "$safeName.m4a")
                    if (!cached.exists() || cached.length() == 0L) {
                        val decoded = Base64.decode(base64Audio, Base64.DEFAULT)
                        cached.writeBytes(decoded)
                    }
                    cached
                }.getOrNull()
            }

            if (audioFile == null || !audioFile.exists()) {
                activeMessageId = null
                playerError = "Unable to decode voice audio."
                return@launch
            }

            try {
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    setDataSource(audioFile.absolutePath)
                    prepare()
                    setOnCompletionListener { mp ->
                        this@VoicePlayerController.isPlaying = false
                        progress = 0f
                        currentPositionSec = 0
                        progressJob?.cancel()
                        runCatching { mp.seekTo(0) }
                    }
                    setOnErrorListener { _, _, _ ->
                        stopPlayback()
                        playerError = "Could not play this voice message."
                        true
                    }
                }
                mediaPlayer = player
                applyPlaybackSpeed(player, playbackSpeed)
                player.start()
                this@VoicePlayerController.isPlaying = true
                progress = 0f
                currentPositionSec = 0
                startProgressLoop()
            } catch (e: Exception) {
                Log.e(TAG, "Error playing voice note", e)
                stopPlayback()
                playerError = "Could not play this voice message."
            }
        }
    }

    fun seekToFraction(messageId: String, fraction: Float) {
        if (activeMessageId != messageId) return
        val player = mediaPlayer ?: return
        val duration = player.duration
        if (duration > 0) {
            val targetMs = (duration * fraction.coerceIn(0f, 1f)).toInt()
            runCatching { player.seekTo(targetMs) }
            progress = fraction.coerceIn(0f, 1f)
            currentPositionSec = targetMs / 1000
        }
    }

    fun cycleSpeed() {
        val next = when {
            playbackSpeed < 1.25f -> 1.5f
            playbackSpeed < 1.75f -> 2f
            else -> 1f
        }
        playbackSpeed = next
        mediaPlayer?.let { player ->
            if (isPlaying) {
                applyPlaybackSpeed(player, next)
            }
        }
    }

    private fun applyPlaybackSpeed(player: MediaPlayer, speed: Float) {
        runCatching {
            val params: PlaybackParams = player.playbackParams
            params.speed = speed
            player.playbackParams = params
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive && isPlaying) {
                val player = mediaPlayer ?: break
                val duration = runCatching { player.duration }.getOrDefault(0)
                val pos = runCatching { player.currentPosition }.getOrDefault(0)
                if (duration > 0) {
                    progress = (pos.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                    currentPositionSec = pos / 1000
                }
                delay(80L)
            }
        }
    }

    fun stopPlayback() {
        progressJob?.cancel()
        progressJob = null
        isPlaying = false
        progress = 0f
        currentPositionSec = 0
        activeMessageId = null
        mediaPlayer?.let { player ->
            runCatching { if (player.isPlaying) player.stop() }
            runCatching { player.release() }
        }
        mediaPlayer = null
    }
}

@Composable
fun rememberVoiceRecorderController(): VoiceRecorderController {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val controller = remember(context, scope) {
        VoiceRecorderController(context, scope)
    }
    DisposableEffect(controller) {
        onDispose {
            controller.cancelRecording()
        }
    }
    return controller
}

@Composable
fun rememberVoicePlayerController(): VoicePlayerController {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val controller = remember(context, scope) {
        VoicePlayerController(context, scope)
    }
    DisposableEffect(controller) {
        onDispose {
            controller.stopPlayback()
        }
    }
    return controller
}

fun formatDurationSec(seconds: Int): String {
    val clamped = seconds.coerceAtLeast(0)
    val mins = clamped / 60
    val secs = clamped % 60
    return "$mins:${secs.toString().padStart(2, '0')}"
}
