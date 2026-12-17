package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.MessageNotificationManager
import com.example.data.firebase.ChatMessage
import com.example.data.firebase.ChatThread
import com.example.data.firebase.DashboardMessage
import com.example.data.firebase.StatusUpdate
import com.example.data.firebase.UserProfile
import com.example.data.repository.ChatRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class AirChatViewModel(
    private val repository: ChatRepository,
    private val notificationManager: MessageNotificationManager,
    val currentUserId: String,
    defaultDisplayName: String?
) : ViewModel() {

    private companion object {
        const val TAG = "HonorablesChartsVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }

    private data class ChatSeenState(
        val unreadCount: Int,
        val preview: String
    )

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeMyProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing profile", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val dashboardMessagesState: StateFlow<UiState<List<DashboardMessage>>> = repository.observeDashboardMessages()
        .map<List<DashboardMessage>, UiState<List<DashboardMessage>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing dashboard messages", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load Dashboard"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val chatsState: StateFlow<UiState<List<ChatThread>>> = repository.observeChats(currentUserId)
        .map<List<ChatThread>, UiState<List<ChatThread>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing chats", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load conversations"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val statusesState: StateFlow<UiState<List<StatusUpdate>>> = repository.observeStatuses(currentUserId)
        .map<List<StatusUpdate>, UiState<List<StatusUpdate>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing statuses", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load status updates"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private val _selectedChatId = MutableStateFlow<String?>(null)
    val selectedChatId: StateFlow<String?> = _selectedChatId.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _replyTarget = MutableStateFlow<ChatMessage?>(null)
    val replyTarget: StateFlow<ChatMessage?> = _replyTarget.asStateFlow()

    private val _dashboardReplyTarget = MutableStateFlow<DashboardMessage?>(null)
    val dashboardReplyTarget: StateFlow<DashboardMessage?> = _dashboardReplyTarget.asStateFlow()

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val notificationSoundEnabled: StateFlow<Boolean> = notificationManager.isSoundEnabledFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = true
        )

    val notificationVibrateEnabled: StateFlow<Boolean> = notificationManager.isVibrateEnabledFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = true
        )

    private var typingStopJob: Job? = null

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(defaultDisplayName)
                .onFailure { error ->
                    _actionError.value = error.localizedMessage ?: "Could not initialize profile."
                }
        }
        observeIncomingDashboardSounds()
        observeIncomingChatThreadSounds()
        observeActiveChatMessageSounds()
    }

    private fun observeIncomingDashboardSounds() {
        viewModelScope.launch {
            var initialized = false
            val seenIds = mutableSetOf<String>()
            dashboardMessagesState.collect { state ->
                val msgs = (state as? UiState.Success)?.data ?: return@collect
                if (!initialized) {
                    seenIds.addAll(msgs.map { it.id })
                    initialized = true
                } else {
                    val hasNewIncoming = msgs.any { msg ->
                        msg.id !in seenIds && msg.senderId.isNotBlank() && msg.senderId != currentUserId
                    }
                    seenIds.addAll(msgs.map { it.id })
                    if (hasNewIncoming) {
                        notificationManager.notifyIncomingMessage(
                            playSound = notificationSoundEnabled.value,
                            vibrate = notificationVibrateEnabled.value
                        )
                    }
                }
            }
        }
    }

    private fun observeIncomingChatThreadSounds() {
        viewModelScope.launch {
            var initialized = false
            val seenChats = mutableMapOf<String, ChatSeenState>()
            chatsState.collect { state ->
                val chats = (state as? UiState.Success)?.data ?: return@collect
                if (!initialized) {
                    chats.forEach { chat ->
                        seenChats[chat.id] = ChatSeenState(
                            unreadCount = chat.myUnreadCount(currentUserId),
                            preview = chat.lastMessagePreview
                        )
                    }
                    initialized = true
                } else {
                    var hasNewIncoming = false
                    val activeChatId = _selectedChatId.value
                    chats.forEach { chat ->
                        val unread = chat.myUnreadCount(currentUserId)
                        val preview = chat.lastMessagePreview
                        val prev = seenChats[chat.id]
                        if (chat.id != activeChatId &&
                            chat.lastSenderId.isNotBlank() &&
                            chat.lastSenderId != currentUserId
                        ) {
                            val isNewMessage = if (prev == null) {
                                unread > 0 || preview.isNotBlank()
                            } else {
                                unread > prev.unreadCount ||
                                    (preview.isNotBlank() && preview != prev.preview)
                            }
                            if (isNewMessage) {
                                hasNewIncoming = true
                            }
                        }
                        seenChats[chat.id] = ChatSeenState(unread, preview)
                    }
                    if (hasNewIncoming) {
                        notificationManager.notifyIncomingMessage(
                            playSound = notificationSoundEnabled.value,
                            vibrate = notificationVibrateEnabled.value
                        )
                    }
                }
            }
        }
    }

    private fun observeActiveChatMessageSounds() {
        viewModelScope.launch {
            _selectedChatId.collectLatest { chatId ->
                if (chatId == null) return@collectLatest
                var initialized = false
                val seenMessageIds = mutableSetOf<String>()
                observeMessages(chatId).collect { state ->
                    val msgs = (state as? UiState.Success)?.data ?: return@collect
                    if (!initialized) {
                        seenMessageIds.addAll(msgs.map { it.id })
                        initialized = true
                    } else {
                        val hasNewIncoming = msgs.any { msg ->
                            msg.id !in seenMessageIds &&
                                msg.senderId.isNotBlank() &&
                                msg.senderId != currentUserId
                        }
                        seenMessageIds.addAll(msgs.map { it.id })
                        if (hasNewIncoming) {
                            notificationManager.notifyIncomingMessage(
                                playSound = notificationSoundEnabled.value,
                                vibrate = notificationVibrateEnabled.value
                            )
                        }
                    }
                }
            }
        }
    }

    fun setNotificationSoundEnabled(enabled: Boolean) {
        viewModelScope.launch {
            notificationManager.setSoundEnabled(enabled)
            if (enabled) {
                notificationManager.playMessageSound()
            }
        }
    }

    fun setNotificationVibrateEnabled(enabled: Boolean) {
        viewModelScope.launch {
            notificationManager.setVibrateEnabled(enabled)
            if (enabled) {
                notificationManager.triggerVibration()
            }
        }
    }

    fun toggleNotificationSound(): Boolean {
        val next = !notificationSoundEnabled.value
        setNotificationSoundEnabled(next)
        return next
    }

    fun observeChat(chatId: String): Flow<UiState<ChatThread?>> =
        repository.observeChat(chatId)
            .map<ChatThread?, UiState<ChatThread?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing chat $chatId", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load chat"))
            }

    fun observeMessages(chatId: String): Flow<UiState<List<ChatMessage>>> =
        repository.observeMessages(chatId, currentUserId)
            .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing messages for $chatId", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load messages"))
            }

    fun selectChat(chatId: String?) {
        _selectedChatId.value = chatId
        _replyTarget.value = null
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun setReplyTarget(message: ChatMessage?) {
        _replyTarget.value = message
    }

    fun setDashboardReplyTarget(message: DashboardMessage?) {
        _dashboardReplyTarget.value = message
    }

    fun clearError() {
        _actionError.value = null
    }

    fun sendDashboardMessage(text: String) {
        val myProfile = (profileState.value as? UiState.Success)?.data ?: return
        val reply = _dashboardReplyTarget.value
        _dashboardReplyTarget.value = null
        viewModelScope.launch {
            repository.sendDashboardMessage(myProfile, text, reply)
                .onFailure { error ->
                    _actionError.value = error.localizedMessage ?: "Failed to send message to Dashboard."
                }
        }
    }

    fun sendDashboardVoiceMessage(audioBase64: String, durationSec: Int, waveform: List<Int>) {
        val myProfile = (profileState.value as? UiState.Success)?.data ?: return
        val reply = _dashboardReplyTarget.value
        _dashboardReplyTarget.value = null
        viewModelScope.launch {
            repository.sendDashboardVoiceMessage(myProfile, audioBase64, durationSec, waveform, reply)
                .onFailure { error ->
                    _actionError.value = error.localizedMessage ?: "Failed to send voice message to Dashboard."
                }
        }
    }

    fun toggleDashboardReaction(message: DashboardMessage, emoji: String) {
        viewModelScope.launch {
            repository.toggleDashboardReaction(message, currentUserId, emoji)
                .onFailure { error ->
                    _actionError.value = error.localizedMessage ?: "Could not add reaction."
                }
        }
    }

    fun deleteDashboardMessage(messageId: String) {
        viewModelScope.launch {
            repository.deleteDashboardMessage(messageId)
                .onFailure { error ->
                    _actionError.value = error.localizedMessage ?: "Could not delete message."
                }
        }
    }

    fun addFriendByCode(
        code: String,
        onChatReady: (String) -> Unit
    ) {
        val myProfile = (profileState.value as? UiState.Success)?.data
        if (myProfile == null) {
            _actionError.value = "Setting up your profile—please try again in a second."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _actionError.value = null
            repository.startChatByShareCode(code, myProfile)
                .onSuccess { chatId ->
                    _selectedChatId.value = chatId
                    onChatReady(chatId)
                }
                .onFailure { error ->
                    _actionError.value = error.localizedMessage ?: "Could not find friend code."
                }
            _isBusy.value = false
        }
    }

    fun sendMessage(chat: ChatThread, text: String) {
        val myProfile = (profileState.value as? UiState.Success)?.data ?: return
        val reply = _replyTarget.value
        _replyTarget.value = null
        typingStopJob?.cancel()
        viewModelScope.launch {
            repository.sendMessage(chat, myProfile, text, reply)
                .onFailure { error ->
                    _actionError.value = error.localizedMessage ?: "Failed to send message."
                }
        }
    }

    fun sendVoiceMessage(chat: ChatThread, audioBase64: String, durationSec: Int, waveform: List<Int>) {
        val myProfile = (profileState.value as? UiState.Success)?.data ?: return
        val reply = _replyTarget.value
        _replyTarget.value = null
        typingStopJob?.cancel()
        viewModelScope.launch {
            repository.sendVoiceMessage(chat, myProfile, audioBase64, durationSec, waveform, reply)
                .onFailure { error ->
                    _actionError.value = error.localizedMessage ?: "Failed to send voice message."
                }
        }
    }

    fun markChatRead(chat: ChatThread) {
        viewModelScope.launch {
            repository.markChatReadAndActive(chat, currentUserId)
        }
    }

    fun onDraftChanged(chat: ChatThread, draft: String) {
        val isTyping = draft.isNotBlank()
        val myTypingCurrently = if (currentUserId == chat.userAId) chat.userATyping else chat.userBTyping
        typingStopJob?.cancel()
        if (isTyping && !myTypingCurrently) {
            viewModelScope.launch {
                repository.setTyping(chat, currentUserId, true)
            }
        }
        if (isTyping) {
            typingStopJob = viewModelScope.launch {
                delay(2500L)
                repository.setTyping(chat, currentUserId, false)
            }
        } else if (myTypingCurrently) {
            viewModelScope.launch {
                repository.setTyping(chat, currentUserId, false)
            }
        }
    }

    fun clearTyping(chat: ChatThread) {
        typingStopJob?.cancel()
        val myTypingCurrently = if (currentUserId == chat.userAId) chat.userATyping else chat.userBTyping
        if (myTypingCurrently) {
            viewModelScope.launch {
                repository.setTyping(chat, currentUserId, false)
            }
        }
    }

    fun toggleReaction(chatId: String, message: ChatMessage, emoji: String) {
        viewModelScope.launch {
            repository.toggleReaction(chatId, message, currentUserId, emoji)
                .onFailure { error ->
                    _actionError.value = error.localizedMessage ?: "Could not add reaction."
                }
        }
    }

    fun deleteMessage(chatId: String, messageId: String) {
        viewModelScope.launch {
            repository.deleteMessage(chatId, messageId)
                .onFailure { error ->
                    _actionError.value = error.localizedMessage ?: "Could not delete message."
                }
        }
    }

    fun postStatus(text: String, bgColorIndex: Int, onSuccess: () -> Unit = {}) {
        val myProfile = (profileState.value as? UiState.Success)?.data ?: return
        val friendUids = (chatsState.value as? UiState.Success)?.data
            ?.map { it.friendId(currentUserId) }
            .orEmpty()
        viewModelScope.launch {
            _isBusy.value = true
            repository.postStatus(myProfile, friendUids, text, bgColorIndex)
                .onSuccess { onSuccess() }
                .onFailure { error ->
                    _actionError.value = error.localizedMessage ?: "Could not post status."
                }
            _isBusy.value = false
        }
    }

    fun deleteStatus(statusId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteStatus(statusId)
                .onSuccess { onSuccess() }
                .onFailure { error ->
                    _actionError.value = error.localizedMessage ?: "Could not delete status."
                }
        }
    }

    fun updateProfile(newName: String, newAbout: String, newColorIndex: Int) {
        val current = (profileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateMyProfile(current, newName, newAbout, newColorIndex)
                .onFailure { error ->
                    _actionError.value = error.localizedMessage ?: "Failed to update profile."
                }
            _isBusy.value = false
        }
    }

    fun deleteChat(chatId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteChat(chatId)
                .onSuccess {
                    if (_selectedChatId.value == chatId) {
                        _selectedChatId.value = null
                    }
                    onDeleted()
                }
                .onFailure { error ->
                    _actionError.value = error.localizedMessage ?: "Could not delete chat."
                }
        }
    }
}
