package com.example.data.repository

import com.example.data.firestore.OperationType
import com.example.data.firestore.handleFirestoreError
import com.example.data.model.Group
import com.example.data.model.GroupInvite
import com.example.data.model.GroupMember
import com.example.data.model.MessageType
import com.example.data.model.serverTime
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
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

class GroupRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing groups.")

    fun observeGroups(userId: String): Flow<List<Group>> = flow {
        val uid = requireUserId()
        if (uid != userId) return@flow
        val path = "groups"
        emitAll(
            db.collection("groups")
                .whereArrayContains("memberUids", userId)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Group::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeGroupMembers(userId: String): Flow<List<GroupMember>> = flow {
        val uid = requireUserId()
        if (uid != userId) return@flow
        val path = "groupMembers"
        emitAll(
            db.collection("groupMembers")
                .whereArrayContains("memberUids", userId)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(GroupMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun createGroup(
        name: String,
        description: String,
        selectedMemberUids: List<String>,
        memberNames: Map<String, String>,
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val groupId = "grp_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val chatId = "chat_$groupId"
        val inviteCode = "ZAPP${UUID.randomUUID().toString().replace("-", "").take(6).uppercase()}"
        val path = "groups/$groupId"
        return try {
            val cleanName = name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Group name cannot be empty" }
            val allMembers = (listOf(uid) + selectedMemberUids).distinct().take(50)

            db.collection("chats").document(chatId).set(
                mapOf(
                    "chatType" to "group",
                    "title" to cleanName,
                    "groupId" to groupId,
                    "participantUids" to allMembers,
                    "lastMessageText" to "Group \"$cleanName\" created",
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
                )
            ).await()

            db.collection("groups").document(groupId).set(
                mapOf(
                    "name" to cleanName,
                    "description" to description.trim().take(300),
                    "chatId" to chatId,
                    "ownerId" to uid,
                    "adminUids" to listOf(uid),
                    "memberUids" to allMembers,
                    "inviteCode" to inviteCode,
                    "announcementsOnly" to false,
                    "createdAt" to serverTime(),
                    "updatedAt" to serverTime(),
                )
            ).await()

            db.collection("groupInvites").document(inviteCode).set(
                mapOf(
                    "groupId" to groupId,
                    "groupName" to cleanName,
                    "chatId" to chatId,
                    "ownerId" to uid,
                    "createdAt" to serverTime(),
                )
            ).await()

            for (memberUid in allMembers) {
                val memberDocId = "${groupId}_${memberUid}"
                db.collection("groupMembers").document(memberDocId).set(
                    mapOf(
                        "groupId" to groupId,
                        "userId" to memberUid,
                        "displayName" to (memberNames[memberUid] ?: "ZAPP Member").take(60),
                        "role" to if (memberUid == uid) "owner" else "member",
                        "memberUids" to allMembers,
                        "joinedAt" to serverTime(),
                        "updatedAt" to serverTime(),
                    )
                ).await()
            }

            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinGroupByInvite(inviteCode: String, myDisplayName: String): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val code = inviteCode.trim().uppercase()
        val path = "groupInvites/$code"
        return try {
            require(code.length >= 6) { "Enter a valid invite code" }
            val inviteSnap = db.collection("groupInvites").document(code).get().await()
            val invite = inviteSnap.toObject(GroupInvite::class.java)
                ?: return Result.failure(IllegalArgumentException("Invite code not found"))

            val groupRef = db.collection("groups").document(invite.groupId)
            val alreadyJoinedGroup = runCatching {
                groupRef.get().await().toObject(Group::class.java)
            }.getOrNull()

            if (alreadyJoinedGroup != null && alreadyJoinedGroup.memberUids.contains(uid)) {
                return Result.success(alreadyJoinedGroup.chatId)
            }

            groupRef.update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to serverTime(),
                )
            ).await()

            val chatRef = db.collection("chats").document(invite.chatId)
            chatRef.update(
                mapOf(
                    "participantUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to serverTime(),
                )
            ).await()

            val joinedGroup = runCatching {
                groupRef.get().await().toObject(Group::class.java)
            }.getOrNull()
            val memberList = joinedGroup?.memberUids?.ifEmpty { listOf(invite.ownerId, uid) }
                ?: listOf(invite.ownerId, uid)

            db.collection("groupMembers").document("${invite.groupId}_$uid").set(
                mapOf(
                    "groupId" to invite.groupId,
                    "userId" to uid,
                    "displayName" to myDisplayName.take(60).ifBlank { "ZAPP Member" },
                    "role" to "member",
                    "memberUids" to memberList,
                    "joinedAt" to serverTime(),
                    "updatedAt" to serverTime(),
                )
            ).await()

            Result.success(invite.chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateGroupDetails(
        group: Group,
        name: String,
        description: String,
        announcementsOnly: Boolean,
    ): Result<Unit> {
        val path = "groups/${group.id}"
        return try {
            requireUserId()
            val cleanName = name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Group name cannot be empty" }
            db.collection("groups").document(group.id).update(
                mapOf(
                    "name" to cleanName,
                    "description" to description.trim().take(300),
                    "announcementsOnly" to announcementsOnly,
                    "updatedAt" to serverTime(),
                )
            ).await()
            db.collection("chats").document(group.chatId).update(
                mapOf(
                    "title" to cleanName,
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

    suspend fun toggleMemberAdmin(group: Group, targetUserId: String): Result<Unit> {
        val path = "groups/${group.id}"
        return try {
            requireUserId()
            if (targetUserId == group.ownerId) {
                return Result.failure(IllegalArgumentException("Group owner stays an admin"))
            }
            val nextAdmins = if (group.adminUids.contains(targetUserId)) {
                group.adminUids - targetUserId
            } else {
                (group.adminUids + targetUserId).distinct()
            }
            db.collection("groups").document(group.id).update(
                mapOf(
                    "adminUids" to nextAdmins,
                    "updatedAt" to serverTime(),
                )
            ).await()
            db.collection("groupMembers").document("${group.id}_$targetUserId").update(
                mapOf(
                    "role" to if (nextAdmins.contains(targetUserId)) "admin" else "member",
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

    suspend fun removeMember(group: Group, targetUserId: String): Result<Unit> {
        val path = "groups/${group.id}"
        return try {
            requireUserId()
            require(targetUserId != group.ownerId) { "Owner cannot be removed" }
            val nextMembers = group.memberUids.filter { it != targetUserId }
            val nextAdmins = group.adminUids.filter { it != targetUserId }
            db.collection("groups").document(group.id).update(
                mapOf(
                    "memberUids" to nextMembers,
                    "adminUids" to nextAdmins,
                    "updatedAt" to serverTime(),
                )
            ).await()
            db.collection("chats").document(group.chatId).update(
                mapOf(
                    "participantUids" to nextMembers,
                    "updatedAt" to serverTime(),
                )
            ).await()
            db.collection("groupMembers").document("${group.id}_$targetUserId").delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveGroup(group: Group): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "groups/${group.id}"
        return try {
            require(uid != group.ownerId) { "Transfer or delete group instead of leaving as owner" }
            val nextMembers = group.memberUids.filter { it != uid }
            db.collection("groups").document(group.id).update(
                mapOf(
                    "memberUids" to nextMembers,
                    "updatedAt" to serverTime(),
                )
            ).await()
            db.collection("chats").document(group.chatId).update(
                mapOf(
                    "participantUids" to nextMembers,
                    "updatedAt" to serverTime(),
                )
            ).await()
            db.collection("groupMembers").document("${group.id}_$uid").delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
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
