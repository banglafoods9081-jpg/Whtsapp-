package com.example.data.repository

import com.example.data.firestore.OperationType
import com.example.data.firestore.handleFirestoreError
import com.example.data.model.StatusUpdate
import com.example.data.model.StatusView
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date
import java.util.UUID

class StatusRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing statuses.")

    fun observeActiveStatuses(userId: String): Flow<List<StatusUpdate>> = flow {
        val uid = requireUserId()
        if (uid != userId) return@flow
        val publicFlow = db.collection("statuses")
            .whereEqualTo("audience", "everyone")
            .limit(50)
            .snapshots()
            .map { it.toObjects(StatusUpdate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        val mineFlow = db.collection("statuses")
            .whereEqualTo("userId", userId)
            .limit(50)
            .snapshots()
            .map { it.toObjects(StatusUpdate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        val allowedFlow = db.collection("statuses")
            .whereArrayContains("allowedViewerUids", userId)
            .limit(50)
            .snapshots()
            .map { it.toObjects(StatusUpdate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

        emitAll(
            combine(publicFlow, mineFlow, allowedFlow) { a, b, c ->
                val now = Timestamp.now()
                (a + b + c)
                    .distinctBy { it.id }
                    .filter { status ->
                        val exp = status.expiresAt
                        exp == null || exp > now
                    }
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }.catch { error ->
                handleFlowError(error, OperationType.LIST, "statuses", uid)
                throw error
            }
        )
    }

    fun observeViewsForMyStatuses(userId: String): Flow<List<StatusView>> = flow {
        val uid = requireUserId()
        if (uid != userId) return@flow
        emitAll(
            db.collection("statusViews")
                .whereEqualTo("statusOwnerId", userId)
                .limit(100)
                .snapshots()
                .map { it.toObjects(StatusView::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, "statusViews", uid)
                    throw error
                }
        )
    }

    suspend fun createStatus(
        authorName: String,
        authorPhotoUrl: String?,
        statusType: String,
        text: String,
        backgroundColorHex: String,
        mediaUrl: String?,
        audience: String,
        allowedViewerUids: List<String>,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val statusId = "st_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "statuses/$statusId"
        return try {
            val cleanText = text.trim().take(500)
            require(cleanText.isNotEmpty() || !mediaUrl.isNullOrBlank()) {
                "Status must include text or media"
            }
            val expiresAt = Timestamp(Date(System.currentTimeMillis() + 24L * 60L * 60L * 1000L))
            val payload = mapOf(
                "userId" to uid,
                "authorName" to authorName.take(60).ifBlank { "ZAPP User" },
                "authorPhotoUrl" to authorPhotoUrl?.take(350000),
                "statusType" to statusType,
                "text" to cleanText,
                "backgroundColorHex" to backgroundColorHex.take(16),
                "mediaUrl" to mediaUrl?.take(350000),
                "audience" to audience,
                "allowedViewerUids" to allowedViewerUids.take(50),
                "viewCount" to 0L,
                "expiresAt" to expiresAt,
                "createdAt" to serverTime(),
                "updatedAt" to serverTime(),
            ).filterValues { it != null }
            db.collection("statuses").document(statusId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordStatusView(
        status: StatusUpdate,
        viewerName: String,
        reaction: String? = null,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (status.userId == uid && reaction == null) return Result.success(Unit)
        val viewId = "${status.id}_${uid}"
        val path = "statusViews/$viewId"
        return try {
            val viewRef = db.collection("statusViews").document(viewId)
            val existing = viewRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "statusId" to status.id,
                    "statusOwnerId" to status.userId,
                    "viewerId" to uid,
                    "viewerName" to viewerName.take(60).ifBlank { "ZAPP User" },
                    "reaction" to reaction?.take(16),
                    "viewedAt" to serverTime(),
                ).filterValues { it != null }
                viewRef.set(payload).await()

                if (status.userId != uid) {
                    db.collection("statuses").document(status.id).update(
                        mapOf(
                            "viewCount" to FieldValue.increment(1L),
                            "updatedAt" to serverTime(),
                        )
                    ).await()
                }
            } else if (reaction != null) {
                viewRef.update(
                    mapOf(
                        "reaction" to reaction.take(16),
                        "viewedAt" to serverTime(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStatus(statusId: String): Result<Unit> {
        val path = "statuses/$statusId"
        return try {
            requireUserId()
            db.collection("statuses").document(statusId).delete().await()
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
