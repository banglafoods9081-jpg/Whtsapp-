package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.data.model.CallType
import com.example.data.model.Chat
import com.example.data.model.ChatMessage
import com.example.data.model.Group
import com.example.data.model.MessageType
import com.example.data.model.UserProfile
import com.example.media.MediaHelper
import com.example.media.VoiceNotePlayer
import com.example.media.VoiceNoteRecorder
import com.example.ui.components.ReportDialog
import com.example.ui.components.ZappAvatar
import com.example.ui.components.formatTimestampShort
import com.example.ui.state.UiState
import com.example.ui.theme.LocalZappChatColors
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatDetailScreen(
    currentUserId: String,
    myDisplayName: String,
    shareReadReceipts: Boolean,
    chat: Chat?,
    messagesState: UiState<List<ChatMessage>>,
    allChats: List<Chat>,
    directoryUsers: List<UserProfile>,
    linkedGroup: Group?,
    onBack: () -> Unit,
    onSendMessage: (
        text: String,
        type: MessageType,
        mediaUrl: String?,
        mediaName: String?,
        mediaSize: Long?,
        replyTo: ChatMessage?,
    ) -> Unit,
    onForwardMessage: (targetChat: Chat, message: ChatMessage) -> Unit,
    onEditMessage: (messageId: String, newText: String) -> Unit,
    onDeleteMessage: (messageId: String) -> Unit,
    onToggleReaction: (ChatMessage, String) -> Unit,
    onMarkRead: (Chat, List<ChatMessage>) -> Unit,
    onTypingChanged: (Chat, Boolean) -> Unit,
    onLoadEarlier: () -> Unit,
    onStartCall: (calleeId: String, calleeName: String, type: CallType) -> Unit,
    onTogglePin: (Chat) -> Unit,
    onToggleMute: (Chat) -> Unit,
    onClearChat: (String) -> Unit,
    onBlockUser: (uid: String, name: String) -> Unit,
    onSubmitReport: (targetType: String, targetId: String, reason: String, details: String) -> Unit,
    onOpenGroupInfo: (Group) -> Unit,
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val userById = remember(directoryUsers) { directoryUsers.associateBy { it.uid } }

    var messageText by remember { mutableStateOf("") }
    var searchMode by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showEmojiBar by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showTopMenu by remember { mutableStateOf(false) }
    var replyToMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var actionTargetMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var forwardTargetMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var reportTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    // Voice note recorder & player
    val recorder = remember(context) { VoiceNoteRecorder(context) }
    val audioPlayer = remember { VoiceNotePlayer() }
    var isRecordingAudio by remember { mutableStateOf(false) }
    var playingMsgId by remember { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            if (isRecordingAudio) recorder.stopRecording()
            audioPlayer.stop()
        }
    }

    // Typing debounce
    LaunchedEffect(messageText, chat?.id) {
        val currentChat = chat ?: return@LaunchedEffect
        if (messageText.isNotBlank()) {
            onTypingChanged(currentChat, true)
            delay(2500L)
            onTypingChanged(currentChat, false)
        } else {
            onTypingChanged(currentChat, false)
        }
    }

    // Mark read when messages arrive
    LaunchedEffect(chat?.id, messagesState) {
        if (chat != null && messagesState is UiState.Success) {
            onMarkRead(chat, messagesState.data)
            if (messagesState.data.isNotEmpty() && searchQuery.isEmpty()) {
                listState.animateScrollToItem(messagesState.data.lastIndex)
            }
        }
    }

    // Media pickers (Photo Picker + FileProvider camera + OpenDocument)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val meta = MediaHelper.readFileMeta(context, uri)
            if (meta.mimeType.startsWith("video/")) {
                if (meta.sizeBytes > MediaHelper.MAX_FILE_SIZE_BYTES) {
                    Toast.makeText(context, "Video exceeds 15 MB limit", Toast.LENGTH_SHORT).show()
                } else {
                    onSendMessage(messageText, MessageType.VIDEO, uri.toString(), meta.displayName, meta.sizeBytes, replyToMessage)
                    messageText = ""
                    replyToMessage = null
                }
            } else {
                val compressed = MediaHelper.compressImageToDataUri(context, uri)
                if (compressed != null) {
                    onSendMessage(messageText, MessageType.IMAGE, compressed, meta.displayName, meta.sizeBytes, replyToMessage)
                    messageText = ""
                    replyToMessage = null
                } else {
                    Toast.makeText(context, "Could not process image", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            val compressed = MediaHelper.compressImageToDataUri(context, uri)
            if (compressed != null) {
                onSendMessage(messageText, MessageType.IMAGE, compressed, "Camera Photo", null, replyToMessage)
                messageText = ""
                replyToMessage = null
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = MediaHelper.createCameraImageUri(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } else {
            Toast.makeText(context, "Camera permission required to take photos", Toast.LENGTH_SHORT).show()
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val meta = MediaHelper.readFileMeta(context, uri)
            if (meta.sizeBytes > MediaHelper.MAX_FILE_SIZE_BYTES) {
                Toast.makeText(context, "File exceeds 15 MB limit", Toast.LENGTH_SHORT).show()
            } else {
                onSendMessage(
                    messageText,
                    MessageType.DOCUMENT,
                    uri.toString(),
                    meta.displayName,
                    meta.sizeBytes,
                    replyToMessage
                )
                messageText = ""
                replyToMessage = null
            }
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            isRecordingAudio = recorder.startRecording()
        } else {
            Toast.makeText(context, "Microphone permission required for voice notes", Toast.LENGTH_SHORT).show()
        }
    }

    val peerUid = if (chat?.chatType == "direct") chat.participantUids.firstOrNull { it != currentUserId } else null
    val peerProfile = peerUid?.let { userById[it] }
    val chatTitle = peerProfile?.displayName ?: chat?.title ?: "Chat"
    val someoneTyping = chat?.typingUids?.any { it != currentUserId } == true
    val subtitleText = when {
        someoneTyping -> "typing..."
        chat?.chatType == "group" -> "${chat.participantUids.size} members"
        peerProfile?.online == true -> "Online"
        peerProfile?.lastSeen != null -> "Last seen ${formatTimestampShort(peerProfile.lastSeen)}"
        else -> "ZAPP Encrypted Transport"
    }
    val canSendInGroup = linkedGroup == null || !linkedGroup.announcementsOnly || linkedGroup.adminUids.contains(currentUserId)

    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        topBar = {
            if (searchMode) {
                TopAppBar(
                    title = {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search messages in chat") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { searchMode = false; searchQuery = "" }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Exit search")
                        }
                    }
                )
            } else {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable(enabled = linkedGroup != null) {
                                linkedGroup?.let(onOpenGroupInfo)
                            }
                        ) {
                            ZappAvatar(
                                displayName = chatTitle,
                                photoUrl = peerProfile?.photoUrl ?: chat?.photoUrl,
                                colorHex = peerProfile?.avatarColorHex ?: "#00A86B",
                                size = 38.dp,
                                showOnlineDot = chat?.chatType == "direct",
                                online = peerProfile?.online == true
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = chatTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = subtitleText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (someoneTyping) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    actions = {
                        if (peerUid != null) {
                            IconButton(
                                onClick = { onStartCall(peerUid, chatTitle, CallType.VOICE) },
                                modifier = Modifier.testTag("voice_call_button")
                            ) {
                                Icon(Icons.Rounded.Call, contentDescription = "Voice call")
                            }
                            IconButton(
                                onClick = { onStartCall(peerUid, chatTitle, CallType.VIDEO) },
                                modifier = Modifier.testTag("video_call_button")
                            ) {
                                Icon(Icons.Rounded.Videocam, contentDescription = "Video call")
                            }
                        }
                        Box {
                            IconButton(onClick = { showTopMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "Chat options")
                            }
                            DropdownMenu(expanded = showTopMenu, onDismissRequest = { showTopMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Search messages") },
                                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                                    onClick = { showTopMenu = false; searchMode = true }
                                )
                                if (linkedGroup != null) {
                                    DropdownMenuItem(
                                        text = { Text("Group info & admins") },
                                        leadingIcon = { Icon(Icons.Rounded.Group, null) },
                                        onClick = { showTopMenu = false; onOpenGroupInfo(linkedGroup) }
                                    )
                                }
                                if (chat != null) {
                                    DropdownMenuItem(
                                        text = { Text(if (chat.pinnedBy.contains(currentUserId)) "Unpin chat" else "Pin chat") },
                                        leadingIcon = { Icon(Icons.Rounded.PushPin, null) },
                                        onClick = { showTopMenu = false; onTogglePin(chat) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (chat.mutedBy.contains(currentUserId)) "Unmute" else "Mute") },
                                        leadingIcon = { Icon(Icons.Rounded.NotificationsOff, null) },
                                        onClick = { showTopMenu = false; onToggleMute(chat) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Clear my messages") },
                                        leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                                        onClick = { showTopMenu = false; onClearChat(chat.id) }
                                    )
                                }
                                if (peerUid != null) {
                                    DropdownMenuItem(
                                        text = { Text("Block $chatTitle") },
                                        leadingIcon = { Icon(Icons.Rounded.Block, null) },
                                        onClick = { showTopMenu = false; onBlockUser(peerUid, chatTitle); onBack() }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Report user") },
                                        leadingIcon = { Icon(Icons.Rounded.Flag, null) },
                                        onClick = { showTopMenu = false; reportTarget = "user" to peerUid }
                                    )
                                }
                            }
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            // Message Thread
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (messagesState) {
                    is UiState.Loading -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                    is UiState.Error -> {
                        Text(
                            text = messagesState.message,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.align(Alignment.Center).padding(20.dp)
                        )
                    }
                    is UiState.Success -> {
                        val q = searchQuery.trim().lowercase()
                        val itemsList = remember(messagesState.data, q) {
                            if (q.isEmpty()) messagesState.data
                            else messagesState.data.filter { it.text.lowercase().contains(q) }
                        }

                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (messagesState.data.size >= 80) {
                                item(key = "load_more") {
                                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        TextButton(onClick = onLoadEarlier) {
                                            Text("Load earlier messages")
                                        }
                                    }
                                }
                            }

                            items(itemsList, key = { it.id }) { msg ->
                                val isMine = msg.senderId == currentUserId
                                MessageBubble(
                                    message = msg,
                                    isMine = isMine,
                                    isGroup = chat?.chatType == "group",
                                    isPlayingAudio = playingMsgId == msg.id,
                                    onPlayAudio = { uriStr ->
                                        if (playingMsgId == msg.id) {
                                            audioPlayer.stop()
                                            playingMsgId = null
                                        } else {
                                            playingMsgId = msg.id
                                            audioPlayer.playUri(context, uriStr) { playingMsgId = null }
                                        }
                                    },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        actionTargetMessage = msg
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Reply or Edit Banner
            val bannerReply = replyToMessage
            val bannerEdit = editingMessage
            if (bannerReply != null || bannerEdit != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (bannerEdit != null) Icons.Rounded.Edit else Icons.AutoMirrored.Rounded.Reply,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (bannerEdit != null) "Editing message" else "Replying to ${bannerReply?.senderName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = (bannerEdit?.text ?: bannerReply?.text).orEmpty().ifBlank { "Media attachment" },
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = {
                            replyToMessage = null
                            editingMessage = null
                            if (bannerEdit != null) messageText = ""
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel")
                        }
                    }
                }
            }

            // Emoji Quick Strip
            if (showEmojiBar) {
                val quickEmojis = listOf("😀", "😂", "❤️", "👍", "🔥", "🎉", "🙏", "😎", "😮", "👏")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    items(quickEmojis) { emoji ->
                        Text(
                            text = emoji,
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable { messageText += emoji }
                                .padding(6.dp)
                        )
                    }
                }
            }

            // Composer Bar
            if (!canSendInGroup) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Only group admins can post announcements here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        ) {
                            IconButton(onClick = { showEmojiBar = !showEmojiBar }) {
                                Icon(Icons.Rounded.EmojiEmotions, contentDescription = "Toggle emojis")
                            }
                            OutlinedTextField(
                                value = messageText,
                                onValueChange = { messageText = it },
                                placeholder = { Text(if (isRecordingAudio) "Recording voice note..." else "Message") },
                                maxLines = 4,
                                enabled = !isRecordingAudio,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("message_input")
                            )
                            IconButton(onClick = { showAttachSheet = true }) {
                                Icon(Icons.Rounded.AttachFile, contentDescription = "Attach media or file")
                            }
                        }
                    }

                    Spacer(Modifier.width(6.dp))

                    val hasText = messageText.trim().isNotEmpty()
                    Surface(
                        shape = CircleShape,
                        color = if (isRecordingAudio) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp)
                    ) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (hasText) {
                                    val editing = editingMessage
                                    if (editing != null) {
                                        onEditMessage(editing.id, messageText)
                                        editingMessage = null
                                        messageText = ""
                                    } else {
                                        onSendMessage(messageText, MessageType.TEXT, null, null, null, replyToMessage)
                                        messageText = ""
                                        replyToMessage = null
                                    }
                                } else if (isRecordingAudio) {
                                    val file = recorder.stopRecording()
                                    isRecordingAudio = false
                                    if (file != null) {
                                        onSendMessage(
                                            "",
                                            MessageType.AUDIO,
                                            Uri.fromFile(file).toString(),
                                            file.name,
                                            file.length(),
                                            replyToMessage
                                        )
                                        replyToMessage = null
                                    }
                                } else {
                                    val hasMic = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasMic) {
                                        isRecordingAudio = recorder.startRecording()
                                    } else {
                                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            },
                            modifier = Modifier.testTag("send_or_mic_button")
                        ) {
                            Icon(
                                imageVector = when {
                                    hasText -> Icons.AutoMirrored.Rounded.Send
                                    isRecordingAudio -> Icons.Rounded.Stop
                                    else -> Icons.Rounded.Mic
                                },
                                contentDescription = if (hasText) "Send" else "Voice note",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }
        }
    }

    // Attachment Bottom Sheet
    if (showAttachSheet) {
        ModalBottomSheet(onDismissRequest = { showAttachSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Share Media & Files", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    AttachOption(
                        icon = Icons.Rounded.CameraAlt,
                        label = "Camera",
                        onClick = {
                            showAttachSheet = false
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                val uri = MediaHelper.createCameraImageUri(context)
                                pendingCameraUri = uri
                                takePictureLauncher.launch(uri)
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        }
                    )
                    AttachOption(
                        icon = Icons.Rounded.PhotoLibrary,
                        label = "Gallery",
                        onClick = {
                            showAttachSheet = false
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        }
                    )
                    AttachOption(
                        icon = Icons.Rounded.Description,
                        label = "Document",
                        onClick = {
                            showAttachSheet = false
                            documentPickerLauncher.launch(arrayOf("application/pdf", "text/*", "application/*"))
                        }
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Long-press Message Actions Sheet
    val targetMsg = actionTargetMessage
    if (targetMsg != null) {
        ModalBottomSheet(onDismissRequest = { actionTargetMessage = null }) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                // Quick reactions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf("👍", "❤️", "😂", "😮", "😢", "🙏").forEach { emoji ->
                        Text(
                            text = emoji,
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable {
                                    onToggleReaction(targetMsg, emoji)
                                    actionTargetMessage = null
                                }
                                .padding(8.dp)
                        )
                    }
                }
                DropdownMenuItem(
                    text = { Text("Reply") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Reply, null) },
                    onClick = { replyToMessage = targetMsg; actionTargetMessage = null }
                )
                if (targetMsg.text.isNotBlank()) {
                    DropdownMenuItem(
                        text = { Text("Copy text") },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("ZAPP message", targetMsg.text))
                            Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                            actionTargetMessage = null
                        }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Forward") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Forward, null) },
                    onClick = { forwardTargetMessage = targetMsg; actionTargetMessage = null }
                )
                if (targetMsg.senderId == currentUserId && !targetMsg.deletedForEveryone) {
                    if (targetMsg.messageType == MessageType.TEXT.wire) {
                        DropdownMenuItem(
                            text = { Text("Edit") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                            onClick = {
                                editingMessage = targetMsg
                                messageText = targetMsg.text
                                actionTargetMessage = null
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Delete for everyone") },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                        onClick = {
                            onDeleteMessage(targetMsg.id)
                            actionTargetMessage = null
                        }
                    )
                } else {
                    DropdownMenuItem(
                        text = { Text("Report message") },
                        leadingIcon = { Icon(Icons.Rounded.Flag, null) },
                        onClick = {
                            reportTarget = "message" to targetMsg.id
                            actionTargetMessage = null
                        }
                    )
                }
            }
        }
    }

    // Forward Message Dialog
    val msgToForward = forwardTargetMessage
    if (msgToForward != null) {
        AlertDialog(
            onDismissRequest = { forwardTargetMessage = null },
            title = { Text("Forward to Chat") },
            text = {
                LazyColumn(modifier = Modifier.height(240.dp)) {
                    items(allChats.filter { it.id != chat?.id }, key = { it.id }) { target ->
                        val peerId = target.participantUids.firstOrNull { it != currentUserId }
                        val title = if (target.chatType == "direct" && peerId != null) {
                            userById[peerId]?.displayName ?: target.title
                        } else target.title
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onForwardMessage(target, msgToForward)
                                    forwardTargetMessage = null
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ZappAvatar(displayName = title, photoUrl = target.photoUrl, size = 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(title, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { forwardTargetMessage = null }) { Text("Cancel") }
            }
        )
    }

    val pendingReport = reportTarget
    if (pendingReport != null) {
        ReportDialog(
            targetTitle = pendingReport.first,
            onSubmit = { reason, details ->
                onSubmitReport(pendingReport.first, pendingReport.second, reason, details)
                reportTarget = null
            },
            onDismiss = { reportTarget = null }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    message: ChatMessage,
    isMine: Boolean,
    isGroup: Boolean,
    isPlayingAudio: Boolean,
    onPlayAudio: (String) -> Unit,
    onLongClick: () -> Unit,
) {
    val chatColors = LocalZappChatColors.current
    val bubbleColor = if (isMine) chatColors.sentBubble else chatColors.receivedBubble
    val textColor = if (isMine) chatColors.onSentBubble else chatColors.onReceivedBubble
    val align = if (isMine) Alignment.End else Alignment.Start
    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (isMine) 18.dp else 4.dp,
        bottomEnd = if (isMine) 4.dp else 18.dp
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = align
    ) {
        Surface(
            color = bubbleColor,
            shape = bubbleShape,
            tonalElevation = 1.dp,
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(bubbleShape)
                .combinedClickable(onClick = {}, onLongClick = onLongClick)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (isGroup && !isMine) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(2.dp))
                }
                if (message.forwarded) {
                    Text(
                        text = "Forwarded",
                        style = MaterialTheme.typography.labelSmall,
                        fontStyle = FontStyle.Italic,
                        color = textColor.copy(alpha = 0.7f)
                    )
                }
                if (!message.replyToPreview.isNullOrBlank()) {
                    Surface(
                        color = textColor.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Text(
                            text = message.replyToPreview,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                if (!message.deletedForEveryone) {
                    when (MessageType.fromWire(message.messageType)) {
                        MessageType.IMAGE -> {
                            val bmp = remember(message.mediaUrl) { MediaHelper.decodeDataUriBitmap(message.mediaUrl) }
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = message.mediaName ?: "Shared photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(190.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            } else if (!message.mediaUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = message.mediaUrl,
                                    contentDescription = message.mediaName ?: "Shared photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(190.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            }
                            if (message.text.isNotBlank()) Spacer(Modifier.height(6.dp))
                        }
                        MessageType.AUDIO -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { message.mediaUrl?.let(onPlayAudio) }
                                    .padding(vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPlayingAudio) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play voice note",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (isPlayingAudio) "Playing voice note..." else "Voice note (${MediaHelper.formatFileSize(message.mediaSizeBytes ?: 0L)})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = textColor
                                )
                            }
                        }
                        MessageType.DOCUMENT, MessageType.VIDEO -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .background(textColor.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                                    .padding(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (message.messageType == "video") Icons.Rounded.Videocam else Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = message.mediaName ?: "Attachment",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = textColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    message.mediaSizeBytes?.let {
                                        Text(
                                            text = MediaHelper.formatFileSize(it),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = textColor.copy(alpha = 0.7f)
                                        )
                                    }
                                }
                            }
                            if (message.text.isNotBlank()) Spacer(Modifier.height(6.dp))
                        }
                        MessageType.TEXT -> Unit
                    }
                }

                if (message.text.isNotBlank()) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        fontStyle = if (message.deletedForEveryone) FontStyle.Italic else FontStyle.Normal,
                        color = if (message.deletedForEveryone) textColor.copy(alpha = 0.65f) else textColor
                    )
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (message.edited && !message.deletedForEveryone) {
                        Text(
                            text = "edited",
                            style = MaterialTheme.typography.labelSmall,
                            color = textColor.copy(alpha = 0.65f)
                        )
                    }
                    Text(
                        text = formatTimestampShort(message.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.7f)
                    )
                    if (isMine && !message.deletedForEveryone) {
                        val isReadByOther = message.readBy.any { it != message.senderId }
                        val isDeliveredToOther = message.deliveredTo.any { it != message.senderId }
                        Icon(
                            imageVector = if (isDeliveredToOther || isReadByOther) Icons.Rounded.DoneAll else Icons.Rounded.Done,
                            contentDescription = "Receipt status",
                            tint = if (isReadByOther) MaterialTheme.colorScheme.secondary else textColor.copy(alpha = 0.65f),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        if (message.reactions.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.padding(top = 2.dp)
            ) {
                Text(
                    text = message.reactions.values.groupingBy { it }.eachCount()
                        .entries.joinToString(" ") { "${it.key}${if (it.value > 1) it.value else ""}" },
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun AttachOption(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(52.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}
