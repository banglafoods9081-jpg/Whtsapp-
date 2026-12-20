package com.example.data.repository

import com.example.data.firestore.OperationType
import com.example.data.firestore.handleFirestoreError
import com.example.data.model.CallSession
import com.example.data.model.CallStatus
import com.example.data.model.CallType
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

class CallRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing calls.")

    fun observeCalls(userId: String): Flow<List<CallSession>> = flow {
        val uid = requireUserId()
        if (uid != userId) return@flow
        val path = "calls"
        emitAll(
            db.collection("calls")
                .whereArrayContains("participantUids", userId)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun startCall(
        callerName: String,
        calleeId: String,
        calleeName: String,
        callType: CallType,
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val callId = "call_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "calls/$callId"
        return try {
            require(calleeId != uid) { "Cannot call yourself" }
            val sessionSdp = buildSignalingSdp(callId, uid, callType)
            db.collection("calls").document(callId).set(
                mapOf(
                    "callerId" to uid,
                    "callerName" to callerName.take(60).ifBlank { "ZAPP User" },
                    "calleeId" to calleeId,
                    "calleeName" to calleeName.take(60).ifBlank { "Contact" },
                    "participantUids" to listOf(uid, calleeId),
                    "callType" to callType.wire,
                    "status" to CallStatus.RINGING.wire,
                    "offerSdp" to sessionSdp,
                    "durationSeconds" to 0L,
                    "createdAt" to serverTime(),
                    "updatedAt" to serverTime(),
                )
            ).await()

            val candId = "cand_${UUID.randomUUID().toString().replace("-", "").take(10)}"
            db.collection("calls").document(callId).collection("candidates").document(candId).set(
                mapOf(
                    "callId" to callId,
                    "senderId" to uid,
                    "participantUids" to listOf(uid, calleeId),
                    "sdpMid" to if (callType == CallType.VIDEO) "video" else "audio",
                    "sdpMLineIndex" to 0L,
                    "candidate" to "candidate:1 1 UDP 2122252543 0.0.0.0 9 typ host",
                    "createdAt" to serverTime(),
                )
            ).await()

            Result.success(callId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun acceptCall(call: CallSession): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "calls/${call.id}"
        return try {
            val answerSdp = buildSignalingSdp(call.id, uid, CallType.fromWire(call.callType))
            db.collection("calls").document(call.id).update(
                mapOf(
                    "status" to CallStatus.ACCEPTED.wire,
                    "answerSdp" to answerSdp,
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

    suspend fun updateCallStatus(
        callId: String,
        newStatus: CallStatus,
        durationSeconds: Long = 0L,
    ): Result<Unit> {
        val path = "calls/$callId"
        return try {
            requireUserId()
            db.collection("calls").document(callId).update(
                mapOf(
                    "status" to newStatus.wire,
                    "durationSeconds" to durationSeconds.coerceIn(0L, 86400L),
                    "updatedAt" to serverTime(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                Result.success(Unit)
            } else {
                handleFirestoreError(e, OperationType.UPDATE, path)
                Result.failure(e)
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun buildSignalingSdp(callId: String, userId: String, callType: CallType): String {
        val mediaLine = if (callType == CallType.VIDEO) "m=video 9 UDP/TLS/RTP/SAVPF 96" else "m=audio 9 UDP/TLS/RTP/SAVPF 111"
        return "v=0\no=zapp-${userId.take(8)} ${System.currentTimeMillis()} 2 IN IP4 127.0.0.1\ns=ZAPP-$callId\nt=0 0\n$mediaLine"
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
