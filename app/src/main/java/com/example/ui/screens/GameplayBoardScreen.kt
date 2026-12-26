package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.audio.GameFeedbackHelper
import com.example.model.AudioOutputDevice
import com.example.model.CharacterCard
import com.example.model.MicMode
import com.example.model.SettingsState
import com.example.ui.components.CharacterAvatar
import com.example.ui.theme.WhoColors
import com.example.ui.theme.WhoTextTokens

@Composable
fun GameplayBoardScreen(
    isOnline: Boolean,
    playerNumber: Int,
    characters: List<CharacterCard>,
    myFlippedIds: Set<String>,
    oppLeftCount: Int,
    mySecretCharacter: CharacterCard?,
    guessMode: Boolean,
    settings: SettingsState,
    feedbackHelper: GameFeedbackHelper,
    // Online-specific controls
    voiceChatEnabled: Boolean = false,
    isMicMuted: Boolean = true,
    isOpponentSpeaking: Boolean = false,
    isOpponentMuted: Boolean = false,
    hasPendingQuestion: Boolean = false,
    isMyTurn: Boolean = true,
    turnLabel: String = "Turn 1",
    audioBlockedNeedsTap: Boolean = false,
    onToggleFlip: (String) -> Unit,
    onSetGuessMode: (Boolean) -> Unit,
    onConfirmGuess: (CharacterCard) -> Unit,
    onEndTurn: () -> Unit,
    onOpenQuestions: () -> Unit = {},
    onToggleMic: (Boolean) -> Unit = {},
    onSpeakingChanged: (Boolean) -> Unit = {},
    onToggleAudioOutput: (AudioOutputDevice) -> Unit = {},
    onUnlockAudio: () -> Unit = {},
    onMicPermissionChanged: (Boolean) -> Unit = {},
    onOpenGuide: () -> Unit = {},
    onExitMatch: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var gridColumns by remember(settings.defaultGridColumns) {
        mutableIntStateOf(if (settings.defaultGridColumns == 4) 4 else 3)
    }
    var showSecretOverlay by remember { mutableStateOf(false) }
    var candidateGuess by remember { mutableStateOf<CharacterCard?>(null) }
    var showExitConfirm by remember { mutableStateOf(false) }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        onMicPermissionChanged(granted)
        if (granted) {
            onUnlockAudio()
            onToggleMic(false)
        }
    }

    LaunchedEffect(hasMicPermission) {
        onMicPermissionChanged(hasMicPermission)
    }

    DisposableEffect(Unit) {
        onDispose {
            if (isOnline) onSpeakingChanged(false)
        }
    }

    BackHandler {
        if (candidateGuess != null) {
            candidateGuess = null
        } else if (guessMode) {
            onSetGuessMode(false)
        } else {
            showExitConfirm = true
        }
    }

    val accentColor = if (playerNumber == 1) WhoColors.PlayerOne else WhoColors.PlayerTwo
    val accentSurface = if (playerNumber == 1) WhoColors.PlayerOneSurface else WhoColors.PlayerTwoSurface
    val onAccentSurface = if (playerNumber == 1) WhoColors.OnPlayerOneSurface else WhoColors.OnPlayerTwoSurface
    val onAccent = WhoColors.LightOnPrimary

    val myLeftCount = (characters.size - myFlippedIds.size).coerceAtLeast(0)

    val frameModifier = if (guessMode) {
        Modifier
            .fillMaxSize()
            .background(WhoColors.LightSurface)
            .border(4.dp, accentColor)
            .statusBarsPadding()
            .navigationBarsPadding()
    } else {
        Modifier
            .fillMaxSize()
            .background(WhoColors.LightSurface)
            .statusBarsPadding()
            .navigationBarsPadding()
    }

    Box(modifier = frameModifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Slim Top Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(WhoColors.LightSurface)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(accentColor),
                        )
                        Surface(
                            shape = RoundedCornerShape(9999.dp),
                            color = WhoColors.LightSurfaceContainer,
                        ) {
                            Text(
                                text = "Left: $myLeftCount | Opp: $oppLeftCount",
                                style = WhoTextTokens.MonoSm,
                                color = WhoColors.LightOnSurfaceContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .padding(horizontal = 9.dp, vertical = 6.dp)
                                    .testTag("counter_pill"),
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        // Discreet ? rules button (36dp visual circle inside 48dp touch target)
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable(onClick = onOpenGuide)
                                .testTag("board_guide_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(WhoColors.LightSurfaceCard)
                                    .border(1.dp, WhoColors.LightOutline, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                    contentDescription = "How to play",
                                    tint = WhoColors.LightOnSurface,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        // 3x / 4x toggle (36dp visual circle inside 48dp touch target)
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    gridColumns = if (gridColumns == 3) 4 else 3
                                }
                                .testTag("grid_density_toggle"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(WhoColors.LightSurfaceCard)
                                    .border(1.dp, WhoColors.LightOutline, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${gridColumns}x",
                                    style = WhoTextTokens.MonoSm,
                                    color = WhoColors.LightOnSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }

                        // Hold-to-reveal My Card single-line pill (36dp height inside 48dp touch target)
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .pointerInput(mySecretCharacter?.id) {
                                    detectTapGestures(
                                        onPress = {
                                            showSecretOverlay = true
                                            try {
                                                tryAwaitRelease()
                                            } finally {
                                                showSecretOverlay = false
                                            }
                                        },
                                    )
                                }
                                .testTag("hold_my_card_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(9999.dp))
                                    .background(WhoColors.LightPrimary)
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Visibility,
                                    contentDescription = "Hold to view my card",
                                    tint = WhoColors.LightOnPrimary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "My Card",
                                    style = WhoTextTokens.LabelSm,
                                    color = WhoColors.LightOnPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }

                // Online Mode Voice Chat Strip (matches 6._Gameplay_Board__Guess_Mode_.html)
                if (isOnline) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = WhoColors.LightSurfaceCard,
                        border = BorderStroke(1.dp, WhoColors.LightOutline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val voiceStatusColor = when {
                                    !voiceChatEnabled -> WhoColors.LightMuted
                                    isOpponentSpeaking -> WhoColors.VoiceActive
                                    isOpponentMuted -> WhoColors.LightMuted
                                    else -> WhoColors.PlayerTwo
                                }
                                val voiceStatusBg = when {
                                    !voiceChatEnabled -> WhoColors.LightSurfaceContainer
                                    isOpponentSpeaking -> WhoColors.VoiceActiveSurface
                                    else -> WhoColors.LightSurface
                                }
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(voiceStatusBg)
                                        .border(2.dp, voiceStatusColor, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(voiceStatusColor),
                                    )
                                }
                                Text(
                                    text = when {
                                        !voiceChatEnabled -> "Voice off · $turnLabel"
                                        isOpponentSpeaking -> "Opp speaking"
                                        isOpponentMuted -> "Opp muted · $turnLabel"
                                        else -> if (isMyTurn) "Your turn · $turnLabel" else "Opp turn · $turnLabel"
                                    },
                                    style = WhoTextTokens.LabelSm,
                                    color = WhoColors.LightOnSurface,
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (voiceChatEnabled) {
                                    val isPush = settings.micMode == MicMode.PUSH
                                    val micModifier = if (isPush) {
                                        Modifier
                                            .heightIn(min = 48.dp)
                                            .pointerInput(hasMicPermission) {
                                                detectTapGestures(
                                                    onPress = {
                                                        if (!hasMicPermission) {
                                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                        } else {
                                                            onUnlockAudio()
                                                            onToggleMic(false)
                                                            try {
                                                                tryAwaitRelease()
                                                            } finally {
                                                                onToggleMic(true)
                                                            }
                                                        }
                                                    },
                                                )
                                            }
                                    } else {
                                        Modifier
                                            .heightIn(min = 48.dp)
                                            .clickable {
                                                if (isMicMuted && !hasMicPermission) {
                                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                } else {
                                                    val nextMuted = !isMicMuted
                                                    if (!nextMuted) {
                                                        onUnlockAudio()
                                                    }
                                                    onToggleMic(nextMuted)
                                                }
                                            }
                                    }

                                    Box(
                                        modifier = micModifier.testTag("mic_toggle_button"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(9999.dp))
                                                .background(
                                                    if (!isMicMuted && hasMicPermission) {
                                                        WhoColors.VoiceActive
                                                    } else {
                                                        WhoColors.LightPrimary
                                                    }
                                                )
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                imageVector = if (!isMicMuted && hasMicPermission) {
                                                    Icons.Filled.Mic
                                                } else {
                                                    Icons.Filled.MicOff
                                                },
                                                contentDescription = null,
                                                tint = WhoColors.OnVoiceActive,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = when {
                                                    !hasMicPermission -> "Allow Mic"
                                                    isPush && isMicMuted -> "Hold"
                                                    !isMicMuted -> "Live"
                                                    else -> "Muted"
                                                },
                                                style = WhoTextTokens.LabelSm,
                                                color = WhoColors.OnVoiceActive,
                                            )
                                        }
                                    }

                                    val isSpeaker = settings.audioOutput == AudioOutputDevice.SPEAKER
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(48.dp)
                                            .clickable {
                                                val nextDevice = if (isSpeaker) {
                                                    AudioOutputDevice.EARPIECE
                                                } else {
                                                    AudioOutputDevice.SPEAKER
                                                }
                                                onToggleAudioOutput(nextDevice)
                                                onUnlockAudio()
                                            }
                                            .testTag("audio_output_toggle"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(WhoColors.LightSurface)
                                                .border(1.dp, WhoColors.LightOutline, CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = if (isSpeaker) {
                                                    Icons.AutoMirrored.Filled.VolumeUp
                                                } else {
                                                    Icons.Filled.Hearing
                                                },
                                                contentDescription = "Switch audio output",
                                                tint = WhoColors.LightOnSurface,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                } else if (isMyTurn) {
                                    TextButton(
                                        onClick = onEndTurn,
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text(
                                            text = "End Turn",
                                            style = WhoTextTokens.LabelSm,
                                            color = accentColor,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (voiceChatEnabled && audioBlockedNeedsTap) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { onUnlockAudio() }
                                .testTag("enable_sound_pill"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(9999.dp),
                                color = WhoColors.PlayerTwoSurface,
                                border = BorderStroke(1.dp, WhoColors.PlayerTwo),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = null,
                                        tint = WhoColors.OnPlayerTwoSurface,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = "Tap to enable sound",
                                        style = WhoTextTokens.LabelSm,
                                        color = WhoColors.OnPlayerTwoSurface,
                                    )
                                }
                            }
                        }
                    }
                }

                // Guess Mode Prompt Banner
                if (guessMode) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accentSurface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Tap a card to make your final guess",
                                style = WhoTextTokens.LabelSm,
                                color = onAccentSurface,
                            )
                            Text(
                                text = "FINAL",
                                style = WhoTextTokens.MonoSm,
                                color = accentColor,
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = WhoColors.LightOutline)

            // Character Grid
            LazyVerticalGrid(
                columns = GridCells.Fixed(gridColumns),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(if (gridColumns == 3) 12.dp else 8.dp),
                verticalArrangement = Arrangement.spacedBy(if (gridColumns == 3) 12.dp else 8.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(characters, key = { it.id }) { character ->
                    val isOut = character.id in myFlippedIds
                    val isCandidate = candidateGuess?.id == character.id
                    val cardBg = when {
                        isCandidate -> accentSurface
                        isOut -> WhoColors.Eliminated
                        else -> WhoColors.LightSurfaceCard
                    }
                    val cardBorderColor = if (isCandidate) accentColor else WhoColors.LightOutline
                    val cardBorderWidth = if (isCandidate) 2.dp else 1.dp

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(cardBg)
                            .border(cardBorderWidth, cardBorderColor, RoundedCornerShape(12.dp))
                            .clickable {
                                if (guessMode) {
                                    candidateGuess = character
                                } else {
                                    if (settings.hapticFeedback) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    feedbackHelper.playFlipClick(settings.soundEffects)
                                    onToggleFlip(character.id)
                                }
                            }
                            .padding(if (gridColumns == 3) 8.dp else 6.dp)
                            .testTag("board_card_${character.id}"),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            CharacterAvatar(
                                character = character,
                                eliminated = isOut,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f),
                                cornerRadiusDp = 8,
                            )
                            Text(
                                text = character.name,
                                style = WhoTextTokens.LabelSm.copy(
                                    textDecoration = if (isOut) TextDecoration.LineThrough else TextDecoration.None,
                                ),
                                color = if (isOut) WhoColors.LightMuted else WhoColors.LightOnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Sticky Bottom Dock (Thumb Zone)
            HorizontalDivider(color = WhoColors.LightOutline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(WhoColors.LightSurface)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (isOnline) {
                    OutlinedButton(
                        onClick = onOpenQuestions,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            width = if (hasPendingQuestion) 2.dp else 1.dp,
                            color = if (hasPendingQuestion) accentColor else WhoColors.LightOutline,
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = WhoColors.LightSurfaceCard,
                            contentColor = WhoColors.LightOnSurfaceCard,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("ask_button"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (hasPendingQuestion) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(accentColor),
                                )
                            }
                            Text(
                                text = if (hasPendingQuestion) "Reply" else "Ask",
                                style = WhoTextTokens.LabelLg,
                            )
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            feedbackHelper.playConfirmChime(settings.soundEffects)
                            onEndTurn()
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, WhoColors.LightOutline),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = WhoColors.LightSurfaceCard,
                            contentColor = WhoColors.LightOnSurfaceCard,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("end_turn_button"),
                    ) {
                        Text(
                            text = "End Turn",
                            style = WhoTextTokens.LabelLg,
                        )
                    }
                }

                Button(
                    onClick = { onSetGuessMode(!guessMode) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(2.dp, accentColor),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (guessMode) accentColor else accentSurface,
                        contentColor = if (guessMode) onAccent else onAccentSurface,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("guess_mode_button"),
                ) {
                    Text(
                        text = if (guessMode) "Guessing..." else "Guess",
                        style = WhoTextTokens.LabelLg,
                    )
                }
            }
        }

        // Hold-to-Reveal Secret Card Modal Overlay
        AnimatedVisibility(
            visible = showSecretOverlay && mySecretCharacter != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(WhoColors.LightOnSurface.copy(alpha = 0.5f))
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = WhoColors.LightSurfaceCard,
                    border = BorderStroke(2.dp, accentColor),
                    modifier = Modifier.width(224.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(9999.dp),
                            color = accentSurface,
                        ) {
                            Text(
                                text = "Your Secret Card",
                                style = WhoTextTokens.LabelSm,
                                color = onAccentSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            )
                        }
                        if (mySecretCharacter != null) {
                            CharacterAvatar(
                                character = mySecretCharacter,
                                modifier = Modifier.size(144.dp),
                                cornerRadiusDp = 12,
                            )
                            Text(
                                text = mySecretCharacter.name,
                                style = WhoTextTokens.HeadlineMd,
                                color = WhoColors.LightOnSurface,
                            )
                        }
                    }
                }
            }
        }

        // Confirm Final Guess Dialog
        val target = candidateGuess
        if (target != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(WhoColors.LightOnSurface.copy(alpha = 0.4f))
                    .clickable(enabled = true) { candidateGuess = null }
                    .padding(horizontal = 20.dp, vertical = 28.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = WhoColors.LightSurfaceCard,
                    border = BorderStroke(1.dp, WhoColors.LightOutline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = false) {},
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CharacterAvatar(
                                character = target,
                                modifier = Modifier
                                    .size(64.dp)
                                    .border(1.dp, WhoColors.LightOutline, RoundedCornerShape(12.dp)),
                                cornerRadiusDp = 12,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Guess ${target.name}?",
                                    style = WhoTextTokens.HeadlineMd,
                                    color = WhoColors.LightOnSurface,
                                )
                                Text(
                                    text = "A wrong guess ends the round.",
                                    style = WhoTextTokens.BodyMd,
                                    color = WhoColors.LightMuted,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedButton(
                                onClick = { candidateGuess = null },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, WhoColors.LightOutline),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = WhoColors.LightSurfaceCard,
                                    contentColor = WhoColors.LightOnSurface,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .testTag("cancel_guess_button"),
                            ) {
                                Text("Cancel", style = WhoTextTokens.LabelLg)
                            }
                            Button(
                                onClick = {
                                    val chosen = target
                                    candidateGuess = null
                                    feedbackHelper.playWinChime(settings.soundEffects)
                                    onConfirmGuess(chosen)
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accentColor,
                                    contentColor = WhoColors.LightOnPrimary,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .testTag("confirm_guess_button"),
                            ) {
                                Text("Confirm", style = WhoTextTokens.LabelLg)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            containerColor = WhoColors.LightSurfaceCard,
            title = { Text("Leave Match?", style = WhoTextTokens.HeadlineMd) },
            text = {
                Text(
                    "Your current round progress will be lost.",
                    style = WhoTextTokens.BodyMd,
                    color = WhoColors.LightMuted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExitConfirm = false
                        onExitMatch()
                    },
                ) {
                    Text("Leave", color = WhoColors.Destructive, style = WhoTextTokens.LabelLg)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirm = false }) {
                    Text("Stay", color = WhoColors.LightOnSurface, style = WhoTextTokens.LabelLg)
                }
            },
        )
    }
}
