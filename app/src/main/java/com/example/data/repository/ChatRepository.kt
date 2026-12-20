package com.example.data.repository

import com.example.data.firestore.OperationType
import com.example.data.firestore.handleFirestoreError
import com.example.data.model.Chat
import com.example.data.model.ChatMessage
import com.example.data.model.MessageType
import com.example.data.model.serverTime
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing chats.")

    fun observeChats(userId: String): Flow<List<Chat>> = flow {
        val uid = requireUserId()
        if (uid != userId) return@flow
        val path = "chats"
        emitAll(
            db.collection("chats")
                .whereArrayContains("participantUids", userId)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<Chat> { it.pinnedBy.contains(userId) }
                                .thenByDescending { it.lastMessageAt ?: it.updatedAt ?: Timestamp(0, 0) }
                        )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeChat(chatId: String): Flow<Chat?> = flow {
        val uid = requireUserId()
        val path = "chats/$chatId"
        emitAll(
            db.collection("chats").document(chatId)
                .snapshots()
                .map { it.toObject(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeMessages(chatId: String, userId: String, pageSize: Long = 80L): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        if (uid != userId) return@flow
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats").document(chatId).collection("messages")
                .whereArrayContains("participantUids", userId)
                .limit(pageSize)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun getOrCreateDirectChat(
        otherUserId: String,
        otherDisplayName: String,
        otherPhotoUrl: String?,
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val sortedIds = listOf(uid, otherUserId).sorted()
        val chatId = "dm_${sortedIds[0]}_${sortedIds[1]}"
        val path = "chats/$chatId"
        return try {
            val docRef = db.collection("chats").document(chatId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "chatType" to "direct",
                    "title" to otherDisplayName.take(80),
                    "photoUrl" to otherPhotoUrl?.take(350000),
                    "participantUids" to sortedIds,
                    "lastMessageText" to "",
                    "lastMessageSenderId" to uid,
                    "lastMessageType" to MessageType.TEXT.wire,
                    "lastMessageAt" to serverTime(),
                    "pinnedBy" to emptyList<String>(),
                    "archivedBy" to emptyList<String>(),
                    "mutedBy" to emptyList<String>(),
                    "typingUids" to emptyList<String>(),
                    "unreadCounts" to emptyMap<String, Long>(),
                    "createdBy" to uid,
                    "createdAt" to serverTime(),
                    "updatedAt" to serverTime(),
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun getChatOnce(chatId: String): Chat? {
        val uid = auth.currentUser?.uid ?: return null
        return try {
            db.collection("chats").document(chatId).get().await()
                .toObject(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "chats/$chatId")
            null
        }
    }

    suspend fun sendMessage(
        chat: Chat,
        senderName: String,
        text: String,
        messageType: MessageType = MessageType.TEXT,
        mediaUrl: String? = null,
        mediaName: String? = null,
        mediaSizeBytes: Long? = null,
        replyToMessageId: String? = null,
        replyToPreview: String? = null,
        forwarded: Boolean = false,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val msgId = "msg_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "chats/${chat.id}/messages/$msgId"
        return try {
            val cleanText = text.trim().take(2000)
            require(cleanText.isNotEmpty() || !mediaUrl.isNullOrBlank() || !mediaName.isNullOrBlank()) {
                "Message cannot be empty"
            }
            val participants = chat.participantUids.ifEmpty { listOf(uid) }
            val msgPayload = mapOf(
                "chatId" to chat.id,
                "senderId" to uid,
                "senderName" to senderName.take(60).ifBlank { "ZAPP User" },
                "participantUids" to participants,
                "text" to cleanText,
                "messageType" to messageType.wire,
                "mediaUrl" to mediaUrl?.take(350000),
                "mediaName" to mediaName?.take(200),
                "mediaSizeBytes" to mediaSizeBytes,
                "replyToMessageId" to replyToMessageId?.take(128),
                "replyToPreview" to replyToPreview?.take(200),
                "forwarded" to forwarded,
                "edited" to false,
                "deletedForEveryone" to false,
                "reactions" to emptyMap<String, String>(),
                "deliveredTo" to listOf(uid),
                "readBy" to listOf(uid),
                "createdAt" to serverTime(),
                "updatedAt" to serverTime(),
            ).filterValues { it != null }

            db.collection("chats").document(chat.id)
                .collection("messages").document(msgId)
                .set(msgPayload).await()

            val previewText = when (messageType) {
                MessageType.IMAGE -> if (cleanText.isNotEmpty()) "Photo: $cleanText" else "Photo"
                MessageType.VIDEO -> if (cleanText.isNotEmpty()) "Video: $cleanText" else "Video"
                MessageType.AUDIO -> "Voice message"
                MessageType.DOCUMENT -> "Document: ${mediaName ?: "Attachment"}"
                MessageType.TEXT -> cleanText
            }.take(500)

            val updatedUnread = chat.unreadCounts.toMutableMap()
            participants.forEach { participant ->
                if (participant != uid) {
                    updatedUnread[participant] = (updatedUnread[participant] ?: 0L) + 1L
                }
            }
            val updatedTyping = chat.typingUids.filter { it != uid }

            db.collection("chats").document(chat.id).update(
                mapOf(
                    "lastMessageText" to previewText,
                    "lastMessageSenderId" to uid,
                    "lastMessageType" to messageType.wire,
                    "lastMessageAt" to serverTime(),
                    "unreadCounts" to updatedUnread,
                    "typingUids" to updatedTyping,
                    "updatedAt" to serverTime(),
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun editMessage(chatId: String, messageId: String, newText: String): Result<Unit> {
        val path = "chats/$chatId/messages/$messageId"
        return try {
            requireUserId()
            val clean = newText.trim().take(2000)
            require(clean.isNotEmpty()) { "Edited message cannot be empty" }
            db.collection("chats").document(chatId).collection("messages").document(messageId)
                .update(
                    mapOf(
                        "text" to clean,
                        "edited" to true,
                        "updatedAt" to serverTime(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessageForEveryone(chatId: String, messageId: String): Result<Unit> {
        val path = "chats/$chatId/messages/$messageId"
        return try {
            requireUserId()
            db.collection("chats").document(chatId).collection("messages").document(messageId)
                .update(
                    mapOf(
                        "text" to "This message was deleted",
                        "deletedForEveryone" to true,
                        "updatedAt" to serverTime(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleReaction(chatId: String, message: ChatMessage, emoji: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "chats/$chatId/messages/${message.id}"
        return try {
            val nextReactions = message.reactions.toMutableMap()
            if (nextReactions[uid] == emoji) {
                nextReactions.remove(uid)
            } else {
                nextReactions[uid] = emoji
            }
            db.collection("chats").document(chatId).collection("messages").document(message.id)
                .update(
                    mapOf(
                        "reactions" to nextReactions,
                        "updatedAt" to serverTime(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markChatAndMessagesRead(
        chat: Chat,
        messages: List<ChatMessage>,
        shareReadReceipt: Boolean,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return try {
            if ((chat.unreadCounts[uid] ?: 0L) > 0L) {
                val updatedUnread = chat.unreadCounts.toMutableMap()
                updatedUnread[uid] = 0L
                db.collection("chats").document(chat.id).update(
                    mapOf(
                        "unreadCounts" to updatedUnread,
                        "updatedAt" to serverTime(),
                    )
                ).await()
            }
            messages.filter { it.senderId != uid && (!it.deliveredTo.contains(uid) || (shareReadReceipt && !it.readBy.contains(uid))) }
                .takeLast(15)
                .forEach { msg ->
                    val nextDelivered = (msg.deliveredTo + uid).distinct()
                    val nextRead = if (shareReadReceipt) (msg.readBy + uid).distinct() else msg.readBy
                    db.collection("chats").document(chat.id).collection("messages").document(msg.id)
                        .update(
                            mapOf(
                                "deliveredTo" to nextDelivered,
                                "readBy" to nextRead,
                                "updatedAt" to serverTime(),
                            )
                        ).await()
                }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/${chat.id}")
            Result.failure(e)
        }
    }

    suspend fun setTyping(chat: Chat, isTyping: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val currentlyTyping = chat.typingUids.contains(uid)
        if (currentlyTyping == isTyping) return Result.success(Unit)
        return try {
            val next = if (isTyping) (chat.typingUids + uid).distinct() else chat.typingUids.filter { it != uid }
            db.collection("chats").document(chat.id).update(
                mapOf(
                    "typingUids" to next,
                    "updatedAt" to serverTime(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleChatFlag(chat: Chat, field: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val currentList = when (field) {
            "pinnedBy" -> chat.pinnedBy
            "archivedBy" -> chat.archivedBy
            "mutedBy" -> chat.mutedBy
            else -> return Result.failure(IllegalArgumentException("Unsupported flag $field"))
        }
        val next = if (currentList.contains(uid)) currentList - uid else (currentList + uid).distinct()
        return try {
            db.collection("chats").document(chat.id).update(
                mapOf(
                    field to next,
                    "updatedAt" to serverTime(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/${chat.id}")
            Result.failure(e)
        }
    }

    suspend fun clearChatHistory(chatId: String, userId: String): Result<Unit> {
        val path = "chats/$chatId/messages"
        return try {
            val uid = requireUserId()
            val msgs = db.collection("chats").document(chatId).collection("messages")
                .whereArrayContains("participantUids", userId)
                .get().await()
            for (doc in msgs.documents) {
                if (doc.getString("senderId") == uid) {
                    doc.reference.delete().await()
                }
            }
            db.collection("chats").document(chatId).update(
                mapOf(
                    "lastMessageText" to "Chat cleared",
                    "updatedAt" to serverTime(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun handleFlowError(error: Throwable, op: OperationType, path: String, uid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
