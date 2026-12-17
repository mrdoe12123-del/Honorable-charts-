package com.example.ai

import android.util.Base64
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.formatDurationSec
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.UUID

data class AssistantTurn(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val isVoiceInput: Boolean = false,
    val durationSec: Int = 0
)

sealed interface AssistantUiState {
    data object Idle : AssistantUiState
    data object Loading : AssistantUiState
    data class Streaming(val text: String) : AssistantUiState
    data class Success(val text: String) : AssistantUiState
    data class Error(val message: String) : AssistantUiState
}

class VoiceAssistantViewModel : ViewModel() {

    private companion object {
        const val TAG = "MiraVoiceAssistantVM"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L

        val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private val systemPrompt = content {
        text(
            "You are Mira, a friendly and helpful voice assistant inside the Honorables Charts messaging app. " +
                "Keep answers natural, warm, and concise (1 to 3 short sentences) so they sound great when spoken aloud. " +
                "You can answer everyday questions, suggest friendly messages or 24-hour status updates, and help with travel or weather tips."
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemPrompt
        )

    private val primaryModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val history = mutableListOf<Content>()

    private val _turns = MutableStateFlow<List<AssistantTurn>>(emptyList())
    val turns: StateFlow<List<AssistantTurn>> = _turns.asStateFlow()

    private val _uiState = MutableStateFlow<AssistantUiState>(AssistantUiState.Idle)
    val uiState: StateFlow<AssistantUiState> = _uiState.asStateFlow()

    private val _autoSpeak = MutableStateFlow(true)
    val autoSpeak: StateFlow<Boolean> = _autoSpeak.asStateFlow()

    private val _speakEvents = MutableSharedFlow<AssistantTurn>(extraBufferCapacity = 4)
    val speakEvents: SharedFlow<AssistantTurn> = _speakEvents.asSharedFlow()

    private var lastTextRequest: String? = null

    fun setAutoSpeak(enabled: Boolean) {
        _autoSpeak.value = enabled
    }

    fun clearConversation() {
        history.clear()
        _turns.value = emptyList()
        _uiState.value = AssistantUiState.Idle
        lastTextRequest = null
    }

    fun askWithText(rawPrompt: String) {
        val cleanPrompt = rawPrompt.trim()
        if (cleanPrompt.isEmpty() || _uiState.value is AssistantUiState.Loading || _uiState.value is AssistantUiState.Streaming) {
            return
        }
        lastTextRequest = cleanPrompt
        val userTurn = AssistantTurn(isUser = true, text = cleanPrompt)
        _turns.value = _turns.value + userTurn

        val userContent = content("user") { text(cleanPrompt) }
        sendContentToAssistant(userContent)
    }

    fun askWithVoiceAudio(audioBase64: String, durationSec: Int) {
        if (_uiState.value is AssistantUiState.Loading || _uiState.value is AssistantUiState.Streaming) {
            return
        }
        val audioBytes = runCatching { Base64.decode(audioBase64, Base64.DEFAULT) }.getOrNull()
        if (audioBytes == null || audioBytes.size < 64) {
            _uiState.value = AssistantUiState.Error("Could not read your recorded voice clip. Please try again.")
            return
        }

        lastTextRequest = null
        val userTurn = AssistantTurn(
            isUser = true,
            text = "Voice message (${formatDurationSec(durationSec)})",
            isVoiceInput = true,
            durationSec = durationSec
        )
        _turns.value = _turns.value + userTurn

        val userContent = content("user") {
            inlineData(audioBytes, "audio/mp4")
            text("Listen to the user's spoken request and reply concisely in 1 to 3 natural sentences.")
        }
        sendContentToAssistant(userContent)
    }

    fun retryLastText() {
        val retryPrompt = lastTextRequest ?: return
        if (_uiState.value is AssistantUiState.Loading || _uiState.value is AssistantUiState.Streaming) return
        val userContent = content("user") { text(retryPrompt) }
        sendContentToAssistant(userContent)
    }

    private fun sendContentToAssistant(userContent: Content) {
        viewModelScope.launch {
            _uiState.value = AssistantUiState.Loading
            try {
                val replyText = runWithFallback { model ->
                    val chat = model.startChat(history = history.toList())
                    val accumulatedText = StringBuilder()
                    chat.sendMessageStream(userContent).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            accumulatedText.append(delta)
                            _uiState.value = AssistantUiState.Streaming(accumulatedText.toString())
                        }
                    }
                    accumulatedText.toString().trim()
                }

                if (replyText.isNotBlank()) {
                    history.add(userContent)
                    history.add(content("model") { text(replyText) })
                    if (history.size > 24) {
                        history.subList(0, history.size - 24).clear()
                    }
                    val assistantTurn = AssistantTurn(isUser = false, text = replyText)
                    _turns.value = _turns.value + assistantTurn
                    _uiState.value = AssistantUiState.Success(replyText)
                    if (_autoSpeak.value) {
                        _speakEvents.tryEmit(assistantTurn)
                    }
                } else {
                    _uiState.value = AssistantUiState.Error("Mira returned an empty response. Please try asking again.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Assistant response timed out after fallback attempt", e)
                _uiState.value = AssistantUiState.Error("Voice assistant timed out. Please check your connection and try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice assistant inference failed", e)
                _uiState.value = AssistantUiState.Error(
                    e.localizedMessage ?: "Mira could not respond right now."
                )
            }
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }
}
