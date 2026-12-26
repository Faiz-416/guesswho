package com.example.data

import com.example.model.CharacterCard
import com.example.model.Deck
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class DeckRepository(
    private val db: FirebaseFirestore,
    private val guestId: String,
    private val imageStorage: DeckImageStorage,
) {
    private fun requireGuestId(): String {
        require(guestId.isNotBlank() && guestId.startsWith("guest_")) {
            "Guest session is not ready yet."
        }
        return guestId
    }

    fun observeCustomDecks(): Flow<List<Deck>> = flow {
        val uid = guestId
        if (uid.isBlank() || !uid.startsWith("guest_")) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/decks"
        emitAll(
            db.collection("users").document(uid).collection("decks")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Deck::class.java,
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

    fun observePublicDecks(): Flow<List<Deck>> = flow {
        val path = COLLECTION_PUBLIC_DECKS
        emitAll(
            db.collection(COLLECTION_PUBLIC_DECKS)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(PUBLIC_DECK_LIMIT)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Deck::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).map { deck ->
                        deck.copy(
                            userId = deck.authorUid.ifBlank { deck.userId },
                            visibility = VISIBILITY_PUBLIC,
                            builtIn = false,
                        )
                    }.filter { it.characters.size in 12..24 }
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

    suspend fun saveDeck(
        deckId: String?,
        name: String,
        characters: List<CharacterCard>,
        isPublic: Boolean = false,
    ): Result<String> {
        val trimmedName = name.trim().take(24)
        var docPath = "users/$guestId/decks"
        return try {
            val uid = requireGuestId()
            require(trimmedName.isNotEmpty()) { "Deck name cannot be empty." }
            require(characters.isNotEmpty() && characters.size <= 24) {
                "Deck must contain between 1 and 24 characters."
            }
            if (isPublic) {
                require(characters.size in 12..24) {
                    "Public decks require between 12 and 24 characters."
                }
            }

            val finalCards = if (isPublic) {
                imageStorage.ensureCloudImagesForCards(characters)
            } else {
                characters
            }
            val visibility = if (isPublic) VISIBILITY_PUBLIC else VISIBILITY_PRIVATE

            val collection = db.collection("users").document(uid).collection("decks")
            val characterMaps = finalCards.map { it.toMap() }

            val targetDeckId = if (deckId.isNullOrBlank()) {
                val docRef = collection.document()
                docPath = docRef.path
                val payload = mapOf(
                    "userId" to uid,
                    "name" to trimmedName,
                    "characters" to characterMaps,
                    "visibility" to visibility,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
                docRef.id
            } else {
                val docRef = collection.document(deckId)
                docPath = docRef.path
                docRef.update(
                    mapOf(
                        "name" to trimmedName,
                        "characters" to characterMaps,
                        "visibility" to visibility,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                deckId
            }

            val publicRef = db.collection(COLLECTION_PUBLIC_DECKS).document(targetDeckId)
            docPath = publicRef.path
            if (isPublic) {
                val existingPublic = runCatching { publicRef.get().await() }.getOrNull()
                if (existingPublic != null && existingPublic.exists()) {
                    publicRef.update(
                        mapOf(
                            "name" to trimmedName,
                            "characters" to characterMaps,
                            "visibility" to VISIBILITY_PUBLIC,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                } else {
                    publicRef.set(
                        mapOf(
                            "authorUid" to uid,
                            "name" to trimmedName,
                            "characters" to characterMaps,
                            "visibility" to VISIBILITY_PUBLIC,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            } else if (!deckId.isNullOrBlank()) {
                runCatching { publicRef.delete().await() }
            }

            Result.success(targetDeckId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (deckId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            handleFirestoreError(e, op, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteDeck(deckId: String): Result<Unit> {
        var docPath = "users/$guestId/decks/$deckId"
        return try {
            val uid = requireGuestId()
            require(deckId.isNotBlank()) { "Deck ID cannot be blank." }
            val docRef = db.collection("users").document(uid).collection("decks").document(deckId)
            docPath = docRef.path
            docRef.delete().await()
            runCatching { db.collection(COLLECTION_PUBLIC_DECKS).document(deckId).delete().await() }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearAllCustomDecks(): Result<Unit> {
        val path = "users/$guestId/decks"
        return try {
            val uid = requireGuestId()
            val snapshot = db.collection("users").document(uid).collection("decks").get().await()
            if (!snapshot.isEmpty) {
                val batch = db.batch()
                snapshot.documents.forEach { batch.delete(it.reference) }
                batch.commit().await()
                snapshot.documents.forEach { doc ->
                    runCatching { db.collection(COLLECTION_PUBLIC_DECKS).document(doc.id).delete().await() }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val COLLECTION_PUBLIC_DECKS = "public_decks"
        const val VISIBILITY_PUBLIC = "public"
        const val VISIBILITY_PRIVATE = "private"
        private const val PUBLIC_DECK_LIMIT = 40L
    }
}
