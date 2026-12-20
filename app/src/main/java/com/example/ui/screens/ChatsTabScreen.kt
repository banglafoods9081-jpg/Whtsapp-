package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Chat
import com.example.data.model.UserBlock
import com.example.data.model.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.UserPickerDialog
import com.example.ui.components.ZappAvatar
import com.example.ui.components.formatTimestampShort
import com.example.ui.state.UiState
import com.example.ui.theme.LocalZappChatColors

private enum class ChatFilter(val label: String) {
    ALL("All"),
    UNREAD("Unread"),
    GROUPS("Groups"),
    ARCHIVED("Archived"),
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatsTabScreen(
    currentUserId: String,
    chatsState: UiState<List<Chat>>,
    directoryUsers: List<UserProfile>,
    blockedUsers: List<UserBlock>,
    onOpenChat: (String) -> Unit,
    onStartDirectChat: (UserProfile) -> Unit,
    onTogglePin: (Chat) -> Unit,
    onToggleArchive: (Chat) -> Unit,
    onToggleMute: (Chat) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(ChatFilter.ALL) }
    var showNewChatPicker by remember { mutableStateOf(false) }

    val userById = remember(directoryUsers) { directoryUsers.associateBy { it.uid } }
    val blockedIds = remember(blockedUsers) { blockedUsers.map { it.blockedUserId }.toSet() }
    val availableContacts = remember(directoryUsers, currentUserId, blockedIds) {
        directoryUsers.filter { it.uid != currentUserId && !blockedIds.contains(it.uid) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search chats or messages") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search chats") },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("chats_search_input")
            )

            // Filter Chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(ChatFilter.entries) { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label) }
                    )
                }
            }

            when (chatsState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                        EmptyStateCard(
                            icon = Icons.Rounded.ChatBubbleOutline,
                            title = "Could not load chats",
                            subtitle = chatsState.message
                        )
                    }
                }
                is UiState.Success -> {
                    val q = searchQuery.trim().lowercase()
                    val filteredChats = remember(chatsState.data, selectedFilter, q, userById, blockedIds) {
                        chatsState.data.filter { chat ->
                            val isArchived = chat.archivedBy.contains(currentUserId)
                            val matchesArchive = if (selectedFilter == ChatFilter.ARCHIVED) isArchived else !isArchived
                            val peerUid = if (chat.chatType == "direct") {
                                chat.participantUids.firstOrNull { it != currentUserId }
                            } else null
                            val isBlockedPeer = peerUid != null && blockedIds.contains(peerUid)
                            val unread = chat.unreadCounts[currentUserId] ?: 0L
                            val matchesFilter = when (selectedFilter) {
                                ChatFilter.ALL, ChatFilter.ARCHIVED -> true
                                ChatFilter.UNREAD -> unread > 0L
                                ChatFilter.GROUPS -> chat.chatType == "group"
                            }
                            val resolvedTitle = peerUid?.let { userById[it]?.displayName } ?: chat.title
                            val matchesSearch = q.isEmpty() ||
                                resolvedTitle.lowercase().contains(q) ||
                                chat.lastMessageText.lowercase().contains(q)
                            matchesArchive && !isBlockedPeer && matchesFilter && matchesSearch
                        }
                    }

                    if (filteredChats.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            EmptyStateCard(
                                icon = Icons.AutoMirrored.Rounded.Chat,
                                title = if (selectedFilter == ChatFilter.ARCHIVED) "No archived chats" else "Start a conversation",
                                subtitle = if (selectedFilter == ChatFilter.ARCHIVED)
                                    "Long-press any chat to archive or unarchive it."
                                else
                                    "Tap the button below to message any signed-in ZAPP user in real time.",
                                actionLabel = if (selectedFilter == ChatFilter.ARCHIVED) null else "New Chat",
                                onAction = if (selectedFilter == ChatFilter.ARCHIVED) null else {
                                    { showNewChatPicker = true }
                                }
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 96.dp, top = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            items(filteredChats, key = { it.id }) { chat ->
                                val peerUid = if (chat.chatType == "direct") {
                                    chat.participantUids.firstOrNull { it != currentUserId }
                                } else null
                                val peer = peerUid?.let { userById[it] }
                                val title = peer?.displayName ?: chat.title.ifBlank { "Chat" }
                                val photo = peer?.photoUrl ?: chat.photoUrl
                                val colorHex = peer?.avatarColorHex ?: "#00A86B"
                                val isOnline = peer?.online == true
                                val isPinned = chat.pinnedBy.contains(currentUserId)
                                val isMuted = chat.mutedBy.contains(currentUserId)
                                val isArchived = chat.archivedBy.contains(currentUserId)
                                val unreadCount = chat.unreadCounts[currentUserId] ?: 0L
                                val someoneTyping = chat.typingUids.any { it != currentUserId }

                                var showMenu by remember { mutableStateOf(false) }

                                Box {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .combinedClickable(
                                                onClick = { onOpenChat(chat.id) },
                                                onLongClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    showMenu = true
                                                }
                                            )
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ZappAvatar(
                                            displayName = title,
                                            photoUrl = photo,
                                            colorHex = colorHex,
                                            size = 52.dp,
                                            showOnlineDot = chat.chatType == "direct",
                                            online = isOnline
                                        )
                                        Spacer(Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = title,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = formatTimestampShort(chat.lastMessageAt ?: chat.updatedAt),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (unreadCount > 0L)
                                                        MaterialTheme.colorScheme.primary
                                                    else
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Spacer(Modifier.height(3.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (chat.lastMessageSenderId == currentUserId && chat.lastMessageText.isNotBlank()) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DoneAll,
                                                        contentDescription = "Sent",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                }
                                                Text(
                                                    text = if (someoneTyping) "typing..."
                                                    else chat.lastMessageText.ifBlank { "Tap to start chatting" },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = if (someoneTyping)
                                                        MaterialTheme.colorScheme.primary
                                                    else
                                                        MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontWeight = if (someoneTyping || unreadCount > 0L) FontWeight.SemiBold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (isPinned) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Icon(
                                                        imageVector = Icons.Rounded.PushPin,
                                                        contentDescription = "Pinned",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                                if (isMuted) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Icon(
                                                        imageVector = Icons.Rounded.NotificationsOff,
                                                        contentDescription = "Muted",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                                if (unreadCount > 0L) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = LocalZappChatColors.current.unreadBadge
                                                    ) {
                                                        Text(
                                                            text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = LocalZappChatColors.current.onUnreadBadge,
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    DropdownMenu(
                                        expanded = showMenu,
                                        onDismissRequest = { showMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(if (isPinned) "Unpin chat" else "Pin chat") },
                                            leadingIcon = { Icon(Icons.Rounded.PushPin, null) },
                                            onClick = { showMenu = false; onTogglePin(chat) }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(if (isMuted) "Unmute notifications" else "Mute notifications") },
                                            leadingIcon = { Icon(Icons.Rounded.NotificationsOff, null) },
                                            onClick = { showMenu = false; onToggleMute(chat) }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(if (isArchived) "Unarchive chat" else "Archive chat") },
                                            leadingIcon = { Icon(Icons.Rounded.Archive, null) },
                                            onClick = { showMenu = false; onToggleArchive(chat) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showNewChatPicker = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("new_chat_fab")
        ) {
            Icon(Icons.Rounded.Edit, contentDescription = "Start new chat")
        }
    }

    if (showNewChatPicker) {
        UserPickerDialog(
            title = "Start New Chat",
            users = availableContacts,
            onSelect = { selected ->
                showNewChatPicker = false
                onStartDirectChat(selected)
            },
            onDismiss = { showNewChatPicker = false }
        )
    }
}
