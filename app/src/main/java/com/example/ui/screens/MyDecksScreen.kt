package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.ZipImportResult
import com.example.model.ClassicDeck
import com.example.model.Deck
import com.example.ui.components.CharacterAvatar
import com.example.ui.theme.WhoColors
import com.example.ui.theme.WhoTextTokens
import com.example.viewmodel.UiState
import kotlinx.coroutines.launch

private enum class DecksBrowserTab {
    MY_DECKS,
    PUBLIC,
}

@Composable
fun MyDecksScreen(
    activeDeckId: String,
    currentGuestId: String,
    customDecksState: UiState<List<Deck>>,
    publicDecksState: UiState<List<Deck>>,
    onSelectDeck: (String) -> Unit,
    onCreateNewDeck: () -> Unit,
    onEditDeck: (Deck) -> Unit,
    onImportZip: suspend (Uri) -> ZipImportResult,
    onOpenImportedDeckEditor: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val scope = rememberCoroutineScope()
    val customDecks = (customDecksState as? UiState.Success)?.data ?: emptyList()
    val publicDecks = (publicDecksState as? UiState.Success)?.data ?: emptyList()
    val myDecks = remember(customDecks) { listOf(ClassicDeck.deck) + customDecks }

    var selectedTab by remember { mutableStateOf(DecksBrowserTab.MY_DECKS) }
    var pendingSelectedId by remember { mutableStateOf(activeDeckId.ifBlank { ClassicDeck.ID }) }
    var isImportingZip by remember { mutableStateOf(false) }
    var previewDeck by remember { mutableStateOf<Deck?>(null) }

    LaunchedEffect(activeDeckId) {
        if (activeDeckId.isNotBlank()) {
            pendingSelectedId = activeDeckId
        }
    }

    val zipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isImportingZip = true
                val result = onImportZip(uri)
                isImportingZip = false
                if (result is ZipImportResult.Success) {
                    onOpenImportedDeckEditor()
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WhoColors.LightSurface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 20.dp),
    ) {
        // Top Bar: Back + My Decks + "+ New Deck"
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    onClick = onBack,
                    shape = RoundedCornerShape(12.dp),
                    color = WhoColors.LightSurfaceCard,
                    border = BorderStroke(1.dp, WhoColors.LightOutline),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("decks_back_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to home",
                            tint = WhoColors.LightOnSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Text(
                    text = "My Decks",
                    style = WhoTextTokens.HeadlineMd,
                    color = WhoColors.LightOnSurface,
                )
            }

            Button(
                onClick = onCreateNewDeck,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WhoColors.LightPrimary,
                    contentColor = WhoColors.LightOnPrimary,
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("new_deck_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = "New Deck", style = WhoTextTokens.LabelSm)
            }
        }

        Text(
            text = "Select a deck to play with, browse public decks, or import a ZIP up to 24 characters.",
            style = WhoTextTokens.BodyMd,
            color = WhoColors.LightMuted,
            modifier = Modifier.padding(bottom = 12.dp),
        )

        // Compact Tabs ("My Decks" / "Public") + "Import ZIP" action
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DecksTabChip(
                    label = "My Decks",
                    selected = selectedTab == DecksBrowserTab.MY_DECKS,
                    onClick = { selectedTab = DecksBrowserTab.MY_DECKS },
                    testTag = "tab_my_decks",
                )
                DecksTabChip(
                    label = "Public",
                    selected = selectedTab == DecksBrowserTab.PUBLIC,
                    onClick = { selectedTab = DecksBrowserTab.PUBLIC },
                    testTag = "tab_public_decks",
                )
            }

            OutlinedButton(
                onClick = {
                    zipLauncher.launch(
                        arrayOf(
                            "application/zip",
                            "application/x-zip-compressed",
                            "application/octet-stream",
                        )
                    )
                },
                enabled = !isImportingZip,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, WhoColors.LightOutline),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = WhoColors.LightSurfaceCard,
                    contentColor = WhoColors.LightOnSurface,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("import_zip_button"),
            ) {
                if (isImportingZip) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = WhoColors.LightOnSurface,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.FolderZip,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isImportingZip) "Importing..." else "Import ZIP",
                    style = WhoTextTokens.LabelSm,
                    maxLines = 1,
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            if (selectedTab == DecksBrowserTab.MY_DECKS) {
                items(myDecks, key = { it.id }) { deck ->
                    val isSelected = deck.id == pendingSelectedId
                    val isActive = deck.id == activeDeckId
                    DeckListItemCard(
                        deck = deck,
                        isSelected = isSelected,
                        isActive = isActive,
                        isPublicTab = false,
                        isMine = true,
                        onClick = {
                            if (deck.isPlayable) {
                                pendingSelectedId = deck.id
                            } else {
                                onEditDeck(deck)
                            }
                        },
                        onEdit = { onEditDeck(deck) },
                        onPreview = { previewDeck = deck },
                    )
                }

                if (customDecksState is UiState.Loading) {
                    item(key = "loading_decks") {
                        SyncingDecksRow("Syncing custom decks...")
                    }
                } else if (customDecksState is UiState.Error) {
                    item(key = "error_decks") {
                        DecksErrorBanner(customDecksState.message)
                    }
                }
            } else {
                items(publicDecks, key = { "pub_${it.id}" }) { deck ->
                    val isSelected = deck.id == pendingSelectedId
                    val isActive = deck.id == activeDeckId
                    val isMine = deck.authorUid == currentGuestId || deck.userId == currentGuestId
                    DeckListItemCard(
                        deck = deck,
                        isSelected = isSelected,
                        isActive = isActive,
                        isPublicTab = true,
                        isMine = isMine,
                        onClick = {
                            if (deck.isPlayable) {
                                pendingSelectedId = deck.id
                            }
                        },
                        onEdit = { onEditDeck(deck) },
                        onPreview = { previewDeck = deck },
                    )
                }

                when (publicDecksState) {
                    is UiState.Loading -> {
                        item(key = "loading_public_decks") {
                            SyncingDecksRow("Loading public decks...")
                        }
                    }
                    is UiState.Error -> {
                        item(key = "error_public_decks") {
                            DecksErrorBanner(publicDecksState.message)
                        }
                    }
                    is UiState.Success -> {
                        if (publicDecks.isEmpty()) {
                            item(key = "empty_public_decks") {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = WhoColors.LightSurfaceCard,
                                    border = BorderStroke(1.dp, WhoColors.LightOutline),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(20.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = "No public decks yet",
                                            style = WhoTextTokens.TitleMd,
                                            color = WhoColors.LightOnSurface,
                                        )
                                        Text(
                                            text = "Toggle any 12–24 card deck to Public in the Deck Editor to share it here.",
                                            style = WhoTextTokens.BodyMd,
                                            color = WhoColors.LightMuted,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Thumb-Zone Primary Action
        OutlinedButton(
            onClick = {
                onSelectDeck(pendingSelectedId)
                onBack()
            },
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, WhoColors.LightOutline),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = WhoColors.LightSurfaceCard,
                contentColor = WhoColors.LightOnSurface,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .heightIn(min = 56.dp)
                .testTag("use_selected_deck_button"),
        ) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = "Use Selected Deck", style = WhoTextTokens.LabelLg)
        }
    }

    val deckToPreview = previewDeck
    if (deckToPreview != null) {
        PublicDeckPreviewDialog(
            deck = deckToPreview,
            onDismiss = { previewDeck = null },
            onPlayDeck = {
                previewDeck = null
                onSelectDeck(deckToPreview.id)
                onBack()
            },
        )
    }
}

@Composable
private fun DecksTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) WhoColors.LightPrimary else WhoColors.LightSurfaceCard,
        border = BorderStroke(1.dp, if (selected) WhoColors.LightPrimary else WhoColors.LightOutline),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTag),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(
                text = label,
                style = WhoTextTokens.LabelSm,
                color = if (selected) WhoColors.LightOnPrimary else WhoColors.LightOnSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SyncingDecksRow(message: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            color = WhoColors.LightMuted,
            strokeWidth = 2.dp,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = message,
            style = WhoTextTokens.BodyMd,
            color = WhoColors.LightMuted,
        )
    }
}

@Composable
private fun DecksErrorBanner(message: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = WhoColors.PlayerOneSurface,
        border = BorderStroke(1.dp, WhoColors.PlayerOne),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = message,
            style = WhoTextTokens.BodyMd,
            color = WhoColors.OnPlayerOneSurface,
            modifier = Modifier.padding(14.dp),
        )
    }
}

@Composable
private fun DeckListItemCard(
    deck: Deck,
    isSelected: Boolean,
    isActive: Boolean,
    isPublicTab: Boolean,
    isMine: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onPreview: () -> Unit,
) {
    val playable = deck.isPlayable
    val outlineColor = WhoColors.LightOutline
    val cardModifier = if (playable) {
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(WhoColors.LightSurfaceCard)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) WhoColors.LightPrimary else WhoColors.LightOutline,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
    } else {
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(WhoColors.LightSurfaceCard)
            .drawBehind {
                drawRoundRect(
                    color = outlineColor,
                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                    ),
                )
            }
            .clickable(onClick = onClick)
    }

    Row(
        modifier = cardModifier
            .padding(16.dp)
            .testTag("deck_card_${deck.id}"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 3-Avatar Preview Stack
            val previewChars = deck.characters.take(3)
            Box(
                modifier = Modifier.width(
                    when (previewChars.size) {
                        0 -> 40.dp
                        1 -> 40.dp
                        2 -> 70.dp
                        else -> 98.dp
                    }
                ),
                contentAlignment = Alignment.CenterStart,
            ) {
                previewChars.forEachIndexed { index, character ->
                    Box(
                        modifier = Modifier
                            .offset(x = (index * 28).dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(WhoColors.LightSurfaceCard)
                            .border(2.dp, WhoColors.LightSurfaceCard, CircleShape)
                            .padding(1.dp)
                            .clip(CircleShape),
                    ) {
                        CharacterAvatar(
                            character = character,
                            modifier = Modifier.fillMaxSize(),
                            cornerRadiusDp = 20,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = deck.name,
                        style = WhoTextTokens.TitleMd,
                        color = WhoColors.LightOnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isActive) {
                        Surface(
                            shape = RoundedCornerShape(9999.dp),
                            color = WhoColors.LightPrimary,
                        ) {
                            Text(
                                text = "Active",
                                style = WhoTextTokens.LabelSm,
                                color = WhoColors.LightOnPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    } else if (!isPublicTab && deck.isPublic) {
                        Surface(
                            shape = RoundedCornerShape(9999.dp),
                            color = WhoColors.PlayerTwoSurface,
                        ) {
                            Text(
                                text = "Public",
                                style = WhoTextTokens.LabelSm,
                                color = WhoColors.OnPlayerTwoSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                Text(
                    text = when {
                        deck.builtIn -> "Built-in deck"
                        isPublicTab -> if (isMine) "Shared by you" else "Community deck"
                        playable && deck.isPublic -> "Custom · Public"
                        playable -> "Custom deck"
                        else -> "Add ${12 - deck.characters.size} more to play (min 12)"
                    },
                    style = WhoTextTokens.BodyMd,
                    color = if (!playable && !deck.builtIn) {
                        WhoColors.OnPlayerOneSurface
                    } else {
                        WhoColors.LightMuted
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = WhoColors.LightSurface,
                border = BorderStroke(1.dp, WhoColors.LightOutline),
            ) {
                Text(
                    text = "${deck.characters.size} / 24",
                    style = WhoTextTokens.MonoSm,
                    color = if (playable) WhoColors.LightOnSurface else WhoColors.LightMuted,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }

            if (isPublicTab) {
                Surface(
                    onClick = onPreview,
                    shape = RoundedCornerShape(12.dp),
                    color = WhoColors.LightSurface,
                    border = BorderStroke(1.dp, WhoColors.LightOutline),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("preview_deck_${deck.id}"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Visibility,
                            contentDescription = "Preview ${deck.name} deck",
                            tint = WhoColors.LightOnSurface,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else if (!deck.builtIn) {
                Surface(
                    onClick = onEdit,
                    shape = RoundedCornerShape(12.dp),
                    color = WhoColors.LightSurface,
                    border = BorderStroke(1.dp, WhoColors.LightOutline),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("edit_deck_${deck.id}"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit ${deck.name} deck",
                            tint = WhoColors.LightOnSurface,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PublicDeckPreviewDialog(
    deck: Deck,
    onDismiss: () -> Unit,
    onPlayDeck: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = WhoColors.LightSurfaceCard,
            border = BorderStroke(1.dp, WhoColors.LightOutline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Public,
                            contentDescription = null,
                            tint = WhoColors.PlayerTwo,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = deck.name,
                            style = WhoTextTokens.HeadlineMd,
                            color = WhoColors.LightOnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Surface(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(10.dp),
                        color = WhoColors.LightSurface,
                        border = BorderStroke(1.dp, WhoColors.LightOutline),
                        modifier = Modifier.size(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close preview",
                                tint = WhoColors.LightOnSurface,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                Text(
                    text = "${deck.characters.size} characters · Ready for Pass & Play or Online",
                    style = WhoTextTokens.BodyMd,
                    color = WhoColors.LightMuted,
                )

                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(290.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(deck.characters, key = { it.id }) { character ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            CharacterAvatar(
                                character = character,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .border(1.dp, WhoColors.LightOutline, RoundedCornerShape(8.dp)),
                                cornerRadiusDp = 8,
                            )
                            Text(
                                text = character.name,
                                style = WhoTextTokens.LabelSm,
                                color = WhoColors.LightOnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Button(
                    onClick = onPlayDeck,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WhoColors.LightPrimary,
                        contentColor = WhoColors.LightOnPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("use_previewed_public_deck"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Use This Deck", style = WhoTextTokens.LabelLg)
                }
            }
        }
    }
}
