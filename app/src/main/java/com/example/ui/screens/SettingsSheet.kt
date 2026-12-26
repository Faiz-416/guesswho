package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AudioOutputDevice
import com.example.model.MicMode
import com.example.model.SettingsState
import com.example.ui.theme.WhoColors
import com.example.ui.theme.WhoTextTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: SettingsState,
    onDismiss: () -> Unit,
    onToggleSoundEffects: (Boolean) -> Unit,
    onToggleHapticFeedback: (Boolean) -> Unit,
    onSelectDefaultGrid: (Int) -> Unit,
    onToggleStartMuted: (Boolean) -> Unit,
    onSelectMicMode: (MicMode) -> Unit,
    onSelectAudioOutput: (AudioOutputDevice) -> Unit,
    onClearCustomDecks: () -> Unit,
    onResetCache: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showClearDecksConfirm by remember { mutableStateOf(false) }
    var showResetCacheConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = WhoColors.LightSurfaceCard,
        scrimColor = WhoColors.LightOnSurface.copy(alpha = 0.35f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 4.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(WhoColors.LightOutline),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.title_settings),
                    style = WhoTextTokens.HeadlineMd,
                    color = WhoColors.LightOnSurface,
                )
                Surface(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    color = WhoColors.LightSurface,
                    border = BorderStroke(1.dp, WhoColors.LightOutline),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("settings_close_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = WhoColors.LightOnSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // Group 1: Gameplay
            SettingsSection(title = "GAMEPLAY") {
                SettingsSwitchRow(
                    label = "Sound Effects",
                    checked = settings.soundEffects,
                    onCheckedChange = onToggleSoundEffects,
                    testTag = "switch_sound_effects",
                )
                HorizontalDivider(color = WhoColors.LightOutline)
                SettingsSwitchRow(
                    label = "Haptic Feedback",
                    checked = settings.hapticFeedback,
                    onCheckedChange = onToggleHapticFeedback,
                    testTag = "switch_haptic_feedback",
                )
                HorizontalDivider(color = WhoColors.LightOutline)
                SettingsSegmentRow(
                    label = "Default Grid",
                    options = listOf("3-col", "4-col"),
                    selectedIndex = if (settings.defaultGridColumns == 4) 1 else 0,
                    onSelectIndex = { idx -> onSelectDefaultGrid(if (idx == 1) 4 else 3) },
                )
            }

            // Group 2: Voice Chat
            SettingsSection(title = "VOICE CHAT") {
                SettingsSwitchRow(
                    label = "Start Matches Muted",
                    checked = settings.startMatchesMuted,
                    onCheckedChange = onToggleStartMuted,
                    testTag = "switch_start_muted",
                )
                HorizontalDivider(color = WhoColors.LightOutline)
                SettingsSegmentRow(
                    label = "Mic Mode",
                    options = listOf("Open", "Push"),
                    selectedIndex = if (settings.micMode == MicMode.PUSH) 1 else 0,
                    onSelectIndex = { idx ->
                        onSelectMicMode(if (idx == 1) MicMode.PUSH else MicMode.OPEN)
                    },
                )
                HorizontalDivider(color = WhoColors.LightOutline)
                SettingsSegmentRow(
                    label = "Audio Output",
                    options = listOf("Speaker", "Earpiece"),
                    selectedIndex = if (settings.audioOutput == AudioOutputDevice.EARPIECE) 1 else 0,
                    onSelectIndex = { idx ->
                        onSelectAudioOutput(
                            if (idx == 1) AudioOutputDevice.EARPIECE else AudioOutputDevice.SPEAKER
                        )
                    },
                )
            }

            // Group 3: Data
            SettingsSection(title = "DATA") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable { showClearDecksConfirm = true }
                        .padding(horizontal = 16.dp)
                        .testTag("clear_custom_decks_button"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Clear Custom Decks",
                        style = WhoTextTokens.LabelLg,
                        color = WhoColors.Destructive,
                    )
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = null,
                        tint = WhoColors.Destructive,
                        modifier = Modifier.size(18.dp),
                    )
                }
                HorizontalDivider(color = WhoColors.LightOutline)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable { showResetCacheConfirm = true }
                        .padding(horizontal = 16.dp)
                        .testTag("reset_cache_button"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Reset Cache",
                        style = WhoTextTokens.LabelLg,
                        color = WhoColors.Destructive,
                    )
                    Icon(
                        imageVector = Icons.Filled.RestartAlt,
                        contentDescription = null,
                        tint = WhoColors.Destructive,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }

    if (showClearDecksConfirm) {
        AlertDialog(
            onDismissRequest = { showClearDecksConfirm = false },
            containerColor = WhoColors.LightSurfaceCard,
            title = { Text("Clear Custom Decks?", style = WhoTextTokens.HeadlineMd) },
            text = {
                Text(
                    "This removes all custom decks saved to your account. Classic (24) stays available.",
                    style = WhoTextTokens.BodyMd,
                    color = WhoColors.LightMuted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDecksConfirm = false
                        onClearCustomDecks()
                    },
                ) {
                    Text("Clear", color = WhoColors.Destructive, style = WhoTextTokens.LabelLg)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDecksConfirm = false }) {
                    Text("Cancel", color = WhoColors.LightOnSurface, style = WhoTextTokens.LabelLg)
                }
            },
        )
    }

    if (showResetCacheConfirm) {
        AlertDialog(
            onDismissRequest = { showResetCacheConfirm = false },
            containerColor = WhoColors.LightSurfaceCard,
            title = { Text("Reset Cache?", style = WhoTextTokens.HeadlineMd) },
            text = {
                Text(
                    "This resets your local gameplay, voice preferences, and selected deck back to defaults.",
                    style = WhoTextTokens.BodyMd,
                    color = WhoColors.LightMuted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetCacheConfirm = false
                        onResetCache()
                    },
                ) {
                    Text("Reset", color = WhoColors.Destructive, style = WhoTextTokens.LabelLg)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetCacheConfirm = false }) {
                    Text("Cancel", color = WhoColors.LightOnSurface, style = WhoTextTokens.LabelLg)
                }
            },
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = WhoTextTokens.LabelSm,
            color = WhoColors.LightMuted,
        )
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = WhoColors.LightSurface,
            border = BorderStroke(1.dp, WhoColors.LightOutline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = WhoTextTokens.BodyMd,
            color = WhoColors.LightOnSurface,
        )
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(width = 48.dp, height = 28.dp)
                .clip(CircleShape)
                .background(if (checked) WhoColors.LightPrimary else WhoColors.LightOutline)
                .padding(4.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(WhoColors.LightSurfaceCard),
            )
        }
    }
}

@Composable
private fun SettingsSegmentRow(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = WhoTextTokens.BodyMd,
            color = WhoColors.LightOnSurface,
        )
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = WhoColors.LightSurfaceCard,
            border = BorderStroke(1.dp, WhoColors.LightOutline),
        ) {
            Row(
                modifier = Modifier.padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                options.forEachIndexed { index, option ->
                    val selected = index == selectedIndex
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) WhoColors.LightPrimary else WhoColors.LightSurfaceCard)
                            .clickable { onSelectIndex(index) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = option,
                            style = WhoTextTokens.LabelSm,
                            color = if (selected) WhoColors.LightOnPrimary else WhoColors.LightMuted,
                        )
                    }
                }
            }
        }
    }
}
