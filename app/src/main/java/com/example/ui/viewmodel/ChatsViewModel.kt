package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.Chat
import com.example.data.model.ChatMessage
import com.example.data.model.MessageType
import com.example.data.repository.ChatRepository
import com.example.ui.state.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ChatsViewModel(
    private val chatRepository: ChatRepository,
    private val currentUserId: String,
) : ViewModel() {

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    private val _activeChatId = MutableStateFlow<String?>(null)
    val activeChatId: StateFlow<String?> = _activeChatId.asStateFlow()

    private val _messagePageSize = MutableStateFlow(80L)

    val chats: StateFlow<UiState<List<Chat>>> = chatRepository.observeChats(currentUserId)
        .asUiState("Failed to load chats")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val activeChat: StateFlow<Chat?> = _activeChatId
        .flatMapLatest { chatId ->
            if (chatId.isNullOrBlank()) flowOf(null)
            else chatRepository.observeChat(chatId).catch { emit(null) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val activeMessages: StateFlow<UiState<List<ChatMessage>>> = combine(_activeChatId, _messagePageSize) { chatId, limit ->
        chatId to limit
    }.flatMapLatest { (chatId, limit) ->
        if (chatId.isNullOrBlank()) flowOf(UiState.Success(emptyList()))
        else chatRepository.observeMessages(chatId, currentUserId, limit).asUiState("Failed to load messages")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    fun openChat(chatId: String?) {
        _activeChatId.value = chatId
        _messagePageSize.value = 80L
    }

    fun loadEarlierMessages() {
        _messagePageSize.value = (_messagePageSize.value + 80L).coerceAtMost(400L)
    }

    fun startDirectChat(
        otherUid: String,
        otherName: String,
        otherPhotoUrl: String?,
        onChatReady: (String) -> Unit,
    ) {
        viewModelScope.launch {
            chatRepository.getOrCreateDirectChat(otherUid, otherName, otherPhotoUrl)
                .onSuccess { chatId ->
                    _activeChatId.value = chatId
                    onChatReady(chatId)
                }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Failed to open chat") }
        }
    }

    fun sendStatusReply(
        otherUid: String,
        otherName: String,
        otherPhotoUrl: String?,
        senderName: String,
        replyText: String,
        onReady: (String) -> Unit,
    ) {
        viewModelScope.launch {
            chatRepository.getOrCreateDirectChat(otherUid, otherName, otherPhotoUrl)
                .onSuccess { chatId ->
                    val chat = chatRepository.getChatOnce(chatId)
                    if (chat != null) {
                        chatRepository.sendMessage(
                            chat = chat,
                            senderName = senderName,
                            text = "Replied to status: $replyText",
                        ).onFailure {
                            _events.tryEmit(it.localizedMessage ?: "Failed to send status reply")
                        }
                    }
                    _activeChatId.value = chatId
                    onReady(chatId)
                }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Failed to open chat") }
        }
    }

    fun sendMessage(
        chat: Chat,
        senderName: String,
        text: String,
        messageType: MessageType = MessageType.TEXT,
        mediaUrl: String? = null,
        mediaName: String? = null,
        mediaSizeBytes: Long? = null,
        replyTo: ChatMessage? = null,
        forwarded: Boolean = false,
        onSent: () -> Unit = {},
    ) {
        viewModelScope.launch {
            val replyPreview = replyTo?.let {
                when (MessageType.fromWire(it.messageType)) {
                    MessageType.IMAGE -> "Photo"
                    MessageType.VIDEO -> "Video"
                    MessageType.AUDIO -> "Voice message"
                    MessageType.DOCUMENT -> it.mediaName ?: "Document"
                    MessageType.TEXT -> it.text
                }.take(120)
            }
            chatRepository.sendMessage(
                chat = chat,
                senderName = senderName,
                text = text,
                messageType = messageType,
                mediaUrl = mediaUrl,
                mediaName = mediaName,
                mediaSizeBytes = mediaSizeBytes,
                replyToMessageId = replyTo?.id,
                replyToPreview = replyPreview,
                forwarded = forwarded,
            ).onSuccess { onSent() }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Failed to send message") }
        }
    }

    fun forwardMessage(targetChat: Chat, senderName: String, message: ChatMessage) {
        sendMessage(
            chat = targetChat,
            senderName = senderName,
            text = message.text,
            messageType = MessageType.fromWire(message.messageType),
            mediaUrl = message.mediaUrl,
            mediaName = message.mediaName,
            mediaSizeBytes = message.mediaSizeBytes,
            forwarded = true,
            onSent = { _events.tryEmit("Message forwarded to ${targetChat.title}") }
        )
    }

    fun editMessage(chatId: String, messageId: String, newText: String) {
        viewModelScope.launch {
            chatRepository.editMessage(chatId, messageId, newText)
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Edit failed") }
        }
    }

    fun deleteMessageForEveryone(chatId: String, messageId: String) {
        viewModelScope.launch {
            chatRepository.deleteMessageForEveryone(chatId, messageId)
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Delete failed") }
        }
    }

    fun toggleReaction(chatId: String, message: ChatMessage, emoji: String) {
        viewModelScope.launch {
            chatRepository.toggleReaction(chatId, message, emoji)
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Reaction failed") }
        }
    }

    fun markRead(chat: Chat, messages: List<ChatMessage>, shareReadReceipt: Boolean) {
        viewModelScope.launch {
            chatRepository.markChatAndMessagesRead(chat, messages, shareReadReceipt)
        }
    }

    fun setTyping(chat: Chat, isTyping: Boolean) {
        viewModelScope.launch {
            chatRepository.setTyping(chat, isTyping)
        }
    }

    fun toggleFlag(chat: Chat, field: String) {
        viewModelScope.launch {
            chatRepository.toggleChatFlag(chat, field)
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Update failed") }
        }
    }

    fun clearChat(chatId: String) {
        viewModelScope.launch {
            chatRepository.clearChatHistory(chatId, currentUserId)
                .onSuccess { _events.tryEmit("Your sent messages were cleared") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Clear failed") }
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
