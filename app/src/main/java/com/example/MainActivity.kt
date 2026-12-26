package com.example

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import coil.Coil
import coil.ImageLoader
import com.example.audio.GameFeedbackHelper
import com.example.audio.VoiceRtcClient
import com.example.data.CloudDeckImageFetcher
import com.example.data.DeckImageStorage
import com.example.data.DeckRepository
import com.example.data.RoomRepository
import com.example.data.SettingsRepository
import com.example.data.ZipDeckImporter
import com.example.model.AudioOutputDevice
import com.example.model.OnlineRoom
import com.example.model.PassPlayStage
import com.example.model.RoomStatus
import com.example.model.WinReason
import com.example.ui.screens.DeckEditorScreen
import com.example.ui.screens.GameplayBoardScreen
import com.example.ui.screens.GuideSheet
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MyDecksScreen
import com.example.ui.screens.OnlineRoomSheet
import com.example.ui.screens.PassCurtainScreen
import com.example.ui.screens.QuestionReplySheet
import com.example.ui.screens.ResultScreen
import com.example.ui.screens.SecretSelectionScreen
import com.example.ui.screens.SettingsSheet
import com.example.ui.theme.WhoColors
import com.example.ui.theme.WhoTheme
import com.example.viewmodel.UiState
import com.example.viewmodel.WhoViewModel
import com.google.firebase.firestore.FirebaseFirestore

private const val ROUTE_HOME = "home"
private const val ROUTE_MY_DECKS = "my_decks"
private const val ROUTE_DECK_EDITOR = "deck_editor"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val db = FirebaseFirestore.getInstance(getString(R.string.firestore_database_id))
        val imageStorage = DeckImageStorage(applicationContext, db, "")
        Coil.setImageLoader(
            ImageLoader.Builder(applicationContext)
                .components {
                    add(CloudDeckImageFetcher.Factory(imageStorage))
                }
                .build()
        )
        setContent {
            WhoTheme {
                WhoRootApp()
            }
        }
    }
}

@Composable
private fun WhoRootApp() {
    val context = LocalContext.current
    val app = context.applicationContext as Application
    val settingsRepository = remember(app) { SettingsRepository(app) }
    val guestSessionId by produceState<String?>(initialValue = null, settingsRepository) {
        value = settingsRepository.getOrCreateGuestId()
    }

    val sessionId = guestSessionId
    if (sessionId == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(WhoColors.LightSurface),
        )
    } else {
        key(sessionId) {
            val viewModel: WhoViewModel = viewModel(
                key = sessionId,
                factory = viewModelFactory {
                    initializer {
                        val db = FirebaseFirestore.getInstance(
                            app.getString(R.string.firestore_database_id)
                        )
                        val imageStorage = DeckImageStorage(app, db, sessionId)
                        WhoViewModel(
                            deckRepository = DeckRepository(db, sessionId, imageStorage),
                            roomRepository = RoomRepository(db, sessionId, imageStorage),
                            settingsRepository = settingsRepository,
                            deckImageStorage = imageStorage,
                            zipDeckImporter = ZipDeckImporter(app, imageStorage),
                            guestSessionId = sessionId,
                        )
                    }
                },
            )
            WhoAppShell(viewModel = viewModel)
        }
    }
}

@Composable
private fun WhoAppShell(
    viewModel: WhoViewModel,
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val feedbackHelper = remember(context) { GameFeedbackHelper(context.applicationContext) }
    val voiceRtcClient = remember(context, feedbackHelper, viewModel.guestSessionId) {
        VoiceRtcClient(
            context = context.applicationContext,
            feedbackHelper = feedbackHelper,
            guestSessionId = viewModel.guestSessionId,
            onSendSignal = { room, type, sdp, sdpMid, sdpMLineIndex ->
                viewModel.sendRtcSignal(room, type, sdp, sdpMid, sdpMLineIndex)
            },
            onLocalSpeakingChanged = { speaking ->
                val currentRoom = (viewModel.onlineRoomState.value as? UiState.Success)?.data
                val meta = viewModel.onlineMeta.value
                if (currentRoom != null &&
                    currentRoom.voiceChatEnabled &&
                    currentRoom.statusEnum == RoomStatus.PLAYING &&
                    speaking != meta.localSpeaking
                ) {
                    viewModel.updateOnlineVoice(
                        room = currentRoom,
                        muted = meta.localMuted,
                        speaking = speaking,
                    )
                }
            },
        )
    }

    DisposableEffect(feedbackHelper, voiceRtcClient) {
        onDispose {
            voiceRtcClient.release()
            feedbackHelper.release()
        }
    }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val activeDeck by viewModel.activeDeck.collectAsStateWithLifecycle()
    val allDecks by viewModel.allDecks.collectAsStateWithLifecycle()
    val customDecksState by viewModel.customDecksState.collectAsStateWithLifecycle()
    val publicDecksState by viewModel.publicDecksState.collectAsStateWithLifecycle()
    val importedDeckDraft by viewModel.importedDeckDraft.collectAsStateWithLifecycle()
    val passPlayState by viewModel.passPlayState.collectAsStateWithLifecycle()
    val onlineMeta by viewModel.onlineMeta.collectAsStateWithLifecycle()
    val onlineRoomState by viewModel.onlineRoomState.collectAsStateWithLifecycle()
    val roomQuestions by viewModel.roomQuestions.collectAsStateWithLifecycle()
    val roomSignals by viewModel.roomSignals.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val audioBlockedNeedsTap by voiceRtcClient.audioBlockedNeedsTap.collectAsStateWithLifecycle()

    var showGuideSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showOnlineSheet by remember { mutableStateOf(false) }
    var showQuestionsSheet by remember { mutableStateOf(false) }
    var initialRoomCode by remember { mutableStateOf(viewModel.generateRoomCode()) }
    var trackedActiveRoomCode by remember { mutableStateOf<String?>(null) }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val onlineRoom: OnlineRoom? = (onlineRoomState as? UiState.Success)?.data
    val inActiveOnlineMatch = onlineRoom != null &&
        onlineRoom.statusEnum != RoomStatus.WAITING &&
        onlineRoom.statusEnum != RoomStatus.CLOSED
    val inPassPlayMatch = passPlayState.stage != PassPlayStage.NONE
    val voiceCallActive = onlineRoom != null &&
        onlineRoom.voiceChatEnabled &&
        onlineRoom.memberUids.size == 2 &&
        (onlineRoom.statusEnum == RoomStatus.PICKING || onlineRoom.statusEnum == RoomStatus.PLAYING)

    LaunchedEffect(
        voiceCallActive,
        onlineRoom?.roomCode,
        onlineRoom?.p2Uid,
        hasMicPermission,
    ) {
        val room = onlineRoom
        if (voiceCallActive && room != null) {
            voiceRtcClient.startOrUpdate(
                room = room,
                hasMicPermission = hasMicPermission,
                localMuted = onlineMeta.localMuted,
                outputDevice = settings.audioOutput,
            )
        } else {
            voiceRtcClient.stop()
        }
    }

    LaunchedEffect(onlineMeta.localMuted, voiceCallActive) {
        if (voiceCallActive) {
            voiceRtcClient.setLocalMuted(onlineMeta.localMuted)
        }
    }

    LaunchedEffect(settings.audioOutput, voiceCallActive) {
        if (voiceCallActive) {
            voiceRtcClient.applyOutputDevice(settings.audioOutput)
        }
    }

    LaunchedEffect(roomSignals, voiceCallActive) {
        if (voiceCallActive) {
            voiceRtcClient.processSignals(roomSignals)
        }
    }

    LaunchedEffect(onlineRoom?.roomCode, onlineRoom?.status, onlineMeta.roomCode) {
        val code = onlineMeta.roomCode
        if (code == null) {
            trackedActiveRoomCode = null
            showQuestionsSheet = false
            return@LaunchedEffect
        }

        if (onlineRoom == null) {
            if (trackedActiveRoomCode == code) {
                // Room vanished unexpectedly while we were inside it (e.g., host cancelled/deleted it)
                trackedActiveRoomCode = null
                showQuestionsSheet = false
                viewModel.handlePeerClosedRoom("Host left the room.")
                showOnlineSheet = true
            }
            return@LaunchedEffect
        }

        if (onlineRoom.statusEnum == RoomStatus.CLOSED) {
            trackedActiveRoomCode = null
            showQuestionsSheet = false
            if (onlineRoom.closedByUid != viewModel.guestSessionId) {
                val msg = if (onlineRoom.closedByUid == onlineRoom.p1Uid) {
                    "Host left the room."
                } else {
                    "Player 2 left the room."
                }
                viewModel.handlePeerClosedRoom(msg, deleteRoomCode = onlineRoom.roomCode)
                showOnlineSheet = true
            }
            return@LaunchedEffect
        }

        trackedActiveRoomCode = onlineRoom.roomCode
        if (onlineRoom.statusEnum != RoomStatus.WAITING) {
            showOnlineSheet = false
        }
        if (onlineRoom.statusEnum == RoomStatus.FINISHED) {
            showQuestionsSheet = false
        }
    }

    LaunchedEffect(actionMessage) {
        val msg = actionMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearActionMessage()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            inPassPlayMatch -> {
                PassAndPlayFlow(
                    viewModel = viewModel,
                    feedbackHelper = feedbackHelper,
                    onOpenGuide = { showGuideSheet = true },
                )
            }

            inActiveOnlineMatch && onlineRoom != null -> {
                val isP1 = onlineRoom.p1Uid == viewModel.guestSessionId
                val playerNumber = if (isP1) 1 else 2

                when (onlineRoom.statusEnum) {
                    RoomStatus.PICKING -> {
                        val mySecretId = if (isP1) onlineRoom.p1SecretId else onlineRoom.p2SecretId
                        val oppSecretId = if (isP1) onlineRoom.p2SecretId else onlineRoom.p1SecretId
                        SecretSelectionScreen(
                            playerNumber = playerNumber,
                            characters = onlineRoom.characters,
                            alreadyLockedCharacterId = mySecretId,
                            waitingForOpponent = !mySecretId.isNullOrBlank() && oppSecretId.isNullOrBlank(),
                            isBusy = onlineMeta.isBusy,
                            onLockSecret = { chosen ->
                                viewModel.lockOnlineSecret(onlineRoom.roomCode, chosen.id)
                            },
                            onBack = { viewModel.leaveOnlineRoom(notifyPeerIfActive = true) },
                        )
                    }

                    RoomStatus.PLAYING -> {
                        val mySecretId = if (isP1) onlineRoom.p1SecretId else onlineRoom.p2SecretId
                        val mySecret = onlineRoom.characters.firstOrNull { it.id == mySecretId }
                        val myFlipped = if (isP1) {
                            onlineRoom.p1FlippedIds.toSet()
                        } else {
                            onlineRoom.p2FlippedIds.toSet()
                        }
                        val oppFlippedCount = if (isP1) {
                            onlineRoom.p2FlippedIds.size
                        } else {
                            onlineRoom.p1FlippedIds.size
                        }
                        val oppLeftCount = (onlineRoom.characters.size - oppFlippedCount).coerceAtLeast(0)
                        val isOppSpeaking = if (isP1) onlineRoom.p2Speaking else onlineRoom.p1Speaking
                        val isOppMuted = if (isP1) onlineRoom.p2Muted else onlineRoom.p1Muted
                        val hasPendingQuestion = roomQuestions.any {
                            it.answer.isBlank() && it.senderUid != viewModel.guestSessionId
                        }

                        GameplayBoardScreen(
                            isOnline = true,
                            playerNumber = playerNumber,
                            characters = onlineRoom.characters,
                            myFlippedIds = myFlipped,
                            oppLeftCount = oppLeftCount,
                            mySecretCharacter = mySecret,
                            guessMode = onlineMeta.guessMode,
                            settings = settings,
                            feedbackHelper = feedbackHelper,
                            voiceChatEnabled = onlineRoom.voiceChatEnabled,
                            isMicMuted = onlineMeta.localMuted,
                            isOpponentSpeaking = isOppSpeaking,
                            isOpponentMuted = isOppMuted,
                            hasPendingQuestion = hasPendingQuestion,
                            isMyTurn = onlineRoom.turnUid == viewModel.guestSessionId,
                            turnLabel = "Turn ${onlineRoom.turnCount}",
                            audioBlockedNeedsTap = audioBlockedNeedsTap,
                            onToggleFlip = { id -> viewModel.toggleOnlineFlip(onlineRoom, id) },
                            onSetGuessMode = { enabled -> viewModel.setOnlineGuessMode(enabled) },
                            onConfirmGuess = { card -> viewModel.confirmOnlineGuess(onlineRoom, card.id) },
                            onEndTurn = { viewModel.endOnlineTurn(onlineRoom) },
                            onOpenQuestions = { showQuestionsSheet = true },
                            onToggleMic = { muted ->
                                if (!muted) {
                                    voiceRtcClient.unlockAudioFromUserGesture(settings.audioOutput)
                                }
                                viewModel.updateOnlineVoice(
                                    room = onlineRoom,
                                    muted = muted,
                                    speaking = !muted && onlineMeta.localSpeaking,
                                )
                            },
                            onSpeakingChanged = { speaking ->
                                val latestRoom = (viewModel.onlineRoomState.value as? UiState.Success)?.data
                                if (latestRoom != null &&
                                    latestRoom.roomCode == onlineRoom.roomCode &&
                                    latestRoom.statusEnum == RoomStatus.PLAYING &&
                                    speaking != onlineMeta.localSpeaking
                                ) {
                                    viewModel.updateOnlineVoice(
                                        room = latestRoom,
                                        muted = onlineMeta.localMuted,
                                        speaking = speaking,
                                    )
                                }
                            },
                            onToggleAudioOutput = { device ->
                                viewModel.setAudioOutput(device)
                                voiceRtcClient.unlockAudioFromUserGesture(device)
                            },
                            onUnlockAudio = {
                                voiceRtcClient.unlockAudioFromUserGesture(settings.audioOutput)
                            },
                            onMicPermissionChanged = { granted ->
                                hasMicPermission = granted
                            },
                            onOpenGuide = { showGuideSheet = true },
                            onExitMatch = { viewModel.leaveOnlineRoom(notifyPeerIfActive = true) },
                        )

                        if (showQuestionsSheet) {
                            QuestionReplySheet(
                                roomCode = onlineRoom.roomCode,
                                playerNumber = playerNumber,
                                currentUserId = viewModel.guestSessionId,
                                questions = roomQuestions,
                                onSendQuestion = { text -> viewModel.askOnlineQuestion(onlineRoom, text) },
                                onAnswerQuestion = { qId, answer ->
                                    viewModel.answerOnlineQuestion(onlineRoom.roomCode, qId, answer)
                                },
                                onDismiss = { showQuestionsSheet = false },
                            )
                        }
                    }

                    RoomStatus.FINISHED -> {
                        val winnerPlayer = if (onlineRoom.winnerUid == onlineRoom.p1Uid) 1 else 2
                        val didIWin = onlineRoom.winnerUid == viewModel.guestSessionId
                        val p1Secret = onlineRoom.characters.firstOrNull { it.id == onlineRoom.p1SecretId }
                        val p2Secret = onlineRoom.characters.firstOrNull { it.id == onlineRoom.p2SecretId }
                        ResultScreen(
                            turnsPlayed = onlineRoom.turnCount,
                            winnerPlayer = winnerPlayer,
                            headline = if (didIWin) "You Win!" else "Opponent Wins!",
                            winReason = onlineRoom.winReasonEnum,
                            p1Secret = p1Secret,
                            p2Secret = p2Secret,
                            onRematch = {
                                viewModel.leaveOnlineRoom(notifyPeerIfActive = false)
                                initialRoomCode = viewModel.generateRoomCode()
                                showOnlineSheet = true
                            },
                            onHome = { viewModel.leaveOnlineRoom(notifyPeerIfActive = false) },
                        )
                    }

                    RoomStatus.WAITING, RoomStatus.CLOSED -> Unit
                }
            }

            else -> {
                NavHost(
                    navController = navController,
                    startDestination = ROUTE_HOME,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    composable(ROUTE_HOME) {
                        HomeScreen(
                            activeDeck = activeDeck,
                            onOpenGuide = { showGuideSheet = true },
                            onOpenSettings = { showSettingsSheet = true },
                            onStartPassAndPlay = { viewModel.startPassPlay(activeDeck) },
                            onOpenOnlineSheet = {
                                if (onlineRoom == null) {
                                    initialRoomCode = viewModel.generateRoomCode()
                                }
                                viewModel.clearOnlineError()
                                showOnlineSheet = true
                            },
                            onOpenMyDecks = { navController.navigate(ROUTE_MY_DECKS) },
                        )
                    }

                    composable(ROUTE_MY_DECKS) {
                        MyDecksScreen(
                            activeDeckId = activeDeck.id,
                            currentGuestId = viewModel.guestSessionId,
                            customDecksState = customDecksState,
                            publicDecksState = publicDecksState,
                            onSelectDeck = { deckId -> viewModel.selectActiveDeck(deckId) },
                            onCreateNewDeck = {
                                viewModel.clearImportedDeckDraft()
                                navController.navigate(ROUTE_DECK_EDITOR)
                            },
                            onEditDeck = { deck ->
                                viewModel.clearImportedDeckDraft()
                                navController.navigate("$ROUTE_DECK_EDITOR?deckId=${deck.id}")
                            },
                            onImportZip = { uri -> viewModel.importZipForNewDeck(uri) },
                            onOpenImportedDeckEditor = {
                                navController.navigate(ROUTE_DECK_EDITOR)
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable(
                        route = "$ROUTE_DECK_EDITOR?deckId={deckId}",
                        arguments = listOf(
                            navArgument("deckId") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            }
                        ),
                    ) { backStackEntry ->
                        val deckId = backStackEntry.arguments?.getString("deckId")
                        val existing = if (deckId != null) {
                            allDecks.firstOrNull { it.id == deckId }
                        } else {
                            null
                        }
                        DeckEditorScreen(
                            existingDeck = existing,
                            importedDraft = if (existing == null) importedDeckDraft else null,
                            onConsumeImportedDraft = { viewModel.clearImportedDeckDraft() },
                            onImportZip = { uri -> viewModel.importZipIntoEditor(uri) },
                            onCompressPickedPhoto = { uri -> viewModel.compressPickedPhoto(uri) },
                            onSaveDeck = { id, name, cards, isPublic ->
                                viewModel.saveDeck(id, name, cards, isPublic)
                            },
                            onDeleteDeck = { id ->
                                viewModel.deleteDeck(id)
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
            }
        }

        if (showGuideSheet) {
            GuideSheet(onDismiss = { showGuideSheet = false })
        }

        if (showSettingsSheet) {
            SettingsSheet(
                settings = settings,
                onDismiss = { showSettingsSheet = false },
                onToggleSoundEffects = viewModel::setSoundEffects,
                onToggleHapticFeedback = viewModel::setHapticFeedback,
                onSelectDefaultGrid = viewModel::setDefaultGridColumns,
                onToggleStartMuted = viewModel::setStartMatchesMuted,
                onSelectMicMode = viewModel::setMicMode,
                onSelectAudioOutput = viewModel::setAudioOutput,
                onClearCustomDecks = viewModel::clearCustomDecks,
                onResetCache = viewModel::resetCache,
            )
        }

        if (showOnlineSheet && !inActiveOnlineMatch) {
            OnlineRoomSheet(
                activeDeck = activeDeck,
                waitingRoom = onlineRoom,
                onlineMeta = onlineMeta,
                initialCode = initialRoomCode,
                onGenerateNewCode = {
                    val fresh = viewModel.generateRoomCode()
                    initialRoomCode = fresh
                    fresh
                },
                onOpenLobby = { code, voiceEnabled ->
                    if (voiceEnabled) {
                        voiceRtcClient.unlockAudioFromUserGesture(AudioOutputDevice.SPEAKER)
                    }
                    viewModel.createOnlineRoom(
                        preferredCode = code,
                        deck = activeDeck,
                        voiceEnabled = voiceEnabled,
                        onCreated = {},
                    )
                },
                onJoinRoom = { code ->
                    voiceRtcClient.unlockAudioFromUserGesture(AudioOutputDevice.SPEAKER)
                    viewModel.joinOnlineRoom(code, onJoined = {})
                },
                onCancelWaitingLobby = {
                    viewModel.leaveOnlineRoom(notifyPeerIfActive = true)
                    showOnlineSheet = false
                },
                onOpenMyDecks = {
                    showOnlineSheet = false
                    if (navController.currentDestination?.route != ROUTE_MY_DECKS) {
                        navController.navigate(ROUTE_MY_DECKS)
                    }
                },
                onClearError = viewModel::clearOnlineError,
                onDismiss = {
                    viewModel.clearOnlineError()
                    showOnlineSheet = false
                },
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        )
    }
}

@Composable
private fun PassAndPlayFlow(
    viewModel: WhoViewModel,
    feedbackHelper: GameFeedbackHelper,
    onOpenGuide: () -> Unit,
) {
    val state by viewModel.passPlayState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val characters = state.deck.characters

    when (state.stage) {
        PassPlayStage.NONE -> Unit

        PassPlayStage.P1_PICK_SECRET -> {
            SecretSelectionScreen(
                playerNumber = 1,
                characters = characters,
                onLockSecret = { chosen -> viewModel.lockPassPlaySecret(chosen.id) },
                onBack = viewModel::exitPassPlay,
            )
        }

        PassPlayStage.CURTAIN_TO_P2_PICK -> {
            PassCurtainScreen(
                targetPlayer = 2,
                badgeLabel = "Setup",
                subtitle = "Keep the screen hidden until Player 2 is ready to pick their secret card.",
                onReady = viewModel::revealPassCurtain,
                onBack = viewModel::exitPassPlay,
            )
        }

        PassPlayStage.P2_PICK_SECRET -> {
            SecretSelectionScreen(
                playerNumber = 2,
                characters = characters,
                onLockSecret = { chosen -> viewModel.lockPassPlaySecret(chosen.id) },
                onBack = viewModel::exitPassPlay,
            )
        }

        PassPlayStage.CURTAIN_TO_P1_TURN -> {
            PassCurtainScreen(
                targetPlayer = 1,
                badgeLabel = "Turn ${state.turnCount}",
                subtitle = "Board is hidden so your secret character and clues stay private.",
                onReady = viewModel::revealPassCurtain,
                onBack = viewModel::exitPassPlay,
            )
        }

        PassPlayStage.CURTAIN_TO_P2_TURN -> {
            PassCurtainScreen(
                targetPlayer = 2,
                badgeLabel = "Turn ${state.turnCount}",
                subtitle = "Board is hidden so your secret character and clues stay private.",
                onReady = viewModel::revealPassCurtain,
                onBack = viewModel::exitPassPlay,
            )
        }

        PassPlayStage.BOARD_ACTIVE -> {
            val isP1 = state.activePlayer == 1
            val mySecretId = if (isP1) state.p1SecretId else state.p2SecretId
            val mySecret = characters.firstOrNull { it.id == mySecretId }
            val myFlipped = if (isP1) state.p1FlippedIds else state.p2FlippedIds
            val oppFlippedCount = if (isP1) state.p2FlippedIds.size else state.p1FlippedIds.size
            val oppLeft = (characters.size - oppFlippedCount).coerceAtLeast(0)

            GameplayBoardScreen(
                isOnline = false,
                playerNumber = state.activePlayer,
                characters = characters,
                myFlippedIds = myFlipped,
                oppLeftCount = oppLeft,
                mySecretCharacter = mySecret,
                guessMode = state.guessMode,
                settings = settings,
                feedbackHelper = feedbackHelper,
                onToggleFlip = viewModel::togglePassPlayFlip,
                onSetGuessMode = viewModel::setPassPlayGuessMode,
                onConfirmGuess = { chosen -> viewModel.confirmPassPlayGuess(chosen.id) },
                onEndTurn = viewModel::endPassPlayTurn,
                onOpenGuide = onOpenGuide,
                onExitMatch = viewModel::exitPassPlay,
            )
        }

        PassPlayStage.RESULT -> {
            val winner = state.winnerPlayer ?: 1
            val p1Secret = characters.firstOrNull { it.id == state.p1SecretId }
            val p2Secret = characters.firstOrNull { it.id == state.p2SecretId }
            ResultScreen(
                turnsPlayed = state.turnCount,
                winnerPlayer = winner,
                headline = "Player $winner Wins!",
                winReason = state.winReason ?: WinReason.CORRECT_GUESS,
                p1Secret = p1Secret,
                p2Secret = p2Secret,
                onRematch = viewModel::rematchPassPlay,
                onHome = viewModel::exitPassPlay,
            )
        }
    }
}
