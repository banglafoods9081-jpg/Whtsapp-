package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.LocalPrefsRepository
import com.example.data.model.UserBlock
import com.example.data.model.UserPrivateInfo
import com.example.data.model.UserProfile
import com.example.data.repository.UserRepository
import com.example.ui.state.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ZappSessionViewModel(
    private val userRepository: UserRepository,
    private val localPrefs: LocalPrefsRepository,
    private val currentUserId: String,
) : ViewModel() {

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    val myProfile: StateFlow<UiState<UserProfile?>> = userRepository.observeMyProfile(currentUserId)
        .asUiState("Failed to load profile")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val myPrivateInfo: StateFlow<UiState<UserPrivateInfo?>> = userRepository.observeMyPrivateInfo(currentUserId)
        .asUiState("Failed to load preferences")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val directory: StateFlow<UiState<List<UserProfile>>> = userRepository.observeDirectory()
        .asUiState("Failed to load contacts")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val blockedUsers: StateFlow<UiState<List<UserBlock>>> = userRepository.observeBlockedUsers(currentUserId)
        .asUiState("Failed to load blocked contacts")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    init {
        viewModelScope.launch {
            Firebase.auth.currentUser?.let { user ->
                userRepository.ensureUserInitialized(user).onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Profile initialization failed")
                }
            }
        }
    }

    fun setOnline(online: Boolean) {
        viewModelScope.launch {
            userRepository.setOnlinePresence(online)
        }
    }

    fun updateProfile(
        displayName: String,
        username: String,
        about: String,
        photoUrl: String?,
        phoneNumber: String?,
        onDone: () -> Unit = {},
    ) {
        viewModelScope.launch {
            userRepository.updateProfile(displayName, username, about, photoUrl, phoneNumber)
                .onSuccess {
                    _events.tryEmit("Profile updated")
                    onDone()
                }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Could not update profile") }
        }
    }

    fun updatePrivacy(
        lastSeen: String,
        photo: String,
        status: String,
        readReceipts: Boolean,
    ) {
        viewModelScope.launch {
            userRepository.updatePrivacySettings(lastSeen, photo, status, readReceipts)
                .onSuccess { _events.tryEmit("Privacy settings saved") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Failed to save privacy") }
        }
    }

    fun updateTheme(mode: String) {
        viewModelScope.launch {
            localPrefs.setThemeMode(mode)
            userRepository.updatePrivatePreferences(themeMode = mode)
        }
    }

    fun updateNotificationPrefs(
        pushMessages: Boolean? = null,
        pushGroups: Boolean? = null,
        pushCalls: Boolean? = null,
        pushStatus: Boolean? = null,
        enterToSend: Boolean? = null,
        mediaAutoDownload: Boolean? = null,
    ) {
        viewModelScope.launch {
            userRepository.updatePrivatePreferences(
                pushMessages = pushMessages,
                pushGroups = pushGroups,
                pushCalls = pushCalls,
                pushStatus = pushStatus,
                enterToSend = enterToSend,
                mediaAutoDownload = mediaAutoDownload,
            ).onFailure { _events.tryEmit(it.localizedMessage ?: "Failed to update setting") }
        }
    }

    fun blockUser(targetUid: String, targetName: String) {
        viewModelScope.launch {
            userRepository.blockUser(targetUid, targetName)
                .onSuccess { _events.tryEmit("$targetName blocked") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Block failed") }
        }
    }

    fun unblockUser(targetUid: String) {
        viewModelScope.launch {
            userRepository.unblockUser(targetUid)
                .onSuccess { _events.tryEmit("Contact unblocked") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Unblock failed") }
        }
    }

    fun submitReport(targetType: String, targetId: String, reason: String, details: String) {
        viewModelScope.launch {
            userRepository.submitReport(targetType, targetId, reason, details)
                .onSuccess { _events.tryEmit("Report submitted. Thank you.") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Report failed") }
        }
    }

    fun deleteAccount(onDeleted: () -> Unit) {
        viewModelScope.launch {
            userRepository.deleteAccount()
                .onSuccess { onDeleted() }
                .onFailure {
                    _events.tryEmit(it.localizedMessage ?: "Re-sign in required before deleting account")
                }
        }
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
