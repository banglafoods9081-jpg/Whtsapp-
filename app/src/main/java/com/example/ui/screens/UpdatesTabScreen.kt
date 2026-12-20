package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.model.StatusUpdate
import com.example.data.model.StatusView
import com.example.data.model.UserProfile
import com.example.media.MediaHelper
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ZappAvatar
import com.example.ui.components.formatTimestampShort
import com.example.ui.state.UiState
import kotlinx.coroutines.delay

@Composable
fun UpdatesTabScreen(
    currentUserId: String,
    myProfile: UserProfile?,
    statusesState: UiState<List<StatusUpdate>>,
    myStatusViews: List<StatusView>,
    directoryUsers: List<UserProfile>,
    onPostStatus: (
        statusType: String,
        text: String,
        bgHex: String,
        mediaUrl: String?,
        audience: String,
        allowedViewerUids: List<String>,
    ) -> Unit,
    onViewOrReactStatus: (StatusUpdate, String?) -> Unit,
    onReplyToStatusAuthor: (StatusUpdate, String) -> Unit,
    onDeleteStatus: (String) -> Unit,
) {
    val context = LocalContext.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var viewingStatus by remember { mutableStateOf<StatusUpdate?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        when (statusesState) {
            is UiState.Loading -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
            is UiState.Error -> {
                Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                    EmptyStateCard(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Could not load updates",
                        subtitle = statusesState.message
                    )
                }
            }
            is UiState.Success -> {
                val allStatuses = statusesState.data
                val myStatuses = remember(allStatuses, currentUserId) {
                    allStatuses.filter { it.userId == currentUserId }
                }
                val othersStatuses = remember(allStatuses, currentUserId) {
                    allStatuses.filter { it.userId != currentUserId }
                }

                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (myStatuses.isNotEmpty()) viewingStatus = myStatuses.first()
                                    else showCreateDialog = true
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ZappAvatar(
                                    displayName = myProfile?.displayName ?: "You",
                                    photoUrl = myProfile?.photoUrl,
                                    colorHex = myProfile?.avatarColorHex ?: "#00A86B",
                                    size = 54.dp,
                                    hasStatusRing = myStatuses.isNotEmpty()
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("My Status", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = if (myStatuses.isEmpty()) "Tap to share a 24-hour text or photo update"
                                        else "${myStatuses.size} active update(s) • ${myStatuses.sumOf { it.viewCount }} views",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { showCreateDialog = true }) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Add status")
                                }
                            }
                        }
                    }

                    if (myStatuses.isNotEmpty()) {
                        item {
                            Text(
                                "Your Active Updates",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        items(myStatuses, key = { it.id }) { status ->
                            StatusRowItem(
                                status = status,
                                isMine = true,
                                onClick = { viewingStatus = status },
                                onDelete = { onDeleteStatus(status.id) }
                            )
                        }
                    }

                    item {
                        Text(
                            "Recent Updates",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (othersStatuses.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.AutoAwesome,
                                title = "No recent updates",
                                subtitle = "Status updates disappear automatically after 24 hours. Share yours to kick things off!",
                                actionLabel = "Post Status",
                                onAction = { showCreateDialog = true }
                            )
                        }
                    } else {
                        items(othersStatuses, key = { it.id }) { status ->
                            StatusRowItem(
                                status = status,
                                isMine = false,
                                onClick = {
                                    onViewOrReactStatus(status, null)
                                    viewingStatus = status
                                },
                                onDelete = {}
                            )
                        }
                    }

                    item { Spacer(Modifier.height(72.dp)) }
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
                .testTag("post_status_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Post status")
        }
    }

    if (showCreateDialog) {
        CreateStatusDialog(
            contacts = directoryUsers.filter { it.uid != currentUserId },
            onPickImageFailed = {
                Toast.makeText(context, "Could not process selected photo", Toast.LENGTH_SHORT).show()
            },
            onPost = { type, text, bgHex, mediaUrl, audience, allowed ->
                showCreateDialog = false
                onPostStatus(type, text, bgHex, mediaUrl, audience, allowed)
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    val activeStatus = viewingStatus
    if (activeStatus != null) {
        StatusViewerDialog(
            status = activeStatus,
            isMine = activeStatus.userId == currentUserId,
            views = myStatusViews.filter { it.statusId == activeStatus.id },
            onReact = { emoji ->
                onViewOrReactStatus(activeStatus, emoji)
                Toast.makeText(context, "Reacted with $emoji", Toast.LENGTH_SHORT).show()
            },
            onReply = { replyText ->
                onReplyToStatusAuthor(activeStatus, replyText)
                viewingStatus = null
            },
            onDelete = {
                onDeleteStatus(activeStatus.id)
                viewingStatus = null
            },
            onDismiss = { viewingStatus = null }
        )
    }
}

@Composable
private fun StatusRowItem(
    status: StatusUpdate,
    isMine: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ZappAvatar(
                displayName = status.authorName,
                photoUrl = status.authorPhotoUrl,
                size = 48.dp,
                hasStatusRing = true
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isMine) "My Update" else status.authorName,
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "${status.text.ifBlank { "Photo update" }} • ${formatTimestampShort(status.createdAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            if (isMine) {
                Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(status.viewCount.toString(), style = MaterialTheme.typography.labelMedium)
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete status")
                }
            }
        }
    }
}

@Composable
private fun CreateStatusDialog(
    contacts: List<UserProfile>,
    onPickImageFailed: () -> Unit,
    onPost: (
        statusType: String,
        text: String,
        bgHex: String,
        mediaUrl: String?,
        audience: String,
        allowedViewerUids: List<String>,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val bgPalette = listOf("#00A86B", "#0E7490", "#6D28D9", "#BE123C", "#D97706")
    var selectedBg by remember { mutableStateOf(bgPalette.first()) }
    var text by remember { mutableStateOf("") }
    var mediaDataUri by remember { mutableStateOf<String?>(null) }
    var audience by remember { mutableStateOf("everyone") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val compressed = MediaHelper.compressImageToDataUri(context, uri)
            if (compressed != null) mediaDataUri = compressed
            else onPickImageFailed()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Share 24h Status") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("What's happening?") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    bgPalette.forEach { hex ->
                        val color = Color(android.graphics.Color.parseColor(hex))
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(color)
                                .clickable { selectedBg = hex }
                        ) {
                            if (selectedBg == hex) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                )
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (mediaDataUri != null) "Photo Attached (Tap to change)" else "Attach Photo")
                }
                Text("Privacy", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("everyone" to "Everyone", "contacts" to "Contacts").forEach { (key, label) ->
                        FilterChip(
                            selected = audience == key,
                            onClick = { audience = key },
                            label = { Text(label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val allowed = if (audience == "contacts") contacts.map { it.uid } else emptyList()
                    onPost(
                        if (mediaDataUri != null) "image" else "text",
                        text,
                        selectedBg,
                        mediaDataUri,
                        audience,
                        allowed
                    )
                },
                enabled = text.trim().isNotEmpty() || mediaDataUri != null
            ) { Text("Share") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun StatusViewerDialog(
    status: StatusUpdate,
    isMine: Boolean,
    views: List<StatusView>,
    onReact: (String) -> Unit,
    onReply: (String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var progress by remember { mutableStateOf(0f) }
    var replyText by remember { mutableStateOf("") }

    LaunchedEffect(status.id) {
        progress = 0f
        while (progress < 1f) {
            delay(100L)
            progress += 0.015f
        }
    }

    val bgColor = remember(status.backgroundColorHex) {
        try {
            Color(android.graphics.Color.parseColor(status.backgroundColorHex))
        } catch (_: Exception) {
            Color(0xFF00A86B)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgColor)
                .safeDrawingPadding()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.3f),
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp))
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ZappAvatar(
                        displayName = status.authorName,
                        photoUrl = status.authorPhotoUrl,
                        size = 42.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(status.authorName, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(
                            formatTimestampShort(status.createdAt),
                            color = Color.White.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    if (isMine) {
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Color.White)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        val bmp = remember(status.mediaUrl) { MediaHelper.decodeDataUriBitmap(status.mediaUrl) }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Status photo",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(340.dp)
                                    .clip(RoundedCornerShape(20.dp))
                            )
                        } else if (!status.mediaUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = status.mediaUrl,
                                contentDescription = "Status photo",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(340.dp)
                                    .clip(RoundedCornerShape(20.dp))
                            )
                        }
                        if (status.text.isNotBlank()) {
                            Text(
                                text = status.text,
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                        }
                    }
                }

                if (isMine) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "Viewed by ${status.viewCount} (${views.size} logged)",
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge
                            )
                            views.take(4).forEach { v ->
                                Text(
                                    text = "${v.viewerName} ${v.reaction.orEmpty()}",
                                    color = Color.White.copy(alpha = 0.85f),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            listOf("❤️", "🔥", "😂", "👏", "😮").forEach { emoji ->
                                Text(
                                    text = emoji,
                                    style = MaterialTheme.typography.headlineMedium,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .clickable { onReact(emoji) }
                                        .padding(6.dp)
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = replyText,
                                onValueChange = { replyText = it },
                                placeholder = { Text("Reply privately...", color = Color.White.copy(alpha = 0.7f)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            IconButton(
                                onClick = {
                                    if (replyText.isNotBlank()) onReply(replyText)
                                }
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send reply", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}
