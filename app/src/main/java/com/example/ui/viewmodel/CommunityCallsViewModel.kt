package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.CallSession
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.model.Group
import com.example.data.model.GroupMember
import com.example.data.model.StatusUpdate
import com.example.data.model.StatusView
import com.example.data.repository.CallRepository
import com.example.data.repository.GroupRepository
import com.example.data.repository.StatusRepository
import com.example.ui.state.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CommunityCallsViewModel(
    private val groupRepository: GroupRepository,
    private val statusRepository: StatusRepository,
    private val callRepository: CallRepository,
    private val currentUserId: String,
) : ViewModel() {

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    val groups: StateFlow<UiState<List<Group>>> = groupRepository.observeGroups(currentUserId)
        .asUiState("Failed to load groups")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val groupMembers: StateFlow<UiState<List<GroupMember>>> = groupRepository.observeGroupMembers(currentUserId)
        .asUiState("Failed to load group members")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val statuses: StateFlow<UiState<List<StatusUpdate>>> = statusRepository.observeActiveStatuses(currentUserId)
        .asUiState("Failed to load status updates")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val myStatusViews: StateFlow<UiState<List<StatusView>>> = statusRepository.observeViewsForMyStatuses(currentUserId)
        .asUiState("Failed to load status views")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val calls: StateFlow<UiState<List<CallSession>>> = callRepository.observeCalls(currentUserId)
        .asUiState("Failed to load call history")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _activeCallId = MutableStateFlow<String?>(null)
    val activeCallId: StateFlow<String?> = _activeCallId.asStateFlow()

    private val _callElapsedSeconds = MutableStateFlow(0L)
    val callElapsedSeconds: StateFlow<Long> = _callElapsedSeconds.asStateFlow()

    private var timerJob: Job? = null

    fun createGroup(
        name: String,
        description: String,
        memberUids: List<String>,
        memberNames: Map<String, String>,
        onCreated: (String) -> Unit,
    ) {
        viewModelScope.launch {
            groupRepository.createGroup(name, description, memberUids, memberNames)
                .onSuccess { chatId ->
                    _events.tryEmit("Group \"$name\" created")
                    onCreated(chatId)
                }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Group creation failed") }
        }
    }

    fun joinGroupByInvite(code: String, myDisplayName: String, onJoined: (String) -> Unit) {
        viewModelScope.launch {
            groupRepository.joinGroupByInvite(code, myDisplayName)
                .onSuccess { chatId ->
                    _events.tryEmit("Joined group")
                    onJoined(chatId)
                }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Invalid invite code") }
        }
    }

    fun updateGroup(group: Group, name: String, description: String, announcementsOnly: Boolean) {
        viewModelScope.launch {
            groupRepository.updateGroupDetails(group, name, description, announcementsOnly)
                .onSuccess { _events.tryEmit("Group updated") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Update failed") }
        }
    }

    fun toggleAdmin(group: Group, userId: String) {
        viewModelScope.launch {
            groupRepository.toggleMemberAdmin(group, userId)
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Permission update failed") }
        }
    }

    fun removeMember(group: Group, userId: String) {
        viewModelScope.launch {
            groupRepository.removeMember(group, userId)
                .onSuccess { _events.tryEmit("Member removed") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Remove failed") }
        }
    }

    fun leaveGroup(group: Group, onLeft: () -> Unit = {}) {
        viewModelScope.launch {
            groupRepository.leaveGroup(group)
                .onSuccess {
                    _events.tryEmit("Left group")
                    onLeft()
                }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Could not leave group") }
        }
    }

    fun postStatus(
        authorName: String,
        authorPhotoUrl: String?,
        statusType: String,
        text: String,
        bgHex: String,
        mediaUrl: String?,
        audience: String,
        allowedViewerUids: List<String>,
        onPosted: () -> Unit = {},
    ) {
        viewModelScope.launch {
            statusRepository.createStatus(
                authorName = authorName,
                authorPhotoUrl = authorPhotoUrl,
                statusType = statusType,
                text = text,
                backgroundColorHex = bgHex,
                mediaUrl = mediaUrl,
                audience = audience,
                allowedViewerUids = allowedViewerUids,
            ).onSuccess {
                _events.tryEmit("Status shared for 24 hours")
                onPosted()
            }.onFailure { _events.tryEmit(it.localizedMessage ?: "Could not post status") }
        }
    }

    fun viewOrReactStatus(status: StatusUpdate, viewerName: String, reaction: String? = null) {
        viewModelScope.launch {
            statusRepository.recordStatusView(status, viewerName, reaction)
        }
    }

    fun deleteStatus(statusId: String) {
        viewModelScope.launch {
            statusRepository.deleteStatus(statusId)
                .onSuccess { _events.tryEmit("Status deleted") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Delete failed") }
        }
    }

    fun startCall(
        callerName: String,
        calleeId: String,
        calleeName: String,
        callType: CallType,
    ) {
        viewModelScope.launch {
            callRepository.startCall(callerName, calleeId, calleeName, callType)
                .onSuccess { callId ->
                    _activeCallId.value = callId
                    _callElapsedSeconds.value = 0L
                }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Call failed to start") }
        }
    }

    fun acceptCall(call: CallSession) {
        viewModelScope.launch {
            callRepository.acceptCall(call)
                .onSuccess {
                    _activeCallId.value = call.id
                    startCallTimer()
                }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Could not accept call") }
        }
    }

    fun rejectCall(callId: String) {
        stopCallTimer()
        _activeCallId.value = null
        viewModelScope.launch {
            callRepository.updateCallStatus(callId, CallStatus.REJECTED, 0L)
        }
    }

    fun endOrMissCall(call: CallSession) {
        val elapsed = _callElapsedSeconds.value
        stopCallTimer()
        _activeCallId.value = null
        val targetStatus = if (call.status == CallStatus.RINGING.wire && call.callerId == currentUserId) {
            CallStatus.MISSED
        } else {
            CallStatus.ENDED
        }
        viewModelScope.launch {
            callRepository.updateCallStatus(call.id, targetStatus, elapsed)
        }
    }

    fun ensureTimerRunning(call: CallSession?) {
        if (call != null && call.status == CallStatus.ACCEPTED.wire) {
            if (timerJob == null || timerJob?.isActive != true) {
                startCallTimer()
            }
        } else if (call == null || call.status in listOf("ended", "rejected", "missed")) {
            stopCallTimer()
            if (call != null && _activeCallId.value == call.id) {
                _activeCallId.value = null
            }
        }
    }

    private fun startCallTimer() {
        timerJob?.cancel()
        _callElapsedSeconds.value = 0L
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                _callElapsedSeconds.value += 1L
            }
        }
    }

    private fun stopCallTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    private fun <T> Flow<T>.asUiState(fallbackError: String): Flow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(rootError.message ?: fallbackError))
            }
}
