package com.example.ai

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.util.Locale
import java.util.UUID

@Stable
class AssistantSpeechPlayer(context: Context) {
    var isReady by mutableStateOf(false)
        private set

    var isSpeaking by mutableStateOf(false)
        private set

    var speakingTurnId by mutableStateOf<String?>(null)
        private set

    private var tts: TextToSpeech? = null
    private var pendingSpeak: Pair<String, String>? = null

    init {
        val engine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.getDefault()
                isReady = true
                pendingSpeak?.let { (turnId, text) ->
                    pendingSpeak = null
                    speak(turnId, text)
                }
            }
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                isSpeaking = true
            }

            override fun onDone(utteranceId: String?) {
                isSpeaking = false
                speakingTurnId = null
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                isSpeaking = false
                speakingTurnId = null
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                isSpeaking = false
                speakingTurnId = null
            }
        })
        tts = engine
    }

    fun speak(turnId: String, rawText: String) {
        val cleanText = rawText
            .replace(Regex("[*_`#]+"), "")
            .trim()
        if (cleanText.isEmpty()) return

        if (!isReady) {
            pendingSpeak = turnId to cleanText
            return
        }

        speakingTurnId = turnId
        isSpeaking = true
        val utteranceId = "${turnId}_${UUID.randomUUID()}"
        tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun stop() {
        pendingSpeak = null
        isSpeaking = false
        speakingTurnId = null
        runCatching { tts?.stop() }
    }

    fun shutdown() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
    }
}

@Composable
fun rememberAssistantSpeechPlayer(): AssistantSpeechPlayer {
    val context = LocalContext.current.applicationContext
    val player = remember(context) { AssistantSpeechPlayer(context) }
    DisposableEffect(player) {
        onDispose {
            player.shutdown()
        }
    }
    return player
}
