package com.example.ui.screens

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.PrivacyLevel
import com.example.data.model.ThemeMode
import com.example.data.model.UserBlock
import com.example.data.model.UserPrivateInfo
import com.example.data.model.UserProfile
import com.example.media.MediaHelper
import com.example.notifications.ZappNotificationHelper
import com.example.ui.components.ZappAvatar

@Composable
fun SettingsTabScreen(
    myProfile: UserProfile?,
    myPrivateInfo: UserPrivateInfo?,
    blockedUsers: List<UserBlock>,
    currentThemeMode: String,
    cacheSizeBytes: Long,
    onUpdateProfile: (displayName: String, username: String, about: String, photoUrl: String?, phone: String?) -> Unit,
    onUpdatePrivacy: (lastSeen: String, photo: String, status: String, readReceipts: Boolean) -> Unit,
    onUpdateTheme: (String) -> Unit,
    onUpdatePrefs: (
        pushMessages: Boolean?,
        pushGroups: Boolean?,
        pushCalls: Boolean?,
        pushStatus: Boolean?,
        enterToSend: Boolean?,
        mediaAutoDownload: Boolean?,
    ) -> Unit,
    onUnblockUser: (String) -> Unit,
    onClearCache: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
) {
    val context = LocalContext.current
    var showEditProfile by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var showChatSettingsDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showBlockedDialog by remember { mutableStateOf(false) }
    var showStorageDialog by remember { mutableStateOf(false) }
    var showHelpAboutDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Profile Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showEditProfile = true }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ZappAvatar(
                        displayName = myProfile?.displayName ?: "ZAPP User",
                        photoUrl = myProfile?.photoUrl,
                        colorHex = myProfile?.avatarColorHex ?: "#00A86B",
                        size = 62.dp,
                        showOnlineDot = true,
                        online = true
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = myProfile?.displayName ?: "Loading profile...",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "@${myProfile?.username ?: "zapper"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = myProfile?.about ?: "Hey there! I am using ZAPP.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit profile")
                }
            }
        }

        item {
            SettingsRow(
                icon = Icons.Rounded.Lock,
                title = "Privacy",
                subtitle = "Last seen, profile photo, status & read receipts",
                onClick = { showPrivacyDialog = true }
            )
        }
        item {
            SettingsRow(
                icon = Icons.Rounded.Security,
                title = "Security & Encryption",
                subtitle = "Authenticated transport & extensible E2EE architecture",
                onClick = { showSecurityDialog = true }
            )
        }
        item {
            SettingsRow(
                icon = Icons.Rounded.Notifications,
                title = "Notifications",
                subtitle = "Message, group, call channels & alert permissions",
                onClick = { showNotificationsDialog = true }
            )
        }
        item {
            SettingsRow(
                icon = Icons.AutoMirrored.Rounded.Chat,
                title = "Chats",
                subtitle = "Enter to send & media auto-download",
                onClick = { showChatSettingsDialog = true }
            )
        }
        item {
            SettingsRow(
                icon = Icons.Rounded.DarkMode,
                title = "Theme",
                subtitle = ThemeMode.fromWire(currentThemeMode).label,
                onClick = { showThemeDialog = true }
            )
        }
        item {
            SettingsRow(
                icon = Icons.Rounded.Block,
                title = "Blocked Contacts",
                subtitle = "${blockedUsers.size} blocked contact(s)",
                onClick = { showBlockedDialog = true }
            )
        }
        item {
            SettingsRow(
                icon = Icons.Rounded.Storage,
                title = "Storage & Cache",
                subtitle = "${MediaHelper.formatFileSize(cacheSizeBytes)} cached locally",
                onClick = { showStorageDialog = true }
            )
        }
        item {
            SettingsRow(
                icon = Icons.AutoMirrored.Rounded.HelpOutline,
                title = "Help & About ZAPP",
                subtitle = "Version 1.0 • Build & support details",
                onClick = { showHelpAboutDialog = true }
            )
        }

        item {
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Sign Out")
            }
        }

        item {
            TextButton(
                onClick = { showDeleteConfirm = true },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().testTag("delete_account_button")
            ) {
                Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Delete Account")
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showEditProfile) {
        EditProfileDialog(
            profile = myProfile,
            privateInfo = myPrivateInfo,
            onSave = { name, username, about, photo, phone ->
                showEditProfile = false
                onUpdateProfile(name, username, about, photo, phone)
            },
            onDismiss = { showEditProfile = false }
        )
    }

    if (showPrivacyDialog) {
        var lastSeen by remember { mutableStateOf(myProfile?.privacyLastSeen ?: "everyone") }
        var photo by remember { mutableStateOf(myProfile?.privacyPhoto ?: "everyone") }
        var status by remember { mutableStateOf(myProfile?.privacyStatus ?: "everyone") }
        var readReceipts by remember { mutableStateOf(myProfile?.readReceipts ?: true) }

        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy Settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrivacySelectorRow("Last Seen & Online", lastSeen) { lastSeen = it }
                    PrivacySelectorRow("Profile Photo", photo) { photo = it }
                    PrivacySelectorRow("Status Updates", status) { status = it }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Read Receipts", style = MaterialTheme.typography.titleSmall)
                        Switch(checked = readReceipts, onCheckedChange = { readReceipts = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showPrivacyDialog = false
                    onUpdatePrivacy(lastSeen, photo, status, readReceipts)
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showPrivacyDialog = false }) { Text("Cancel") } }
        )
    }

    if (showSecurityDialog) {
        AlertDialog(
            onDismissRequest = { showSecurityDialog = false },
            icon = { Icon(Icons.Rounded.Security, contentDescription = null) },
            title = { Text("Security & Encryption Architecture") },
            text = {
                Text(
                    "All ZAPP Messenger traffic uses TLS transport security, Firebase Authentication, and participant-scoped Firestore rules so non-members can never read private chats.\n\n" +
                        "Note: Client-side Signal/Double-Ratchet E2EE is not yet activated in this build; the data schema is structured to support future audited E2EE key bundles without claiming unverified E2EE.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = { TextButton(onClick = { showSecurityDialog = false }) { Text("Got it") } }
        )
    }

    if (showNotificationsDialog) {
        var pushMsg by remember { mutableStateOf(myPrivateInfo?.pushMessages ?: true) }
        var pushGrp by remember { mutableStateOf(myPrivateInfo?.pushGroups ?: true) }
        var pushCalls by remember { mutableStateOf(myPrivateInfo?.pushCalls ?: true) }
        var pushStatus by remember { mutableStateOf(myPrivateInfo?.pushStatus ?: true) }
        var hasPerm by remember { mutableStateOf(ZappNotificationHelper.hasNotificationPermission(context)) }

        val notifLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { granted ->
            hasPerm = granted
            ZappNotificationHelper.ensureChannels(context)
        }

        AlertDialog(
            onDismissRequest = { showNotificationsDialog = false },
            title = { Text("Notification Settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!hasPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Button(
                            onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Grant Android Notification Permission") }
                    }
                    ToggleRow("Direct messages", pushMsg) { pushMsg = it }
                    ToggleRow("Group messages", pushGrp) { pushGrp = it }
                    ToggleRow("Voice & video calls", pushCalls) { pushCalls = it }
                    ToggleRow("Status replies", pushStatus) { pushStatus = it }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showNotificationsDialog = false
                    onUpdatePrefs(pushMsg, pushGrp, pushCalls, pushStatus, null, null)
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showNotificationsDialog = false }) { Text("Cancel") } }
        )
    }

    if (showChatSettingsDialog) {
        var enterToSend by remember { mutableStateOf(myPrivateInfo?.enterToSend ?: true) }
        var autoDownload by remember { mutableStateOf(myPrivateInfo?.mediaAutoDownload ?: true) }
        AlertDialog(
            onDismissRequest = { showChatSettingsDialog = false },
            title = { Text("Chat Settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ToggleRow("Enter key sends message", enterToSend) { enterToSend = it }
                    ToggleRow("Auto-download media", autoDownload) { autoDownload = it }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showChatSettingsDialog = false
                    onUpdatePrefs(null, null, null, null, enterToSend, autoDownload)
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showChatSettingsDialog = false }) { Text("Cancel") } }
        )
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("Choose Theme") },
            text = {
                Column {
                    ThemeMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateTheme(mode.wire)
                                    showThemeDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = currentThemeMode == mode.wire,
                                onClick = {
                                    onUpdateTheme(mode.wire)
                                    showThemeDialog = false
                                }
                            )
                            Text(mode.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showThemeDialog = false }) { Text("Close") } }
        )
    }

    if (showBlockedDialog) {
        AlertDialog(
            onDismissRequest = { showBlockedDialog = false },
            title = { Text("Blocked Contacts") },
            text = {
                if (blockedUsers.isEmpty()) {
                    Text("You have not blocked any contacts.")
                } else {
                    LazyColumn(modifier = Modifier.height(220.dp)) {
                        items(blockedUsers, key = { it.blockedUserId }) { block ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(block.blockedName, style = MaterialTheme.typography.titleSmall)
                                TextButton(onClick = { onUnblockUser(block.blockedUserId) }) {
                                    Text("Unblock")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBlockedDialog = false }) { Text("Close") } }
        )
    }

    if (showStorageDialog) {
        AlertDialog(
            onDismissRequest = { showStorageDialog = false },
            title = { Text("Storage & Cache") },
            text = {
                Text("Local media & voice note cache: ${MediaHelper.formatFileSize(cacheSizeBytes)}.\n\nClearing local cache frees disk space without deleting your Firestore messages.")
            },
            confirmButton = {
                Button(onClick = {
                    onClearCache()
                    showStorageDialog = false
                    Toast.makeText(context, "Cache cleared", Toast.LENGTH_SHORT).show()
                }) { Text("Clear Cache") }
            },
            dismissButton = { TextButton(onClick = { showStorageDialog = false }) { Text("Close") } }
        )
    }

    if (showHelpAboutDialog) {
        AlertDialog(
            onDismissRequest = { showHelpAboutDialog = false },
            icon = { Icon(Icons.Rounded.Info, contentDescription = null) },
            title = { Text("About ZAPP Messenger") },
            text = {
                Text(
                    "ZAPP Messenger v1.0\n\n" +
                        "Built with Kotlin, Jetpack Compose, Material 3, CameraX, Credential Manager, and Cloud Firestore.\n\n" +
                        "Account email: ${myPrivateInfo?.email ?: "Signed in with Google"}",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = { TextButton(onClick = { showHelpAboutDialog = false }) { Text("Close") } }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ZAPP Account?") },
            text = {
                Text("This permanently removes your profile, preferences, and authentication account. This cannot be undone.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete Forever") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(9.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EditProfileDialog(
    profile: UserProfile?,
    privateInfo: UserPrivateInfo?,
    onSave: (String, String, String, String?, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var displayName by remember { mutableStateOf(profile?.displayName.orEmpty()) }
    var username by remember { mutableStateOf(profile?.username.orEmpty()) }
    var about by remember { mutableStateOf(profile?.about.orEmpty()) }
    var phone by remember { mutableStateOf(privateInfo?.phoneNumber.orEmpty()) }
    var photoUrl by remember { mutableStateOf(profile?.photoUrl) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val compressed = MediaHelper.compressImageToDataUri(context, uri)
            if (compressed != null) photoUrl = compressed
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Profile") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Change Profile Photo")
                }
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = about,
                    onValueChange = { about = it },
                    label = { Text("About / Bio") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone Number (Private)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(displayName, username, about, photoUrl, phone) },
                enabled = displayName.trim().isNotEmpty() && username.trim().length >= 2
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PrivacySelectorRow(label: String, current: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PrivacyLevel.entries.forEach { level ->
                FilterChip(
                    selected = current == level.wire,
                    onClick = { onSelect(level.wire) },
                    label = { Text(level.label) }
                )
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChanged: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChanged)
    }
}
