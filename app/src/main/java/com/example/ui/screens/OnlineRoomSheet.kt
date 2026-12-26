package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.Deck
import com.example.model.OnlineRoom
import com.example.model.RoomStatus
import com.example.ui.theme.WhoColors
import com.example.ui.theme.WhoTextTokens
import com.example.viewmodel.OnlineUiMeta
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineRoomSheet(
    activeDeck: Deck,
    waitingRoom: OnlineRoom?,
    onlineMeta: OnlineUiMeta,
    initialCode: String,
    onGenerateNewCode: () -> String,
    onOpenLobby: (code: String, voiceEnabled: Boolean) -> Unit,
    onJoinRoom: (code: String) -> Unit,
    onCancelWaitingLobby: () -> Unit,
    onOpenMyDecks: () -> Unit,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Create, 1 = Join
    var draftCode by remember(initialCode) { mutableStateOf(initialCode) }
    var voiceEnabled by remember { mutableStateOf(true) }
    var copiedFeedback by remember { mutableStateOf(false) }

    val joinChars = remember { mutableStateListOf("", "", "", "") }
    val focusRequesters = remember { List(4) { FocusRequester() } }
    var focusedIndex by remember { mutableIntStateOf(-1) }

    LaunchedEffect(copiedFeedback) {
        if (copiedFeedback) {
            delay(1600)
            copiedFeedback = false
        }
    }

    val dismissAction: () -> Unit = {
        if (waitingRoom != null && waitingRoom.statusEnum == RoomStatus.WAITING) {
            onCancelWaitingLobby()
        } else {
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = dismissAction,
        sheetState = sheetState,
        containerColor = WhoColors.LightSurfaceCard,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 4.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(9999.dp))
                    .background(WhoColors.LightOutline),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Header + Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Play Online",
                    style = WhoTextTokens.HeadlineMd,
                    color = WhoColors.LightOnSurface,
                )
                Surface(
                    onClick = dismissAction,
                    shape = RoundedCornerShape(12.dp),
                    color = WhoColors.LightSurface,
                    border = BorderStroke(1.dp, WhoColors.LightOutline),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("close_online_sheet"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close sheet",
                            tint = WhoColors.LightOnSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            if (waitingRoom != null && waitingRoom.statusEnum == RoomStatus.WAITING) {
                // Waiting Lobby State
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = WhoColors.LightSurface,
                    border = BorderStroke(1.dp, WhoColors.LightOutline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "ROOM CODE",
                            style = WhoTextTokens.LabelSm,
                            color = WhoColors.LightMuted,
                        )
                        Text(
                            text = waitingRoom.roomCode,
                            style = WhoTextTokens.MonoLg,
                            color = WhoColors.LightOnSurface,
                            modifier = Modifier.testTag("waiting_room_code"),
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(waitingRoom.roomCode))
                                    copiedFeedback = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, WhoColors.LightOutline),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = WhoColors.LightSurfaceCard,
                                    contentColor = WhoColors.LightOnSurface,
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("copy_waiting_code_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (copiedFeedback) "Copied" else "Copy",
                                    style = WhoTextTokens.LabelSm,
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = WhoColors.LightSurfaceCard,
                                border = BorderStroke(1.dp, WhoColors.LightOutline),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Style,
                                        contentDescription = null,
                                        tint = WhoColors.LightMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = "${waitingRoom.deckName} (${waitingRoom.characters.size})",
                                        style = WhoTextTokens.LabelSm,
                                        color = WhoColors.LightOnSurface,
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = WhoColors.PlayerOne,
                            strokeWidth = 2.5.dp,
                        )
                        Text(
                            text = "Share this code with a friend. Waiting for Player 2 to join...",
                            style = WhoTextTokens.BodyMd,
                            color = WhoColors.LightMuted,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                OutlinedButton(
                    onClick = onCancelWaitingLobby,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, WhoColors.LightOutline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = WhoColors.LightSurfaceCard,
                        contentColor = WhoColors.Destructive,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .testTag("cancel_lobby_button"),
                ) {
                    Text(text = "Cancel Lobby", style = WhoTextTokens.LabelLg)
                }
            } else {
                // Create / Join Segmented Toggle
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = WhoColors.LightSurface,
                    border = BorderStroke(1.dp, WhoColors.LightOutline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val createSelected = selectedTab == 0
                        Surface(
                            onClick = {
                                selectedTab = 0
                                onClearError()
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = if (createSelected) WhoColors.LightSurfaceCard else WhoColors.LightSurface,
                            border = if (createSelected) BorderStroke(1.dp, WhoColors.LightOutline) else null,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("tab_create_room"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "Create",
                                    style = WhoTextTokens.LabelLg,
                                    color = if (createSelected) WhoColors.LightOnSurface else WhoColors.LightMuted,
                                )
                            }
                        }

                        val joinSelected = selectedTab == 1
                        Surface(
                            onClick = {
                                selectedTab = 1
                                onClearError()
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = if (joinSelected) WhoColors.LightSurfaceCard else WhoColors.LightSurface,
                            border = if (joinSelected) BorderStroke(1.dp, WhoColors.LightOutline) else null,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("tab_join_room"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "Join",
                                    style = WhoTextTokens.LabelLg,
                                    color = if (joinSelected) WhoColors.LightOnSurface else WhoColors.LightMuted,
                                )
                            }
                        }
                    }
                }

                if (onlineMeta.errorMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = WhoColors.PlayerOneSurface,
                        border = BorderStroke(1.dp, WhoColors.PlayerOne),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = onlineMeta.errorMessage,
                            style = WhoTextTokens.BodyMd,
                            color = WhoColors.OnPlayerOneSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }

                if (selectedTab == 0) {
                    // CREATE PANEL
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = WhoColors.LightSurface,
                            border = BorderStroke(1.dp, WhoColors.LightOutline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "ROOM CODE",
                                    style = WhoTextTokens.LabelSm,
                                    color = WhoColors.LightMuted,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = draftCode,
                                        style = WhoTextTokens.MonoLg,
                                        color = WhoColors.LightOnSurface,
                                        modifier = Modifier.testTag("draft_room_code"),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { draftCode = onGenerateNewCode() }
                                            .testTag("refresh_code_button"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = "Generate new room code",
                                            tint = WhoColors.LightMuted,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(draftCode))
                                            copiedFeedback = true
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, WhoColors.LightOutline),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = WhoColors.LightSurfaceCard,
                                            contentColor = WhoColors.LightOnSurface,
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("copy_code_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (copiedFeedback) "Copied" else "Copy",
                                            style = WhoTextTokens.LabelSm,
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = onOpenMyDecks,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, WhoColors.LightOutline),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = WhoColors.LightSurfaceCard,
                                            contentColor = WhoColors.LightOnSurface,
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("sheet_deck_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Style,
                                            contentDescription = null,
                                            tint = WhoColors.LightMuted,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Deck: ${activeDeck.name} (${activeDeck.characters.size}) ▾",
                                            style = WhoTextTokens.LabelSm,
                                        )
                                    }
                                }
                            }
                        }

                        // Pre-match Voice Chat Toggle Row
                        Surface(
                            onClick = { voiceEnabled = !voiceEnabled },
                            shape = RoundedCornerShape(12.dp),
                            color = WhoColors.LightSurface,
                            border = BorderStroke(1.dp, WhoColors.LightOutline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .testTag("prematch_voice_toggle"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = if (voiceEnabled) Icons.Filled.Mic else Icons.Filled.MicOff,
                                        contentDescription = null,
                                        tint = if (voiceEnabled) WhoColors.VoiceActive else WhoColors.LightMuted,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = "Voice Chat",
                                        style = WhoTextTokens.LabelSm,
                                        color = WhoColors.LightOnSurface,
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(9999.dp),
                                    color = if (voiceEnabled) WhoColors.VoiceActive else WhoColors.LightPrimary,
                                ) {
                                    Text(
                                        text = if (voiceEnabled) "On" else "Off",
                                        style = WhoTextTokens.LabelSm,
                                        color = WhoColors.OnVoiceActive,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = { onOpenLobby(draftCode, voiceEnabled) },
                            enabled = !onlineMeta.isBusy && activeDeck.isPlayable,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = WhoColors.LightPrimary,
                                contentColor = WhoColors.LightOnPrimary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .testTag("open_lobby_button"),
                        ) {
                            if (onlineMeta.isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = WhoColors.LightOnPrimary,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Text(text = "Open Lobby", style = WhoTextTokens.LabelLg)
                            }
                        }
                    }
                } else {
                    // JOIN PANEL
                    Column(
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "Enter 4-character room code",
                            style = WhoTextTokens.LabelSm,
                            color = WhoColors.LightMuted,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        ) {
                            for (index in 0..3) {
                                val value = joinChars[index]
                                val isFocused = focusedIndex == index
                                Box(
                                    modifier = Modifier
                                        .size(width = 62.dp, height = 64.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(WhoColors.LightSurface)
                                        .border(
                                            width = if (isFocused) 2.dp else 1.dp,
                                            color = if (isFocused) WhoColors.LightPrimary else WhoColors.LightOutline,
                                            shape = RoundedCornerShape(12.dp),
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    BasicTextField(
                                        value = value,
                                        onValueChange = { raw ->
                                            onClearError()
                                            val filtered = raw.uppercase().filter { it.isLetterOrDigit() }
                                            if (filtered.length >= 2) {
                                                // Paste or multi-character input support
                                                for (offset in 0 until minOf(4 - index, filtered.length)) {
                                                    joinChars[index + offset] = filtered[offset].toString()
                                                }
                                                val target = minOf(3, index + filtered.length)
                                                focusRequesters[target].requestFocus()
                                            } else if (filtered.length == 1) {
                                                joinChars[index] = filtered
                                                if (index < 3) {
                                                    focusRequesters[index + 1].requestFocus()
                                                }
                                            } else {
                                                joinChars[index] = ""
                                            }
                                        },
                                        singleLine = true,
                                        textStyle = WhoTextTokens.MonoLg.copy(
                                            color = WhoColors.LightOnSurface,
                                            textAlign = TextAlign.Center,
                                            letterSpacing = WhoTextTokens.MonoSm.letterSpacing,
                                        ),
                                        cursorBrush = SolidColor(WhoColors.LightPrimary),
                                        keyboardOptions = KeyboardOptions(
                                            capitalization = KeyboardCapitalization.Characters,
                                            imeAction = if (index == 3) ImeAction.Done else ImeAction.Next,
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(focusRequesters[index])
                                            .onFocusChanged { state ->
                                                if (state.isFocused) {
                                                    focusedIndex = index
                                                } else if (focusedIndex == index) {
                                                    focusedIndex = -1
                                                }
                                            }
                                            .onPreviewKeyEvent { event ->
                                                if (event.key == Key.Backspace && joinChars[index].isEmpty() && index > 0) {
                                                    joinChars[index - 1] = ""
                                                    focusRequesters[index - 1].requestFocus()
                                                    true
                                                } else {
                                                    false
                                                }
                                            }
                                            .testTag("join_code_box_$index"),
                                        decorationBox = { innerTextField ->
                                            Box(contentAlignment = Alignment.Center) {
                                                if (value.isEmpty()) {
                                                    Text(
                                                        text = "·",
                                                        style = WhoTextTokens.MonoLg,
                                                        color = WhoColors.LightMuted,
                                                        textAlign = TextAlign.Center,
                                                    )
                                                }
                                                innerTextField()
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        val fullCode = joinChars.joinToString("")
                        Button(
                            onClick = { onJoinRoom(fullCode) },
                            enabled = fullCode.length == 4 && !onlineMeta.isBusy,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = WhoColors.LightPrimary,
                                contentColor = WhoColors.LightOnPrimary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .testTag("join_room_button"),
                        ) {
                            if (onlineMeta.isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = WhoColors.LightOnPrimary,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Text(text = "Join Room", style = WhoTextTokens.LabelLg)
                            }
                        }
                    }
                }
            }
        }
    }
}
