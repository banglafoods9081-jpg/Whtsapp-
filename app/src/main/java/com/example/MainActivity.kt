package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.auth.authStateFlow
import com.example.data.auth.safeFirebaseAuth
import com.example.data.auth.signOutUser
import com.example.data.model.CallStatus
import com.example.data.model.Group
import com.example.data.preferences.LocalPrefsRepository
import com.example.data.repository.CallRepository
import com.example.data.repository.ChatRepository
import com.example.data.repository.GroupRepository
import com.example.data.repository.StatusRepository
import com.example.data.repository.UserRepository
import com.example.notifications.ZappNotificationHelper
import com.example.ui.screens.ActiveCallOverlay
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CallsTabScreen
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.ChatsTabScreen
import com.example.ui.screens.CommunitiesTabScreen
import com.example.ui.screens.SettingsTabScreen
import com.example.ui.screens.UpdatesTabScreen
import com.example.ui.state.UiState
import com.example.ui.theme.ZappMessengerTheme
import com.example.ui.viewmodel.ChatsViewModel
import com.example.ui.viewmodel.CommunityCallsViewModel
import com.example.ui.viewmodel.ZappSessionViewModel
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.merge

private enum class ZappTab(
    val titleRes: Int,
    val icon: ImageVector,
    val tag: String,
) {
    CHATS(R.string.nav_chats, Icons.AutoMirrored.Rounded.Chat, "tab_chats"),
    UPDATES(R.string.nav_updates, Icons.Rounded.AutoAwesome, "tab_updates"),
    COMMUNITIES(R.string.nav_communities, Icons.Rounded.Groups, "tab_communities"),
    CALLS(R.string.nav_calls, Icons.Rounded.Call, "tab_calls"),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Settings, "tab_settings"),
}

class MainActivity : ComponentActivity() {
    private var deepLinkChatId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ZappNotificationHelper.ensureChannels(this)
        handleDeepLinkIntent(intent)

        setContent {
            val localPrefs = remember { LocalPrefsRepository(applicationContext) }
            val themeMode by localPrefs.themeMode.collectAsStateWithLifecycle(initialValue = "system")

            ZappMessengerTheme(themeMode = themeMode) {
                ZappAppRoot(
                    localPrefs = localPrefs,
                    themeMode = themeMode,
                    deepLinkChatId = deepLinkChatId,
                    onConsumeDeepLink = { deepLinkChatId = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "zapp" && data.host == "chat") {
            deepLinkChatId = data.lastPathSegment
        }
    }
}

@Composable
private fun ZappAppRoot(
    localPrefs: LocalPrefsRepository,
    themeMode: String,
    deepLinkChatId: String?,
    onConsumeDeepLink: () -> Unit,
) {
    val context = LocalContext.current
    val firebaseAuth = remember(context) { safeFirebaseAuth(context) }

    if (firebaseAuth == null) {
        AuthScreen(
            firebaseConfigured = false,
            onAuthSuccess = {}
        )
    } else {
        val currentUser by firebaseAuth.authStateFlow()
            .collectAsStateWithLifecycle(initialValue = firebaseAuth.currentUser)
        val user = currentUser

        if (user == null) {
            AuthScreen(
                firebaseConfigured = true,
                onAuthSuccess = {}
            )
        } else {
            key(user.uid) {
                ZappAuthenticatedShell(
                    currentUserId = user.uid,
                    localPrefs = localPrefs,
                    currentThemeMode = themeMode,
                    deepLinkChatId = deepLinkChatId,
                    onConsumeDeepLink = onConsumeDeepLink
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ZappAuthenticatedShell(
    currentUserId: String,
    localPrefs: LocalPrefsRepository,
    currentThemeMode: String,
    deepLinkChatId: String?,
    onConsumeDeepLink: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val sessionVm: ZappSessionViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                ZappSessionViewModel(UserRepository(db), localPrefs, currentUserId)
            }
        }
    )

    val chatsVm: ChatsViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                ChatsViewModel(ChatRepository(db), currentUserId)
            }
        }
    )

    val communityCallsVm: CommunityCallsViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                CommunityCallsViewModel(
                    GroupRepository(db),
                    StatusRepository(db),
                    CallRepository(db),
                    currentUserId
                )
            }
        }
    )

    val myProfileState by sessionVm.myProfile.collectAsStateWithLifecycle()
    val myPrivateState by sessionVm.myPrivateInfo.collectAsStateWithLifecycle()
    val directoryState by sessionVm.directory.collectAsStateWithLifecycle()
    val blockedState by sessionVm.blockedUsers.collectAsStateWithLifecycle()
    val chatsState by chatsVm.chats.collectAsStateWithLifecycle()
    val activeChatId by chatsVm.activeChatId.collectAsStateWithLifecycle()
    val activeChat by chatsVm.activeChat.collectAsStateWithLifecycle()
    val activeMessagesState by chatsVm.activeMessages.collectAsStateWithLifecycle()
    val groupsState by communityCallsVm.groups.collectAsStateWithLifecycle()
    val statusesState by communityCallsVm.statuses.collectAsStateWithLifecycle()
    val myStatusViewsState by communityCallsVm.myStatusViews.collectAsStateWithLifecycle()
    val callsState by communityCallsVm.calls.collectAsStateWithLifecycle()
    val activeCallId by communityCallsVm.activeCallId.collectAsStateWithLifecycle()
    val callElapsedSeconds by communityCallsVm.callElapsedSeconds.collectAsStateWithLifecycle()

    val myProfile = (myProfileState as? UiState.Success)?.data
    val myPrivate = (myPrivateState as? UiState.Success)?.data
    val directoryUsers = (directoryState as? UiState.Success)?.data ?: emptyList()
    val blockedUsers = (blockedState as? UiState.Success)?.data ?: emptyList()
    val allChats = (chatsState as? UiState.Success)?.data ?: emptyList()
    val allGroups = (groupsState as? UiState.Success)?.data ?: emptyList()
    val myStatusViews = (myStatusViewsState as? UiState.Success)?.data ?: emptyList()
    val allCalls = (callsState as? UiState.Success)?.data ?: emptyList()

    var selectedTab by remember { mutableStateOf(ZappTab.CHATS) }
    var groupInfoTarget by remember { mutableStateOf<Group?>(null) }
    var cacheBytes by remember { mutableStateOf(localPrefs.calculateCacheSizeBytes()) }

    // Sync private theme preference once loaded
    LaunchedEffect(myPrivate?.themeMode) {
        val remoteTheme = myPrivate?.themeMode
        if (!remoteTheme.isNullOrBlank() && remoteTheme != currentThemeMode) {
            localPrefs.setThemeMode(remoteTheme)
        }
    }

    // Handle deep link navigation
    LaunchedEffect(deepLinkChatId) {
        if (!deepLinkChatId.isNullOrBlank()) {
            chatsVm.openChat(deepLinkChatId)
            onConsumeDeepLink()
        }
    }

    // Lifecycle online presence
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, currentUserId) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> sessionVm.setOnline(true)
                Lifecycle.Event.ON_STOP -> sessionVm.setOnline(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Collect toast/snackbar events
    LaunchedEffect(Unit) {
        merge(sessionVm.events, chatsVm.events, communityCallsVm.events).collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Resolve active or incoming ringing call
    val ongoingOrIncomingCall = remember(allCalls, activeCallId, currentUserId) {
        allCalls.firstOrNull { it.id == activeCallId && it.status in listOf("ringing", "accepted") }
            ?: allCalls.firstOrNull {
                it.calleeId == currentUserId && it.status == CallStatus.RINGING.wire
            }
    }
    LaunchedEffect(ongoingOrIncomingCall?.id, ongoingOrIncomingCall?.status) {
        communityCallsVm.ensureTimerRunning(ongoingOrIncomingCall)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (activeChatId != null) {
            val linkedGroup = allGroups.firstOrNull { it.chatId == activeChatId }
            ChatDetailScreen(
                currentUserId = currentUserId,
                myDisplayName = myProfile?.displayName ?: "ZAPP User",
                shareReadReceipts = myProfile?.readReceipts ?: true,
                chat = activeChat,
                messagesState = activeMessagesState,
                allChats = allChats,
                directoryUsers = directoryUsers,
                linkedGroup = linkedGroup,
                onBack = { chatsVm.openChat(null) },
                onSendMessage = { text, type, mediaUrl, mediaName, mediaSize, replyTo ->
                    val chat = activeChat ?: return@ChatDetailScreen
                    chatsVm.sendMessage(
                        chat = chat,
                        senderName = myProfile?.displayName ?: "ZAPP User",
                        text = text,
                        messageType = type,
                        mediaUrl = mediaUrl,
                        mediaName = mediaName,
                        mediaSizeBytes = mediaSize,
                        replyTo = replyTo,
                    )
                },
                onForwardMessage = { target, msg ->
                    chatsVm.forwardMessage(target, myProfile?.displayName ?: "ZAPP User", msg)
                },
                onEditMessage = { msgId, newText ->
                    activeChatId?.let { chatsVm.editMessage(it, msgId, newText) }
                },
                onDeleteMessage = { msgId ->
                    activeChatId?.let { chatsVm.deleteMessageForEveryone(it, msgId) }
                },
                onToggleReaction = { msg, emoji ->
                    activeChatId?.let { chatsVm.toggleReaction(it, msg, emoji) }
                },
                onMarkRead = { chat, msgs ->
                    chatsVm.markRead(chat, msgs, myProfile?.readReceipts ?: true)
                },
                onTypingChanged = { chat, typing ->
                    chatsVm.setTyping(chat, typing)
                },
                onLoadEarlier = { chatsVm.loadEarlierMessages() },
                onStartCall = { calleeId, calleeName, type ->
                    communityCallsVm.startCall(
                        callerName = myProfile?.displayName ?: "ZAPP User",
                        calleeId = calleeId,
                        calleeName = calleeName,
                        callType = type
                    )
                },
                onTogglePin = { chatsVm.toggleFlag(it, "pinnedBy") },
                onToggleMute = { chatsVm.toggleFlag(it, "mutedBy") },
                onClearChat = { chatsVm.clearChat(it) },
                onBlockUser = { uid, name -> sessionVm.blockUser(uid, name) },
                onSubmitReport = { type, id, reason, details ->
                    sessionVm.submitReport(type, id, reason, details)
                },
                onOpenGroupInfo = { group ->
                    groupInfoTarget = group
                    selectedTab = ZappTab.COMMUNITIES
                    chatsVm.openChat(null)
                }
            )
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavRail = maxWidth >= 600.dp
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            title = {
                                Text(
                                    text = if (selectedTab == ZappTab.CHATS) "ZAPP"
                                    else stringResource(selectedTab.titleRes),
                                    style = MaterialTheme.typography.headlineSmall
                                )
                            }
                        )
                    },
                    bottomBar = {
                        if (!useNavRail) {
                            NavigationBar {
                                ZappTab.entries.forEach { tab ->
                                    NavigationBarItem(
                                        selected = selectedTab == tab,
                                        onClick = { selectedTab = tab },
                                        icon = { Icon(tab.icon, contentDescription = stringResource(tab.titleRes)) },
                                        label = { Text(stringResource(tab.titleRes), maxLines = 1) },
                                        modifier = Modifier.testTag(tab.tag)
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        if (useNavRail) {
                            NavigationRail {
                                ZappTab.entries.forEach { tab ->
                                    NavigationRailItem(
                                        selected = selectedTab == tab,
                                        onClick = { selectedTab = tab },
                                        icon = { Icon(tab.icon, contentDescription = stringResource(tab.titleRes)) },
                                        label = { Text(stringResource(tab.titleRes)) },
                                        modifier = Modifier.testTag(tab.tag)
                                    )
                                }
                            }
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                            when (selectedTab) {
                                ZappTab.CHATS -> ChatsTabScreen(
                                    currentUserId = currentUserId,
                                    chatsState = chatsState,
                                    directoryUsers = directoryUsers,
                                    blockedUsers = blockedUsers,
                                    onOpenChat = { chatsVm.openChat(it) },
                                    onStartDirectChat = { user ->
                                        chatsVm.startDirectChat(user.uid, user.displayName, user.photoUrl) { }
                                    },
                                    onTogglePin = { chatsVm.toggleFlag(it, "pinnedBy") },
                                    onToggleArchive = { chatsVm.toggleFlag(it, "archivedBy") },
                                    onToggleMute = { chatsVm.toggleFlag(it, "mutedBy") },
                                )
                                ZappTab.UPDATES -> UpdatesTabScreen(
                                    currentUserId = currentUserId,
                                    myProfile = myProfile,
                                    statusesState = statusesState,
                                    myStatusViews = myStatusViews,
                                    directoryUsers = directoryUsers,
                                    onPostStatus = { type, text, bgHex, mediaUrl, audience, allowed ->
                                        communityCallsVm.postStatus(
                                            authorName = myProfile?.displayName ?: "ZAPP User",
                                            authorPhotoUrl = myProfile?.photoUrl,
                                            statusType = type,
                                            text = text,
                                            bgHex = bgHex,
                                            mediaUrl = mediaUrl,
                                            audience = audience,
                                            allowedViewerUids = allowed,
                                        )
                                    },
                                    onViewOrReactStatus = { status, reaction ->
                                        communityCallsVm.viewOrReactStatus(
                                            status,
                                            myProfile?.displayName ?: "ZAPP User",
                                            reaction
                                        )
                                    },
                                    onReplyToStatusAuthor = { status, replyText ->
                                        chatsVm.sendStatusReply(
                                            otherUid = status.userId,
                                            otherName = status.authorName,
                                            otherPhotoUrl = status.authorPhotoUrl,
                                            senderName = myProfile?.displayName ?: "ZAPP User",
                                            replyText = replyText
                                        ) {
                                            selectedTab = ZappTab.CHATS
                                        }
                                    },
                                    onDeleteStatus = { communityCallsVm.deleteStatus(it) }
                                )
                                ZappTab.COMMUNITIES -> CommunitiesTabScreen(
                                    currentUserId = currentUserId,
                                    myDisplayName = myProfile?.displayName ?: "ZAPP User",
                                    groupsState = groupsState,
                                    directoryUsers = directoryUsers,
                                    selectedGroupForInfo = groupInfoTarget,
                                    onDismissGroupInfo = { groupInfoTarget = null },
                                    onSelectGroupForInfo = { groupInfoTarget = it },
                                    onOpenGroupChat = { chatId -> chatsVm.openChat(chatId) },
                                    onCreateGroup = { name, desc, memberUids, memberNames ->
                                        communityCallsVm.createGroup(name, desc, memberUids, memberNames) { chatId ->
                                            chatsVm.openChat(chatId)
                                        }
                                    },
                                    onJoinGroupByCode = { code ->
                                        communityCallsVm.joinGroupByInvite(
                                            code,
                                            myProfile?.displayName ?: "ZAPP User"
                                        ) { chatId ->
                                            chatsVm.openChat(chatId)
                                        }
                                    },
                                    onUpdateGroup = { grp, name, desc, ann ->
                                        communityCallsVm.updateGroup(grp, name, desc, ann)
                                    },
                                    onToggleAdmin = { grp, uid -> communityCallsVm.toggleAdmin(grp, uid) },
                                    onRemoveMember = { grp, uid -> communityCallsVm.removeMember(grp, uid) },
                                    onLeaveGroup = { grp -> communityCallsVm.leaveGroup(grp) },
                                    onReportGroup = { gid, reason, details ->
                                        sessionVm.submitReport("group", gid, reason, details)
                                    }
                                )
                                ZappTab.CALLS -> CallsTabScreen(
                                    currentUserId = currentUserId,
                                    callsState = callsState,
                                    directoryUsers = directoryUsers,
                                    onStartCall = { calleeId, calleeName, type ->
                                        communityCallsVm.startCall(
                                            callerName = myProfile?.displayName ?: "ZAPP User",
                                            calleeId = calleeId,
                                            calleeName = calleeName,
                                            callType = type
                                        )
                                    }
                                )
                                ZappTab.SETTINGS -> SettingsTabScreen(
                                    myProfile = myProfile,
                                    myPrivateInfo = myPrivate,
                                    blockedUsers = blockedUsers,
                                    currentThemeMode = currentThemeMode,
                                    cacheSizeBytes = cacheBytes,
                                    onUpdateProfile = { name, username, about, photo, phone ->
                                        sessionVm.updateProfile(name, username, about, photo, phone)
                                    },
                                    onUpdatePrivacy = { ls, ph, st, rr ->
                                        sessionVm.updatePrivacy(ls, ph, st, rr)
                                    },
                                    onUpdateTheme = { sessionVm.updateTheme(it) },
                                    onUpdatePrefs = { m, g, c, s, enter, auto ->
                                        sessionVm.updateNotificationPrefs(m, g, c, s, enter, auto)
                                    },
                                    onUnblockUser = { sessionVm.unblockUser(it) },
                                    onClearCache = { cacheBytes = localPrefs.clearLocalCache() },
                                    onSignOut = {
                                        signOutUser(
                                            credentialManager = credentialManager,
                                            scope = scope,
                                            beforeSignOut = { sessionVm.setOnline(false) }
                                        )
                                    },
                                    onDeleteAccount = {
                                        sessionVm.deleteAccount {
                                            signOutUser(credentialManager, scope)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Active or incoming call overlay
        if (ongoingOrIncomingCall != null) {
            ActiveCallOverlay(
                call = ongoingOrIncomingCall,
                currentUserId = currentUserId,
                elapsedSeconds = callElapsedSeconds,
                onAccept = { communityCallsVm.acceptCall(ongoingOrIncomingCall) },
                onReject = { communityCallsVm.rejectCall(ongoingOrIncomingCall.id) },
                onEnd = { communityCallsVm.endOrMissCall(ongoingOrIncomingCall) }
            )
        }
    }
}
