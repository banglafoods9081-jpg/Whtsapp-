package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Group
import com.example.data.model.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ReportDialog
import com.example.ui.components.ZappAvatar
import com.example.ui.state.UiState

@Composable
fun CommunitiesTabScreen(
    currentUserId: String,
    myDisplayName: String,
    groupsState: UiState<List<Group>>,
    directoryUsers: List<UserProfile>,
    selectedGroupForInfo: Group?,
    onDismissGroupInfo: () -> Unit,
    onSelectGroupForInfo: (Group) -> Unit,
    onOpenGroupChat: (String) -> Unit,
    onCreateGroup: (name: String, desc: String, memberUids: List<String>, memberNames: Map<String, String>) -> Unit,
    onJoinGroupByCode: (code: String) -> Unit,
    onUpdateGroup: (Group, name: String, desc: String, announcementsOnly: Boolean) -> Unit,
    onToggleAdmin: (Group, targetUid: String) -> Unit,
    onRemoveMember: (Group, targetUid: String) -> Unit,
    onLeaveGroup: (Group) -> Unit,
    onReportGroup: (groupId: String, reason: String, details: String) -> Unit,
) {
    val context = LocalContext.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var reportGroupId by remember { mutableStateOf<String?>(null) }

    val userById = remember(directoryUsers) { directoryUsers.associateBy { it.uid } }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Action Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.weight(1f).testTag("create_group_button")
                ) {
                    Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("New Group")
                }
                OutlinedButton(
                    onClick = { showJoinDialog = true },
                    modifier = Modifier.weight(1f).testTag("join_group_button")
                ) {
                    Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Join Invite")
                }
            }

            when (groupsState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                        EmptyStateCard(
                            icon = Icons.Rounded.Groups,
                            title = "Could not load groups",
                            subtitle = groupsState.message
                        )
                    }
                }
                is UiState.Success -> {
                    val groups = groupsState.data
                    if (groups.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            EmptyStateCard(
                                icon = Icons.Rounded.Groups,
                                title = "Build your ZAPP Communities",
                                subtitle = "Create group chats with announcement controls, admin roles, and shareable invite codes.",
                                actionLabel = "Create Group",
                                onAction = { showCreateDialog = true }
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(groups, key = { it.id }) { group ->
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenGroupChat(group.chatId) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ZappAvatar(
                                            displayName = group.name,
                                            photoUrl = group.photoUrl,
                                            colorHex = "#0E7490",
                                            size = 50.dp
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = group.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (group.announcementsOnly) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = MaterialTheme.colorScheme.secondaryContainer
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Campaign,
                                                            contentDescription = "Announcements only",
                                                            tint = MaterialTheme.colorScheme.secondary,
                                                            modifier = Modifier.padding(4.dp).size(14.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = group.description.ifBlank { "${group.memberUids.size} members • Code ${group.inviteCode}" },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${group.memberUids.size} members",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(onClick = { onSelectGroupForInfo(group) }) {
                                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = "Group settings")
                                        }
                                    }
                                }
                            }
                            item { Spacer(Modifier.height(72.dp)) }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreateDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Create group")
        }
    }

    if (showCreateDialog) {
        CreateGroupDialog(
            contacts = directoryUsers.filter { it.uid != currentUserId },
            myUid = currentUserId,
            myDisplayName = myDisplayName,
            onCreate = { name, desc, memberUids, memberNames ->
                showCreateDialog = false
                onCreateGroup(name, desc, memberUids, memberNames)
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    if (showJoinDialog) {
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            title = { Text("Join Group via Invite Code") },
            text = {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Invite code (e.g. ZAPP123ABC)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showJoinDialog = false
                        onJoinGroupByCode(code)
                    },
                    enabled = code.trim().length >= 6
                ) {
                    Text("Join")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJoinDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (selectedGroupForInfo != null) {
        GroupInfoSheet(
            group = selectedGroupForInfo,
            currentUserId = currentUserId,
            userById = userById,
            onDismiss = onDismissGroupInfo,
            onCopyInvite = {
                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cb.setPrimaryClip(ClipData.newPlainText("Group invite", selectedGroupForInfo.inviteCode))
                Toast.makeText(context, "Invite code ${selectedGroupForInfo.inviteCode} copied", Toast.LENGTH_SHORT).show()
            },
            onUpdateGroup = onUpdateGroup,
            onToggleAdmin = onToggleAdmin,
            onRemoveMember = onRemoveMember,
            onLeaveGroup = {
                onLeaveGroup(selectedGroupForInfo)
                onDismissGroupInfo()
            },
            onReportGroup = {
                reportGroupId = selectedGroupForInfo.id
            }
        )
    }

    val pendingReportGroupId = reportGroupId
    if (pendingReportGroupId != null) {
        ReportDialog(
            targetTitle = "Group",
            onSubmit = { reason, details ->
                onReportGroup(pendingReportGroupId, reason, details)
                reportGroupId = null
            },
            onDismiss = { reportGroupId = null }
        )
    }
}

@Composable
private fun CreateGroupDialog(
    contacts: List<UserProfile>,
    myUid: String,
    myDisplayName: String,
    onCreate: (name: String, desc: String, memberUids: List<String>, memberNames: Map<String, String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedUids by remember { mutableStateOf(setOf<String>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create ZAPP Group") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Group name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Select members (${selectedUids.size} added)", style = MaterialTheme.typography.labelMedium)
                LazyColumn(modifier = Modifier.height(160.dp)) {
                    items(contacts, key = { it.uid }) { user ->
                        val checked = selectedUids.contains(user.uid)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedUids = if (checked) selectedUids - user.uid else selectedUids + user.uid
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedUids = if (checked) selectedUids - user.uid else selectedUids + user.uid
                                }
                            )
                            Text(user.displayName, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val names = buildMap {
                        put(myUid, myDisplayName)
                        contacts.filter { selectedUids.contains(it.uid) }.forEach { put(it.uid, it.displayName) }
                    }
                    onCreate(name, description, selectedUids.toList(), names)
                },
                enabled = name.trim().isNotEmpty()
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupInfoSheet(
    group: Group,
    currentUserId: String,
    userById: Map<String, UserProfile>,
    onDismiss: () -> Unit,
    onCopyInvite: () -> Unit,
    onUpdateGroup: (Group, name: String, desc: String, announcementsOnly: Boolean) -> Unit,
    onToggleAdmin: (Group, String) -> Unit,
    onRemoveMember: (Group, String) -> Unit,
    onLeaveGroup: () -> Unit,
    onReportGroup: () -> Unit,
) {
    val isAdmin = group.adminUids.contains(currentUserId)
    var editName by remember(group.id) { mutableStateOf(group.name) }
    var editDesc by remember(group.id) { mutableStateOf(group.description) }
    var announcementsOnly by remember(group.id) { mutableStateOf(group.announcementsOnly) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("Group Settings", style = MaterialTheme.typography.headlineSmall)
            }
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onCopyInvite)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Invite Code", style = MaterialTheme.typography.labelMedium)
                            Text(group.inviteCode, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy invite code")
                    }
                }
            }
            if (isAdmin) {
                item {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("Group name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = editDesc,
                        onValueChange = { editDesc = it },
                        label = { Text("Description") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Announcements Only", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Only admins can send messages",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = announcementsOnly,
                            onCheckedChange = { announcementsOnly = it }
                        )
                    }
                }
                item {
                    Button(
                        onClick = { onUpdateGroup(group, editName, editDesc, announcementsOnly) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Save Group Settings") }
                }
            }
            item {
                Text("Members (${group.memberUids.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(group.memberUids, key = { it }) { memberUid ->
                val profile = userById[memberUid]
                val memberName = profile?.displayName ?: if (memberUid == currentUserId) "You" else "Member"
                val isMemberAdmin = group.adminUids.contains(memberUid)
                val isOwner = group.ownerId == memberUid

                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ZappAvatar(
                        displayName = memberName,
                        photoUrl = profile?.photoUrl,
                        colorHex = profile?.avatarColorHex ?: "#00A86B",
                        size = 40.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(memberName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = when {
                                isOwner -> "Owner"
                                isMemberAdmin -> "Admin"
                                else -> "Member"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (isAdmin && !isOwner && memberUid != currentUserId) {
                        IconButton(onClick = { onToggleAdmin(group, memberUid) }) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = "Toggle admin")
                        }
                        IconButton(onClick = { onRemoveMember(group, memberUid) }) {
                            Icon(Icons.Rounded.PersonRemove, contentDescription = "Remove member")
                        }
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (group.ownerId != currentUserId) {
                        OutlinedButton(
                            onClick = onLeaveGroup,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ExitToApp, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Leave")
                        }
                    }
                    OutlinedButton(
                        onClick = onReportGroup,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Flag, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Report")
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
