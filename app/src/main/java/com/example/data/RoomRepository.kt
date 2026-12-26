package com.example.data

import com.example.model.Deck
import com.example.model.OnlineRoom
import com.example.model.RoomQuestion
import com.example.model.RoomStatus
import com.example.model.RtcSignal
import com.example.model.WinReason
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class RoomRepository(
    private val db: FirebaseFirestore,
    private val guestId: String,
    private val imageStorage: DeckImageStorage,
) {
    private class RoomCodeCollisionException(val cleanupOld: Boolean) : Exception()

    private fun requireGuestId(): String {
        require(guestId.isNotBlank() && guestId.startsWith("guest_")) {
            "Guest session is not initialized."
        }
        return guestId
    }

    private fun freshExpiry(ttlMillis: Long = ACTIVE_ROOM_TTL_MILLIS): Timestamp =
        Timestamp(Date(System.currentTimeMillis() + ttlMillis))

    fun generateRoomCode(): String {
        // Excludes ambiguous characters O/0 and I/1
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(4) {
            repeat(4) { append(alphabet.random()) }
        }
    }

    fun observeRoom(roomCode: String): Flow<OnlineRoom?> = flow {
        val normalized = roomCode.trim().uppercase()
        if (guestId.isBlank() || normalized.length !in 4..6) {
            emit(null)
            return@flow
        }
        val path = "rooms/$normalized"
        emitAll(
            db.collection("rooms").document(normalized)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        OnlineRoom::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeQuestions(roomCode: String): Flow<List<RoomQuestion>> = flow {
        val normalized = roomCode.trim().uppercase()
        if (guestId.isBlank() || normalized.length !in 4..6) {
            emit(emptyList())
            return@flow
        }
        val path = "rooms/$normalized/questions"
        emitAll(
            db.collection("rooms").document(normalized).collection("questions")
                .whereArrayContains("memberUids", guestId)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        RoomQuestion::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRtcSignals(roomCode: String): Flow<List<RtcSignal>> = flow {
        val normalized = roomCode.trim().uppercase()
        if (guestId.isBlank() || normalized.length !in 4..6) {
            emit(emptyList())
            return@flow
        }
        val path = "rooms/$normalized/signals"
        emitAll(
            db.collection("rooms").document(normalized).collection("signals")
                .whereArrayContains("memberUids", guestId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        RtcSignal::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedWith(
                        compareBy<RtcSignal>(
                            { it.createdAt?.seconds ?: 0L },
                            { it.createdAt?.nanoseconds ?: 0 },
                            { it.id },
                        )
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun sendRtcSignal(
        room: OnlineRoom,
        type: String,
        sdp: String,
        sdpMid: String = "",
        sdpMLineIndex: Int = 0,
    ): Result<Unit> {
        val path = "rooms/${room.roomCode}/signals"
        return try {
            val uid = requireGuestId()
            require(room.memberUids.size == 2 && uid in room.memberUids) {
                "Waiting for both players in room."
            }
            val cleanSdp = sdp.take(32768)
            require(cleanSdp.isNotEmpty()) { "Signal payload is empty." }
            val docRef = db.collection("rooms").document(room.roomCode)
                .collection("signals").document()
            docRef.set(
                mapOf(
                    "roomCode" to room.roomCode,
                    "memberUids" to room.memberUids,
                    "senderUid" to uid,
                    "type" to type,
                    "sdp" to cleanSdp,
                    "sdpMid" to sdpMid.take(64),
                    "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 64),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    suspend fun createRoom(
        preferredCode: String,
        deck: Deck,
        voiceChatEnabled: Boolean,
        startMuted: Boolean,
    ): Result<String> {
        val cleanPreferred = preferredCode.trim().uppercase().filter { it.isLetterOrDigit() }
        var lastPath = "rooms/$cleanPreferred"
        return try {
            val uid = requireGuestId()
            require(deck.characters.size in 12..24) {
                "Deck must have between 12 and 24 characters to play online."
            }

            // Ensure all local/device character photos are compressed (<=512px) and uploaded to shared storage
            val syncedCharacters = imageStorage.ensureCloudImagesForCards(deck.characters)

            repeat(MAX_CODE_ATTEMPTS) { attempt ->
                val candidate = if (attempt == 0 && cleanPreferred.length in 4..6) {
                    cleanPreferred
                } else {
                    generateRoomCode()
                }
                lastPath = "rooms/$candidate"
                val docRef = db.collection("rooms").document(candidate)

                try {
                    db.runTransaction { tx ->
                        val existing = tx.get(docRef)
                        if (existing.exists()) {
                            val status = existing.getString("status") ?: ""
                            val expiresAt = existing.getTimestamp("expiresAt")
                            val isExpired = expiresAt != null &&
                                expiresAt.toDate().time <= System.currentTimeMillis()
                            val isInactive = isExpired ||
                                status == RoomStatus.FINISHED.wire ||
                                status == RoomStatus.CLOSED.wire
                            throw RoomCodeCollisionException(cleanupOld = isInactive)
                        }

                        val payload = mapOf(
                            "p1Uid" to uid,
                            "memberUids" to listOf(uid),
                            "deckName" to deck.name.take(24),
                            "characters" to syncedCharacters.map { it.toMap() },
                            "p1FlippedIds" to emptyList<String>(),
                            "p2FlippedIds" to emptyList<String>(),
                            "turnUid" to uid,
                            "turnCount" to 1,
                            "status" to RoomStatus.WAITING.wire,
                            "voiceChatEnabled" to voiceChatEnabled,
                            "p1Muted" to startMuted,
                            "p2Muted" to false,
                            "p1Speaking" to false,
                            "p2Speaking" to false,
                            "expiresAt" to freshExpiry(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                        tx.set(docRef, payload)
                    }.await()
                    return Result.success(candidate)
                } catch (collision: RoomCodeCollisionException) {
                    if (collision.cleanupOld) {
                        deleteRoomAndQuestions(candidate)
                    }
                    // Continue loop to pick a fresh unused code
                }
            }

            throw IllegalStateException("Could not allocate a fresh room code. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, lastPath)
            Result.failure(e)
        }
    }

    suspend fun joinRoom(rawCode: String): Result<String> {
        val code = rawCode.trim().uppercase()
        val path = "rooms/$code"
        var shouldCleanupExpired = false
        return try {
            val uid = requireGuestId()
            require(code.length in 4..6 && code.all { it.isLetterOrDigit() }) {
                "Enter a valid room code."
            }
            val docRef = db.collection("rooms").document(code)
            db.runTransaction { tx ->
                val snapshot = tx.get(docRef)
                if (!snapshot.exists()) {
                    throw IllegalStateException("Room not found or expired.")
                }
                val p1Uid = snapshot.getString("p1Uid") ?: ""
                val p2Uid = snapshot.getString("p2Uid")
                val status = snapshot.getString("status") ?: ""
                val expiresAt = snapshot.getTimestamp("expiresAt")
                val isExpired = expiresAt != null && expiresAt.toDate().time <= System.currentTimeMillis()
                if (isExpired || status == RoomStatus.CLOSED.wire || status == RoomStatus.FINISHED.wire) {
                    shouldCleanupExpired = true
                    throw IllegalStateException("Room not found or expired.")
                }
                if (p1Uid == uid || p2Uid == uid) {
                    return@runTransaction
                }
                if (status != RoomStatus.WAITING.wire || p2Uid != null) {
                    throw IllegalStateException("Room is full.")
                }
                tx.update(
                    docRef,
                    mapOf(
                        "p2Uid" to uid,
                        "memberUids" to listOf(p1Uid, uid),
                        "status" to RoomStatus.PICKING.wire,
                        "expiresAt" to freshExpiry(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }.await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (shouldCleanupExpired) {
                deleteRoomAndQuestions(code)
            }
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun lockSecret(roomCode: String, characterId: String): Result<Unit> {
        val path = "rooms/$roomCode"
        return try {
            val uid = requireGuestId()
            require(characterId.isNotBlank()) { "Pick a secret character first." }
            val docRef = db.collection("rooms").document(roomCode)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) {
                    throw IllegalStateException("Room not found or expired.")
                }
                val status = snap.getString("status") ?: ""
                if (status == RoomStatus.CLOSED.wire || status == RoomStatus.FINISHED.wire) {
                    throw IllegalStateException("Room is no longer active.")
                }
                if (status == RoomStatus.PLAYING.wire) {
                    return@runTransaction
                }
                val p1Uid = snap.getString("p1Uid") ?: ""
                val p2Uid = snap.getString("p2Uid")
                val p1Secret = snap.getString("p1SecretId")
                val p2Secret = snap.getString("p2SecretId")
                val updates = mutableMapOf<String, Any>(
                    "expiresAt" to freshExpiry(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                when (uid) {
                    p1Uid -> {
                        updates["p1SecretId"] = characterId
                        if (!p2Secret.isNullOrBlank()) {
                            updates["status"] = RoomStatus.PLAYING.wire
                        }
                    }
                    p2Uid -> {
                        updates["p2SecretId"] = characterId
                        if (!p1Secret.isNullOrBlank()) {
                            updates["status"] = RoomStatus.PLAYING.wire
                        }
                    }
                    else -> throw IllegalStateException("You are not a member of room $roomCode.")
                }
                tx.update(docRef, updates)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateFlippedIds(room: OnlineRoom, flippedIds: List<String>): Result<Unit> {
        val path = "rooms/${room.roomCode}"
        return try {
            val uid = requireGuestId()
            if (room.statusEnum != RoomStatus.PLAYING) {
                return Result.success(Unit)
            }
            val docRef = db.collection("rooms").document(room.roomCode)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists() || snap.getString("status") != RoomStatus.PLAYING.wire) {
                    return@runTransaction
                }
                val p1 = snap.getString("p1Uid")
                val p2 = snap.getString("p2Uid")
                val field = when (uid) {
                    p1 -> "p1FlippedIds"
                    p2 -> "p2FlippedIds"
                    else -> throw IllegalStateException("Not a member of this room.")
                }
                tx.update(
                    docRef,
                    mapOf(
                        field to flippedIds.take(24),
                        "expiresAt" to freshExpiry(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun endTurn(room: OnlineRoom): Result<Unit> {
        val path = "rooms/${room.roomCode}"
        return try {
            val uid = requireGuestId()
            if (room.statusEnum != RoomStatus.PLAYING || room.turnUid != uid) {
                return Result.success(Unit)
            }
            val docRef = db.collection("rooms").document(room.roomCode)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists() || snap.getString("status") != RoomStatus.PLAYING.wire) {
                    return@runTransaction
                }
                val serverTurnUid = snap.getString("turnUid") ?: ""
                if (serverTurnUid != uid) {
                    return@runTransaction
                }
                val p1 = snap.getString("p1Uid") ?: room.p1Uid
                val p2 = snap.getString("p2Uid") ?: room.p2Uid
                val serverTurnCount = (snap.getLong("turnCount") ?: room.turnCount.toLong()).toInt()
                val nextUid = if (uid == p1) p2 ?: p1 else p1
                tx.update(
                    docRef,
                    mapOf(
                        "turnUid" to nextUid,
                        "turnCount" to (serverTurnCount + 1).coerceAtMost(999),
                        "expiresAt" to freshExpiry(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun makeFinalGuess(room: OnlineRoom, characterId: String): Result<Unit> {
        val path = "rooms/${room.roomCode}"
        return try {
            val uid = requireGuestId()
            if (room.statusEnum != RoomStatus.PLAYING) {
                return Result.success(Unit)
            }
            val docRef = db.collection("rooms").document(room.roomCode)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists() || snap.getString("status") != RoomStatus.PLAYING.wire) {
                    return@runTransaction
                }
                val p1 = snap.getString("p1Uid") ?: room.p1Uid
                val p2 = snap.getString("p2Uid") ?: room.p2Uid
                val oppUid = if (uid == p1) p2 ?: "" else p1
                val oppSecret = if (uid == p1) {
                    snap.getString("p2SecretId")
                } else {
                    snap.getString("p1SecretId")
                }
                val isCorrect = oppSecret == characterId
                val winnerUid = if (isCorrect) uid else oppUid
                val reason = if (isCorrect) WinReason.CORRECT_GUESS.wire else WinReason.WRONG_GUESS.wire
                tx.update(
                    docRef,
                    mapOf(
                        "status" to RoomStatus.FINISHED.wire,
                        "winnerUid" to winnerUid,
                        "winReason" to reason,
                        "guessedCharacterId" to characterId,
                        "expiresAt" to freshExpiry(CLOSED_CLEANUP_TTL_MILLIS),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateVoiceState(room: OnlineRoom, muted: Boolean, speaking: Boolean): Result<Unit> {
        val path = "rooms/${room.roomCode}"
        return try {
            val uid = requireGuestId()
            if (room.statusEnum != RoomStatus.PLAYING) {
                return Result.success(Unit)
            }
            val docRef = db.collection("rooms").document(room.roomCode)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists() || snap.getString("status") != RoomStatus.PLAYING.wire) {
                    return@runTransaction
                }
                val p1 = snap.getString("p1Uid")
                val p2 = snap.getString("p2Uid")
                val updates = when (uid) {
                    p1 -> mapOf(
                        "p1Muted" to muted,
                        "p1Speaking" to speaking,
                        "expiresAt" to freshExpiry(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    p2 -> mapOf(
                        "p2Muted" to muted,
                        "p2Speaking" to speaking,
                        "expiresAt" to freshExpiry(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    else -> return@runTransaction
                }
                tx.update(docRef, updates)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun askQuestion(room: OnlineRoom, text: String): Result<Unit> {
        val cleanText = text.trim().take(160)
        val path = "rooms/${room.roomCode}/questions"
        return try {
            val uid = requireGuestId()
            require(cleanText.isNotEmpty()) { "Question cannot be empty." }
            require(room.memberUids.size == 2 && uid in room.memberUids) {
                "Waiting for opponent to join."
            }
            val docRef = db.collection("rooms").document(room.roomCode).collection("questions").document()
            docRef.set(
                mapOf(
                    "roomCode" to room.roomCode,
                    "memberUids" to room.memberUids,
                    "senderUid" to uid,
                    "text" to cleanText,
                    "answer" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    suspend fun answerQuestion(roomCode: String, questionId: String, answer: String): Result<Unit> {
        val path = "rooms/$roomCode/questions/$questionId"
        return try {
            requireGuestId()
            require(answer == "YES" || answer == "NO") { "Answer must be YES or NO." }
            db.collection("rooms").document(roomCode)
                .collection("questions").document(questionId)
                .update(
                    mapOf(
                        "answer" to answer,
                        "updatedAt" to FieldValue.serverTimestamp(),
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

    suspend fun closeRoom(room: OnlineRoom): Result<Unit> {
        val path = "rooms/${room.roomCode}"
        return try {
            val uid = requireGuestId()
            val docRef = db.collection("rooms").document(room.roomCode)
            var shouldDeleteWaiting = false
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) {
                    return@runTransaction
                }
                val status = snap.getString("status") ?: ""
                val p1 = snap.getString("p1Uid")
                val members = (snap.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
                if (uid !in members) {
                    return@runTransaction
                }
                if (status == RoomStatus.WAITING.wire && p1 == uid) {
                    shouldDeleteWaiting = true
                    return@runTransaction
                }
                if (status in setOf(RoomStatus.WAITING.wire, RoomStatus.PICKING.wire, RoomStatus.PLAYING.wire)) {
                    tx.update(
                        docRef,
                        mapOf(
                            "status" to RoomStatus.CLOSED.wire,
                            "closedByUid" to uid,
                            "expiresAt" to freshExpiry(CLOSED_CLEANUP_TTL_MILLIS),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            }.await()
            if (shouldDeleteWaiting) {
                deleteRoomAndQuestions(room.roomCode)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteWaitingRoom(roomCode: String): Result<Unit> {
        return deleteRoomAndQuestions(roomCode)
    }

    suspend fun deleteRoomAndQuestions(roomCode: String): Result<Unit> {
        val path = "rooms/$roomCode"
        return try {
            requireGuestId()
            val roomRef = db.collection("rooms").document(roomCode)
            val questions = roomRef.collection("questions").get().await()
            val signals = roomRef.collection("signals").get().await()
            if (!questions.isEmpty || !signals.isEmpty) {
                val batch = db.batch()
                questions.documents.forEach { batch.delete(it.reference) }
                signals.documents.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            roomRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private companion object {
        const val MAX_CODE_ATTEMPTS = 10
        const val ACTIVE_ROOM_TTL_MILLIS = 2L * 60L * 60L * 1000L // 2 hours
        const val CLOSED_CLEANUP_TTL_MILLIS = 5L * 60L * 1000L // 5 minutes
    }
}
