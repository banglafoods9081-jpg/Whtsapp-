package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.CallSession
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.model.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.UserPickerDialog
import com.example.ui.components.ZappAvatar
import com.example.ui.components.formatDuration
import com.example.ui.components.formatTimestampShort
import com.example.ui.state.UiState

@Composable
fun CallsTabScreen(
    currentUserId: String,
    callsState: UiState<List<CallSession>>,
    directoryUsers: List<UserProfile>,
    onStartCall: (calleeId: String, calleeName: String, callType: CallType) -> Unit,
) {
    val context = LocalContext.current
    var missedOnly by remember { mutableStateOf(false) }
    var showCallPicker by remember { mutableStateOf(false) }
    var pendingCallTarget by remember { mutableStateOf<Pair<UserProfile, CallType>?>(null) }
    var selectedTypeForNewCall by remember { mutableStateOf(CallType.VOICE) }

    val userById = remember(directoryUsers) { directoryUsers.associateBy { it.uid } }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micOk = results[Manifest.permission.RECORD_AUDIO] == true
        val pending = pendingCallTarget
        pendingCallTarget = null
        if (micOk && pending != null) {
            onStartCall(pending.first.uid, pending.first.displayName, pending.second)
        } else if (!micOk) {
            Toast.makeText(context, "Microphone permission is required for ZAPP calls", Toast.LENGTH_SHORT).show()
        }
    }

    fun launchWithPermissions(target: UserProfile, type: CallType) {
        val needed = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (type == CallType.VIDEO) add(Manifest.permission.CAMERA)
        }
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            onStartCall(target.uid, target.displayName, type)
        } else {
            pendingCallTarget = target to type
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !missedOnly,
                    onClick = { missedOnly = false },
                    label = { Text("All Calls") }
                )
                FilterChip(
                    selected = missedOnly,
                    onClick = { missedOnly = true },
                    label = { Text("Missed") }
                )
            }

            when (callsState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                        EmptyStateCard(
                            icon = Icons.Rounded.Call,
                            title = "Could not load calls",
                            subtitle = callsState.message
                        )
                    }
                }
                is UiState.Success -> {
                    val itemsList = remember(callsState.data, missedOnly) {
                        if (!missedOnly) callsState.data
                        else callsState.data.filter {
                            it.status == CallStatus.MISSED.wire ||
                                (it.status == CallStatus.REJECTED.wire && it.calleeId == currentUserId)
                        }
                    }

                    if (itemsList.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                            EmptyStateCard(
                                icon = Icons.Rounded.Call,
                                title = if (missedOnly) "No missed calls" else "No recent calls",
                                subtitle = "Start a voice or video call with any ZAPP contact using Firebase WebRTC signaling.",
                                actionLabel = "New Call",
                                onAction = { showCallPicker = true }
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(itemsList, key = { it.id }) { call ->
                                val isOutgoing = call.callerId == currentUserId
                                val otherUid = if (isOutgoing) call.calleeId else call.callerId
                                val otherName = if (isOutgoing) call.calleeName else call.callerName
                                val otherUser = userById[otherUid]
                                val isMissed = call.status == CallStatus.MISSED.wire || call.status == CallStatus.REJECTED.wire
                                val callType = CallType.fromWire(call.callType)

                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 1.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ZappAvatar(
                                            displayName = otherName,
                                            photoUrl = otherUser?.photoUrl,
                                            colorHex = otherUser?.avatarColorHex ?: "#00A86B",
                                            size = 46.dp
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = otherName,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = if (isMissed && !isOutgoing) MaterialTheme.colorScheme.error
                                                else MaterialTheme.colorScheme.onSurface
                                            )
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = when {
                                                        isMissed -> Icons.AutoMirrored.Rounded.CallMissed
                                                        isOutgoing -> Icons.AutoMirrored.Rounded.CallMade
                                                        else -> Icons.AutoMirrored.Rounded.CallReceived
                                                    },
                                                    contentDescription = null,
                                                    tint = if (isMissed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                val durationLabel = if (call.durationSeconds > 0L) " • ${formatDuration(call.durationSeconds)}" else ""
                                                Text(
                                                    text = "${call.status.replaceFirstChar { it.uppercase() }}$durationLabel • ${formatTimestampShort(call.createdAt)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                val target = otherUser ?: UserProfile(uid = otherUid, displayName = otherName)
                                                launchWithPermissions(target, callType)
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (callType == CallType.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.Call,
                                                contentDescription = "Call back",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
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
            onClick = { showCallPicker = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("new_call_fab")
        ) {
            Icon(Icons.Rounded.Call, contentDescription = "Start new call")
        }
    }

    var showContactPicker by remember { mutableStateOf(false) }

    if (showCallPicker) {
        AlertDialog(
            onDismissRequest = { showCallPicker = false },
            title = { Text("New Call") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Select call mode, then pick a contact:")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedTypeForNewCall == CallType.VOICE,
                            onClick = { selectedTypeForNewCall = CallType.VOICE },
                            label = { Text("Voice Call") }
                        )
                        FilterChip(
                            selected = selectedTypeForNewCall == CallType.VIDEO,
                            onClick = { selectedTypeForNewCall = CallType.VIDEO },
                            label = { Text("Video Call") }
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showCallPicker = false
                    showContactPicker = true
                }) {
                    Text("Choose Contact")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCallPicker = false }) { Text("Cancel") }
            }
        )
    }

    if (showContactPicker) {
        UserPickerDialog(
            title = if (selectedTypeForNewCall == CallType.VIDEO) "Start Video Call" else "Start Voice Call",
            users = directoryUsers.filter { it.uid != currentUserId },
            onSelect = { user ->
                showContactPicker = false
                launchWithPermissions(user, selectedTypeForNewCall)
            },
            onDismiss = { showContactPicker = false }
        )
    }
}

@Composable
fun ActiveCallOverlay(
    call: CallSession,
    currentUserId: String,
    elapsedSeconds: Long,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onEnd: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }

    var isMuted by remember { mutableStateOf(false) }
    var isSpeakerOn by remember { mutableStateOf(call.callType == CallType.VIDEO.wire) }
    var useFrontCamera by remember { mutableStateOf(true) }

    val isIncomingRinging = call.status == CallStatus.RINGING.wire && call.calleeId == currentUserId
    val isVideo = call.callType == CallType.VIDEO.wire
    val peerName = if (call.callerId == currentUserId) call.calleeName else call.callerName

    val hasCameraPermission = remember(context) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }

    LaunchedEffect(isMuted, isSpeakerOn) {
        try {
            audioManager?.isMicrophoneMute = isMuted
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = isSpeakerOn
        } catch (_: Exception) {
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                audioManager?.isMicrophoneMute = false
                @Suppress("DEPRECATION")
                audioManager?.isSpeakerphoneOn = false
            } catch (_: Exception) {
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF061913), Color(0xFF0B2A20), Color(0xFF07130F))
                )
            )
            .safeDrawingPadding()
            .padding(24.dp)
    ) {
        if (isVideo && hasCameraPermission && !isIncomingRinging) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).also { previewView ->
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                        cameraProviderFuture.addListener({
                            try {
                                val cameraProvider = cameraProviderFuture.get()
                                val preview = Preview.Builder().build().apply {
                                    surfaceProvider = previewView.surfaceProvider
                                }
                                val selector = if (useFrontCamera) {
                                    CameraSelector.DEFAULT_FRONT_CAMERA
                                } else {
                                    CameraSelector.DEFAULT_BACK_CAMERA
                                }
                                cameraProvider.unbindAll()
                                cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview)
                            } catch (_: Exception) {
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                    }
                },
                update = { previewView ->
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                    cameraProviderFuture.addListener({
                        try {
                            val cameraProvider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().apply {
                                surfaceProvider = previewView.surfaceProvider
                            }
                            val selector = if (useFrontCamera) {
                                CameraSelector.DEFAULT_FRONT_CAMERA
                            } else {
                                CameraSelector.DEFAULT_BACK_CAMERA
                            }
                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview)
                        } catch (_: Exception) {
                        }
                    }, ContextCompat.getMainExecutor(context))
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(width = 120.dp, height = 165.dp)
                    .clip(RoundedCornerShape(18.dp))
            )
        }

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ZappAvatar(displayName = peerName, photoUrl = null, size = 96.dp)
            Text(
                text = peerName,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )
            Text(
                text = when {
                    isIncomingRinging -> "Incoming ${call.callType} call..."
                    call.status == CallStatus.RINGING.wire -> "Ringing (Signaling SDP ready)..."
                    call.status == CallStatus.ACCEPTED.wire -> "Connected • ${formatDuration(elapsedSeconds)}"
                    else -> call.status
                },
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFFA7F3D0)
            )
            Text(
                text = "WebRTC ICE / SDP via Cloud Firestore",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.65f)
            )
        }

        if (isIncomingRinging) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Button(
                    onClick = onReject,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = CircleShape,
                    modifier = Modifier.height(56.dp)
                ) {
                    Icon(Icons.Rounded.CallEnd, contentDescription = "Decline")
                    Spacer(Modifier.width(8.dp))
                    Text("Decline")
                }
                Button(
                    onClick = onAccept,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00A86B)),
                    shape = CircleShape,
                    modifier = Modifier.height(56.dp)
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = "Accept")
                    Spacer(Modifier.width(8.dp))
                    Text("Accept")
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CallControlButton(
                    icon = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    label = if (isMuted) "Unmute" else "Mute",
                    active = isMuted,
                    onClick = { isMuted = !isMuted }
                )
                CallControlButton(
                    icon = Icons.AutoMirrored.Rounded.VolumeUp,
                    label = if (isSpeakerOn) "Speaker On" else "Speaker",
                    active = isSpeakerOn,
                    onClick = { isSpeakerOn = !isSpeakerOn }
                )
                if (isVideo) {
                    CallControlButton(
                        icon = Icons.Rounded.Cameraswitch,
                        label = "Flip",
                        active = false,
                        onClick = { useFrontCamera = !useFrontCamera }
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(62.dp)
                ) {
                    IconButton(onClick = onEnd) {
                        Icon(Icons.Rounded.CallEnd, contentDescription = "End call", tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun CallControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = CircleShape,
            color = if (active) Color.White else Color.White.copy(alpha = 0.16f),
            modifier = Modifier.size(54.dp)
        ) {
            IconButton(onClick = onClick) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (active) Color(0xFF061913) else Color.White
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White)
    }
}
