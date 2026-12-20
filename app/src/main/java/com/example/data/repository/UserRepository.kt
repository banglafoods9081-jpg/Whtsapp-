package com.example.data.repository

import android.util.Log
import com.example.data.firestore.OperationType
import com.example.data.firestore.handleFirestoreError
import com.example.data.model.PrivacyLevel
import com.example.data.model.ThemeMode
import com.example.data.model.UserBlock
import com.example.data.model.UserPrivateInfo
import com.example.data.model.UserProfile
import com.example.data.model.serverTime
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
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

class UserRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun observeMyProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        if (uid != userId) return@flow
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeMyPrivateInfo(userId: String): Flow<UserPrivateInfo?> = flow {
        val uid = requireUserId()
        if (uid != userId) return@flow
        val path = "users/$userId/private/prefs"
        emitAll(
            db.collection("users").document(userId).collection("private").document("prefs")
                .snapshots()
                .map { it.toObject(UserPrivateInfo::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeDirectory(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        val path = "users"
        emitAll(
            db.collection("users")
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayName.lowercase() }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeBlockedUsers(userId: String): Flow<List<UserBlock>> = flow {
        val uid = requireUserId()
        if (uid != userId) return@flow
        val path = "userBlocks"
        emitAll(
            db.collection("userBlocks")
                .whereEqualTo("blockerId", userId)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(UserBlock::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun ensureUserInitialized(firebaseUser: FirebaseUser): Result<Unit> {
        val userPath = "users/${firebaseUser.uid}"
        return try {
            val uid = requireUserId()
            check(uid == firebaseUser.uid) { "Authenticated UID mismatch" }

            val userRef = db.collection("users").document(uid)
            val existing = userRef.get().await()
            if (!existing.exists()) {
                val rawName = firebaseUser.displayName?.takeIf { it.isNotBlank() }
                    ?: firebaseUser.email?.substringBefore("@")
                    ?: "ZAPP User"
                val safeDisplayName = rawName.take(60)
                val baseHandle = rawName.lowercase()
                    .replace(Regex("[^a-z0-9_]"), "")
                    .ifBlank { "zapper" }
                    .take(20)
                val handle = "${baseHandle}_${uid.take(4).lowercase()}"

                val palette = listOf("#00A86B", "#0E7490", "#2563EB", "#7C3AED", "#D97706", "#DC2626")
                val colorHex = palette[kotlin.math.abs(uid.hashCode()) % palette.size]

                val publicPayload = mapOf(
                    "uid" to uid,
                    "displayName" to safeDisplayName,
                    "username" to handle,
                    "about" to "Hey there! I am using ZAPP.",
                    "photoUrl" to firebaseUser.photoUrl?.toString()?.take(500),
                    "avatarColorHex" to colorHex,
                    "online" to true,
                    "lastSeen" to serverTime(),
                    "privacyLastSeen" to PrivacyLevel.EVERYONE.wire,
                    "privacyPhoto" to PrivacyLevel.EVERYONE.wire,
                    "privacyStatus" to PrivacyLevel.EVERYONE.wire,
                    "readReceipts" to true,
                    "createdAt" to serverTime(),
                    "updatedAt" to serverTime(),
                ).filterValues { it != null }
                userRef.set(publicPayload).await()
            } else {
                userRef.update(
                    mapOf(
                        "online" to true,
                        "lastSeen" to serverTime(),
                        "updatedAt" to serverTime(),
                    )
                ).await()
            }

            val prefsRef = userRef.collection("private").document("prefs")
            val existingPrefs = prefsRef.get().await()
            if (!existingPrefs.exists()) {
                val prefsPayload = mapOf(
                    "uid" to uid,
                    "email" to firebaseUser.email?.take(200),
                    "phoneNumber" to firebaseUser.phoneNumber?.take(30),
                    "themeMode" to ThemeMode.SYSTEM.wire,
                    "pushMessages" to true,
                    "pushGroups" to true,
                    "pushCalls" to true,
                    "pushStatus" to true,
                    "enterToSend" to true,
                    "mediaAutoDownload" to true,
                    "createdAt" to serverTime(),
                    "updatedAt" to serverTime(),
                ).filterValues { it != null }
                prefsRef.set(prefsPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userPath)
            Result.failure(e)
        }
    }

    suspend fun setOnlinePresence(isOnline: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "online" to isOnline,
                        "lastSeen" to serverTime(),
                        "updatedAt" to serverTime(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("UserRepo", "Presence update skipped: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        displayName: String,
        username: String,
        about: String,
        photoUrl: String?,
        phoneNumber: String?,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val cleanName = displayName.trim().take(60)
            val cleanUser = username.trim().lowercase().replace(Regex("[^a-z0-9_.]"), "").take(32)
            val cleanAbout = about.trim().take(160)
            require(cleanName.isNotEmpty()) { "Display name cannot be empty" }
            require(cleanUser.length >= 2) { "Username must be at least 2 characters" }

            val updates = mutableMapOf<String, Any>(
                "displayName" to cleanName,
                "username" to cleanUser,
                "about" to cleanAbout,
                "updatedAt" to serverTime(),
            )
            if (!photoUrl.isNullOrBlank()) {
                updates["photoUrl"] = photoUrl.take(350000)
            }
            db.collection("users").document(uid).update(updates).await()

            if (phoneNumber != null) {
                db.collection("users").document(uid).collection("private").document("prefs")
                    .update(
                        mapOf(
                            "phoneNumber" to phoneNumber.trim().take(30),
                            "updatedAt" to serverTime(),
                        )
                    ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePrivacySettings(
        privacyLastSeen: String,
        privacyPhoto: String,
        privacyStatus: String,
        readReceipts: Boolean,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "privacyLastSeen" to privacyLastSeen,
                    "privacyPhoto" to privacyPhoto,
                    "privacyStatus" to privacyStatus,
                    "readReceipts" to readReceipts,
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

    suspend fun updatePrivatePreferences(
        themeMode: String? = null,
        pushMessages: Boolean? = null,
        pushGroups: Boolean? = null,
        pushCalls: Boolean? = null,
        pushStatus: Boolean? = null,
        enterToSend: Boolean? = null,
        mediaAutoDownload: Boolean? = null,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/private/prefs"
        return try {
            val updates = mutableMapOf<String, Any>("updatedAt" to serverTime())
            themeMode?.let { updates["themeMode"] = it }
            pushMessages?.let { updates["pushMessages"] = it }
            pushGroups?.let { updates["pushGroups"] = it }
            pushCalls?.let { updates["pushCalls"] = it }
            pushStatus?.let { updates["pushStatus"] = it }
            enterToSend?.let { updates["enterToSend"] = it }
            mediaAutoDownload?.let { updates["mediaAutoDownload"] = it }
            db.collection("users").document(uid).collection("private").document("prefs")
                .update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun blockUser(blockedUserId: String, blockedName: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docId = "${uid}_${blockedUserId}"
        val path = "userBlocks/$docId"
        return try {
            require(blockedUserId != uid) { "Cannot block yourself" }
            db.collection("userBlocks").document(docId).set(
                mapOf(
                    "blockerId" to uid,
                    "blockedUserId" to blockedUserId,
                    "blockedName" to blockedName.take(60),
                    "createdAt" to serverTime(),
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

    suspend fun unblockUser(blockedUserId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docId = "${uid}_${blockedUserId}"
        val path = "userBlocks/$docId"
        return try {
            db.collection("userBlocks").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun submitReport(
        targetType: String,
        targetId: String,
        reason: String,
        details: String,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val reportId = "rep_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "reports/$reportId"
        return try {
            require(reason.trim().length >= 2) { "Please provide a reason" }
            db.collection("reports").document(reportId).set(
                mapOf(
                    "reporterId" to uid,
                    "targetType" to targetType,
                    "targetId" to targetId,
                    "reason" to reason.trim().take(100),
                    "details" to details.trim().take(500),
                    "createdAt" to serverTime(),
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

    suspend fun deleteAccount(): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        return try {
            db.collection("users").document(uid).collection("private").document("prefs").delete().await()
            db.collection("users").document(uid).delete().await()
            user.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid")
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
