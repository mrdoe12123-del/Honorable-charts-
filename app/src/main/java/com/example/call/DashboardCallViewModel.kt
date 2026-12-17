package com.example.call

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.CallNotificationHelper
import com.example.audio.MessageNotificationManager
import com.example.data.firebase.CallParticipant
import com.example.data.firebase.DashboardCall
import com.example.data.firebase.UserProfile
import com.example.data.repository.CallRepository
import com.example.ui.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.webrtc.EglBase
import org.webrtc.VideoTrack

class DashboardCallViewModel(
    context: Context,
    private val callRepository: CallRepository,
    private val notificationManager: MessageNotificationManager,
    val currentUserId: String
) : ViewModel() {

    private val appContext = context.applicationContext

    private companion object {
        const val TAG = "DashboardCallVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }

    private val callManager = DashboardCallManager(
        context = appContext,
        myUid = currentUserId,
        onSendSignal = { toUid, signalType, payload, sessionTs ->
            viewModelScope.launch {
                callRepository.sendSignal(toUid, signalType, payload, sessionTs)
            }
        },
        onConsumeSignal = { signalId ->
            viewModelScope.launch {
                callRepository.deleteSignal(signalId)
            }
        }
    )

    val globalCallState: StateFlow<UiState<DashboardCall?>> = callRepository.observeGlobalCall()
        .map<DashboardCall?, UiState<DashboardCall?>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing global call", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Could not load Dashboard call status"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UiState.Loading
        )

    val participantsState: StateFlow<UiState<List<CallParticipant>>> = callRepository.observeParticipants()
        .map<List<CallParticipant>, UiState<List<CallParticipant>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing call participants", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Could not load participants"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val eglContext: StateFlow<EglBase.Context?> = callManager.eglContext
    val localVideoTrack: StateFlow<VideoTrack?> = callManager.localVideoTrack
    val remoteVideoTracks: StateFlow<Map<String, VideoTrack>> = callManager.remoteVideoTracks
    val isMicMuted: StateFlow<Boolean> = callManager.isMicMuted
    val isVideoOn: StateFlow<Boolean> = callManager.isVideoOn
    val isSpeakerOn: StateFlow<Boolean> = callManager.isSpeakerOn

    private val _inCall = MutableStateFlow(false)
    val inCall: StateFlow<Boolean> = _inCall.asStateFlow()

    private val _isTransitioning = MutableStateFlow(false)
    val isTransitioning: StateFlow<Boolean> = _isTransitioning.asStateFlow()

    private val _callError = MutableStateFlow<String?>(null)
    val callError: StateFlow<String?> = _callError.asStateFlow()

    private var activeCallObserversJob: Job? = null
    private var lastAlertedCallKey: String? = null

    init {
        observeCallNotificationsAndLifecycle()
    }

    private fun observeCallNotificationsAndLifecycle() {
        viewModelScope.launch {
            globalCallState.collect { state ->
                val call = (state as? UiState.Success)?.data
                if (call == null || !call.isOngoing()) {
                    lastAlertedCallKey = null
                    CallNotificationHelper.cancelOngoingCallNotification(appContext)
                    if (_inCall.value) {
                        leaveCallInternal(endForAll = false)
                    }
                    return@collect
                }

                if (_inCall.value || currentUserId in call.activeParticipantIds) {
                    CallNotificationHelper.cancelOngoingCallNotification(appContext)
                    return@collect
                }

                val sessionKey = "${call.startedAt?.seconds ?: 0L}_${call.hostId}_${call.callType}"
                if (lastAlertedCallKey != sessionKey) {
                    lastAlertedCallKey = sessionKey
                    val soundOn = runCatching { notificationManager.isSoundEnabledFlow.first() }.getOrDefault(true)
                    val vibrateOn = runCatching { notificationManager.isVibrateEnabledFlow.first() }.getOrDefault(true)
                    notificationManager.notifyIncomingMessage(
                        playSound = soundOn,
                        vibrate = vibrateOn
                    )
                    CallNotificationHelper.showOngoingCallNotification(
                        context = appContext,
                        callType = call.callType,
                        hostName = call.hostName,
                        participantCount = call.activeParticipantIds.size.coerceAtLeast(1)
                    )
                }
            }
        }
    }

    fun startOrJoinCall(
        myProfile: UserProfile?,
        requestedType: String
    ) {
        if (myProfile == null) {
            _callError.value = "Setting up your profile—please try again in a second."
            return
        }
        if (_isTransitioning.value) return

        viewModelScope.launch {
            _isTransitioning.value = true
            _callError.value = null
            val existingCall = (globalCallState.value as? UiState.Success)?.data
            val effectiveType = if (existingCall != null && existingCall.isOngoing()) {
                existingCall.callType
            } else {
                requestedType
            }
            val startWithVideo = effectiveType == "VIDEO"

            callRepository.startOrJoinGlobalCall(
                myProfile = myProfile,
                requestedType = effectiveType,
                videoEnabled = startWithVideo
            ).onSuccess { call ->
                val sessionTs = call.startedAt?.toDate()?.time ?: System.currentTimeMillis()
                callManager.startSession(sessionTs = sessionTs, enableVideoInitially = startWithVideo)
                _inCall.value = true
                CallNotificationHelper.cancelOngoingCallNotification(appContext)
                startActiveCallSync()
            }.onFailure { error ->
                _callError.value = error.localizedMessage ?: "Could not connect to Dashboard call."
            }
            _isTransitioning.value = false
        }
    }

    fun toggleMic(myProfile: UserProfile?) {
        val nextMuted = !callManager.isMicMuted.value
        callManager.setMicMuted(nextMuted)
        if (myProfile != null && _inCall.value) {
            viewModelScope.launch {
                callRepository.updateMyMediaState(
                    myProfile = myProfile,
                    videoEnabled = callManager.isVideoOn.value,
                    micMuted = nextMuted
                )
            }
        }
    }

    fun toggleVideo(myProfile: UserProfile?) {
        val nextVideo = !callManager.isVideoOn.value
        callManager.setVideoEnabled(nextVideo)
        if (myProfile != null && _inCall.value) {
            viewModelScope.launch {
                callRepository.updateMyMediaState(
                    myProfile = myProfile,
                    videoEnabled = callManager.isVideoOn.value,
                    micMuted = callManager.isMicMuted.value
                )
            }
        }
    }

    fun switchCamera() {
        callManager.switchCamera()
    }

    fun toggleSpeaker() {
        callManager.setSpeakerphone(!callManager.isSpeakerOn.value)
    }

    fun leaveCall(endForAll: Boolean = false) {
        viewModelScope.launch {
            leaveCallInternal(endForAll = endForAll)
        }
    }

    fun clearError() {
        _callError.value = null
    }

    private fun startActiveCallSync() {
        activeCallObserversJob?.cancel()
        activeCallObserversJob = viewModelScope.launch {
            launch {
                participantsState.collect { state ->
                    val participants = (state as? UiState.Success)?.data ?: return@collect
                    callManager.syncParticipants(participants)
                }
            }
            launch {
                callRepository.observeIncomingSignals(myUid = currentUserId)
                    .catch { error ->
                        if (error is CancellationException) throw error
                        Log.w(TAG, "Signal listener error", error)
                    }
                    .collect { signals ->
                        callManager.handleIncomingSignals(signals)
                    }
            }
        }
    }

    private suspend fun leaveCallInternal(endForAll: Boolean) {
        activeCallObserversJob?.cancel()
        activeCallObserversJob = null
        _inCall.value = false
        callManager.stopSession()
        withContext(NonCancellable) {
            callRepository.leaveGlobalCall(endForAll = endForAll)
        }
    }

    override fun onCleared() {
        activeCallObserversJob?.cancel()
        callManager.stopSession()
        super.onCleared()
    }
}
