package com.example.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DeckImageStorage
import com.example.data.DeckRepository
import com.example.data.RoomRepository
import com.example.data.SettingsRepository
import com.example.data.ZipDeckImporter
import com.example.data.ZipImportResult
import com.example.model.AudioOutputDevice
import com.example.model.CharacterCard
import com.example.model.ClassicDeck
import com.example.model.Deck
import com.example.model.MicMode
import com.example.model.OnlineRoom
import com.example.model.PassPlayStage
import com.example.model.PassPlayState
import com.example.model.RoomQuestion
import com.example.model.RoomStatus
import com.example.model.RtcSignal
import com.example.model.SettingsState
import com.example.model.WinReason
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class OnlineUiMeta(
    val roomCode: String? = null,
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val guessMode: Boolean = false,
    val localMuted: Boolean = false,
    val localSpeaking: Boolean = false,
)

data class ImportedDeckDraft(
    val suggestedName: String,
    val cards: List<CharacterCard>,
    val noticeMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class WhoViewModel(
    private val deckRepository: DeckRepository,
    private val roomRepository: RoomRepository,
    private val settingsRepository: SettingsRepository,
    private val deckImageStorage: DeckImageStorage,
    private val zipDeckImporter: ZipDeckImporter,
    val guestSessionId: String,
) : ViewModel() {

    val settings: StateFlow<SettingsState> = settingsRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = SettingsState(),
        )

    val customDecksState: StateFlow<UiState<List<Deck>>> = deckRepository.observeCustomDecks()
        .map<List<Deck>, UiState<List<Deck>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing decks", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load decks"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    val publicDecksState: StateFlow<UiState<List<Deck>>> = deckRepository.observePublicDecks()
        .map<List<Deck>, UiState<List<Deck>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing public decks", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load public decks"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    val allDecks: StateFlow<List<Deck>> = customDecksState
        .map { state ->
            val custom = (state as? UiState.Success)?.data ?: emptyList()
            listOf(ClassicDeck.deck) + custom
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = listOf(ClassicDeck.deck),
        )

    val activeDeck: StateFlow<Deck> = combine(allDecks, publicDecksState, settings) { decks, pubState, prefs ->
        val publicList = (pubState as? UiState.Success)?.data ?: emptyList()
        val combined = decks + publicList
        val found = combined.firstOrNull { it.id == prefs.selectedDeckId && it.isPlayable }
        found ?: ClassicDeck.deck
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = ClassicDeck.deck,
    )

    private val _importedDeckDraft = MutableStateFlow<ImportedDeckDraft?>(null)
    val importedDeckDraft: StateFlow<ImportedDeckDraft?> = _importedDeckDraft.asStateFlow()

    private val _passPlayState = MutableStateFlow(PassPlayState())
    val passPlayState: StateFlow<PassPlayState> = _passPlayState.asStateFlow()

    private val _onlineMeta = MutableStateFlow(OnlineUiMeta())
    val onlineMeta: StateFlow<OnlineUiMeta> = _onlineMeta.asStateFlow()

    private val activeRoomCodeFlow = _onlineMeta.map { it.roomCode }

    val onlineRoomState: StateFlow<UiState<OnlineRoom?>> = activeRoomCodeFlow
        .flatMapLatest { code ->
            if (code == null) {
                flowOf(UiState.Success(null))
            } else {
                roomRepository.observeRoom(code)
                    .map<OnlineRoom?, UiState<OnlineRoom?>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing room $code", rootError)
                        emit(UiState.Error(rootError.message ?: "Failed to sync online room"))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Success(null),
        )

    val roomQuestions: StateFlow<List<RoomQuestion>> = activeRoomCodeFlow
        .flatMapLatest { code ->
            if (code == null) {
                flowOf(emptyList())
            } else {
                roomRepository.observeQuestions(code)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        Log.w(TAG, "Error observing questions", firestoreError ?: error)
                        emit(emptyList())
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList(),
        )

    val roomSignals: StateFlow<List<RtcSignal>> = activeRoomCodeFlow
        .flatMapLatest { code ->
            if (code == null) {
                flowOf(emptyList())
            } else {
                roomRepository.observeRtcSignals(code)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        Log.w(TAG, "Error observing RTC signals", firestoreError ?: error)
                        emit(emptyList())
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList(),
        )

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    // --- Settings Actions ---
    fun setSoundEffects(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setSoundEffects(enabled) }
    }

    fun setHapticFeedback(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setHapticFeedback(enabled) }
    }

    fun setDefaultGridColumns(cols: Int) {
        viewModelScope.launch { settingsRepository.setDefaultGridColumns(cols) }
    }

    fun setStartMatchesMuted(muted: Boolean) {
        viewModelScope.launch { settingsRepository.setStartMatchesMuted(muted) }
    }

    fun setMicMode(mode: MicMode) {
        viewModelScope.launch { settingsRepository.setMicMode(mode) }
    }

    fun setAudioOutput(output: AudioOutputDevice) {
        viewModelScope.launch { settingsRepository.setAudioOutput(output) }
    }

    fun selectActiveDeck(deckId: String) {
        viewModelScope.launch { settingsRepository.setSelectedDeckId(deckId) }
    }

    fun clearCustomDecks() {
        viewModelScope.launch {
            val res = deckRepository.clearAllCustomDecks()
            if (res.isSuccess) {
                settingsRepository.setSelectedDeckId(ClassicDeck.ID)
                _actionMessage.value = "Custom decks cleared"
            } else {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to clear decks"
            }
        }
    }

    fun resetCache() {
        viewModelScope.launch {
            settingsRepository.resetAll()
            _passPlayState.value = PassPlayState()
            _actionMessage.value = "Settings and local cache reset"
        }
    }

    // --- Deck Editor & ZIP Import Actions ---
    suspend fun compressPickedPhoto(uri: Uri): String? =
        deckImageStorage.saveCompressedUriToLocalFile(uri, prefix = "char")

    suspend fun importZipForNewDeck(uri: Uri): ZipImportResult {
        val result = zipDeckImporter.importFromUri(uri)
        when (result) {
            is ZipImportResult.Success -> {
                val notice = if (result.truncatedOver24) {
                    "Found ${result.totalImagesFound} images in ZIP; kept the first 24."
                } else {
                    null
                }
                _importedDeckDraft.value = ImportedDeckDraft(
                    suggestedName = result.suggestedDeckName,
                    cards = result.cards,
                    noticeMessage = notice,
                )
            }
            is ZipImportResult.Error -> {
                _actionMessage.value = result.message
            }
        }
        return result
    }

    suspend fun importZipIntoEditor(uri: Uri): ZipImportResult =
        zipDeckImporter.importFromUri(uri)

    fun clearImportedDeckDraft() {
        _importedDeckDraft.value = null
    }

    suspend fun saveDeck(
        deckId: String?,
        name: String,
        characters: List<CharacterCard>,
        isPublic: Boolean,
    ): Result<String> {
        val result = deckRepository.saveDeck(deckId, name, characters, isPublic)
        if (result.isFailure) {
            _actionMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Could not save deck"
        }
        return result
    }

    suspend fun deleteDeck(deckId: String): Result<Unit> {
        val result = deckRepository.deleteDeck(deckId)
        if (result.isSuccess && settings.value.selectedDeckId == deckId) {
            settingsRepository.setSelectedDeckId(ClassicDeck.ID)
        } else if (result.isFailure) {
            _actionMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Could not delete deck"
        }
        return result
    }

    // --- Pass & Play Actions ---
    fun startPassPlay(deck: Deck = activeDeck.value) {
        _passPlayState.value = PassPlayState(
            stage = PassPlayStage.P1_PICK_SECRET,
            deck = deck,
            activePlayer = 1,
            turnCount = 1,
        )
    }

    fun lockPassPlaySecret(characterId: String) {
        _passPlayState.update { state ->
            when (state.stage) {
                PassPlayStage.P1_PICK_SECRET -> state.copy(
                    p1SecretId = characterId,
                    stage = PassPlayStage.CURTAIN_TO_P2_PICK,
                )
                PassPlayStage.P2_PICK_SECRET -> state.copy(
                    p2SecretId = characterId,
                    activePlayer = 1,
                    turnCount = 1,
                    stage = PassPlayStage.CURTAIN_TO_P1_TURN,
                )
                else -> state
            }
        }
    }

    fun revealPassCurtain() {
        _passPlayState.update { state ->
            when (state.stage) {
                PassPlayStage.CURTAIN_TO_P2_PICK -> state.copy(
                    activePlayer = 2,
                    stage = PassPlayStage.P2_PICK_SECRET,
                )
                PassPlayStage.CURTAIN_TO_P1_TURN -> state.copy(
                    activePlayer = 1,
                    stage = PassPlayStage.BOARD_ACTIVE,
                )
                PassPlayStage.CURTAIN_TO_P2_TURN -> state.copy(
                    activePlayer = 2,
                    stage = PassPlayStage.BOARD_ACTIVE,
                )
                else -> state
            }
        }
    }

    fun togglePassPlayFlip(characterId: String) {
        _passPlayState.update { state ->
            if (state.activePlayer == 1) {
                val updated = if (characterId in state.p1FlippedIds) {
                    state.p1FlippedIds - characterId
                } else {
                    state.p1FlippedIds + characterId
                }
                state.copy(p1FlippedIds = updated)
            } else {
                val updated = if (characterId in state.p2FlippedIds) {
                    state.p2FlippedIds - characterId
                } else {
                    state.p2FlippedIds + characterId
                }
                state.copy(p2FlippedIds = updated)
            }
        }
    }

    fun endPassPlayTurn() {
        _passPlayState.update { state ->
            val nextPlayer = if (state.activePlayer == 1) 2 else 1
            val nextStage = if (nextPlayer == 2) {
                PassPlayStage.CURTAIN_TO_P2_TURN
            } else {
                PassPlayStage.CURTAIN_TO_P1_TURN
            }
            state.copy(
                activePlayer = nextPlayer,
                turnCount = state.turnCount + 1,
                guessMode = false,
                stage = nextStage,
            )
        }
    }

    fun setPassPlayGuessMode(enabled: Boolean) {
        _passPlayState.update { it.copy(guessMode = enabled) }
    }

    fun confirmPassPlayGuess(characterId: String) {
        _passPlayState.update { state ->
            val targetSecret = if (state.activePlayer == 1) state.p2SecretId else state.p1SecretId
            val isCorrect = characterId == targetSecret
            val winner = if (isCorrect) state.activePlayer else (if (state.activePlayer == 1) 2 else 1)
            val reason = if (isCorrect) WinReason.CORRECT_GUESS else WinReason.WRONG_GUESS
            state.copy(
                guessMode = false,
                winnerPlayer = winner,
                winReason = reason,
                guessedCharacterId = characterId,
                stage = PassPlayStage.RESULT,
            )
        }
    }

    fun rematchPassPlay() {
        val currentDeck = _passPlayState.value.deck
        startPassPlay(currentDeck)
    }

    fun exitPassPlay() {
        _passPlayState.value = PassPlayState()
    }

    // --- Online Room Actions ---
    fun generateRoomCode(): String = roomRepository.generateRoomCode()

    fun clearOnlineError() {
        _onlineMeta.update { it.copy(errorMessage = null) }
    }

    fun createOnlineRoom(
        preferredCode: String,
        deck: Deck,
        voiceEnabled: Boolean,
        onCreated: (String) -> Unit,
    ) {
        viewModelScope.launch {
            if (voiceEnabled) {
                settingsRepository.setAudioOutput(AudioOutputDevice.SPEAKER)
            }
            val startMuted = settings.value.startMatchesMuted
            _onlineMeta.update {
                it.copy(
                    isBusy = true,
                    errorMessage = null,
                    localMuted = startMuted,
                    localSpeaking = false,
                )
            }
            val result = roomRepository.createRoom(
                preferredCode = preferredCode,
                deck = deck,
                voiceChatEnabled = voiceEnabled,
                startMuted = startMuted,
            )
            result.fold(
                onSuccess = { code ->
                    _onlineMeta.update {
                        it.copy(roomCode = code, isBusy = false, errorMessage = null, guessMode = false)
                    }
                    onCreated(code)
                },
                onFailure = { err ->
                    _onlineMeta.update {
                        it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Failed to create room")
                    }
                },
            )
        }
    }

    fun joinOnlineRoom(rawCode: String, onJoined: (String) -> Unit) {
        viewModelScope.launch {
            settingsRepository.setAudioOutput(AudioOutputDevice.SPEAKER)
            val startMuted = settings.value.startMatchesMuted
            _onlineMeta.update {
                it.copy(
                    isBusy = true,
                    errorMessage = null,
                    localMuted = startMuted,
                    localSpeaking = false,
                )
            }
            val result = roomRepository.joinRoom(rawCode)
            result.fold(
                onSuccess = { code ->
                    _onlineMeta.update {
                        it.copy(roomCode = code, isBusy = false, errorMessage = null, guessMode = false)
                    }
                    onJoined(code)
                },
                onFailure = { err ->
                    _onlineMeta.update {
                        it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Room not found or expired.")
                    }
                },
            )
        }
    }

    fun lockOnlineSecret(roomCode: String, characterId: String) {
        viewModelScope.launch {
            _onlineMeta.update { it.copy(isBusy = true, errorMessage = null) }
            val result = roomRepository.lockSecret(roomCode, characterId)
            _onlineMeta.update {
                it.copy(
                    isBusy = false,
                    errorMessage = result.exceptionOrNull()?.localizedMessage,
                )
            }
        }
    }

    fun toggleOnlineFlip(room: OnlineRoom, characterId: String) {
        val currentFlipped = if (guestSessionId == room.p1Uid) room.p1FlippedIds else room.p2FlippedIds
        val updated = if (characterId in currentFlipped) {
            currentFlipped - characterId
        } else {
            currentFlipped + characterId
        }
        viewModelScope.launch {
            val res = roomRepository.updateFlippedIds(room, updated)
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not sync flip"
            }
        }
    }

    fun endOnlineTurn(room: OnlineRoom) {
        _onlineMeta.update { it.copy(guessMode = false) }
        viewModelScope.launch {
            val res = roomRepository.endTurn(room)
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not end turn"
            }
        }
    }

    fun setOnlineGuessMode(enabled: Boolean) {
        _onlineMeta.update { it.copy(guessMode = enabled) }
    }

    fun confirmOnlineGuess(room: OnlineRoom, characterId: String) {
        _onlineMeta.update { it.copy(guessMode = false, isBusy = true) }
        viewModelScope.launch {
            val res = roomRepository.makeFinalGuess(room, characterId)
            _onlineMeta.update { it.copy(isBusy = false) }
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not submit guess"
            }
        }
    }

    fun askOnlineQuestion(room: OnlineRoom, text: String) {
        viewModelScope.launch {
            val res = roomRepository.askQuestion(room, text)
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not send question"
            }
        }
    }

    fun answerOnlineQuestion(roomCode: String, questionId: String, answer: String) {
        viewModelScope.launch {
            val res = roomRepository.answerQuestion(roomCode, questionId, answer)
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not send reply"
            }
        }
    }

    fun updateOnlineVoice(room: OnlineRoom, muted: Boolean, speaking: Boolean) {
        _onlineMeta.update { it.copy(localMuted = muted, localSpeaking = speaking) }
        viewModelScope.launch {
            roomRepository.updateVoiceState(room, muted, speaking)
        }
    }

    fun sendRtcSignal(
        room: OnlineRoom,
        type: String,
        sdp: String,
        sdpMid: String = "",
        sdpMLineIndex: Int = 0,
    ) {
        viewModelScope.launch {
            roomRepository.sendRtcSignal(room, type, sdp, sdpMid, sdpMLineIndex)
        }
    }

    fun leaveOnlineRoom(notifyPeerIfActive: Boolean = true) {
        val code = _onlineMeta.value.roomCode
        val room = (onlineRoomState.value as? UiState.Success)?.data
        _onlineMeta.value = OnlineUiMeta()
        if (code != null && room != null) {
            viewModelScope.launch {
                if (room.statusEnum == RoomStatus.FINISHED || room.statusEnum == RoomStatus.CLOSED) {
                    roomRepository.deleteRoomAndQuestions(code)
                } else if (notifyPeerIfActive) {
                    roomRepository.closeRoom(room)
                }
            }
        }
    }

    fun handlePeerClosedRoom(notice: String, deleteRoomCode: String? = null) {
        _onlineMeta.value = OnlineUiMeta(errorMessage = notice)
        _actionMessage.value = notice
        if (!deleteRoomCode.isNullOrBlank()) {
            viewModelScope.launch {
                roomRepository.deleteRoomAndQuestions(deleteRoomCode)
            }
        }
    }

    private companion object {
        const val TAG = "WhoViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
