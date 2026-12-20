package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties

enum class PrivacyLevel(val wire: String, val label: String) {
    EVERYONE("everyone", "Everyone"),
    CONTACTS("contacts", "My Contacts"),
    NOBODY("nobody", "Nobody");

    companion object {
        fun fromWire(value: String?): PrivacyLevel =
            entries.firstOrNull { it.wire == value } ?: EVERYONE
    }
}

enum class ThemeMode(val wire: String, val label: String) {
    SYSTEM("system", "System default"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromWire(value: String?): ThemeMode =
            entries.firstOrNull { it.wire == value } ?: SYSTEM
    }
}

enum class MessageType(val wire: String) {
    TEXT("text"),
    IMAGE("image"),
    VIDEO("video"),
    AUDIO("audio"),
    DOCUMENT("document");

    companion object {
        fun fromWire(value: String?): MessageType =
            entries.firstOrNull { it.wire == value } ?: TEXT
    }
}

enum class CallType(val wire: String) {
    VOICE("voice"),
    VIDEO("video");

    companion object {
        fun fromWire(value: String?): CallType =
            entries.firstOrNull { it.wire == value } ?: VOICE
    }
}

enum class CallStatus(val wire: String) {
    RINGING("ringing"),
    ACCEPTED("accepted"),
    REJECTED("rejected"),
    ENDED("ended"),
    MISSED("missed");

    companion object {
        fun fromWire(value: String?): CallStatus =
            entries.firstOrNull { it.wire == value } ?: ENDED
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val username: String = "",
    val about: String = "Hey there! I am using ZAPP.",
    val photoUrl: String? = null,
    val avatarColorHex: String = "#00A86B",
    val online: Boolean = false,
    @com.google.firebase.firestore.ServerTimestamp val lastSeen: Timestamp? = null,
    val privacyLastSeen: String = PrivacyLevel.EVERYONE.wire,
    val privacyPhoto: String = PrivacyLevel.EVERYONE.wire,
    val privacyStatus: String = PrivacyLevel.EVERYONE.wire,
    val readReceipts: Boolean = true,
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserPrivateInfo(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String? = null,
    val phoneNumber: String? = null,
    val themeMode: String = ThemeMode.SYSTEM.wire,
    val pushMessages: Boolean = true,
    val pushGroups: Boolean = true,
    val pushCalls: Boolean = true,
    val pushStatus: Boolean = true,
    val enterToSend: Boolean = true,
    val mediaAutoDownload: Boolean = true,
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Chat(
    @DocumentId val id: String = "",
    val chatType: String = "direct",
    val title: String = "",
    val groupId: String? = null,
    val photoUrl: String? = null,
    val participantUids: List<String> = emptyList(),
    val lastMessageText: String = "",
    val lastMessageSenderId: String = "",
    val lastMessageType: String = "text",
    @com.google.firebase.firestore.ServerTimestamp val lastMessageAt: Timestamp? = null,
    val pinnedBy: List<String> = emptyList(),
    val archivedBy: List<String> = emptyList(),
    val mutedBy: List<String> = emptyList(),
    val typingUids: List<String> = emptyList(),
    val unreadCounts: Map<String, Long> = emptyMap(),
    val createdBy: String = "",
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val participantUids: List<String> = emptyList(),
    val text: String = "",
    val messageType: String = "text",
    val mediaUrl: String? = null,
    val mediaName: String? = null,
    val mediaSizeBytes: Long? = null,
    val replyToMessageId: String? = null,
    val replyToPreview: String? = null,
    val forwarded: Boolean = false,
    val edited: Boolean = false,
    val deletedForEveryone: Boolean = false,
    val reactions: Map<String, String> = emptyMap(),
    val deliveredTo: List<String> = emptyList(),
    val readBy: List<String> = emptyList(),
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Group(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val photoUrl: String? = null,
    val chatId: String = "",
    val ownerId: String = "",
    val adminUids: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    val inviteCode: String = "",
    val announcementsOnly: Boolean = false,
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class GroupInvite(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val groupName: String = "",
    val chatId: String = "",
    val ownerId: String = "",
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class GroupMember(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val userId: String = "",
    val displayName: String = "",
    val role: String = "member",
    val memberUids: List<String> = emptyList(),
    @com.google.firebase.firestore.ServerTimestamp val joinedAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class StatusUpdate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "",
    val authorPhotoUrl: String? = null,
    val statusType: String = "text",
    val text: String = "",
    val backgroundColorHex: String = "#00A86B",
    val mediaUrl: String? = null,
    val audience: String = "everyone",
    val allowedViewerUids: List<String> = emptyList(),
    val viewCount: Long = 0L,
    val expiresAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class StatusView(
    @DocumentId val id: String = "",
    val statusId: String = "",
    val statusOwnerId: String = "",
    val viewerId: String = "",
    val viewerName: String = "",
    val reaction: String? = null,
    @com.google.firebase.firestore.ServerTimestamp val viewedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val callerId: String = "",
    val callerName: String = "",
    val calleeId: String = "",
    val calleeName: String = "",
    val participantUids: List<String> = emptyList(),
    val callType: String = "voice",
    val status: String = "ringing",
    val offerSdp: String? = null,
    val answerSdp: String? = null,
    val durationSeconds: Long = 0L,
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class IceCandidateRecord(
    @DocumentId val id: String = "",
    val callId: String = "",
    val senderId: String = "",
    val participantUids: List<String> = emptyList(),
    val sdpMid: String = "0",
    val sdpMLineIndex: Long = 0L,
    val candidate: String = "",
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserBlock(
    @DocumentId val id: String = "",
    val blockerId: String = "",
    val blockedUserId: String = "",
    val blockedName: String = "",
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Report(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val targetType: String = "user",
    val targetId: String = "",
    val reason: String = "",
    val details: String = "",
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class DeviceToken(
    @DocumentId val id: String = "",
    val userId: String = "",
    val token: String = "",
    val platform: String = "android",
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: Timestamp? = null,
)

fun serverTime(): Any = FieldValue.serverTimestamp()
